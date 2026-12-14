package app.nebula.diary.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import app.nebula.diary.ui.components.NebulaLogo
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.nebula.diary.Graph
import app.nebula.diary.data.SgoApi
import app.nebula.diary.ui.components.GlassBox
import app.nebula.diary.ui.components.GradientText
import app.nebula.diary.ui.components.bounceClick
import app.nebula.diary.ui.components.rounded
import app.nebula.diary.ui.components.glass
import app.nebula.diary.ui.theme.LocalAccent
import app.nebula.diary.ui.theme.NebulaColors
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

const val GOSUSLUGI_PACKAGE = "ru.rostel"

fun isGosuslugiInstalled(context: Context): Boolean =
    runCatching { context.packageManager.getPackageInfo(GOSUSLUGI_PACKAGE, 0); true }.getOrDefault(false)

// ------------------------------------------------------------------------------------------------
// Экран приветствия
// ------------------------------------------------------------------------------------------------

@Composable
fun WelcomeScreen(notice: String?, restoring: Boolean = false, onLogin: (role: Int, viaApp: Boolean) -> Unit) {
    val accent = LocalAccent.current
    val context = LocalContext.current
    val hasApp = remember { isGosuslugiInstalled(context) }
    var role by rememberSaveable { mutableIntStateOf(1) }
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    // Поэтапное появление: логотип → заголовок → панель
    val aLogo by animateFloatAsState(if (appeared) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 120f), label = "l")
    val aText by animateFloatAsState(if (appeared) 1f else 0f, tween(700, delayMillis = 180), label = "t")
    val aPanel by animateFloatAsState(if (appeared) 1f else 0f, spring(dampingRatio = 0.85f, stiffness = 140f), label = "p")

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        NebulaLogo(
            170.dp,
            Modifier.graphicsLayer {
                alpha = aLogo.coerceIn(0f, 1f)
                val s = 0.6f + 0.4f * aLogo
                scaleX = s; scaleY = s
            },
        )
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.graphicsLayer { alpha = aText; translationY = (1f - aText) * 40f },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GradientText("Nebula", MaterialTheme.typography.displayLarge.copy(fontSize = 60.sp))
            Spacer(Modifier.height(4.dp))
            Text(
                "Оценки, домашка и расписание —\nкрасиво и всегда под рукой",
                style = MaterialTheme.typography.bodyLarge,
                color = NebulaColors.TextDim,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.weight(1f))

        // Стеклянная панель входа
        Column(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = aPanel.coerceIn(0f, 1f); translationY = (1f - aPanel) * 160f }
                .glass(RoundedCornerShape(rounded(32.dp)))
                .padding(14.dp),
        ) {
            AnimatedVisibility(restoring, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Row(Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = accent.primary, strokeWidth = 2.5.dp)
                    Spacer(Modifier.size(12.dp))
                    Text("Восстанавливаю вход…", color = NebulaColors.Text, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (notice != null && !restoring) {
                Text(notice, Modifier.padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 14.dp), color = NebulaColors.Mark3, style = MaterialTheme.typography.bodyMedium)
            }

            // Ученик / Родитель — «жидкий» переключатель
            val pos by animateFloatAsState(if (role == 1) 0f else 1f, spring(dampingRatio = 0.72f, stiffness = 380f), label = "seg")
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(rounded(18.dp)))
                    .background(NebulaColors.Overlay.copy(alpha = 0.06f))
                    .padding(4.dp),
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val half = maxWidth / 2
                    Box(
                        Modifier
                            .offset(x = half * pos)
                            .width(half)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(rounded(14.dp)))
                            .background(NebulaColors.Overlay.copy(alpha = 0.14f)),
                    )
                    Row(Modifier.fillMaxSize()) {
                        listOf(1 to "Ученик", 2 to "Родитель").forEach { (r, label) ->
                            Box(
                                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(rounded(14.dp))).bounceClick { role = r },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(label, style = MaterialTheme.typography.labelLarge, color = if (role == r) NebulaColors.Text else NebulaColors.TextDim)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    // Только логин и пароль Госуслуг: подтверждение в приложении Госуслуг на том же телефоне
                    // не поддерживается (приложение открывает сканер QR), поэтому этот путь убран
                    .bounceClick { onLogin(role, false) }
                    .clip(RoundedCornerShape(rounded(20.dp)))
                    .background(accent.brush),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Войти через Госуслуги", color = accent.on, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("логин и пароль Госуслуг", color = accent.on.copy(alpha = 0.65f), fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Неофициальный клиент «Сетевой Город. Образование» · sgo.cit73.ru\nNebula не видит и не хранит ваш пароль от Госуслуг",
            style = MaterialTheme.typography.labelSmall,
            color = NebulaColors.TextFaint,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = aText },
        )
    }
}

