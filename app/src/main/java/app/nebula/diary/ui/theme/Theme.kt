package app.nebula.diary.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ------------------------------------------------------------------------------------------------
// Акценты
// ------------------------------------------------------------------------------------------------

data class Accent(val name: String, val primary: Color, val secondary: Color) {
    val brush: Brush get() = Brush.linearGradient(listOf(primary, secondary))
    /** Цвет текста/иконок поверх акцентной заливки. */
    val on: Color get() = if (primary.luminance() > 0.42f) Color.Black else Color.White
}

val Accents = listOf(
    Accent("Туманность", Color(0xFF8B7CFF), Color(0xFF4FC3F7)),
    Accent("Океан", Color(0xFF3FA9FF), Color(0xFF38E8D0)),
    Accent("Аврора", Color(0xFF3DDC97), Color(0xFF9BE15D)),
    Accent("Закат", Color(0xFFFF8A5B), Color(0xFFFF5C8A)),
    Accent("Сакура", Color(0xFFFF6FB5), Color(0xFFB38CFF)),
    Accent("Золото", Color(0xFFFFC857), Color(0xFFFF8A5B)),
    Accent("Лёд", Color(0xFFE6ECFF), Color(0xFF8FA8FF)),
    Accent("Графит", Color(0xFFFFFFFF), Color(0xFF8E8E96)),
)

/** На белой теме светлые акценты делаем тёмными, иначе они исчезают. */
fun Accent.adaptedTo(palette: Palette): Accent =
    if (palette.isLight && primary.luminance() > 0.7f) Accent(name, Color(0xFF1B1B20), Color(0xFF6E6E78)) else this

// ------------------------------------------------------------------------------------------------
// Полные темы
// ------------------------------------------------------------------------------------------------

enum class FullTheme(val title: String) {
    Black("Чёрная"), Gray("Серая"), White("Белая");

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: Black
    }
}

data class Palette(
    val isLight: Boolean,
    val background: Color,
    val card: Color,
    val sheet: Color,
    val glassTint: Color,
    val text: Color,
    val textDim: Color,
    val textFaint: Color,
    val stroke: Color,
    /** «Чернила» для тонких заливок и кантов: белые на тёмном, чёрные на светлом. */
    val overlay: Color,
)

fun paletteOf(theme: FullTheme): Palette = when (theme) {
    FullTheme.Black -> Palette(
        isLight = false,
        background = Color(0xFF000000),
        card = Color(0xFF0E0E11),
        sheet = Color(0xFF0B0B0E),
        glassTint = Color(0xFF050507),
        text = Color(0xFFF4F4F8),
        textDim = Color(0xFF9C9CA8),
        textFaint = Color(0xFF5E5E68),
        stroke = Color(0x1FFFFFFF),
        overlay = Color.White,
    )
    FullTheme.Gray -> Palette(
        isLight = false,
        background = Color(0xFF17171A),
        card = Color(0xFF26262A),
        sheet = Color(0xFF202024),
        glassTint = Color(0xFF1F1F23),
        text = Color(0xFFF2F2F5),
        textDim = Color(0xFFA3A3AD),
        textFaint = Color(0xFF6C6C76),
        stroke = Color(0x26FFFFFF),
        overlay = Color.White,
    )
    FullTheme.White -> Palette(
        isLight = true,
        background = Color(0xFFF2F2F6),
        card = Color(0xFFFFFFFF),
        sheet = Color(0xFFF8F8FB),
        glassTint = Color(0xFFFFFFFF),
        text = Color(0xFF111115),
        textDim = Color(0xFF6A6A75),
        textFaint = Color(0xFFA2A2AC),
        stroke = Color(0x1A000000),
        overlay = Color.Black,
    )
}

/** «Акцент захватывает тему»: фон, панели и второстепенный текст слегка окрашиваются. */
fun Palette.tinted(accent: Accent, amount: Float): Palette {
    if (amount <= 0f) return this
    val k = amount.coerceIn(0f, 1f)
    return copy(
        background = lerp(background, accent.primary, (if (isLight) 0.08f else 0.10f) * k),
        card = lerp(card, accent.primary, (if (isLight) 0.06f else 0.13f) * k),
        sheet = lerp(sheet, accent.primary, 0.10f * k),
        glassTint = lerp(glassTint, accent.primary, 0.20f * k),
        textDim = lerp(textDim, accent.primary, 0.28f * k),
        stroke = lerp(stroke, accent.primary.copy(alpha = stroke.alpha * 1.6f), 0.5f * k),
    )
}

val LocalPalette = staticCompositionLocalOf { paletteOf(FullTheme.Black) }
val LocalAccent = staticCompositionLocalOf { Accents.first() }

