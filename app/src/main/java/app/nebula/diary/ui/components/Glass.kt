package app.nebula.diary.ui.components

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nebula.diary.ui.theme.LocalPalette
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild
import kotlinx.coroutines.delay

// ------------------------------------------------------------------------------------------------
// Общие настройки интерфейса
// ------------------------------------------------------------------------------------------------

enum class MarkShape(val title: String) {
    Tile("Плитка"), Circle("Кружок"), Outline("Контур"), Plain("Цифра");

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: Tile
    }
}

data class UiPrefs(
    val animations: Boolean = true,
    val solidPanels: Boolean = false,
    val cornerScale: Float = 1f,
    val markShape: MarkShape = MarkShape.Tile,
    /** true — «жидкое» прозрачное стекло-линза (OriginOS); false — матовое (размытие). */
    val liquidGlass: Boolean = false,
)

val LocalUi = staticCompositionLocalOf { UiPrefs() }
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }
val LocalGlassStrength = compositionLocalOf { 0.6f }

/** Момент открытия экрана: длинный каскад — только сразу после открытия. */
val LocalAppearStart = staticCompositionLocalOf { 0L }

/** Радиус с учётом настройки «Скругление». */
@Composable
@ReadOnlyComposable
fun rounded(base: Dp): Dp = base * LocalUi.current.cornerScale

/** Пружины в духе OriginOS; при выключенных анимациях — мгновенно. */
object Motion {
    @Composable
    @ReadOnlyComposable
    fun <T> soft(): FiniteAnimationSpec<T> =
        if (LocalUi.current.animations) spring(dampingRatio = 0.86f, stiffness = 260f) else snap()

    @Composable
    @ReadOnlyComposable
    fun <T> snappy(): FiniteAnimationSpec<T> =
        if (LocalUi.current.animations) spring(dampingRatio = 0.78f, stiffness = 520f) else snap()

    @Composable
    @ReadOnlyComposable
    fun <T> spec(dampingRatio: Float, stiffness: Float): AnimationSpec<T> =
        if (LocalUi.current.animations) spring(dampingRatio = dampingRatio, stiffness = stiffness) else snap()
}

// ------------------------------------------------------------------------------------------------
// Панели
// ------------------------------------------------------------------------------------------------

/**
 * AGSL-шейдер преломления: у кромки панели сдвигает выборку размытого фона наружу,
 * из-за чего фон «загибается» по краю — как линза жидкого стекла в OriginOS 7.
 * Центр не трогается, поэтому текст (с внутренним отступом) остаётся ровным.
 */
private const val REFRACT_AGSL = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float band;
uniform float strength;

float sdRoundRect(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 coord) {
    float2 c = size * 0.5;
    float2 p = coord - c;
    float2 b = c;
    float e = 1.0;
    float d = sdRoundRect(p, b, radius);
    float2 grad = normalize(float2(
        sdRoundRect(p + float2(e, 0.0), b, radius) - sdRoundRect(p - float2(e, 0.0), b, radius),
        sdRoundRect(p + float2(0.0, e), b, radius) - sdRoundRect(p - float2(0.0, e), b, radius)
    ) + float2(1e-6));
    float dist = -d;
    float t = clamp(1.0 - dist / band, 0.0, 1.0);
    t = t * t;
    float2 offset = grad * (t * strength);
    return content.eval(coord - offset);
}
"""

private fun edgeRefractionEffect(w: Float, h: Float, radiusPx: Float, bandPx: Float, strengthPx: Float): RenderEffect {
    val shader = RuntimeShader(REFRACT_AGSL)
    shader.setFloatUniform("size", w, h)
    shader.setFloatUniform("radius", radiusPx.coerceAtMost(minOf(w, h) / 2f))
    shader.setFloatUniform("band", bandPx.coerceAtLeast(1f))
    shader.setFloatUniform("strength", strengthPx)
    return RenderEffect.createRuntimeShaderEffect(shader, "content")
}

/**
 * AGSL-шейдер «жидкого стекла» (OriginOS 7): сильнее гнёт фон у самой кромки и добавляет
 * радужную кайму (хроматическую аберрацию). Действует только в полосе у края,
 * поэтому центр панели и текст остаются чёткими.
 */
private const val LIQUID_AGSL = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float band;
uniform float strength;
uniform float chroma;

float sdRoundRect(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 coord) {
    float2 c = size * 0.5;
    float2 p = coord - c;
    float2 b = c;
    float e = 1.0;
    float d = sdRoundRect(p, b, radius);
    float2 grad = normalize(float2(
        sdRoundRect(p + float2(e, 0.0), b, radius) - sdRoundRect(p - float2(e, 0.0), b, radius),
        sdRoundRect(p + float2(0.0, e), b, radius) - sdRoundRect(p - float2(0.0, e), b, radius)
    ) + float2(1e-6));
    float dist = -d;
    float t = clamp(1.0 - dist / band, 0.0, 1.0);
    t = t * t;
    float2 uv = coord - grad * (t * strength);
    float ca = chroma * t;
    half rC = content.eval(uv + grad * ca).r;
    half gC = content.eval(uv).g;
    half bC = content.eval(uv - grad * ca).b;
    half aC = content.eval(uv).a;
    return half4(rC, gC, bC, aC);
}
"""