// ------------------------------------------------------------------------------------------------
// Вход через ЕСИА (WebView)
// ------------------------------------------------------------------------------------------------

/**
 * Скрипт для страницы входа Госуслуг (esia.gosuslugi.ru):
 *  1) включает способ «Вход по QR-коду»;
 *  2) перехватывает ответ qr/generate и собирает ту же ссылку, что зашита в QR
 *     (gosuslugi://auth/signed_token=...), и передаёт её в приложение.
 * Страница сама ждёт подтверждения (EventSource) и после него продолжает вход.
 */
private const val ESIA_QR_HOOK = """
(function(){
  if (window.__nebulaHooked) return; window.__nebulaHooked = true;
  function report(o){
    try {
      if (o && o.signed_token) {
        var link = 'gosuslugi://' + (o.type || 'auth') + '/signed_token=' + o.signed_token + (o.url ? '&url=' + o.url : '');
        NebulaBridge.onQr(link);
      }
    } catch(e) {}
  }
  var oo = XMLHttpRequest.prototype.open, os = XMLHttpRequest.prototype.send;
  XMLHttpRequest.prototype.open = function(m, u){ this.__nu = String(u); return oo.apply(this, arguments); };
  XMLHttpRequest.prototype.send = function(){
    var x = this;
    if (x.__nu && x.__nu.indexOf('qr/generate') >= 0) {
      x.addEventListener('load', function(){
        try { report(typeof x.response === 'object' && x.response ? x.response : JSON.parse(x.responseText)); } catch(e) {}
      });
    }
    return os.apply(this, arguments);
  };
  if (window.fetch) {
    var of = window.fetch;
    window.fetch = function(i){
      var u = (typeof i === 'string') ? i : ((i && i.url) || '');
      var p = of.apply(this, arguments);
      if (u.indexOf('qr/generate') >= 0) p.then(function(r){ r.clone().json().then(report).catch(function(){}); }).catch(function(){});
      return p;
    };
  }
  var tries = 0;
  var timer = setInterval(function(){
    tries++;
    if (window.__nebulaQrClicked || tries > 80) { clearInterval(timer); return; }
    var els = document.querySelectorAll('button, a, [role=button]');
    for (var i = 0; i < els.length; i++) {
      var e = els[i];
      var s = (e.textContent || '') + ' ' + (e.getAttribute('aria-label') || '');
      if (/QR/i.test(s) && e.offsetParent !== null) {
        window.__nebulaQrClicked = true; clearInterval(timer); e.click(); return;
      }
    }
  }, 400);
})();
"""

private class EsiaBridge(private val onQrLink: (String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onQr(link: String) {
        if (link.startsWith("gosuslugi://")) main.post { onQrLink(link) }
    }
}

private fun openGosuslugi(context: Context, link: String): Boolean {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(Intent(intent).setPackage(GOSUSLUGI_PACKAGE)); true
    } catch (e: ActivityNotFoundException) {
        try { context.startActivity(intent); true } catch (e2: ActivityNotFoundException) { false }
    }
}

private fun openExternal(context: Context, view: WebView, url: String) {
    val intent = runCatching {
        if (url.startsWith("intent:")) Intent.parseUri(url, Intent.URI_INTENT_SCHEME) else Intent(Intent.ACTION_VIEW, Uri.parse(url))
    }.getOrNull() ?: return
    intent.addCategory(Intent.CATEGORY_BROWSABLE)
    intent.component = null
    intent.selector = null
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        val fallback = intent.getStringExtra("browser_fallback_url")
        if (fallback != null) view.loadUrl(fallback)
        else Toast.makeText(context, "Нужное приложение не установлено", Toast.LENGTH_SHORT).show()
    }
}

