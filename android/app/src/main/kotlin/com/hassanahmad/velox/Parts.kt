package com.hassanahmad.velox

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val EASE = CubicBezierEasing(.22f, 1f, .36f, 1f)
@Composable fun <T> soft(ms: Int = 300) = tween<T>(if (V.calm) 0 else ms, easing = EASE)

/* ── Text ── */
@Composable
fun T(text: String, size: Int = 17, color: Color = V.c.text, weight: FontWeight = FontWeight.Medium, modifier: Modifier = Modifier,
      spacing: TextUnit = .01.em, align: TextAlign = TextAlign.Start, lines: Int = Int.MAX_VALUE, family: FontFamily = if (V.prefs.font == "system") FontFamily.Default else BARLOW) =
    BasicText(text, modifier, TextStyle(fontFamily = family, fontSize = size.sp, fontWeight = weight, letterSpacing = spacing, textAlign = align, lineHeight = 1.25.em),
        color = { color }, maxLines = lines, overflow = TextOverflow.Ellipsis)
@Composable
fun Bold(text: String, size: Int = 18, color: Color = V.c.text, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE) =
    T(text, size, color, FontWeight.SemiBold, modifier, lines = lines)
/** Figures: tall, so they can be large on a narrow screen. */
fun numberStyle(size: TextUnit) = TextStyle(fontFamily = BEBAS, fontSize = size, letterSpacing = .01.em)
@Composable
fun Num(text: String, size: Int, unit: String = "", color: Color = V.c.text, modifier: Modifier = Modifier) = Row(modifier) {
    BasicText(text, Modifier.alignByBaseline(), numberStyle(size.sp), color = { color }, maxLines = 1)
    if (unit.isNotEmpty()) Bold(unit, (size * .36f).roundToInt().coerceAtLeast(13), V.c.text3, Modifier.alignByBaseline().padding(start = 6.dp), 1)
}
@Composable
fun Cap(text: String, modifier: Modifier = Modifier) = T(text, 15, V.c.text2, modifier = modifier, lines = 1)
@Composable
fun Section(text: String) = Bold(text, 16, V.c.text2, Modifier.fillMaxWidth().padding(start = 4.dp, top = 32.dp, bottom = 12.dp).semantics { heading() }, 1)

/* ── Icons: Lucide (lucide.dev), ISC License ── */
class Glyph(val line: String, val solid: String = "")
private fun circle(x: Int, y: Int, r: Int) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"
object Glyphs {
    val gauge = Glyph("m12 14 4-4M3.34 19a10 10 0 1 1 17.32 0")
    val route = Glyph(circle(6, 19, 3) + "M9 19h8.5a3.5 3.5 0 0 0 0-7h-11a3.5 3.5 0 0 1 0-7H15" + circle(18, 5, 3))
    val gear = Glyph("M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z" + circle(12, 12, 3))
    val back = Glyph("m15 18-6-6 6-6")
    val next = Glyph("m9 18 6-6-6-6")
    val choose = Glyph("m7 15 5 5 5-5M7 9l5-5 5 5")
    val search = Glyph(circle(11, 11, 8) + "M21 21l-4.3-4.3")
    val close = Glyph("M18 6 6 18M6 6l12 12")
    val phone = Glyph(circle(12, 12, 9), "M12 3a9 9 0 0 1 0 18z")
    val sun = Glyph(circle(12, 12, 4) + "M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41")
    val moon = Glyph("M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z")
    val target = Glyph("M2 12h3M19 12h3M12 2v3M12 19v3" + circle(12, 12, 7))
    val arrow = Glyph("", "M12 3l6 17-6-4-6 4z")
    val check = Glyph("M20 6 9 17l-5-5")
    val pencil = Glyph("M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497zM15 5l4 4")
}
@Composable
fun Ico(glyph: Glyph, size: Dp = 22.dp, tint: Color = V.c.text, modifier: Modifier = Modifier, width: Float = 1.75f) {
    val line = remember(glyph) { PathParser().parsePathString(glyph.line).toPath() }
    val solid = remember(glyph) { PathParser().parsePathString(glyph.solid).toPath() }
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, Offset.Zero) {
            drawPath(line, tint, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(solid, tint)
        }
    }
}
/** The V of the logo: its right arm is the needle. */
@Composable
fun Mark(size: Dp, modifier: Modifier = Modifier) {
    val left = remember { PathParser().parsePathString("M30 38H40.8L53.23 66.9L49.2 78H47.2Z").toPath() }
    val right = remember { PathParser().parsePathString("M69.2 30H80L58.5 78H51.8Z").toPath() }
    val c = V.c
    Canvas(modifier.size(size)) {
        scale(this.size.width / 50f, Offset.Zero) {
            drawContext.transform.translate(-30f, -29f)
            drawPath(left, c.text)
            drawPath(right, c.accent)
        }
    }
}

