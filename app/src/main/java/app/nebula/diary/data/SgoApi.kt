package app.nebula.diary.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class SessionExpiredException : IOException("Сессия истекла — войдите снова")

/**
 * Клиент внутреннего REST API «Сетевой Город. Образование».
 * Авторизация: заголовок `at` + cookie сессии, полученные после входа через Госуслуги.
 */
class SgoApi(private val session: SessionStore) {

    companion object {
        const val BASE = "https://sgo.cit73.ru"
        const val DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36"

        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            explicitNulls = false
            isLenient = true
        }

        /** JS для страницы СГО после входа: рабочий токен `at` и refresh-токен из localStorage. */
        /**
         * Скрипт для страниц sgo.cit73.ru (до загрузки страницы): ловит ответ на вход /webapi/auth/login
         * и сохраняет свежий refresh-токен в localStorage['nebula-rt'] — самый надёжный источник ключа.
         */
        const val SGO_AUTH_HOOK = "(function(){if(window.__nebulaSgo)return;window.__nebulaSgo=1;" +
            "function keep(o){try{if(o&&o.refreshToken){localStorage.setItem('nebula-rt',o.refreshToken);localStorage.setItem('nebula-rt-t',String(Date.now()))}}catch(e){}}" +
            "var oo=XMLHttpRequest.prototype.open,os=XMLHttpRequest.prototype.send;" +
            "XMLHttpRequest.prototype.open=function(m,u){this.__nu=String(u);return oo.apply(this,arguments)};" +
            "XMLHttpRequest.prototype.send=function(){var x=this;if(x.__nu&&x.__nu.indexOf('auth/login')>=0){" +
            "x.addEventListener('load',function(){try{keep(typeof x.response==='object'&&x.response?x.response:JSON.parse(x.responseText))}catch(e){}})}" +
            "return os.apply(this,arguments)};" +
            "if(window.fetch){var of=window.fetch;window.fetch=function(i){var u=(typeof i==='string')?i:((i&&i.url)||'');" +
            "var p=of.apply(this,arguments);if(u.indexOf('auth/login')>=0){p.then(function(r){r.clone().json().then(keep).catch(function(){})}).catch(function(){})}return p}}" +
            "})();"

        const val EXTRACT_JS = "(function(){var at='',rt='',src='';" +
            "try{at=(window.appContext&&window.appContext.at)||''}catch(e){}" +
            "try{var tt=+(localStorage.getItem('nebula-rt-t')||0);if(Date.now()-tt<180000){rt=localStorage.getItem('nebula-rt')||'';if(rt)src='resp'}}catch(e){}" +
            "if(!rt){try{var l=JSON.parse(localStorage.getItem('refresh-tokens-store')||'[]');" +
            "for(var i=l.length-1;i>=0;i--){if(l[i]&&l[i].refreshToken){rt=l[i].refreshToken;src='store';break}}}catch(e){}}" +
            "return JSON.stringify({at:at,rt:rt,src:src});})()"

        data class Extracted(val at: String, val refreshToken: String?, val source: String)