private fun desktopUserAgent(mobileUa: String): String {
    val chrome = Regex("Chrome/([\\d.]+)").find(mobileUa)?.groupValues?.get(1) ?: "130.0.0.0"
    return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chrome Safari/537.36"
}

/** JS: открыта ли страница СГО «Запись не найдена / не связан ни один пользователь». */
private const val NOT_LINKED_JS = "(function(){var t=(document.body&&document.body.innerText)||'';" +
    "return (t.indexOf('Запись не найдена')>=0||t.indexOf('не связан ни один пользователь')>=0)?'1':'0'})()"

private fun checkNotLinked(view: WebView, attempt: Int = 0, onFound: () -> Unit) {
    if (attempt > 8) return
    view.evaluateJavascript(NOT_LINKED_JS) { r ->
        if (r?.trim('"') == "1") onFound() else view.postDelayed({ checkNotLinked(view, attempt + 1, onFound) }, 500)
    }
}

/**
 * Забыть вход в Госуслуги во встроенном браузере (cookie esia.gosuslugi.ru и *.gosuslugi.ru) и сессию СГО —
 * чтобы войти другим аккаунтом (например, родителя вместо ученика).
 */
private fun forgetGosuslugiLogin() {
    val cm = CookieManager.getInstance()
    for (url in listOf("https://esia.gosuslugi.ru", "https://www.gosuslugi.ru", "https://gosuslugi.ru", SgoApi.BASE)) {
        val host = android.net.Uri.parse(url).host.orEmpty()
        cm.getCookie(url).orEmpty().split(';').map { it.substringBefore('=').trim() }.filter { it.isNotEmpty() }.forEach { name ->
            cm.setCookie(url, "$name=; Max-Age=0; Path=/")
            cm.setCookie(url, "$name=; Max-Age=0; Path=/; Domain=$host")
            cm.setCookie(url, "$name=; Max-Age=0; Path=/; Domain=.gosuslugi.ru")
        }
    }
    cm.flush()
    android.webkit.WebStorage.getInstance().deleteOrigin("https://esia.gosuslugi.ru")
    android.webkit.WebStorage.getInstance().deleteOrigin(SgoApi.BASE)
}