private fun liquidLensEffect(w: Float, h: Float, radiusPx: Float, bandPx: Float, strengthPx: Float, chromaPx: Float): RenderEffect {
    val shader = RuntimeShader(LIQUID_AGSL)
    shader.setFloatUniform("size", w, h)
    shader.setFloatUniform("radius", radiusPx.coerceAtMost(minOf(w, h) / 2f))
    shader.setFloatUniform("band", bandPx.coerceAtLeast(1f))
    shader.setFloatUniform("strength", strengthPx)
    shader.setFloatUniform("chroma", chromaPx)
    return RenderEffect.createRuntimeShaderEffect(shader, "content")
}

/**
 * Панель интерфейса.
 *  • «Жидкое стекло»: прозрачная поверхность, размытие живого фона и лёгкое преломление
 *    фона у краёв (как в OriginOS 7).
 *  • «Сплошные»: один цвет, без размытия и бликов.
 */
@Composable
fun Modifier.glass(
    shape: Shape = RoundedCornerShape(rounded(26.dp)),
    highlight: Boolean = true,
    tintAlpha: Float? = null,
    /**
     * Преломление краёв (шейдер). Шейдер искажает ВСЁ, что рисует узел, включая содержимое,
     * поэтому включается только для «пустого» слоя-подложки под содержимым (GlassCard, GlassBox, док).
     */
    refract: Boolean = false,
): Modifier {
    val ui = LocalUi.current
    val palette = LocalPalette.current
    if (ui.solidPanels) {
        return this
            .clip(shape)
            .background(palette.card)
            .then(if (highlight && !palette.isLight) Modifier.border(1.dp, palette.stroke.copy(alpha = palette.stroke.alpha * 0.6f), shape) else Modifier)
    }
    val haze = LocalHazeState.current
    val strength = LocalGlassStrength.current
    val density = LocalDensity.current
    val ink = palette.overlay
    // Прозрачнее, чем раньше: тонкая подложка, фон видно насквозь
    val alpha = tintAlpha ?: if (palette.isLight) (0.30f + 0.32f * strength) else (0.08f + 0.26f * strength)
    val edge = if (highlight) 1f else 0.6f
    // Радиус угла считаем по НАСТОЯЩЕМУ размеру панели (в graphicsLayer) и не больше половины
    // меньшей стороны — иначе кайма преломления «срезает» закругление (круглые кнопки, низкие панели).
    val fallbackRadiusPx = with(density) { 26.dp.toPx() }
    fun cornerPx(w: Float, h: Float): Float {
        val r = (shape as? androidx.compose.foundation.shape.CornerBasedShape)
            ?.topStart?.toPx(androidx.compose.ui.geometry.Size(w, h), density) ?: fallbackRadiusPx
        return r.coerceIn(0f, minOf(w, h) / 2f)
    }
    // Тонкая кайма преломления — чтобы гнулся только самый край фона, не задевая текст
    val bandPx = with(density) { (8f + 4f * strength).dp.toPx() }
    val strengthPx = with(density) { (4f + 3f * strength).dp.toPx() } * edge
    val canRefract = refract && haze != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    val liquid = ui.liquidGlass
    val style: HazeStyle
    val refractLayer: Modifier
    if (liquid) {
        // Жидкое: прозрачная линза, почти без матовости
        val lensAlpha = tintAlpha ?: if (palette.isLight) (0.14f + 0.20f * strength) else (0.04f + 0.12f * strength)
        style = HazeStyle(
            backgroundColor = palette.background,
            tint = HazeTint(palette.glassTint.copy(alpha = lensAlpha)),
            blurRadius = (2f + 6f * strength).dp,
            noiseFactor = 0f,
        )
        // Полоса преломления у края: шире и сильнее матовой, с лёгкой радужной каймой, но не достаёт до текста
        val liquidBandPx = with(density) { (9f + 3f * strength).dp.toPx() }
        val liquidStrengthPx = with(density) { (7f + 5f * strength).dp.toPx() } * edge
        // Без хроматической каймы: на тонких элементах (док) она читалась как синяя обводка
        val chromaPx = 0f
        refractLayer = if (canRefract) {
            Modifier.graphicsLayer {
                val band = minOf(liquidBandPx, minOf(size.width, size.height) * 0.3f)
                renderEffect = liquidLensEffect(size.width, size.height, cornerPx(size.width, size.height), band, liquidStrengthPx, chromaPx).asComposeRenderEffect()
            }
        } else {
            Modifier
        }
    } else {
        // Матовое: размытие + тонкая кайма преломления у края
        style = HazeStyle(
            backgroundColor = palette.background,
            tint = HazeTint(palette.glassTint.copy(alpha = alpha)),
            blurRadius = (8f + 34f * strength).dp,
            noiseFactor = 0.03f,
        )
        refractLayer = if (canRefract) {
            Modifier.graphicsLayer {
                val band = minOf(bandPx, minOf(size.width, size.height) * 0.3f)
                renderEffect = edgeRefractionEffect(size.width, size.height, cornerPx(size.width, size.height), band, strengthPx).asComposeRenderEffect()
            }
        } else {
            Modifier
        }
    }

    // Крышка (блик + кант) рисуется ПОВЕРХ преломления, поэтому остаётся ровной
    val rim = if (liquid) 1.3f else 1f
    val cap = Modifier.drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = (if (palette.isLight) 0.55f else 0.12f) * edge * rim),
                1f to Color.Transparent,
                startY = 0f, endY = 16.dp.toPx(),
            ),
            size = size.copy(height = 16.dp.toPx()),
        )
    }.border(
        width = if (liquid) 1.2.dp else 1.dp,
        brush = Brush.linearGradient(
            0f to (if (palette.isLight) Color.White else ink).copy(alpha = (if (palette.isLight) 0.9f else 0.34f) * edge * rim),
            0.35f to ink.copy(alpha = 0.06f * edge),
            0.7f to ink.copy(alpha = 0.03f * edge),
            1f to ink.copy(alpha = (if (palette.isLight) 0.08f else 0.16f) * edge * rim),
            start = Offset.Zero, end = Offset.Infinite,
        ),
        shape = shape,
    )

    val base = this.clip(shape).then(cap)
    return if (haze != null) {
        base.then(refractLayer).hazeChild(state = haze, style = style)
    } else {
        base.background(palette.card.copy(alpha = if (palette.isLight) 0.92f else 0.86f))
    }
}

