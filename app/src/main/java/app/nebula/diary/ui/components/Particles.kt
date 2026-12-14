package app.nebula.diary.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class ParticleStyle(val title: String) {
    Constellation("Созвездия"),
    Starfall("Звездопад"),
    Snow("Снегопад"),
    Fireflies("Светлячки"),
    Warp("Гиперпрыжок"),
    Bokeh("Боке"),
    Dust("Пыль");

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: Constellation
    }
}

enum class ParticleColor(val title: String) {
    White("Белые"), Accent("Акцент"), Rainbow("Радуга");

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: White
    }
}

/** Последняя точка касания экрана (в координатах фона) — частицы на неё реагируют. */
class TouchState {
    @Volatile var position: Offset? = null
}

private class P {
    var x = 0f; var y = 0f
    var vx = 0f; var vy = 0f
    var r = 1f
    var phase = 0f
    var speed = 1f
    var tone = 0
    var kind = 0       // 0 — звезда/частица, 1 — метеор
    var z = 1f         // глубина (гиперпрыжок)
    var px = 0f; var py = 0f
    var len = 0f
    var amp = 0f
    var active = true
    var delay = 0f
    var life = 0f
}

private class Field {
    val items = ArrayList<P>()
    var w = 0f
    var h = 0f
    var d = 1f
    var style: ParticleStyle? = null
    var count = -1
    var cx = 0f
    var cy = 0f
    val rnd = Random(7)
}

private fun Random.range(a: Float, b: Float) = a + nextFloat() * (b - a)

@Composable
fun NebulaBackground(
    style: ParticleStyle,
    colorMode: ParticleColor,
    primary: Color,
    secondary: Color,
    particles: Boolean,
    amount: Float,
    speed: Float,
    links: Boolean,
    aurora: Boolean,
    modifier: Modifier = Modifier,
    touch: TouchState? = null,
    ink: Color = Color.White,
) {
    val field = remember { Field() }
    var time by remember { mutableFloatStateOf(0f) }
    val speedNow by rememberUpdatedState(speed)
    val enabled by rememberUpdatedState(particles)

    LaunchedEffect(Unit) {
        var last = -1L
        while (true) {
            withFrameNanos { now ->
                if (last > 0) {
                    val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
                    time += dt
                    if (enabled) step(field, dt * speedNow, time, touch?.position)
                }
                last = now
            }
        }
    }

    Canvas(modifier.fillMaxSize()) {
        val t = time
        if (aurora) drawAurora(t, primary, secondary)
        if (!particles) return@Canvas

        val target = targetCount(style, size.width / density, size.height / density, amount)
        if (field.w != size.width || field.h != size.height || field.style != style || field.count != target) {
            field.w = size.width; field.h = size.height; field.d = density
            field.style = style; field.count = target
            field.cx = size.width / 2; field.cy = size.height / 2
            field.items.clear()
            repeat(target) { field.items += P().also { spawn(field, it, initial = true) } }
            if (style == ParticleStyle.Starfall) {
                val meteors = (3 + amount * 2).toInt().coerceIn(2, 8)
                repeat(meteors) { field.items += P().also { it.kind = 1; it.active = false; it.delay = field.rnd.range(0f, 3f) } }
            }
        }
        val palette = arrayOf(ink, primary, secondary)
        fun colorOf(p: P): Color = when (colorMode) {
            ParticleColor.White -> if (p.tone == 2) lerp(ink, Color(0xFF8FB0FF), 0.25f) else ink
            ParticleColor.Accent -> palette[p.tone]
            ParticleColor.Rainbow -> Color.hsv(((p.tone * 53 + p.phase * 40 + t * 25) % 360 + 360) % 360, 0.55f, 1f)
        }

        when (style) {
            ParticleStyle.Constellation -> drawConstellation(field, t, links, touch?.position, ::colorOf)
            ParticleStyle.Starfall -> drawStarfall(field, t, ::colorOf)
            ParticleStyle.Snow -> drawSnow(field, ::colorOf)
            ParticleStyle.Fireflies -> drawFireflies(field, t, colorMode, ::colorOf)
            ParticleStyle.Warp -> drawWarp(field, ::colorOf)
            ParticleStyle.Bokeh -> drawBokeh(field, t, ::colorOf)
            ParticleStyle.Dust -> drawDust(field, t, ::colorOf)
        }
    }
}

