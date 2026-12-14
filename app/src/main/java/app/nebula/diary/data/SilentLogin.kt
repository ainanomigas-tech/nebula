package app.nebula.diary.data

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlin.coroutines.resume

/**
 * Тихий автовход: невидимый WebView проходит вход через Госуслуги,
 * используя уже сохранённую сессию Госуслуг (cookie во встроенном браузере).
 * Если Госуслуги просят ввести данные или подтвердить вход — возвращает null,
 * и тогда нужен обычный вход.
 */
class SilentLogin(private val app: Context, private val log: (String) -> Unit = {}) {

    data class Result(val at: String, val cookies: String, val refreshToken: String? = null)

    @SuppressLint("SetJavaScriptEnabled")
    /** Адрес без параметров — для журнала (токены и коды в query не пишем). */
    private fun short(u: String?) = u.orEmpty().substringBefore('?').substringBefore('#').removePrefix("https://")

    @Volatile private var lastUrl = ""

    companion object {
        /**
         * Страница СГО после Госуслуг: «С учётной записью портала Госуслуг связаны следующие пользователи…
         * [Иванов Иван (МБОУ …)] [Войти] [Выйти]». Пользователь в списке уже выбран — нажимаем «Войти».
         * «Выйти» и «Нет нужной организации» не трогаем.
         */
        const val CHOOSER_JS = "(function(){try{var t=(document.body&&document.body.innerText)||'';" +
            "if(t.indexOf('связаны следующие пользовател')<0&&t.indexOf('Выберите того пользователя')<0)return 'no';" +
            "var els=[].slice.call(document.querySelectorAll('button,input[type=submit],input[type=button],a'));" +
            "var b=els.filter(function(e){var s=((e.innerText||e.value||'')+'').trim();return s==='Войти'&&e.offsetParent!==null&&!e.disabled})[0];" +
            "if(!b)return 'nobtn';b.click();return 'clicked'}catch(e){return 'err'}})()"
    }

    /** Нажимает «Войти» на странице выбора пользователя СГО (если она открыта). */
    private fun tryChooser(view: WebView, main: Handler, attempt: Int, isDone: () -> Boolean) {
        if (isDone() || attempt > 20) return
        view.evaluateJavascript(CHOOSER_JS) { r ->
            when (r?.trim('"')) {
                "clicked" -> log("Тихий вход: выбран пользователь СГО, нажал «Войти»")
                "no", "nobtn", "err", null -> main.postDelayed({ tryChooser(view, main, attempt + 1, isDone) }, 500)
            }
        }
    }

    suspend fun obtain(role: Int, userAgent: String?): Result? = withContext(Dispatchers.Main) {
        lastUrl = ""
        val r = withTimeoutOrNull(40_000) { obtainInner(role, userAgent) }
        if (r == null) log("Тихий вход: остановился на ${short(lastUrl).ifBlank { "(страница не загрузилась)" }}")
        r
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun obtainInner(role: Int, userAgent: String?): Result? = run {
            suspendCancellableCoroutine { cont ->
                val main = Handler(Looper.getMainLooper())
                val wv = WebView(app)
                var done = false

                fun finish(r: Result?) {
                    if (done) return
                    done = true
                    main.post {
                        runCatching { wv.stopLoading(); wv.destroy() }
                    }
                    if (cont.isActive) cont.resume(r)
                }

                fun poll(view: WebView, attempt: Int) {
                    if (done) return
                    view.evaluateJavascript(SgoApi.EXTRACT_JS) { raw ->
                        val ex = SgoApi.parseExtract(raw)
                        val at = ex.at
                        val rt = ex.refreshToken.takeIf { ex.source == "resp" }
                        if (at.isNotBlank()) {
                            CookieManager.getInstance().flush()
                            finish(Result(at, CookieManager.getInstance().getCookie(SgoApi.BASE).orEmpty(), rt))
                        } else if (attempt < 40) {
                            // токена ещё нет — возможно, открыта страница выбора пользователя
                            if (attempt % 3 == 0) view.evaluateJavascript(CHOOSER_JS) { r ->
                                if (r?.trim('"') == "clicked") log("Тихий вход: выбран пользователь СГО, нажал «Войти»")
                            }
                            main.postDelayed({ poll(view, attempt + 1) }, 400)
                        } else {
                            finish(null)
                        }
                    }
                }

                wv.settings.javaScriptEnabled = true
                wv.settings.domStorageEnabled = true
                if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    androidx.webkit.WebViewCompat.addDocumentStartJavaScript(wv, SgoApi.SGO_AUTH_HOOK, setOf(SgoApi.BASE))
                }
                if (!userAgent.isNullOrBlank()) wv.settings.userAgentString = userAgent
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
                wv.webViewClient = object : WebViewClient() {
                    // Никаких внешних приложений в тихом режиме
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                        request.url.scheme != "http" && request.url.scheme != "https"

                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) = Unit

                    override fun onPageFinished(view: WebView, url: String?) {
                        val u = url.orEmpty()
                        lastUrl = u
                        when {
                            u.startsWith(SgoApi.BASE) && u.contains("/app/") -> poll(view, 0)
                            // СГО после Госуслуг просит выбрать пользователя — жмём «Войти»
                            u.startsWith(SgoApi.BASE) -> tryChooser(view, main, 0) { done }
                            // Госуслуги показывают форму входа — нужен пользователь
                            u.startsWith("https://esia.gosuslugi.ru/login") ->
                                main.postDelayed({ if (view.url.orEmpty().startsWith("https://esia.gosuslugi.ru/login")) finish(null) }, 5000)
                        }
                    }
                }
                cont.invokeOnCancellation { main.post { if (!done) { done = true; runCatching { wv.destroy() } } } }
                wv.loadUrl(SgoApi.esiaLoginUrl(role))
            }
        }
}