/* ── Touch ── */
/** How far a control is pressed, 0 to 1. A quick tap still shows, a scroll that takes the finger ends it at once. */
@Composable
fun pressed(source: InteractionSource): State<Float> {
    val amount = remember(source) { Animatable(0f) }
    val rise by rememberUpdatedState(soft<Float>(100))
    val fall by rememberUpdatedState(soft<Float>(150))
    // Not keyed on Reduce motion: a control that switches it must still come back up
    LaunchedEffect(source) {
        val fingers = mutableListOf<PressInteraction.Press>()
        var job: Job? = null
        source.interactions.collect {
            when (it) {
                is PressInteraction.Press -> {
                    fingers.add(it)
                    job?.cancel()
                    job = launch { amount.animateTo(1f, rise); delay(100) }
                }
                is PressInteraction.Release -> {
                    fingers.remove(it.press)
                    val shown = job
                    if (fingers.isEmpty()) job = launch { shown?.join(); amount.animateTo(0f, fall) }
                }
                is PressInteraction.Cancel -> {
                    fingers.remove(it.press)
                    if (fingers.isEmpty()) { job?.cancel(); job = launch { amount.snapTo(0f) } }
                }
            }
        }
    }
    return amount.asState()
}
/** The fill behind a pressed control, and the outline of a focused one. */
@Composable
fun Modifier.pressFill(amount: () -> Float, color: Color, shape: Shape, bleed: Dp = 0.dp, focused: () -> Boolean = { false }): Modifier {
    val ink = V.c.text
    val ring = V.inner
    return drawBehind {
        val out = bleed.toPx()
        val wide = Size(size.width + 2 * out, size.height)
        val a = amount()
        if (a > 0f) translate(-out) { drawOutline(shape.createOutline(wide, layoutDirection, this), color, a) }
        if (focused()) {
            val gap = 3.dp.toPx() // the middle of a 2 dp line that starts 2 dp outside
            translate(-out - gap, -gap) { drawOutline(ring.createOutline(Size(wide.width + 2 * gap, wide.height + 2 * gap), layoutDirection, this), ink, style = Stroke(2.dp.toPx())) }
        }
    }
}
/** A tap with a soft press instead of a ripple. */
@Composable
fun Modifier.press(label: String? = null, enabled: Boolean = true, shrink: Float = .97f, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val down by pressed(source)
    return graphicsLayer { val by = 1f - (1f - shrink) * down; scaleX = by; scaleY = by; alpha = 1f - (1f - by) * 6f }
        .clickable(source, null, enabled, label, Role.Button, onClick)
}
@Composable
fun Button(text: String, modifier: Modifier = Modifier, solid: Boolean = false, color: Color = V.c.text, enabled: Boolean = true, onClick: () -> Unit) =
    Box(modifier.press(enabled = enabled, onClick = onClick).alpha(if (enabled) 1f else .38f).clip(V.inner).background(if (solid) V.c.text else V.c.raised).defaultMinSize(minHeight = 48.dp).padding(horizontal = 20.dp), Alignment.Center) {
        Bold(text, 16, if (solid) V.c.bg else color, lines = 1)
    }
@Composable
fun RoundButton(glyph: Glyph, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val down by pressed(source)
    val focus by source.collectIsFocusedAsState()
    Box(modifier.clickable(source, null, role = Role.Button, onClick = onClick).size(48.dp).pressFill({ down }, V.c.raised, CircleShape, focused = { focus })
        .semantics { contentDescription = label }, Alignment.Center) {
        Ico(glyph, modifier = Modifier.graphicsLayer { val by = 1f - .08f * down; scaleX = by; scaleY = by })
    }
}

