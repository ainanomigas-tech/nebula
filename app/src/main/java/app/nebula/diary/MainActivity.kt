package app.nebula.diary

import android.graphics.Color as AndroidColor
import android.app.Activity
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import app.nebula.diary.ui.components.LocalGlassStrength
import app.nebula.diary.ui.components.LocalHazeState
import app.nebula.diary.ui.components.LocalUi
import app.nebula.diary.ui.components.MarkShape
import app.nebula.diary.ui.components.UiPrefs
import app.nebula.diary.ui.components.NebulaBackground
import app.nebula.diary.ui.components.ParticleColor
import app.nebula.diary.ui.components.ParticleStyle
import app.nebula.diary.ui.components.TouchState
import app.nebula.diary.ui.screens.EsiaLoginScreen
import app.nebula.diary.ui.screens.LockScreen
import kotlinx.coroutines.launch
import app.nebula.diary.ui.screens.MainScreen
import app.nebula.diary.ui.screens.WelcomeScreen
import app.nebula.diary.ui.theme.Accents
import app.nebula.diary.ui.theme.FullTheme
import app.nebula.diary.ui.theme.MarkPalette
import app.nebula.diary.ui.theme.adaptedTo
import app.nebula.diary.ui.theme.markColorsOf
import app.nebula.diary.ui.theme.paletteOf
import app.nebula.diary.ui.theme.tinted
import app.nebula.diary.ui.theme.NebulaTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Graph.init(this)
        preferHighestRefreshRate()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        handleNav(intent)
        setContent { NebulaRoot() }
    }

    override fun onStop() {
        super.onStop()
        Graph.backgroundAt = android.os.SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        // Свернули и вернулись — код НЕ спрашиваем, пока не прошло 7 минут
        val away = Graph.backgroundAt
        if (away > 0 && android.os.SystemClock.elapsedRealtime() - away > Graph.PIN_GRACE_MS) Graph.lockIfPin()
    }

    override fun onDestroy() {
        // Приложение закрыли («Назад» или смахнули из недавних) — при следующем открытии нужен код.
        // Поворот экрана и смена темы — не закрытие.
        if (!isChangingConfigurations) Graph.lockIfPin()
        super.onDestroy()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNav(intent)
    }

    private fun handleNav(intent: android.content.Intent?) {
        intent?.getStringExtra(app.nebula.diary.work.Notifications.EXTRA_NAV)?.let { Graph.navRequest.value = it }
        intent?.removeExtra(app.nebula.diary.work.Notifications.EXTRA_NAV)
    }
}

/** Максимальная частота экрана (на vivo — 120 Гц) для плавности анимаций. */
private fun ComponentActivity.preferHighestRefreshRate() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    val d = display ?: return
    val current = d.mode
    val best = d.supportedModes
        .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
        .maxByOrNull { it.refreshRate } ?: return
    window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
}

private enum class Screen { Welcome, Esia, Lock, Main }