/** Цвета текущей темы (читаются из LocalPalette). */
object NebulaColors {
    val Background: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.background
    val Card: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.card
    val Sheet: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.sheet
    val Text: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.text
    val TextDim: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.textDim
    val TextFaint: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.textFaint
    val Stroke: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.stroke
    val Overlay: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.overlay

    val Mark5: Color @Composable @ReadOnlyComposable get() = LocalMarkPalette.current.c5
    val Mark2: Color @Composable @ReadOnlyComposable get() = LocalMarkPalette.current.c2
    val Mark3: Color @Composable @ReadOnlyComposable get() = LocalMarkPalette.current.c3
}

// ------------------------------------------------------------------------------------------------
// Оценки: палитра и форма
// ------------------------------------------------------------------------------------------------

enum class MarkPalette(val title: String, val c5: Color, val c4: Color, val c3: Color, val c2: Color) {
    Classic("Классика", Color(0xFF3DDC97), Color(0xFF6CB8FF), Color(0xFFFFC857), Color(0xFFFF5C6C)),
    Neon("Неон", Color(0xFF00FFA3), Color(0xFF00D1FF), Color(0xFFFFE600), Color(0xFFFF2E63)),
    Pastel("Пастель", Color(0xFFA8E6CF), Color(0xFFA0C4FF), Color(0xFFFFD6A5), Color(0xFFFFADAD)),
    Mono("Монохром", Color(0xFFFFFFFF), Color(0xFFC4C4CC), Color(0xFF8C8C98), Color(0xFFFF5C6C));

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: Classic
    }
}

/** Палитра оценок с поправкой на тему (пастель/моно на белом фоне делаем темнее). */
data class MarkColors(val c5: Color, val c4: Color, val c3: Color, val c2: Color)

fun markColorsOf(p: MarkPalette, palette: Palette): MarkColors {
    if (!palette.isLight) return MarkColors(p.c5, p.c4, p.c3, p.c2)
    return when (p) {
        MarkPalette.Mono -> MarkColors(Color(0xFF111115), Color(0xFF4A4A55), Color(0xFF85858F), Color(0xFFE5394B))
        MarkPalette.Pastel -> MarkColors(Color(0xFF3BAA7E), Color(0xFF4F86D9), Color(0xFFD99A3C), Color(0xFFD9575B))
        MarkPalette.Neon -> MarkColors(Color(0xFF00B371), Color(0xFF0091C7), Color(0xFFC9A800), Color(0xFFE0144A))
        MarkPalette.Classic -> MarkColors(Color(0xFF1FB57A), Color(0xFF3A8FE0), Color(0xFFE0A21B), Color(0xFFE5394B))
    }
}

val LocalMarkPalette = staticCompositionLocalOf { markColorsOf(MarkPalette.Classic, paletteOf(FullTheme.Black)) }

@Composable
@ReadOnlyComposable
fun markColor(mark: Int?, duty: Boolean = false): Color {
    val m = LocalMarkPalette.current
    return when {
        duty -> m.c2
        mark == null -> LocalPalette.current.textDim
        mark >= 5 -> m.c5
        mark == 4 -> m.c4
        mark == 3 -> m.c3
        else -> m.c2
    }
}

@Composable
@ReadOnlyComposable
fun averageColor(avg: Double?): Color {
    val m = LocalMarkPalette.current
    return when {
        avg == null -> LocalPalette.current.textDim
        avg >= 4.5 -> m.c5
        avg >= 3.5 -> m.c4
        avg >= 2.5 -> m.c3
        else -> m.c2
    }
}

// ------------------------------------------------------------------------------------------------
// Типографика и тема
// ------------------------------------------------------------------------------------------------

private val NebulaTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.Black, fontSize = 56.sp, letterSpacing = (-1.5).sp),
    displaySmall = TextStyle(fontWeight = FontWeight.Black, fontSize = 36.sp, letterSpacing = (-0.8).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 19.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.4.sp),
)

@Composable
fun NebulaTheme(accent: Accent, palette: Palette, marks: MarkColors, content: @Composable () -> Unit) {
    val base = if (palette.isLight) lightColorScheme() else darkColorScheme()
    val scheme = base.copy(
        primary = accent.primary,
        onPrimary = accent.on,
        secondary = accent.secondary,
        background = palette.background,
        onBackground = palette.text,
        surface = palette.card,
        onSurface = palette.text,
        surfaceVariant = palette.card,
        onSurfaceVariant = palette.textDim,
        surfaceContainerHigh = palette.sheet,
        surfaceContainerLow = palette.sheet,
        outline = palette.stroke,
        error = marks.c2,
    )
    CompositionLocalProvider(
        LocalAccent provides accent,
        LocalPalette provides palette,
        LocalMarkPalette provides marks,
    ) {
        MaterialTheme(colorScheme = scheme, typography = NebulaTypography, content = content)
    }
}