@Composable
fun EsiaLoginScreen(role: Int, viaApp: Boolean, onBack: () -> Unit, onSuccess: () -> Unit) {
    // Вход только логином и паролем Госуслуг: режим «через приложение Госуслуги (QR)» отключён
    var appMode by rememberSaveable { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    key(appMode) {
        EsiaWebLogin(
            role = role,
            appMode = appMode,
            onBack = onBack,
            onSuccess = onSuccess,
            onUsePassword = { appMode = false },
        )
    }
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
private fun EsiaWebLogin(
    role: Int,
    appMode: Boolean,
    onBack: () -> Unit,
    onSuccess: () -> Unit,
    onUsePassword: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current
    var progress by remember { mutableIntStateOf(0) }
    var finishing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var handled by remember { mutableStateOf(false) }

    // Режим «через приложение»
    var qrLink by remember { mutableStateOf<String?>(null) }
    var appOpened by remember { mutableStateOf(false) }
    var overlay by remember { mutableStateOf(appMode) }

    // СГО: «Запись не найдена — с выбранной учётной записью Госуслуг не связан ни один пользователь»
    var notLinked by remember { mutableStateOf(false) }
    var webRef by remember { mutableStateOf<WebView?>(null) }

    var pendingCamera by remember { mutableStateOf<PermissionRequest?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pendingCamera?.let { if (granted) it.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) else it.deny() }
        pendingCamera = null
    }

    fun extract(view: WebView, attempt: Int = 0) {
        if (handled) return
        view.evaluateJavascript(SgoApi.EXTRACT_JS) { raw ->
            val ex = SgoApi.parseExtract(raw)
            val at = ex.at
            val rt = ex.refreshToken
            Graph.diag.log("Ключ СГО при входе: " + when (ex.source) {
                "resp" -> "взят из ответа сервера"
                "store" -> "взят из хранилища (запасной путь)"
                else -> "не найден"
            })
            if (at.isBlank()) {
                if (attempt < 25) view.postDelayed({ extract(view, attempt + 1) }, 400)
                return@evaluateJavascript
            }
            if (handled) return@evaluateJavascript
            handled = true
            finishing = true
            CookieManager.getInstance().flush()
            val cookies = CookieManager.getInstance().getCookie(SgoApi.BASE).orEmpty()
            val ua = view.settings.userAgentString
            scope.launch {
                runCatching { Graph.repo.completeLogin(at, cookies, ua, role, rt) }
                    .onSuccess { onSuccess() }
                    .onFailure {
                        handled = false; finishing = false
                        error = "Не удалось загрузить профиль: ${it.message}"
                    }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(NebulaColors.Background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).glass(CircleShape).bounceClick(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", tint = NebulaColors.Text) }
                Spacer(Modifier.size(12.dp))
                Column {
                    Text("Вход через Госуслуги", style = MaterialTheme.typography.titleMedium, color = NebulaColors.Text)
                    Text(
                        if (appMode) "Подтверждение в приложении Госуслуги" else "Данные вводятся на сайте Госуслуг",
                        style = MaterialTheme.typography.labelSmall,
                        color = NebulaColors.TextDim,
                    )
                }
            }
            AnimatedVisibility(progress in 1..99, enter = fadeIn(), exit = fadeOut()) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = accent.primary,
                    trackColor = Color.Transparent,
                )
            }
            error?.let {
                Text(it, color = NebulaColors.Mark2, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
            }
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
                factory = { ctx ->
                    WebView(ctx).apply {
                        webRef = this
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        if (appMode) {
                            // QR-вход Госуслуги показывают только «компьютерным» браузерам
                            settings.userAgentString = desktopUserAgent(settings.userAgentString)
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            addJavascriptInterface(EsiaBridge { link ->
                                qrLink = link
                                if (!appOpened) {
                                    appOpened = true
                                    if (!openGosuslugi(ctx, link)) {
                                        error = "Приложение Госуслуги не открылось — войдите по паролю"
                                        overlay = false
                                    }
                                }
                            }, "NebulaBridge")
                            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                                WebViewCompat.addDocumentStartJavaScript(this, ESIA_QR_HOOK, setOf("https://esia.gosuslugi.ru"))
                            }
                        }
                        // Свежий ключ СГО: ловим ответ на вход прямо со страницы СГО
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                            WebViewCompat.addDocumentStartJavaScript(this, SgoApi.SGO_AUTH_HOOK, setOf(SgoApi.BASE))
                        }
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView, newProgress: Int) {
                                progress = newProgress
                            }

                            override fun onPermissionRequest(request: PermissionRequest) {
                                if (PermissionRequest.RESOURCE_VIDEO_CAPTURE !in request.resources) { request.deny(); return }
                                if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                    request.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
                                } else {
                                    pendingCamera = request
                                    cameraLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val uri = request.url
                                if (uri.scheme == "http" || uri.scheme == "https") return false
                                if (uri.scheme == "gosuslugi") openGosuslugi(ctx, uri.toString()) else openExternal(ctx, view, uri.toString())
                                return true
                            }

                            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                error = null
                                val u = url.orEmpty()
                                // Ушли со страницы входа (согласие, выбор роли, СГО) — показываем страницу
                                if (appMode && !u.startsWith("https://esia.gosuslugi.ru/login")) {
                                    if (appOpened) overlay = false
                                }
                            }

                            override fun onPageFinished(view: WebView, url: String?) {
                                val u = url.orEmpty()
                                if (appMode && u.startsWith("https://esia.gosuslugi.ru") &&
                                    !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
                                ) view.evaluateJavascript(ESIA_QR_HOOK, null)
                                if (u.startsWith(SgoApi.BASE) && u.contains("/app/")) extract(view)
                                // Страница СГО «Запись не найдена» (рисуется скриптом — проверяем несколько раз)
                                if (u.startsWith(SgoApi.BASE)) checkNotLinked(view) { notLinked = true }
                            }
                        }
                        // Старые ключи СГО в хранилище браузера мешают — начинаем с чистого листа
                        android.webkit.WebStorage.getInstance().deleteOrigin(SgoApi.BASE)
                        loadUrl(SgoApi.esiaLoginUrl(role))
                    }
                },
            )
        }

        // Экран ожидания подтверждения в приложении Госуслуги
        AnimatedVisibility(appMode && overlay && !finishing, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize().background(NebulaColors.Background.copy(alpha = 0.95f)).statusBarsPadding().navigationBarsPadding(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (qrLink == null) {
                        CircularProgressIndicator(color = accent.primary, strokeWidth = 3.dp)
                        Text("Готовлю вход через Госуслуги…", color = NebulaColors.Text, style = MaterialTheme.typography.titleMedium)
                    } else {
                        Text("📲", fontSize = 48.sp)
                        Text(
                            "Подтвердите вход\nв приложении Госуслуги",
                            color = NebulaColors.Text,
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            "После подтверждения вернитесь в Nebula — дневник откроется сам.",
                            color = NebulaColors.TextDim,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .bounceClick { qrLink?.let { openGosuslugi(context, it) } }
                                .clip(RoundedCornerShape(rounded(20.dp)))
                                .background(accent.brush),
                            contentAlignment = Alignment.Center,
                        ) { Text("Открыть Госуслуги", color = accent.on, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                    }
                    Box(
                        Modifier.clip(RoundedCornerShape(rounded(14.dp))).bounceClick { overlay = false }.padding(10.dp),
                    ) { Text("Показать страницу входа", style = MaterialTheme.typography.labelLarge, color = NebulaColors.TextDim) }
                    Box(
                        Modifier.clip(RoundedCornerShape(rounded(14.dp))).bounceClick(onClick = onUsePassword).padding(10.dp),
                    ) { Text("Войти по логину и паролю", style = MaterialTheme.typography.labelLarge, color = NebulaColors.TextDim) }
                }
            }
        }

        // Аккаунт Госуслуг не привязан к этой роли — понятное объяснение и вход другим аккаунтом
        AnimatedVisibility(notLinked && !finishing, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize().background(NebulaColors.Background.copy(alpha = 0.96f)).statusBarsPadding().navigationBarsPadding(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text("🔗", fontSize = 48.sp)
                    Text(
                        if (role == 2) "Этот аккаунт Госуслуг\nне родительский" else "Аккаунт Госуслуг\nне привязан",
                        color = NebulaColors.Text,
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        if (role == 2) {
                            "К нему в Сетевом Городе не привязан ни один родитель. Похоже, вход выполнен аккаунтом ученика — " +
                                "войдите аккаунтом Госуслуг родителя."
                        } else {
                            "К нему в Сетевом Городе не привязан ни один ученик. Войдите другим аккаунтом Госуслуг " +
                                "или выберите «Родитель», если это аккаунт родителя."
                        },
                        color = NebulaColors.TextDim,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .bounceClick {
                                notLinked = false
                                forgetGosuslugiLogin()
                                webRef?.loadUrl(SgoApi.esiaLoginUrl(role))
                            }
                            .clip(RoundedCornerShape(rounded(20.dp)))
                            .background(accent.brush),
                        contentAlignment = Alignment.Center,
                    ) { Text("Войти другим аккаунтом", color = accent.on, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                    Box(
                        Modifier.clip(RoundedCornerShape(rounded(14.dp))).bounceClick(onClick = onBack).padding(10.dp),
                    ) { Text("Назад", style = MaterialTheme.typography.labelLarge, color = NebulaColors.TextDim) }
                }
            }
        }

        AnimatedVisibility(finishing, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(NebulaColors.Background.copy(alpha = 0.92f)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(color = accent.primary, strokeWidth = 3.dp)
                    Text("Загружаю дневник…", color = NebulaColors.Text, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