        /** Разбор результата evaluateJavascript(EXTRACT_JS). source: "resp" — из ответа сервера, "store" — из хранилища. */
        fun parseExtract(raw: String?): Extracted = runCatching {
            val inner = json.decodeFromString<String>(raw ?: "\"\"")
            val o = json.parseToJsonElement(inner) as kotlinx.serialization.json.JsonObject
            fun s(k: String) = (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
            Extracted(s("at"), s("rt").takeIf { it.isNotBlank() }, s("src"))
        }.getOrDefault(Extracted("", null, ""))

        fun esiaLoginUrl(role: Int) = "$BASE/webapi/sso/esia/login?esia_permissions=1&esia_role=$role"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .build()

    private suspend fun raw(method: String, path: String, params: Map<String, Any?> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            val url = "$BASE/webapi/$path".toHttpUrl().newBuilder().apply {
                params.forEach { (k, v) -> if (v != null) addQueryParameter(k, v.toString()) }
            }.build()
            val builder = Request.Builder()
                .url(url)
                .header("at", session.at.orEmpty())
                .header("Cookie", session.cookies.orEmpty())
                .header("Referer", "$BASE/")
                .header("Accept", "application/json, text/plain, */*")
                .header("User-Agent", session.userAgent ?: DEFAULT_UA)
            if (method == "POST") builder.post(ByteArray(0).toRequestBody()) else builder.get()

            client.newCall(builder.build()).execute().use { r ->
                if (r.code == 401 || r.code == 403) throw SessionExpiredException()
                if (!r.isSuccessful) throw IOException("Сервер ответил ${r.code}")
                r.body?.string().orEmpty()
            }
        }

    private suspend inline fun <reified T> get(path: String, params: Map<String, Any?> = emptyMap()): T =
        json.decodeFromString(raw("GET", path, params))

    suspend fun context(): SgoContext = get("context")
    suspend fun diaryInit(): DiaryInit = get("student/diary/init")
    suspend fun currentYear(): SchoolYear = get("years/current")
    suspend fun assignmentTypes(): List<AssignmentType> = get("grade/assignment/types", mapOf("all" to false))
    suspend fun dashboard(): Dashboard = get("dashboard")

    suspend fun diary(start: LocalDate, end: LocalDate): Diary = get(
        "student/diary",
        mapOf(
            "studentId" to session.studentId,
            "yearId" to session.yearId,
            "schoolId" to session.schoolId.takeIf { it != 0 },
            "weekStart" to start.toString(),
            "weekEnd" to end.toString(),
            "withLaAssigns" to true,
        ),
    )

    /** Просроченные обязательные задания (то, что не сдано). */
    suspend fun pastMandatory(start: LocalDate, end: LocalDate): List<Assignment> = get(
        "student/diary/pastMandatory",
        mapOf(
            "studentId" to session.studentId,
            "yearId" to session.yearId,
            "schoolId" to session.schoolId.takeIf { it != 0 },
            "weekStart" to start.toString(),
            "weekEnd" to end.toString(),
        ),
    )

    suspend fun assignDetails(id: Long): AssignDetails =
        get("student/diary/assigns/$id", mapOf("studentId" to session.studentId))

    data class RefreshResult(val at: String, val refreshToken: String?, val cookies: String)

    /**
     * Вход по refresh-токену (LoginType.Refresh = 9), как веб-версия СГО при «запомненном» аккаунте.
     * Новая серверная сессия: свои cookie, новый `at`, иногда — новый refresh-токен.
     */
    suspend fun refreshLogin(refreshToken: String): RefreshResult = withContext(Dispatchers.IO) {
        // 1) чистая сессия; 2) с cookie встроенного браузера (ключ может быть привязан к «устройству»)
        val errors = mutableListOf<String>()
        for (withBrowserCookies in listOf(false, true)) {
            try {
                return@withContext refreshAttempt(refreshToken, withBrowserCookies)
            } catch (e: IOException) {
                errors += (if (withBrowserCookies) "с cookie: " else "чистая: ") + e.message
            }
        }
        throw IOException(errors.joinToString(" | "))
    }

    private fun refreshAttempt(refreshToken: String, withBrowserCookies: Boolean): RefreshResult {
        val store = mutableMapOf<String, okhttp3.Cookie>()
        val baseUrl = BASE.toHttpUrl()
        if (withBrowserCookies) {
            session.cookies.orEmpty().split(';').map { it.trim() }.filter { '=' in it }.forEach { kv ->
                okhttp3.Cookie.parse(baseUrl, kv)?.let { store[it.name] = it }
            }
        }
        val jar = object : okhttp3.CookieJar {
            override fun saveFromResponse(url: okhttp3.HttpUrl, cookies: List<okhttp3.Cookie>) {
                cookies.forEach { store[it.name] = it }
            }
            override fun loadForRequest(url: okhttp3.HttpUrl): List<okhttp3.Cookie> = store.values.toList()
        }
        val c = client.newBuilder().cookieJar(jar).build()
        val ua = session.userAgent ?: DEFAULT_UA
        fun req(path: String) = Request.Builder()
            .url("$BASE/webapi/$path")
            .header("Referer", "$BASE/")
            .header("Accept", "application/json, text/plain, */*")
            .header("User-Agent", ua)

        c.newCall(req("logindata").get().build()).execute().close()
        val form = okhttp3.FormBody.Builder()
            .add("LoginType", "9")
            .add("grant_type", "refresh_token")
            .add("refresh_token", refreshToken)
            .build()
        return c.newCall(req("auth/login").post(form).build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) {
                val msg = runCatching {
                    ((json.parseToJsonElement(text) as kotlinx.serialization.json.JsonObject)["message"]
                        as kotlinx.serialization.json.JsonPrimitive).content
                }.getOrNull() ?: text.take(160)
                throw IOException("HTTP ${r.code}: $msg")
            }
            val obj = json.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject
                ?: throw IOException("refresh: неожиданный ответ")
            fun str(k: String) = (obj[k] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content
            val at = str("at") ?: str("accessToken") ?: throw IOException("refresh: нет токена")
            RefreshResult(
                at = at,
                refreshToken = str("refreshToken"),
                cookies = store.values.joinToString("; ") { "${it.name}=${it.value}" },
            )
        }
    }

    /** Продлевает серверную сессию (как веб-версия СГО). */
    suspend fun keepAlive() {
        raw("GET", "context/keepAlive", mapOf("token" to session.at))
    }

    suspend fun logout() {
        runCatching { raw("POST", "auth/logout") }
    }
}
