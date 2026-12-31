package com.hassanahmad.velox

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/* The dial is drawn on a 360 x 340 sheet, with its centre at 180, 172. */
const val DIAL_RATIO = 360f / 340f
private const val R = 158f
private const val IDLE_R = 80f
private const val FROM = -135f // degrees from twelve o'clock
private const val SWEEP = 270f

fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
/** Numbers come in one after the other, and all of them get there. */
fun rise(show: Float, i: Int, count: Int): Float { val from = .5f * i / max(count - 1, 1); return part(show, from, from + .5f) }
/** Soft start, long soft landing. */
fun glide(t: Float): Float { val s = t.pow(.8f); return s * s * s * (s * (6 * s - 15) + 10) }

/** Runs a movement on one clock. A slow frame slows the clock down instead of making things jump. */
suspend fun animate(ms: Int, draw: (Float) -> Unit) {
    var t = 0f
    var last = -1L
    while (t < 1f) withFrameNanos { now ->
        if (last >= 0) t = min(1f, t + min((now - last) / 1e6f, 34f) / ms)
        last = now
        draw(t)
    }
}

/** Everything on the dial that moves. Only the drawing reads these, so nothing is laid out again while they change. */
@Stable
class DialMotion {
    var intro by mutableFloatStateOf(0f) // the opening: 0 before, 1 done
    var open by mutableFloatStateOf(0f) // from the Start ring, 0, to the full dial, 1
    var needle by mutableFloatStateOf(0f) // in the shown unit
}

class DialLook(val style: String, val marks: Int, val labels: List<TextLayoutResult>, val limit: Float?, val over: Boolean, val minor: Int = 5)

private fun polar(deg: Float, r: Float, k: Float): Offset {
    val a = Math.toRadians(deg - 90.0)
    return Offset((180 + r * cos(a).toFloat()) * k, (172 + r * sin(a).toFloat()) * k)
}
private fun DrawScope.ray(color: Color, deg: Float, r1: Float, r2: Float, width: Float, k: Float, cap: StrokeCap = StrokeCap.Butt) =
    drawLine(color, polar(deg, r1, k), polar(deg, r2, k), width * k, cap)
/** An arc from a clock angle on. */
private fun DrawScope.arc(brush: Brush, from: Float, sweep: Float, r: Float, width: Float, k: Float, cap: StrokeCap = StrokeCap.Round, alpha: Float = 1f) =
    drawArc(brush, from - 90, sweep, false, Offset((180 - r) * k, (172 - r) * k), Size(2 * r * k, 2 * r * k), alpha, Stroke(width * k, cap = cap))
private fun DrawScope.arc(color: Color, from: Float, sweep: Float, r: Float, width: Float, k: Float, cap: StrokeCap = StrokeCap.Round) =
    drawArc(color, from - 90, sweep, false, Offset((180 - r) * k, (172 - r) * k), Size(2 * r * k, 2 * r * k), style = Stroke(width * k, cap = cap))
/** The travelled part: it fades in from zero and is strongest at the hand. */
private fun DrawScope.trail(color: Color, start: Float, f: Float, r: Float, width: Float, k: Float, alpha: Float) {
    if (f <= .002f) return
    val end = f * SWEEP / 360f
    val dim = color.copy(alpha = color.alpha * start)
    val brush = Brush.sweepGradient(0f to dim, end to color, end + .03f to color, .96f to dim, 1f to dim, center = Offset(180 * k, 172 * k))
    rotate(FROM - 90, Offset(180 * k, 172 * k)) { arc(brush, 90f, f * SWEEP, r, width, k, alpha = alpha) }
}

/** The full dial. show fades in everything but the ring; f is the speed as a part of the scale. The ring only rests on screen when it is the Start button. */
fun DrawScope.dial(look: DialLook, c: Palette, f: Float, open: Float, show: Float, ringed: Boolean = true) {
    val k = size.width / 360f
    val e = glide(open)
    val live = if (look.over) c.bad else c.accent
    val minimal = look.style == "minimal"
    // The Start ring opens up into the track
    val width = when (look.style) { "arc" -> 20f; "ticks" -> 2f; else -> 5f }
    val radius = when (look.style) { "arc" -> 150f; "ticks" -> 132f; else -> R }
    val gap = 90 * e
    val ring = lerp(c.accent, if (look.style == "ticks") c.line else c.track, part(e, .1f, .8f))
    val seen = (if (minimal) 1 - show else 1f) * if (ringed) 1f else part(e, 0f, .3f)
    if (seen > 0f) arc(ring.copy(alpha = ring.alpha * seen), -180 + gap / 2, 360 - gap, mix(IDLE_R, radius, e), mix(3f, width, e), k)
    if (show <= 0f || minimal) return
    val hand = FROM + f * SWEEP
    val lit = if (f > .001f) (f * (look.marks - 1) + 1e-4f).toInt() else -1

    when (look.style) {
        "ticks" -> {
            val n = 72
            for (i in 0..n) {
                val at = i / n.toFloat()
                val on = f > .001f && at <= f + .001f
                val near = if (on) (1 - (f - at) * 5).coerceIn(0f, 1f) else 0f
                val color = if (!on) c.track else if (look.over) c.bad else lerp(c.text, c.accent, near)
                ray(color.copy(alpha = color.alpha * show), FROM + at * SWEEP, 142f, 163f, 3.2f, k, StrokeCap.Round)
            }
        }
        "arc" -> {
            trail(live, 1f, f, 150f, 20f, k, show)
            drawCircle(c.bg.copy(alpha = show), 4.6f * k, polar(hand, 150f, k))
        }
        else -> {
            trail(if (look.over) c.bad else c.text, 1f, f, R, 5f, k, show)
            val n = (look.marks - 1) * look.minor
            for (i in 0..n) {
                val major = i % look.minor == 0
                val on = f > .001f && i / n.toFloat() <= f + .001f
                val color = if (major) (if (on) c.text else c.text2) else c.text3
                ray(color.copy(alpha = show * if (major) 1f else if (on) .9f else .45f), FROM + i / n.toFloat() * SWEEP, if (major) 135f else 141f, 147f, if (major) 2f else 1.2f, k)
            }
            ray(live.copy(alpha = show), hand, 126f, 166f, 5f, k)
        }
    }
    look.limit?.let { ray(c.bad.copy(alpha = show), FROM + it * SWEEP, 132f, 168f, 3f, k) }
    val inner = if (look.style == "classic") 114f else 118f
    look.labels.forEachIndexed { i, text ->
        val at = polar(FROM + i / (look.marks - 1f) * SWEEP, inner, k)
        drawText(text, if (i <= lit) c.text else c.text3, Offset(at.x - text.size.width / 2f, at.y - text.size.height / 2f), rise(show, i, look.labels.size))
    }
}

/** The opening: the hand runs once around and draws the Start ring behind it. Without a Start ring, the line leaves again. */
fun DrawScope.opening(c: Palette, t: Float, ringed: Boolean) {
    val k = size.width / 360f
    val f = glide(t)
    if (f > 0f) arc(c.accent.copy(alpha = if (ringed) 1f else 1 - part(t, .6f, 1f)), 180f, 360 * f, IDLE_R, 3f, k, if (f < 1f) StrokeCap.Round else StrokeCap.Butt)
    val length = 1 - part(t, .72f, 1f)
    if (length > 0f) ray(c.accent.copy(alpha = min(part(t, 0f, .05f), length * 5).coerceIn(0f, 1f)), 180 + 360 * f, mix(IDLE_R, 62f, length), mix(IDLE_R, 92f, length), 5f, k, StrokeCap.Round)
}