@Composable
private fun NebulaRoot() {
    val settings by Graph.settings.state.collectAsStateWithLifecycle()
    val loggedIn by Graph.repo.loggedIn.collectAsStateWithLifecycle()
    val notice by Graph.repo.loginNotice.collectAsStateWithLifecycle()
    val locked by Graph.locked.collectAsStateWithLifecycle()
    val lockScope = androidx.compose.runtime.rememberCoroutineScope()
    val basePalette = paletteOf(FullTheme.of(settings.theme))
    val accent = Accents.getOrElse(settings.accent) { Accents.first() }.adaptedTo(basePalette)
    val palette = if (settings.accentTint) basePalette.tinted(accent, settings.accentTintAmount) else basePalette
    val marks = markColorsOf(MarkPalette.of(settings.markPalette), palette)
    val ui = UiPrefs(
        animations = settings.animations,
        solidPanels = settings.panelStyle == "Solid",
        cornerScale = settings.cornerScale,
        markShape = MarkShape.of(settings.markShape),
        liquidGlass = settings.glassLiquid,
    )

    // Иконки статус-бара: тёмные на белой теме
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = palette.isLight
            isAppearanceLightNavigationBars = palette.isLight
        }
    }
    val baseDensity = LocalDensity.current

    var showEsia by rememberSaveable { mutableStateOf(false) }
    var restoring by remember { mutableStateOf(false) }
    var role by rememberSaveable { mutableIntStateOf(1) }
    var viaApp by rememberSaveable { mutableStateOf(true) }

    // Сессия истекла, но профиль есть — тихо восстанавливаем вход через сохранённые Госуслуги
    LaunchedEffect(loggedIn) {
        if (!loggedIn && Graph.repo.canRestore && !showEsia && !Graph.resetting.value) {
            restoring = true
            val ok = Graph.repo.restoreSession()
            restoring = false
            // Тихо не вышло — сразу открываем вход через Госуслуги (страница с кнопкой «Войти» уже готова)
            if (!ok && Graph.repo.canRestore) {
                role = Graph.session.esiaRole
                viaApp = false
                showEsia = true
            }
        }
    }
    // Хранитель сессии: работает, пока есть профиль (и тихо восстанавливает вход), выключается при выходе
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    LaunchedEffect(loggedIn, settings.keepSession) {
        if (settings.keepSession && Graph.repo.canRestore) app.nebula.diary.work.SessionKeeper.start(appContext)
        else app.nebula.diary.work.SessionKeeper.stop(appContext)
    }
    // Пока приложение на экране — продлеваем серверную сессию, как веб-версия СГО
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, loggedIn) {
        if (!loggedIn) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                Graph.repo.keepAlive()
                delay(4 * 60_000L)
            }
        }
    }
    val hazeState = remember { HazeState() }
    val touch = remember { TouchState() }

    NebulaTheme(accent, palette, marks) {
        Box(
            Modifier
                .fillMaxSize()
                .background(palette.background)
                .pointerInput(Unit) {
                    // Следим за пальцем, не перехватывая касания у интерфейса
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            val c = e.changes.firstOrNull()
                            touch.position = if (c != null && c.pressed) c.position else null
                        }
                    }
                },
        ) {
            // Живой фон — источник для размытия стеклянных панелей
            Box(Modifier.fillMaxSize().haze(hazeState)) {
                NebulaBackground(
                    style = ParticleStyle.of(settings.particleStyle),
                    colorMode = ParticleColor.of(settings.particleColor),
                    primary = accent.primary,
                    secondary = accent.secondary,
                    particles = settings.particles,
                    amount = settings.particleDensity,
                    speed = settings.particleSpeed,
                    links = settings.particleLinks,
                    aurora = settings.aurora,
                    touch = if (settings.particleTouch) touch else null,
                    ink = if (palette.isLight) Color(0xFF2A2A33) else Color.White,
                )
            }
            CompositionLocalProvider(
                LocalHazeState provides hazeState,
                LocalGlassStrength provides settings.glass,
                LocalUi provides ui,
                LocalDensity provides Density(baseDensity.density, baseDensity.fontScale * settings.fontScale),
            ) {
                val screen = when {
                    locked && Graph.repo.canRestore -> Screen.Lock
                    loggedIn -> Screen.Main
                    showEsia -> Screen.Esia
                    else -> Screen.Welcome
                }
                AnimatedContent(
                    targetState = screen,
                    transitionSpec = { fadeIn(tween(350)).togetherWith(fadeOut(tween(200))) },
                    label = "root",
                ) { s ->
                    when (s) {
                        Screen.Welcome -> WelcomeScreen(if (restoring) null else notice, restoring) { r, app -> role = r; viaApp = app; showEsia = true }
                        Screen.Esia -> EsiaLoginScreen(role, viaApp, onBack = { showEsia = false }, onSuccess = { showEsia = false })
                        Screen.Lock -> LockScreen(
                            onUnlocked = { Graph.locked.value = false },
                            onForgot = {
                                lockScope.launch {
                                    Graph.repo.logout()
                                    Graph.markCache.reset()
                                    android.webkit.CookieManager.getInstance().removeAllCookies(null)
                                    Graph.locked.value = false
                                }
                            },
                        )
                        Screen.Main -> MainScreen(settings)
                    }
                }
                // Полный сброс: экран загрузки поверх всего, потом — экран входа
                val resetting by Graph.resetting.collectAsStateWithLifecycle()
                androidx.compose.animation.AnimatedVisibility(
                    resetting,
                    enter = fadeIn(tween(250)),
                    exit = fadeOut(tween(450)),
                ) { app.nebula.diary.ui.screens.ResetOverlay() }
            }
        }
    }
}