/* ── Cards ── */
@Composable
fun Card(modifier: Modifier = Modifier, padding: Dp = 20.dp, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(V.card).background(V.c.card).border(1.dp, V.c.line, V.card).padding(horizontal = padding), content = content)
@Composable fun Rule() = Box(Modifier.fillMaxWidth().height(1.dp).background(V.c.line))
@Composable fun Gap(h: Int) = Spacer(Modifier.height(h.dp))

@Composable
fun Line(title: String, sub: String = "", modifier: Modifier = Modifier, subColor: Color = V.c.text2, end: @Composable () -> Unit = {}) =
    Row(modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp).padding(vertical = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Bold(title, 18)
            if (sub.isNotEmpty()) T(sub, 16, subColor, modifier = Modifier.padding(top = 4.dp))
        }
        end()
    }

/** A line with a wide control: on narrow or enlarged screens the control moves below the text. */
@Composable
fun WideLine(title: String, sub: String, end: @Composable () -> Unit) = BoxWithConstraints {
    if (maxWidth >= 270.dp) Line(title, sub, end = end)
    else Column(Modifier.padding(bottom = 14.dp)) { Line(title, sub); end() }
}

@Composable
fun SwitchLine(title: String, sub: String = "", on: Boolean, onChange: (Boolean) -> Unit) {
    val haptics = V.haptics
    val c = V.c
    val t by animateFloatAsState(if (on) 1f else 0f, soft(150))
    val source = remember { MutableInteractionSource() }
    val down by pressed(source)
    val focus by source.collectIsFocusedAsState()
    val touch = Modifier.toggleable(on, source, null, role = Role.Switch) { haptics.toggle(it); onChange(it) }
        .pressFill({ down }, c.raised, V.inner, 12.dp, focused = { focus })
    Line(title, sub, touch) {
        Canvas(Modifier.size(52.dp, 32.dp)) {
            val edge = 1.5.dp.toPx()
            val r = size.height / 2
            if (t > 0f) drawRoundRect(c.text, cornerRadius = CornerRadius(r), alpha = t)
            drawRoundRect(lerp(c.text3, c.text, t), Offset(edge / 2, edge / 2), Size(size.width - edge, size.height - edge), CornerRadius(r - edge / 2), Stroke(edge))
            // 16 off, 20 on, 24 under a finger
            val rest = (8f + 2f * t).dp.toPx()
            drawCircle(lerp(c.text3, c.bg, t), rest + (12.dp.toPx() - rest) * down, Offset((14f + 21f * t).dp.toPx(), r))
        }
    }
}

/** One choice out of a few, side by side. */
@Composable
fun Choice(options: List<Pair<String, String>>, value: String, modifier: Modifier = Modifier, glyphs: List<Glyph>? = null, onPick: (String) -> Unit) {
    val haptics = V.haptics
    val item = RoundedCornerShape((V.corner * .72f - 4.dp).coerceAtLeast(0.dp))
    Row(modifier.fillMaxWidth().clip(V.inner).background(V.c.raised).padding(4.dp)) {
        options.forEachIndexed { i, (key, name) ->
            val on = key == value
            val fill by animateColorAsState(if (on) V.c.text else V.c.text.copy(alpha = 0f), soft())
            val ink = if (on) V.c.bg else V.c.text2
            val source = remember { MutableInteractionSource() }
            val down by pressed(source)
            Row(Modifier.weight(1f).selectable(on, source, null, role = Role.RadioButton) { if (!on) { haptics.select(); onPick(key) } }
                .graphicsLayer { val by = 1f - .06f * down; scaleX = by; scaleY = by }.clip(item).background(fill)
                .defaultMinSize(minHeight = 48.dp).padding(horizontal = 2.dp), Arrangement.Center, Alignment.CenterVertically) {
                if (glyphs != null) { Ico(glyphs[i], 17.dp, ink); Spacer(Modifier.width(7.dp)) }
                Bold(name, 16, ink, lines = 1)
            }
        }
    }
}