// ------------------------------------------------------------------------------------------------
// Нажатия и появление
// ------------------------------------------------------------------------------------------------

/** Пружинное нажатие: быстро «вдавливается», мягко отпружинивает с перелётом. */
fun Modifier.bounceClick(scaleDown: Float = 0.94f, enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val ui = LocalUi.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }
    LaunchedEffect(pressed, ui.animations) {
        if (!ui.animations) { scale.snapTo(1f); return@LaunchedEffect }
        if (pressed) scale.animateTo(scaleDown, spring(dampingRatio = 1f, stiffness = 1100f))
        else scale.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow))
    }
    this
        .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
        .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick)
}

/**
 * Появление элемента.
 *  • Сразу после открытия экрана — каскад (подъём + проявление + масштаб) с пружиной.
 *  • Если элемент появился позже (прокрутка, флинг) — без прозрачности, только короткий
 *    сдвиг ~120 мс: прозрачность поверх размытого стекла стоит дорого и даёт рывки.
 */
fun Modifier.appear(index: Int = 0): Modifier = composed {
    val ui = LocalUi.current
    val start = LocalAppearStart.current
    val fresh = remember { ui.animations && SystemClock.uptimeMillis() - start < 650L }
    if (!ui.animations) return@composed this
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (fresh) {
            delay(index.coerceIn(0, 10) * 38L)
            p.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 230f))
        } else {
            p.animateTo(1f, tween(120))
        }
    }
    if (fresh) {
        graphicsLayer {
            val v = p.value
            alpha = v.coerceIn(0f, 1f)
            // ModulateAlpha — без отдельного буфера под прозрачность
            compositingStrategy = CompositingStrategy.ModulateAlpha
            translationY = (1f - v) * 42.dp.toPx()
            val s = 0.95f + 0.05f * v
            scaleX = s; scaleY = s
        }
    } else {
        graphicsLayer { translationY = (1f - p.value) * 10.dp.toPx() }
    }
}

// ------------------------------------------------------------------------------------------------
// Готовые контейнеры
// ------------------------------------------------------------------------------------------------

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = 26.dp,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(rounded(corner))
    val clickMod = if (onClick != null) Modifier.bounceClick(0.965f, onClick = onClick) else Modifier
    // Стекло — отдельным слоем ПОД содержимым: преломляется только фон, текст и значки остаются чёткими
    Box(modifier.then(clickMod), propagateMinConstraints = true) {
        Box(Modifier.matchParentSize().glass(shape, refract = true))
        // Содержимое обрезается по той же форме: прокручиваемые ряды не вылезают за скругление углов
        Column(Modifier.clip(shape).padding(padding), content = content)
    }
}

@Composable
fun GlassBox(
    modifier: Modifier = Modifier,
    corner: Dp = 22.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier) {
        Box(Modifier.matchParentSize().glass(RoundedCornerShape(rounded(corner)), refract = true))
        content()
    }
}
