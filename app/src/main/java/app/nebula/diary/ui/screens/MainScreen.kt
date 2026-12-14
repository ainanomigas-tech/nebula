package app.nebula.diary.ui.screens

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableIntStateOf
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import app.nebula.diary.Graph
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.nebula.diary.data.UiSettings
import app.nebula.diary.ui.components.LocalAppearStart
import app.nebula.diary.ui.components.LocalUi
import app.nebula.diary.ui.components.bounceClick
import app.nebula.diary.ui.components.rounded
import app.nebula.diary.ui.components.glass
import app.nebula.diary.ui.theme.LocalAccent
import app.nebula.diary.ui.theme.NebulaColors
import kotlin.math.roundToInt

enum class Tab(val title: String, val icon: ImageVector) {
    Diary("Дневник", Icons.Rounded.DateRange),
    Marks("Оценки", Icons.Rounded.Star),
    Progress("Прогресс", TrendIcon),
    Settings("Настройки", Icons.Rounded.Settings),
}

@Composable
fun MainScreen(settings: UiSettings) {
    var tab by rememberSaveable { mutableStateOf(Tab.entries.firstOrNull { it.name == settings.startTab } ?: Tab.Diary) }
    val context = LocalContext.current

    // Переход по нажатию на уведомление
    val nav by Graph.navRequest.collectAsState()
    LaunchedEffect(nav) {
        when (nav) {
            "marks" -> tab = Tab.Marks
            "diary" -> tab = Tab.Diary
            "progress" -> tab = Tab.Progress
        }
        if (nav != null) Graph.navRequest.value = null
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                if (!settings.animations) return@AnimatedContent EnterTransition.None.togetherWith(ExitTransition.None)
                val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                val inSpring = spring(dampingRatio = 0.86f, stiffness = 300f, visibilityThreshold = IntOffset(1, 1))
                val outSpring = spring(dampingRatio = 0.92f, stiffness = 340f, visibilityThreshold = IntOffset(1, 1))
                (
                    slideInHorizontally(inSpring) { it / 4 * dir } +
                        fadeIn(tween(240, delayMillis = 40)) +
                        scaleIn(spring(dampingRatio = 0.86f, stiffness = 300f), initialScale = 0.94f)
                    ).togetherWith(
                    slideOutHorizontally(outSpring) { -it / 6 * dir } +
                        fadeOut(tween(160)) +
                        scaleOut(spring(dampingRatio = 0.92f, stiffness = 340f), targetScale = 0.96f),
                )
            },
            label = "tabs",
        ) { t ->
            // Каскадное появление — только в первые мгновения после открытия вкладки
            CompositionLocalProvider(LocalAppearStart provides remember { SystemClock.uptimeMillis() }) {
                when (t) {
                    Tab.Diary -> DiaryScreen(settings.showWeights, settings.greeting)
                    Tab.Marks -> MarksScreen(settings.showWeights)
                    Tab.Progress -> ProgressScreen(settings.showWeights)
                    Tab.Settings -> SettingsScreen(settings)
                }
            }
        }
        // Мягкое затемнение под статус-баром — контент уходит под него плавно
        Box(
            Modifier
                .fillMaxWidth()
                .height(with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() } + 28.dp)
                .background(
                    Brush.verticalGradient(
                        0f to NebulaColors.Background.copy(alpha = 0.92f),
                        0.55f to NebulaColors.Background.copy(alpha = 0.6f),
                        1f to Color.Transparent,
                    ),
                ),
        )
        FloatingDock(
            current = tab,
            onSelect = { tab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
        )
    }
}

/**
 * Плавающий «остров» в духе OriginOS: стеклянная капсула с «жидким» индикатором,
 * который при переходе вытягивается к новой вкладке и догоняет её хвостом.
 */
@Composable
private fun FloatingDock(current: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    val density = LocalDensity.current
    val anim = LocalUi.current.animations
    val tabs = Tab.entries
    // Док фиксированной ширины: ширина «острова» не меняется, перераспределяются только слоты.
    val selWeight = 2.3f
    val gapPx = with(density) { 2.dp.toPx() }
    var rowWidth by remember { mutableIntStateOf(0) }
    var itemHeight by remember { mutableIntStateOf(0) }

    // Итоговые границы выбранного слота считаем заранее — индикатор летит к неподвижной цели
    val unit = if (rowWidth == 0) 0f else (rowWidth - gapPx * (tabs.size - 1)) / (tabs.size - 1 + selWeight)
    val targetLeft = (0 until current.ordinal).sumOf { (unit + gapPx).toDouble() }.toFloat()
    val targetRight = targetLeft + unit * selWeight

    var previous by remember { mutableStateOf(current) }
    val movingRight = current.ordinal >= previous.ordinal
    LaunchedEffect(current) { previous = current }
    val fast = spring<Float>(dampingRatio = 0.78f, stiffness = 480f)
    val lazy = spring<Float>(dampingRatio = 0.82f, stiffness = 190f)
    // Передний край — быстрый, задний — ленивый: индикатор «перетекает»
    val left by animateFloatAsState(targetLeft, if (!anim || rowWidth == 0) snap() else if (movingRight) lazy else fast, label = "l")
    val right by animateFloatAsState(targetRight, if (!anim || rowWidth == 0) snap() else if (movingRight) fast else lazy, label = "r")

    Box(
        modifier
            .padding(horizontal = 18.dp)
            .fillMaxWidth(),
    ) {
        // стекло дока — отдельным слоем под кнопками
        Box(Modifier.matchParentSize().glass(RoundedCornerShape(rounded(36.dp)), refract = true))
        Box(Modifier.padding(7.dp)) {
        if (rowWidth > 0 && itemHeight > 0) {
            Box(
                Modifier
                    .offset { IntOffset(left.roundToInt(), 0) }
                    .width(with(density) { (right - left).coerceAtLeast(0f).toDp() })
                    .height(with(density) { itemHeight.toDp() })
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(listOf(NebulaColors.Overlay.copy(alpha = 0.20f), NebulaColors.Overlay.copy(alpha = 0.09f))),
                    )
                    .border(1.dp, Brush.verticalGradient(listOf(NebulaColors.Overlay.copy(alpha = 0.35f), NebulaColors.Overlay.copy(alpha = 0.05f))), CircleShape),
            )
        }
        Row(
            Modifier.fillMaxWidth().onSizeChanged { rowWidth = it.width },
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { t ->
                val selected = t == current
                val tint by animateColorAsState(if (selected) accent.primary else NebulaColors.TextDim, tween(260), label = "tint")
                val w by animateFloatAsState(
                    if (selected) selWeight else 1f,
                    if (anim) spring(dampingRatio = 0.85f, stiffness = 300f) else snap(),
                    label = "w",
                )
                val labelAlpha by animateFloatAsState(if (selected) 1f else 0f, tween(if (selected) 220 else 90, if (selected) 70 else 0), label = "la")
                Row(
                    Modifier
                        .weight(w)
                        .onSizeChanged { itemHeight = it.height }
                        .clip(CircleShape)
                        .bounceClick(0.86f) { onSelect(t) }
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(t.icon, t.title, tint = tint, modifier = Modifier.size(22.dp))
                    if (labelAlpha > 0.01f) {
                        Spacer(Modifier.width(7.dp))
                        Text(
                            t.title,
                            color = NebulaColors.Text,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.graphicsLayer { alpha = labelAlpha },
                        )
                    }
                }
            }
        }
        }
    }
}
