package app.nebula.diary.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.nebula.diary.Graph
import app.nebula.diary.ui.components.GlassCard
import app.nebula.diary.ui.components.NebulaLogo
import app.nebula.diary.ui.components.bounceClick
import app.nebula.diary.ui.components.glass
import app.nebula.diary.ui.components.rounded
import app.nebula.diary.ui.theme.LocalAccent
import app.nebula.diary.ui.theme.NebulaColors
import kotlinx.coroutines.launch

/** Карточка в настройках: «Сбросить настройки» (с предупреждением) и «Вернуть прежние». */
@Composable
fun ResetSettingsCard(modifier: Modifier = Modifier) {
    var ask by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var restored by remember { mutableStateOf(false) }
    GlassCard(modifier.fillMaxWidth(), onClick = { ask = true }) {
        Text("Сбросить настройки", style = MaterialTheme.typography.titleMedium, color = NebulaColors.Mark2)
        Text(
            "Вернёт оформление по умолчанию и выйдет из аккаунта",
            style = MaterialTheme.typography.labelMedium,
            color = NebulaColors.TextDim,
        )
    }
    if (Graph.settings.hasBackup && !restored) {
        Spacer(Modifier.height(10.dp))
        GlassCard(
            Modifier.fillMaxWidth(),
            onClick = { if (Graph.settings.restoreBackup()) restored = true },
        ) {
            Text("Вернуть прежние настройки", style = MaterialTheme.typography.titleMedium, color = NebulaColors.Text)
            Text("Оформление, которое было до последнего сброса", style = MaterialTheme.typography.labelMedium, color = NebulaColors.TextDim)
        }
    }
    if (ask) {
        ConfirmResetDialog(
            onDismiss = { ask = false },
            onConfirm = {
                ask = false
                Graph.startReset()
            },
        )
    }
}

@Composable
private fun ConfirmResetDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .glass(RoundedCornerShape(rounded(30.dp)))
                .padding(22.dp),
        ) {
            Text("Сбросить настройки?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = NebulaColors.Text)
            Spacer(Modifier.height(10.dp))
            Text(
                "• Тема, акцент, частицы, стекло и остальное оформление вернутся по умолчанию.\n" +
                    "• Вы выйдете из аккаунта — нужно будет снова войти через Госуслуги.\n" +
                    "• Код-пароль будет удалён.\n\n" +
                    "Текущие настройки сохранятся — их можно вернуть кнопкой «Вернуть прежние настройки».",
                style = MaterialTheme.typography.bodyMedium,
                color = NebulaColors.TextDim,
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(rounded(18.dp)))
                        .background(NebulaColors.Overlay.copy(alpha = 0.08f))
                        .bounceClick(onClick = onDismiss)
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Отмена", style = MaterialTheme.typography.titleSmall, color = NebulaColors.Text) }
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(rounded(18.dp)))
                        .background(NebulaColors.Mark2.copy(alpha = 0.22f))
                        .bounceClick(onClick = onConfirm)
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Сбросить", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = NebulaColors.Mark2) }
            }
        }
    }
}

/** Экран «Сброс настроек» поверх приложения, пока идёт сброс. */
@Composable
fun ResetOverlay() {
    val accent = LocalAccent.current
    val t = rememberInfiniteTransition(label = "reset")
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "a")
    val dots by t.animateFloat(0f, 3.99f, infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart), label = "d")
    Box(
        Modifier
            .fillMaxSize()
            .background(NebulaColors.Background.copy(alpha = 0.94f))
            // перехватываем касания, пока идёт сброс
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                NebulaLogo(110.dp)
                Canvas(Modifier.size(170.dp)) {
                    val stroke = 3.dp.toPx()
                    drawArc(
                        brush = Brush.sweepGradient(listOf(accent.primary.copy(alpha = 0f), accent.primary, accent.secondary)),
                        startAngle = angle,
                        sweepAngle = 260f,
                        useCenter = false,
                        topLeft = Offset(stroke, stroke),
                        size = Size(size.width - stroke * 2, size.height - stroke * 2),
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
            Text(
                "Сброс настроек" + ".".repeat(dots.toInt()),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = NebulaColors.Text,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(PaddingValues(start = 12.dp)),
            )
            Spacer(Modifier.height(6.dp))
            Text("Сохраняю копию и возвращаю всё по умолчанию", style = MaterialTheme.typography.bodySmall, color = NebulaColors.TextDim)
        }
    }
}
