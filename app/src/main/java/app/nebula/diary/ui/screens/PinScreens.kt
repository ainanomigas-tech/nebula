package app.nebula.diary.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.nebula.diary.Graph
import app.nebula.diary.data.Pin
import app.nebula.diary.ui.components.GlassCard
import app.nebula.diary.ui.components.LocalHazeState
import app.nebula.diary.ui.components.Pill
import app.nebula.diary.ui.components.bounceClick
import app.nebula.diary.ui.components.glass
import app.nebula.diary.ui.theme.LocalAccent
import app.nebula.diary.ui.theme.NebulaColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ------------------------------------------------------------------------------------------------
// Клавиатура кода
// ------------------------------------------------------------------------------------------------

/**
 * Экран ввода кода: заголовок, 4 точки, стеклянная клавиатура 3×4.
 * [onComplete] получает 4 цифры и возвращает true (принято) или false (встряхнуть и очистить).
 */
@Composable
fun PinPad(
    title: String,
    subtitle: String?,
    onComplete: (String) -> Boolean,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit = {},
    footer: @Composable () -> Unit = {},
) {
    val accent = LocalAccent.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }

    fun press(d: String) {
        if (code.length >= Pin.LENGTH) return
        error = false
        code += d
        if (code.length == Pin.LENGTH) {
            val entered = code
            scope.launch {
                delay(140) // дать увидеть последнюю точку
                if (!onComplete(entered)) {
                    error = true
                    shake.animateTo(0f, keyframes {
                        durationMillis = 420
                        -22f at 50; 20f at 110; -16f at 170; 12f at 230; -6f at 300; 0f at 420
                    })
                    code = ""
                } else {
                    code = ""
                }
            }
        }
    }

    Column(
        modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        header()
        Spacer(Modifier.height(18.dp))
        AnimatedContent(
            targetState = title,
            transitionSpec = {
                (fadeIn(tween(220)) + slideInVertically(spring(dampingRatio = 0.8f, stiffness = 300f)) { it / 3 })
                    .togetherWith(fadeOut(tween(120)) + slideOutVertically { -it / 3 })
            },
            label = "pinTitle",
        ) { t ->
            Text(t, style = MaterialTheme.typography.headlineSmall, color = NebulaColors.Text, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (error) "Неверный код" else subtitle.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = if (error) NebulaColors.Mark2 else NebulaColors.TextDim,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(26.dp))

        // Точки
        Row(
            Modifier.offset { IntOffset(shake.value.roundToInt(), 0) },
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            repeat(Pin.LENGTH) { i ->
                val filled = i < code.length
                val scale by animateFloatAsState(
                    if (filled) 1f else 0.62f,
                    spring(dampingRatio = 0.45f, stiffness = 520f),
                    label = "dot",
                )
                val color by animateColorAsState(
                    when {
                        error -> NebulaColors.Mark2
                        filled -> accent.primary
                        else -> NebulaColors.Overlay.copy(alpha = 0.18f)
                    },
                    tween(160),
                    label = "dotc",
                )
                Box(
                    Modifier
                        .size(18.dp)
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                        .clip(CircleShape)
                        .background(color),
                )
            }
        }
        Spacer(Modifier.weight(1f))

        // Клавиатура
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "<"))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    row.forEach { key ->
                        when (key) {
                            "" -> Spacer(Modifier.size(76.dp))
                            "<" -> Box(
                                Modifier.size(76.dp).clip(CircleShape).bounceClick(0.88f) { if (code.isNotEmpty()) code = code.dropLast(1) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Стереть", tint = NebulaColors.Text, modifier = Modifier.size(26.dp))
                            }
                            else -> Box(
                                Modifier.size(76.dp).bounceClick(0.88f) { press(key) }.glass(CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(key, fontSize = 30.sp, fontWeight = FontWeight.Medium, color = NebulaColors.Text)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        footer()
        Spacer(Modifier.height(8.dp))
    }
}

/** Аватар с инициалами и мягким свечением акцента. */
@Composable
private fun PinAvatar() {
    val accent = LocalAccent.current
    val name = Graph.repo.userName
    val initials = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.ifBlank { "N" }
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.size(104.dp).clip(CircleShape).background(accent.primary.copy(alpha = 0.16f)))
        Box(
            Modifier.size(80.dp).clip(CircleShape).background(accent.brush).border(2.dp, Color.White.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(initials, color = accent.on, fontWeight = FontWeight.Black, fontSize = 28.sp) }
    }
}

// ------------------------------------------------------------------------------------------------
// Экран блокировки
// ------------------------------------------------------------------------------------------------

@Composable
fun LockScreen(onUnlocked: () -> Unit, onForgot: () -> Unit) {
    var attempts by remember { mutableIntStateOf(0) }
    val first = Graph.repo.userName.split(" ").getOrNull(1) ?: ""
    BackHandler { /* блокировку назад не закрыть */ }
    PinPad(
        title = if (first.isNotBlank()) "Привет, $first" else "С возвращением",
        subtitle = if (attempts >= 3) "Попыток: $attempts" else "Введите код",
        onComplete = { pin ->
            val ok = Pin.check(Graph.session, pin)
            if (ok) onUnlocked() else attempts++
            ok
        },
        header = { PinAvatar() },
        footer = {
            Box(Modifier.clip(CircleShape).bounceClick(onClick = onForgot).padding(10.dp)) {
                Text("Забыли код? Выйти из аккаунта", style = MaterialTheme.typography.labelLarge, color = NebulaColors.TextDim)
            }
        },
    )
}

// ------------------------------------------------------------------------------------------------
// Настройка кода
// ------------------------------------------------------------------------------------------------

private enum class PinStep { Verify, New, Repeat }

/** Полноэкранный мастер: (проверка старого) → новый код → повтор. [newCode] = false — только отключение. */
@Composable
fun PinSetupDialog(changing: Boolean, disableOnly: Boolean, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        CompositionLocalProvider(LocalHazeState provides null) {
            var step by remember { mutableStateOf(if (changing || disableOnly) PinStep.Verify else PinStep.New) }
            var first by remember { mutableStateOf("") }
            Box(Modifier.fillMaxSize().background(NebulaColors.Background)) {
                PinPad(
                    title = when (step) {
                        PinStep.Verify -> "Текущий код"
                        PinStep.New -> "Придумайте код"
                        PinStep.Repeat -> "Повторите код"
                    },
                    subtitle = when (step) {
                        PinStep.Verify -> "Чтобы продолжить"
                        PinStep.New -> "4 цифры — для входа в Nebula"
                        PinStep.Repeat -> "Ещё раз, чтобы не ошибиться"
                    },
                    onComplete = { pin ->
                        when (step) {
                            PinStep.Verify -> {
                                val ok = Pin.check(Graph.session, pin)
                                if (ok) { if (disableOnly) onDone("") else step = PinStep.New }
                                ok
                            }
                            PinStep.New -> { first = pin; step = PinStep.Repeat; true }
                            PinStep.Repeat -> {
                                if (pin == first) { onDone(pin); true } else { step = PinStep.New; first = ""; false }
                            }
                        }
                    },
                    header = {
                        Box(
                            Modifier.size(64.dp).glass(CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Text("🔐", fontSize = 28.sp) }
                    },
                    footer = {
                        // В диалоге системные отступы не приходят — оставляем место под жестовую панель сами
                        Box(Modifier.padding(bottom = 40.dp).clip(CircleShape).bounceClick(onClick = onDismiss).padding(10.dp)) {
                            Text("Отмена", style = MaterialTheme.typography.labelLarge, color = NebulaColors.TextDim)
                        }
                    },
                )
            }
        }
    }
}

/** Карточка в настройках: установить / изменить / отключить код. */
@Composable
fun PinSettingsCard() {
    var isSet by remember { mutableStateOf(Pin.isSet(Graph.session)) }
    var dialog by remember { mutableStateOf<String?>(null) } // "set" | "change" | "disable"
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Код для входа", style = MaterialTheme.typography.titleMedium, color = NebulaColors.Text)
        Text(
            if (isSet) "Включён — при открытии и после 7 минут в фоне" else "Защити дневник четырёхзначным кодом",
            style = MaterialTheme.typography.labelMedium,
            color = NebulaColors.TextDim,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!isSet) {
                Box(Modifier.bounceClick { dialog = "set" }) { Pill("Установить код", filled = true) }
            } else {
                Box(Modifier.bounceClick { dialog = "change" }) { Pill("Изменить") }
                Box(Modifier.bounceClick { dialog = "disable" }) { Pill("Отключить") }
            }
        }
    }
    dialog?.let { mode ->
        PinSetupDialog(
            changing = mode == "change",
            disableOnly = mode == "disable",
            onDone = { pin ->
                if (mode == "disable") Pin.clear(Graph.session) else Pin.set(Graph.session, pin)
                Graph.diag.log(if (mode == "disable") "Код для входа отключён" else "Код для входа установлен")
                isSet = Pin.isSet(Graph.session)
                dialog = null
            },
            onDismiss = { dialog = null },
        )
    }
}
