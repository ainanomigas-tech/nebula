package app.nebula.diary.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nebula.diary.ui.theme.LocalAccent
import kotlin.math.cos
import kotlin.math.sin

/**
 * Живой логотип Nebula: светящаяся планета, наклонное кольцо (задняя половина — за планетой,
 * передняя — перед ней), спутник на орбите и медленное «дыхание» свечения.
 */
@Composable
fun NebulaLogo(size: Dp = 150.dp, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    val ui = LocalUi.current
    val t = rememberInfiniteTransition(label = "logo")
    val orbit by t.animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "orbit")
    val breath by t.animateFloat(0.85f, 1.1f, infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "breath")
    val angle = if (ui.animations) orbit else 40f
    val glowK = if (ui.animations) breath else 1f

    Canvas(modifier.size(size)) {
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val r = this.size.minDimension * 0.24f

        // свечение
        drawCircle(
            Brush.radialGradient(listOf(accent.primary.copy(alpha = 0.42f * glowK), Color.Transparent), c, r * 3.1f),
            r * 3.1f, c,
        )

        val ringW = r * 2.15f
        val ringH = r * 0.62f
        val tilt = -18f
        val ringStroke = Stroke(width = r * 0.11f, cap = StrokeCap.Round)
        val ringBrush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.95f), accent.secondary.copy(alpha = 0.7f)))

        // кольцо: задняя половина (за планетой)
        rotate(tilt, c) {
            drawArc(
                brush = ringBrush, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                topLeft = Offset(c.x - ringW, c.y - ringH), size = Size(ringW * 2, ringH * 2),
                style = ringStroke, alpha = 0.45f,
            )
        }

        // планета: градиент + блик + тень
        drawCircle(
            Brush.linearGradient(listOf(accent.primary, accent.secondary), Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r)),
            r, c,
        )
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent), Offset(c.x - r * 0.4f, c.y - r * 0.45f), r * 0.9f),
            r, c,
        )
        drawCircle(
            Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f)), Offset(c.x - r * 0.3f, c.y - r * 0.3f), r * 1.5f),
            r, c,
        )

        // кольцо: передняя половина
        rotate(tilt, c) {
            drawArc(
                brush = ringBrush, startAngle = 0f, sweepAngle = 180f, useCenter = false,
                topLeft = Offset(c.x - ringW, c.y - ringH), size = Size(ringW * 2, ringH * 2),
                style = ringStroke,
            )
            // спутник на орбите кольца
            val a = Math.toRadians(angle.toDouble())
            val mx = c.x + (ringW * cos(a)).toFloat()
            val my = c.y + (ringH * sin(a)).toFloat()
            val front = sin(a) > 0
            val mr = r * 0.16f
            drawCircle(Color.White.copy(alpha = if (front) 0.9f else 0.25f), mr * 3f, Offset(mx, my), alpha = 0.18f)
            drawCircle(Color.White.copy(alpha = if (front) 1f else 0.4f), mr, Offset(mx, my))
        }
    }
}