private fun targetCount(style: ParticleStyle, wDp: Float, hDp: Float, amount: Float): Int {
    val a = wDp * hDp * amount
    return when (style) {
        ParticleStyle.Constellation -> (a / 5200f).toInt().coerceIn(8, 130)
        ParticleStyle.Starfall -> (a / 4200f).toInt().coerceIn(10, 160)
        ParticleStyle.Snow -> (a / 3200f).toInt().coerceIn(10, 190)
        ParticleStyle.Fireflies -> (a / 11000f).toInt().coerceIn(5, 55)
        ParticleStyle.Warp -> (a / 2600f).toInt().coerceIn(20, 240)
        ParticleStyle.Bokeh -> (a / 26000f).toInt().coerceIn(4, 26)
        ParticleStyle.Dust -> (a / 1700f).toInt().coerceIn(20, 320)
    }
}

// ---------------------------------------------------------------------------------------------
// Рождение частиц
// ---------------------------------------------------------------------------------------------

private fun spawn(f: Field, p: P, initial: Boolean) {
    val r = f.rnd
    val d = f.d
    p.phase = r.range(0f, 6.28f)
    p.speed = r.range(0.6f, 2.2f)
    p.tone = when (r.nextInt(10)) { in 0..5 -> 0; in 6..7 -> 1; else -> 2 }
    when (f.style) {
        ParticleStyle.Constellation, null -> {
            val ang = r.range(0f, 2f * PI.toFloat())
            val v = r.range(4f, 16f) * d
            p.x = r.range(0f, f.w); p.y = r.range(0f, f.h)
            p.vx = cos(ang) * v; p.vy = sin(ang) * v - 3f * d
            p.r = r.range(0.6f, 2.2f) * d
        }
        ParticleStyle.Starfall -> {
            if (p.kind == 0) {
                p.x = r.range(0f, f.w); p.y = r.range(0f, f.h)
                p.vx = r.range(-2f, 2f) * d; p.vy = r.range(-1f, 1f) * d
                p.r = r.range(0.4f, 1.6f) * d
            } else {
                val ang = (PI * 0.75).toFloat() + r.range(-0.18f, 0.12f) // вниз-влево
                val v = r.range(620f, 1150f) * d
                p.x = r.range(f.w * 0.25f, f.w * 1.25f); p.y = r.range(-f.h * 0.15f, f.h * 0.35f)
                p.vx = cos(ang) * v; p.vy = sin(ang) * v
                p.len = r.range(70f, 190f) * d
                p.r = r.range(1.0f, 1.9f) * d
                p.life = 0f
                p.active = true
            }
        }
        ParticleStyle.Snow -> {
            p.r = r.range(0.8f, 3.4f) * d
            p.x = r.range(0f, f.w)
            p.y = if (initial) r.range(0f, f.h) else -10f * d
            p.vy = (14f + p.r / d * 13f) * d * r.range(0.8f, 1.2f)
            p.amp = r.range(8f, 30f) * d
        }
        ParticleStyle.Fireflies -> {
            p.x = r.range(0f, f.w); p.y = r.range(0f, f.h)
            p.r = r.range(1.4f, 3.2f) * d
            p.z = r.range(0f, 6.28f) // направление
            p.amp = r.range(10f, 26f) * d // скорость
        }
        ParticleStyle.Warp -> {
            p.x = r.range(-1f, 1f) * f.w
            p.y = r.range(-1f, 1f) * f.h
            p.z = if (initial) r.range(0.08f, 1f) else 1f
            p.speed = r.range(0.22f, 0.55f)
            p.r = r.range(0.6f, 1.6f) * d
            p.px = Float.NaN
        }
        ParticleStyle.Bokeh -> {
            p.x = r.range(0f, f.w); p.y = r.range(0f, f.h)
            val ang = r.range(0f, 6.28f)
            val v = r.range(3f, 11f) * d
            p.vx = cos(ang) * v; p.vy = sin(ang) * v
            p.r = r.range(22f, 74f) * d
        }
        ParticleStyle.Dust -> {
            p.x = r.range(0f, f.w); p.y = r.range(0f, f.h)
            p.vx = r.range(-3f, 3f) * d; p.vy = -r.range(3f, 11f) * d
            p.r = r.range(0.3f, 1.15f) * d
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Физика
// ---------------------------------------------------------------------------------------------

private fun step(f: Field, dt: Float, t: Float, touch: Offset?) {
    if (f.w == 0f || f.items.isEmpty()) return
    val d = f.d
    val m = 24f * d
    val pushR = 130f * d
    // центр гиперпрыжка плавно тянется к пальцу
    val tx = touch?.x ?: (f.w / 2)
    val ty = touch?.y ?: (f.h / 2)
    f.cx += (tx - f.cx) * (dt * 2.5f).coerceAtMost(1f)
    f.cy += (ty - f.cy) * (dt * 2.5f).coerceAtMost(1f)

    for (p in f.items) {
        when (f.style) {
            ParticleStyle.Constellation, ParticleStyle.Dust, ParticleStyle.Bokeh, null -> {
                p.x += p.vx * dt; p.y += p.vy * dt
                if (touch != null && f.style != ParticleStyle.Bokeh) push(p, touch, pushR, 140f * d * dt)
                val mm = if (f.style == ParticleStyle.Bokeh) p.r else m
                wrap(p, f, mm)
            }
            ParticleStyle.Starfall -> {
                if (p.kind == 0) {
                    p.x += p.vx * dt; p.y += p.vy * dt; wrap(p, f, m)
                } else if (!p.active) {
                    p.delay -= dt
                    if (p.delay <= 0f) spawn(f, p, initial = false)
                } else {
                    p.x += p.vx * dt; p.y += p.vy * dt; p.life += dt
                    if (p.x < -p.len || p.y > f.h + p.len) {
                        p.active = false
                        p.delay = f.rnd.range(0.5f, 3.8f)
                    }
                }
            }
            ParticleStyle.Snow -> {
                p.y += p.vy * dt
                p.x += cos(t * 0.9f + p.phase) * p.amp * dt
                if (touch != null) push(p, touch, pushR, 170f * d * dt)
                if (p.y > f.h + m) spawn(f, p, initial = false)
                if (p.x < -m) p.x = f.w + m else if (p.x > f.w + m) p.x = -m
            }
            ParticleStyle.Fireflies -> {
                p.z += sin(t * 0.6f + p.phase) * 1.4f * dt
                p.x += cos(p.z) * p.amp * dt
                p.y += sin(p.z) * p.amp * dt
                if (touch != null) {
                    // светлячки слетаются к пальцу
                    p.x += (touch.x - p.x) * 0.55f * dt
                    p.y += (touch.y - p.y) * 0.55f * dt
                }
                wrap(p, f, m)
            }
            ParticleStyle.Warp -> {
                val (sx, sy) = project(f, p)
                p.px = sx; p.py = sy
                p.z -= p.speed * dt
                val (nx, ny) = project(f, p)
                if (p.z < 0.03f || nx < -m || nx > f.w + m || ny < -m || ny > f.h + m) spawn(f, p, initial = false)
            }
        }
    }
}

private fun push(p: P, touch: Offset, radius: Float, strength: Float) {
    val dx = p.x - touch.x
    val dy = p.y - touch.y
    if (abs(dx) > radius || abs(dy) > radius) return
    val dist = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
    if (dist < radius) {
        val k = (1f - dist / radius)
        p.x += dx / dist * k * strength * 6f
        p.y += dy / dist * k * strength * 6f
    }
}

private fun wrap(p: P, f: Field, m: Float) {
    if (p.x < -m) p.x = f.w + m else if (p.x > f.w + m) p.x = -m
    if (p.y < -m) p.y = f.h + m else if (p.y > f.h + m) p.y = -m
}

private fun project(f: Field, p: P): Pair<Float, Float> {
    val k = 0.12f / p.z.coerceAtLeast(0.02f)
    return (f.cx + p.x * k) to (f.cy + p.y * k)
}

// ---------------------------------------------------------------------------------------------
// Отрисовка
// ---------------------------------------------------------------------------------------------

private fun DrawScope.glowDot(c: Color, center: Offset, r: Float, alpha: Float, glow: Float = 1f) {
    if (glow > 0f) {
        drawCircle(c.copy(alpha = (alpha * 0.08f * glow).coerceIn(0f, 1f)), r * 5.5f, center)
        drawCircle(c.copy(alpha = (alpha * 0.22f * glow).coerceIn(0f, 1f)), r * 2.4f, center)
    }
    drawCircle(c.copy(alpha = alpha.coerceIn(0f, 1f)), r, center)
}

private fun twinkle(t: Float, p: P) = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * p.speed + p.phase))

private fun DrawScope.drawAurora(t: Float, primary: Color, secondary: Color) {
    val a1 = Offset(size.width * (0.18f + 0.10f * sin(t * 0.07f)), size.height * (0.12f + 0.05f * cos(t * 0.05f)))
    val a2 = Offset(size.width * (0.85f + 0.08f * cos(t * 0.06f)), size.height * (0.55f + 0.08f * sin(t * 0.04f)))
    drawCircle(Brush.radialGradient(listOf(primary.copy(alpha = 0.26f), Color.Transparent), a1, size.width * 0.75f), size.width * 0.75f, a1)
    drawCircle(Brush.radialGradient(listOf(secondary.copy(alpha = 0.16f), Color.Transparent), a2, size.width * 0.7f), size.width * 0.7f, a2)
}

private fun DrawScope.drawConstellation(f: Field, t: Float, links: Boolean, touch: Offset?, colorOf: (P) -> Color) {
    val linkDist = 92f * density
    val items = f.items
    if (links) {
        for (i in items.indices) {
            val p = items[i]
            for (j in i + 1 until items.size) {
                val q = items[j]
                val dx = p.x - q.x
                val dy = p.y - q.y
                if (dx > linkDist || dx < -linkDist || dy > linkDist || dy < -linkDist) continue
                val dd = sqrt(dx * dx + dy * dy)
                if (dd < linkDist) {
                    drawLine(colorOf(p).copy(alpha = (1f - dd / linkDist) * 0.16f), Offset(p.x, p.y), Offset(q.x, q.y), strokeWidth = 0.8f * density)
                }
            }
        }
        if (touch != null) {
            val r = linkDist * 1.8f
            for (p in items) {
                val dx = p.x - touch.x
                val dy = p.y - touch.y
                val dd = sqrt(dx * dx + dy * dy)
                if (dd < r) drawLine(colorOf(p).copy(alpha = (1f - dd / r) * 0.35f), touch, Offset(p.x, p.y), strokeWidth = 0.9f * density)
            }
        }
    }
    for (p in items) glowDot(colorOf(p), Offset(p.x, p.y), p.r, 0.9f * twinkle(t, p))
}

private fun DrawScope.drawStarfall(f: Field, t: Float, colorOf: (P) -> Color) {
    for (p in f.items) {
        if (p.kind == 0) {
            glowDot(colorOf(p), Offset(p.x, p.y), p.r, 0.8f * twinkle(t, p), glow = 0.5f)
        } else if (p.active) {
            val c = colorOf(p)
            val v = sqrt(p.vx * p.vx + p.vy * p.vy).coerceAtLeast(1f)
            val head = Offset(p.x, p.y)
            val tail = Offset(p.x - p.vx / v * p.len, p.y - p.vy / v * p.len)
            val fade = (p.life * 4f).coerceAtMost(1f)
            drawLine(
                brush = Brush.linearGradient(listOf(Color.Transparent, c.copy(alpha = 0.85f * fade)), start = tail, end = head),
                start = tail, end = head, strokeWidth = p.r * 1.3f, cap = StrokeCap.Round,
            )
            glowDot(c, head, p.r, fade, glow = 1.4f)
        }
    }
}

private fun DrawScope.drawSnow(f: Field, colorOf: (P) -> Color) {
    for (p in f.items) {
        val depth = (p.r / density / 3.4f).coerceIn(0.2f, 1f)
        glowDot(colorOf(p), Offset(p.x, p.y), p.r, 0.35f + 0.55f * depth, glow = 0.6f)
    }
}

private fun DrawScope.drawFireflies(f: Field, t: Float, mode: ParticleColor, colorOf: (P) -> Color) {
    for (p in f.items) {
        val pulse = 0.5f + 0.5f * sin(t * p.speed * 1.3f + p.phase)
        val c = if (mode == ParticleColor.White) Color(0xFFFFF3B0) else colorOf(p)
        glowDot(c, Offset(p.x, p.y), p.r, 0.15f + 0.85f * pulse * pulse, glow = 2.2f)
    }
}

private fun DrawScope.drawWarp(f: Field, colorOf: (P) -> Color) {
    for (p in f.items) {
        if (p.px.isNaN()) continue
        val (x, y) = project(f, p)
        val k = (1f - p.z).coerceIn(0f, 1f)
        val c = colorOf(p).copy(alpha = (0.15f + 0.85f * k).coerceIn(0f, 1f))
        drawLine(c, Offset(p.px, p.py), Offset(x, y), strokeWidth = p.r * (0.6f + 2.2f * k), cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawBokeh(f: Field, t: Float, colorOf: (P) -> Color) {
    for (p in f.items) {
        val pulse = 0.6f + 0.4f * sin(t * 0.5f * p.speed + p.phase)
        val c = colorOf(p)
        val center = Offset(p.x, p.y)
        drawCircle(
            Brush.radialGradient(
                0f to c.copy(alpha = 0.16f * pulse),
                0.7f to c.copy(alpha = 0.07f * pulse),
                1f to Color.Transparent,
                center = center, radius = p.r,
            ),
            p.r, center,
        )
    }
}

private fun DrawScope.drawDust(f: Field, t: Float, colorOf: (P) -> Color) {
    for (p in f.items) glowDot(colorOf(p), Offset(p.x, p.y), p.r, 0.75f * twinkle(t, p), glow = 0.4f)
}
