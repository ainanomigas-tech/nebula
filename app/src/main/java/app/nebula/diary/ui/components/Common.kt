package app.nebula.diary.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.diary.ui.theme.LocalAccent
import app.nebula.diary.ui.theme.NebulaColors
import app.nebula.diary.ui.theme.markColor
import java.util.Locale

@Composable
fun ScreenHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.padding(top = 8.dp, bottom = 14.dp, start = 4.dp)) {
        Text(title, style = MaterialTheme.typography.displaySmall, color = NebulaColors.Text)
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = NebulaColors.TextDim)
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = NebulaColors.TextFaint,
        modifier = modifier.padding(start = 8.dp, top = 18.dp, bottom = 8.dp),
    )
}

@Composable
fun MarkBadge(mark: Int?, duty: Boolean = false, size: Dp = 34.dp, weight: Int? = null) {
    val c = markColor(mark, duty)
    val markShape = LocalUi.current.markShape
    val shape = when (markShape) {
        MarkShape.Circle -> CircleShape
        else -> RoundedCornerShape(size * 0.34f * LocalUi.current.cornerScale.coerceAtMost(1.4f))
    }
    val look = when (markShape) {
        MarkShape.Tile, MarkShape.Circle -> Modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(c.copy(alpha = 0.34f), c.copy(alpha = 0.10f))))
            .border(1.dp, c.copy(alpha = 0.55f), shape)
        MarkShape.Outline -> Modifier.border(1.6.dp, c.copy(alpha = 0.9f), shape)
        MarkShape.Plain -> Modifier
    }
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(size)
                .then(look),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (duty && mark == null) "!" else mark?.toString() ?: "•",
                color = c,
                fontWeight = FontWeight.Black,
                fontSize = (size.value * 0.47f).sp,
            )
        }
        if (weight != null && weight > 0) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = size * 0.22f, y = -size * 0.22f)
                    .clip(CircleShape)
                    .background(NebulaColors.Card)
                    .border(0.7.dp, c.copy(alpha = 0.4f), CircleShape)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                Text("$weight", fontSize = 8.sp, color = NebulaColors.TextDim, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = NebulaColors.TextDim, filled: Boolean = false) {
    val accent = LocalAccent.current
    Box(
        modifier
            .clip(CircleShape)
            .then(
                if (filled) Modifier.background(accent.brush)
                else Modifier.background(NebulaColors.Overlay.copy(alpha = 0.06f)).border(0.7.dp, NebulaColors.Overlay.copy(alpha = 0.08f), CircleShape),
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (filled) accent.on else color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun GradientText(text: String, style: TextStyle, brush: Brush = LocalAccent.current.brush, modifier: Modifier = Modifier) {
    Text(text, style = style.copy(brush = brush), modifier = modifier)
}

/** Скелет-заглушка во время загрузки. */
@Composable
fun SkeletonCard(height: Dp = 86.dp, modifier: Modifier = Modifier) {
    val alpha by animateFloatAsState(0.6f, tween(600), label = "sk")
    GlassBox(modifier.fillMaxWidth().height(height).alpha(alpha)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(NebulaColors.Overlay.copy(alpha = 0.06f)))
            Spacer(Modifier.width(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.width(140.dp).height(12.dp).clip(CircleShape).background(NebulaColors.Overlay.copy(alpha = 0.07f)))
                Box(Modifier.width(90.dp).height(10.dp).clip(CircleShape).background(NebulaColors.Overlay.copy(alpha = 0.05f)))
            }
        }
    }
}

@Composable
fun MessageCard(emoji: String, title: String, text: String? = null, action: String? = null, onAction: (() -> Unit)? = null) {
    GlassCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(22.dp)) {
        Text(emoji, fontSize = 34.sp)
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = NebulaColors.Text)
        if (text != null) {
            Spacer(Modifier.height(4.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = NebulaColors.TextDim)
        }
        if (action != null && onAction != null) {
            Spacer(Modifier.height(14.dp))
            Box(Modifier.bounceClick(onClick = onAction)) { Pill(action, filled = true) }
        }
    }
}

fun Double.fmt(digits: Int = 2): String = String.format(Locale("ru"), "%.${digits}f", this)

fun pluralRu(n: Int, one: String, few: String, many: String): String {
    val m10 = n % 10
    val m100 = n % 100
    return when {
        m10 == 1 && m100 != 11 -> one
        m10 in 2..4 && m100 !in 12..14 -> few
        else -> many
    }
}