/** A choice you can see: a small preview with its name underneath. */
@Composable
fun Preview(name: String, on: Boolean, modifier: Modifier, ratio: Float = 1.7f, background: Color = V.c.bg, onPick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    val haptics = V.haptics
    val edge by animateColorAsState(if (on) V.c.text else V.c.line, soft())
    val source = remember { MutableInteractionSource() }
    val down by pressed(source)
    Column(modifier.selectable(on, source, null, role = Role.RadioButton) { if (!on) { haptics.select(); onPick() } }
        .graphicsLayer { val by = 1f - .06f * down; scaleX = by; scaleY = by }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(ratio).clip(V.inner).background(background).border(if (on) 2.dp else 1.dp, edge, V.inner), Alignment.Center, content = content)
        T(name, 16, if (on) V.c.text else V.c.text2, if (on) FontWeight.SemiBold else FontWeight.Medium, Modifier.padding(top = 8.dp), lines = 1)
    }
}

/** onChange follows the finger, onDone comes once at the end. */
@Composable
fun Slider(label: String, value: Int, range: IntRange, modifier: Modifier = Modifier, step: Int = 1, track: List<Color>? = null, onChange: (Int) -> Unit = {}, onDone: (Int) -> Unit = {}) {
    val c = V.c
    val haptics = V.haptics
    var held by remember { mutableStateOf<Int?>(null) }
    val shown = held ?: value
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val current by rememberUpdatedState(value)
    val grip = remember { MutableInteractionSource() }
    val grown by pressed(grip)
    Canvas(modifier.fillMaxWidth().height(48.dp)
        .semantics {
            contentDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo(shown.toFloat(), range.first.toFloat()..range.last.toFloat())
            setProgress { v -> val n = v.roundToInt().coerceIn(range); change(n); done(n); true }
        }
        .pointerInput(range, step) {
            val pad = 14.dp.toPx()
            fun at(x: Float) = (range.first + ((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f) * (range.last - range.first)).let { (it / step).roundToInt() * step }.coerceIn(range)
            fun move(x: Float) { val n = at(x); if (n != (held ?: current)) haptics.detent(.35f); held = n; change(n) }
            awaitEachGesture {
                val down = awaitFirstDown()
                val touch = PressInteraction.Press(down.position)
                grip.tryEmit(touch)
                var kept = false
                try {
                    // Sideways moves are the slider's, up and down still scrolls the page
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { p, _ -> p.consume() }
                    if (drag != null) {
                        kept = true
                        move(drag.position.x)
                        horizontalDrag(drag.id) { it.consume(); move(it.position.x) }
                    } else if (currentEvent.changes.none { it.pressed || it.isConsumed }) { kept = true; move(down.position.x) }
                } finally {
                    grip.tryEmit(if (kept) PressInteraction.Release(touch) else PressInteraction.Cancel(touch))
                }
                held?.let { done(it) }
                held = null
            }
        }) {
        val pad = 14.dp.toPx()
        val y = size.height / 2
        val x = pad + (size.width - 2 * pad) * (shown - range.first) / (range.last - range.first)
        val w = 7.dp.toPx()
        if (track != null) drawLine(Brush.horizontalGradient(track, pad, size.width - pad), Offset(pad, y), Offset(size.width - pad, y), w * 1.6f, StrokeCap.Round)
        else {
            drawLine(c.track, Offset(pad, y), Offset(size.width - pad, y), w, StrokeCap.Round)
            drawLine(c.accent, Offset(pad, y), Offset(x, y), w, StrokeCap.Round)
        }
        val more = grown.dp.toPx()
        drawCircle(Color.Black.copy(alpha = .28f), 13.5.dp.toPx() + more, Offset(x, y + 1.dp.toPx()))
        drawCircle(if (c.dark || track != null) Color(0xFFF4F3F0) else c.text, 12.dp.toPx() + more, Offset(x, y))
    }
}

/** Soft light in the accent colour. */
fun DrawScope.glow(color: Color, center: Offset, radius: Float, strength: Float) {
    if (strength <= 0f || radius <= 0f) return
    drawCircle(Brush.radialGradient(0f to color.copy(alpha = .42f * strength), .35f to color.copy(alpha = .2f * strength), .7f to color.copy(alpha = .055f * strength), 1f to color.copy(alpha = 0f), center = center, radius = radius), radius, center)
}
/** Fades without laying anything out again. */
fun Modifier.fadeBy(alpha: () -> Float) = graphicsLayer { this.alpha = alpha() }
