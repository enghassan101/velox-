package com.hassanahmad.velox

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate as springTo
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.runtime.State
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

class DriveActions(val start: () -> Unit, val hud: () -> Unit, val gps: () -> Unit, val trip: (TripMeta) -> Unit)

/** The hand eases straight to the latest fix, then sleeps until the next one. */
@Composable
fun MoveNeedle(motion: DialMotion) {
    val engine = V.engine
    val unit = V.prefs.unit
    val haptics = V.haptics
    val marks = unit.marks(V.prefs.range)
    val target = (if (engine.tracking && engine.live.known) engine.live.speed * unit.perMs else 0.0).toFloat()
    val shownUnit = remember { mutableStateOf(unit) }
    LaunchedEffect(target, unit, marks) {
        if (shownUnit.value != unit) { shownUnit.value = unit; motion.needle = target }
        var last = -1L
        while (motion.needle != target) withFrameNanos { now ->
            val frames = if (last < 0) 1f else ((now - last) / 1e9f * 60).coerceIn(0f, 4f)
            last = now
            val from = motion.needle
            val diff = target - from
            motion.needle = if (abs(diff) < .05f) target else from + diff * (1 - (1 - if (diff > 0) .3f else .17f).pow(frames))
            if (diff > 0 && marks.any { it > 0 && it > from && it <= motion.needle }) haptics.detent()
        }
    }
}

@Composable
fun Drive(motion: DialMotion, act: DriveActions) {
    val engine = V.engine
    val prefs = V.prefs
    val haptics = V.haptics
    val calm = V.calm
    val c = V.c
    val tracking = engine.tracking

    // Opening once per launch, then opening and closing the dial
    LaunchedEffect(Unit) {
        if (motion.intro >= 1f) return@LaunchedEffect
        if (tracking || calm || !prefs.intro) { motion.intro = 1f; return@LaunchedEffect }
        // The first frames of an app are slow. Wait until a few arrive on time.
        var last = 0L
        var steady = 0
        val until = System.nanoTime() + 1_200_000_000
        while (steady < 5 && System.nanoTime() < until) withFrameNanos { steady = if (it - last < 30_000_000) steady + 1 else 0; last = it }
        animate(1100) { if (motion.intro < 1f) motion.intro = it } // a touch may have finished it
    }
    LaunchedEffect(tracking) {
        val to = if (tracking) 1f else 0f
        val from = motion.open
        if (from == to) return@LaunchedEffect
        if (tracking) motion.intro = 1f else delay(if (calm) 0 else 700) // let the hand fall back to zero first
        if (calm) motion.open = to else animate(700) { motion.open = mix(from, to, it) }
    }
    LaunchedEffect(engine.locks) { if (engine.locks > 0 && tracking) haptics.lock() }
    val over by remember { derivedStateOf { engine.tracking && engine.live.known && prefs.unit.over(motion.needle / prefs.unit.perMs, prefs.limit.toDouble()) } }

    val fade = Modifier.graphicsLayer { alpha = 1 - (1 - part(motion.intro, .4f, 1f)).pow(3) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight && maxHeight < 600.dp
        // On a small or enlarged screen the numbers under the dial make room for the dial itself
        val roomy = maxHeight >= if (wide) 300.dp else 560.dp
        val stage = @Composable { m: Modifier -> Stage(motion, over, act, m, fade) }
        if (wide) Row(Modifier.fillMaxSize()) {
            stage(Modifier.weight(1.1f).fillMaxHeight())
            Spacer(Modifier.width(28.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Top(act, fade)
                Box(Modifier.weight(1f), Alignment.Center) { Dock(motion, roomy, act, fade) }
                Notes()
            }
        } else Column(Modifier.align(Alignment.Center).widthIn(max = 480.dp).fillMaxSize()) {
            Top(act, fade)
            stage(Modifier.weight(1f).fillMaxWidth())
            Dock(motion, roomy, act, fade)
            Notes()
        }
    }
}

/** A touch during the opening finishes it and does nothing else. A screen reader's action is no touch and passes. */
@Composable
fun SkipOpening(motion: DialMotion) {
    val opening by remember(motion) { derivedStateOf { motion.intro < 1f } }
    if (opening) Box(Modifier.fillMaxSize().pointerInput(motion) { awaitEachGesture { awaitFirstDown().consume(); motion.intro = 1f } })
}

@Composable
private fun Notes() {
    val note = V.engine.note
    T(note.text, 15, if (note.error) V.c.bad else V.c.text2, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 34.dp).padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun Top(act: DriveActions, fade: Modifier) = BoxWithConstraints { val named = maxWidth >= 230.dp; Row(fade.fillMaxWidth().height(48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    val status = V.engine.status
    val c = V.c
    Row(Modifier.weight(1f).clearAndSetSemantics { contentDescription = "Velox" }, verticalAlignment = Alignment.CenterVertically) {
        Mark(24.dp)
        if (named) BasicText("Velox", Modifier.padding(start = 9.dp, top = 3.dp), numberStyle(with(LocalDensity.current) { 27.dp.toSp() }).copy(letterSpacing = .06.em), color = { c.text }, maxLines = 1)
    }
    Row(Modifier.press("GPS details", shrink = .94f, onClick = act.gps).height(48.dp).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val tint = when (status.gps) { Gps.WEAK -> c.warn; Gps.ERROR -> c.bad; Gps.OFF -> c.text2; else -> c.text }
        Box(contentAlignment = Alignment.Center) {
            Ico(Glyphs.target, 18.dp, tint)
            // The centre fills once the position is fixed
            if (status.gps == Gps.SEARCH && !V.calm) {
                val seek by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse))
                Canvas(Modifier.size(5.dp)) { drawCircle(tint, size.minDimension / 2 * mix(.4f, 1f, seek), alpha = seek) }
            } else if (status.gps == Gps.LOCK || status.gps == Gps.WEAK) Canvas(Modifier.size(5.dp)) { drawCircle(tint) }
        }
        Bold(status.text, 16, if (status.gps == Gps.OFF) c.text2 else c.text, Modifier.padding(start = 8.dp), 1)
    }
} }

@Composable
private fun Stage(motion: DialMotion, over: Boolean, act: DriveActions, modifier: Modifier, fade: Modifier) {
    val prefs = V.prefs
    val engine = V.engine
    val haptics = V.haptics
    val c = V.c
    val unit = prefs.unit
    val marks = unit.marks(prefs.range)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val tracking = engine.tracking
    val number by remember { derivedStateOf { if (engine.tracking && !engine.live.known) NO_SPEED else motion.needle.roundToInt().toString() } }
    fun toggle() {
        if (prefs.dial == "minimal") prefs.dial = prefs.lastDial else { prefs.lastDial = prefs.dial; prefs.dial = "minimal" }
        haptics.select()
    }
    val strength = if (prefs.glow) prefs.glowStrength / 100f else 0f
    BoxWithConstraints(modifier.drawBehind {
        // Reaches past the dial, so no edge shows
        val shown = part(motion.intro, .3f, 1f)
        glow(if (over) c.bad else c.accent, center, size.minDimension * mix(.62f, .82f, glide(motion.open)), strength * shown * if (c.dark) 1f else .6f)
    }, Alignment.Center) {
        val width = min(min(maxWidth, maxHeight * DIAL_RATIO), 460.dp)
        val k = width / 360f
        fun textOf(units: Float) = with(density) { (k * units).toSp() }
        val labels = remember(marks, width, density) { marks.map { measurer.measure(it.toString(), numberStyle(textOf(19f))) } }
        val sparse = remember(marks, width, density) { marks.mapIndexed { i, m -> measurer.measure(if (i % 2 == 0) m.toString() else "", numberStyle(textOf(19f))) } }
        val limit = if (prefs.limit > 0) dialFraction(prefs.limit * unit.perMs, marks).toFloat() else null
        val look = DialLook(prefs.dial, marks.size, if (prefs.dial == "arc") sparse else labels, limit, over, if (marks[1] == 20 || marks[1] == 2) 4 else 5)
        val show = { part(motion.open, .5f, 1f) }
        val ringed = prefs.start == "ring"
        Box(Modifier.size(width, width / DIAL_RATIO)
            .drawBehind {
                if (motion.intro < 1f) opening(c, motion.intro, ringed)
                else dial(look, c, dialFraction(motion.needle.toDouble(), marks).toFloat(), motion.open, show(), ringed)
            }, Alignment.Center) {
            val centre = Modifier.offset(y = k * 2f)
            if (!tracking) {
                val gone = Modifier.graphicsLayer { alpha = (1 - part(motion.open, 0f, .25f)) * (1 - (1 - part(motion.intro, .4f, 1f)).pow(3)) }
                if (ringed) Box(gone.then(centre).size(k * 160f).press("Start tracking", shrink = .94f, onClick = act.start).clip(CircleShape), Alignment.Center) {
                    BasicText("Start", style = TextStyle(fontFamily = BARLOW, fontWeight = FontWeight.SemiBold, fontSize = textOf(38f)), color = { c.text })
                } else Mark(k * 96f, gone.then(centre))
            }
            val live = Modifier.graphicsLayer { alpha = part(motion.open, .55f, 1f) }
            if (tracking || motion.open > .5f) {
                val big = prefs.dial == "minimal"
                Column(live.then(centre).offset(y = k * if (big) 6f else 12f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.press("Switch view", shrink = .98f, onClick = ::toggle)) {
                        BasicText(number, Modifier.semantics { contentDescription = if (number == NO_SPEED) "Speed unknown" else "Speed $number ${unit.label}" }, numberStyle(textOf(if (big) 210f else 130f)).copy(letterSpacing = 0.em, lineHeight = .86.em), color = { c.text }, maxLines = 1, softWrap = false)
                    }
                    Box(Modifier.offset(y = k * if (big) -26f else 0f).defaultMinSize(minHeight = 40.dp).padding(horizontal = 16.dp), Alignment.TopCenter) {
                        // Above the alert the limit takes the place of the unit, clear of the numbers around the dial
                        if (over) OverTag(textOf(20f), k * 11f)
                        else BasicText(unit.label, style = TextStyle(fontFamily = BARLOW, fontWeight = FontWeight.SemiBold, fontSize = textOf(19f)), color = { c.text2 })
                    }
                }
                val heading = engine.live.heading
                if (prefs.compass && heading != null) Row(live.align(Alignment.BottomCenter).padding(bottom = k * 8f).clearAndSetSemantics { contentDescription = "Heading ${cardinal(heading)}" }, verticalAlignment = Alignment.CenterVertically) {
                    val turn by animateFloatAsState(heading.toFloat(), soft(500))
                    Ico(Glyphs.arrow, 18.dp, c.accent, Modifier.graphicsLayer { rotationZ = turn })
                    Bold(cardinal(heading), 17, c.text2, Modifier.padding(start = 7.dp))
                }
            }
        }
    }
}

/** Says that the speed is above the alert, so nobody has to know what red means. */
@Composable
private fun OverTag(size: TextUnit, pad: Dp) {
    val c = V.c
    val unit = V.prefs.unit
    val limit = unit.speed(V.prefs.limit.toDouble())
    Box(Modifier.clip(CircleShape).background(c.bad).padding(horizontal = pad, vertical = pad * .3f)
        .clearAndSetSemantics { contentDescription = "Over $limit ${unit.label}"; liveRegion = LiveRegionMode.Polite }) {
        BasicText("Over $limit", style = TextStyle(fontFamily = BARLOW, fontWeight = FontWeight.SemiBold, fontSize = size), color = { c.onBad }, maxLines = 1)
    }
}

/** Last trip and the start control while idle, live numbers and Stop while driving. */
@Composable
private fun Dock(motion: DialMotion, roomy: Boolean, act: DriveActions, fade: Modifier) {
    val engine = V.engine
    val prefs = V.prefs
    val calm = V.calm
    AnimatedContent(engine.tracking, fade.fillMaxWidth(), contentAlignment = Alignment.BottomCenter, label = "dock", transitionSpec = {
        val ms = if (calm) 0 else 340
        (fadeIn(tween(ms)) + slideInVertically(tween(ms, easing = EASE)) { 40 }) togetherWith (fadeOut(tween(ms / 2)) + slideOutVertically(tween(ms)) { 40 })
    }) { tracking ->
        Column(Modifier.fillMaxWidth()) {
            if (tracking) {
                if (prefs.stats && roomy) { Stats(); Gap(10) }
                BoxWithConstraints {
                    if (maxWidth >= 270.dp) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { StopButton(Modifier.weight(1f)); HudOpen(Modifier.size(76.dp, 62.dp), act.hud) }
                    else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { StopButton(Modifier.fillMaxWidth()); HudOpen(Modifier.fillMaxWidth().height(56.dp), act.hud) }
                }
            } else {
                val last = engine.trips?.firstOrNull()
                if (prefs.lastTrip && last != null && (roomy || prefs.start == "ring")) TripRow(last, "Last trip · " + duration(last.moving)) { act.trip(last) }
                if (prefs.start != "ring") {
                    Gap(10)
                    if (prefs.start == "slide") SlideStart(act.start) else PillStart(act.start)
                }
            }
        }
    }
}

@Composable
private fun HudOpen(modifier: Modifier, open: () -> Unit) = Box(Modifier.press("HUD mode", onClick = open).then(modifier).clip(V.inner).background(V.c.raised).semantics { contentDescription = "HUD mode" }, Alignment.Center) {
    Bold("HUD", 18, lines = 1)
}

@Composable
private fun PillStart(start: () -> Unit) = Box(Modifier.press("Start tracking", onClick = start).fillMaxWidth().height(62.dp).clip(CircleShape).background(V.c.accent), Alignment.Center) {
    Bold("Start", 20, V.c.onAccent)
}

@Composable
private fun SlideStart(start: () -> Unit) {
    val c = V.c
    val haptics = V.haptics
    val scope = rememberCoroutineScope()
    var x by remember { mutableFloatStateOf(0f) }
    var room by remember { mutableFloatStateOf(1f) }
    val density = LocalDensity.current
    val go by rememberUpdatedState(start)
    val calm = V.calm
    val give by rememberUpdatedState(pressSpring<Float>())
    val home by rememberUpdatedState(choiceSpring<Float>())
    var back by remember { mutableStateOf<Job?>(null) }
    var speed by remember { mutableFloatStateOf(0f) } // of the handle while it springs
    Box(Modifier.fillMaxWidth().height(62.dp).clip(CircleShape).background(c.card).border(1.dp, c.line, CircleShape)
        .onSizeChanged { room = (it.width - with(density) { 62.dp.toPx() }).coerceAtLeast(1f) }
        .drawBehind { drawRoundRect(c.accent, size = Size(x + 62.dp.toPx(), size.height), cornerRadius = CornerRadius(size.height / 2), alpha = .22f) }
        .semantics(mergeDescendants = true) { onClick("Start tracking") { go(); true } }
        // A tap shows what to do: the handle gives a little and springs back. It never starts a trip
        .pointerInput(Unit) {
            detectTapGestures {
                haptics.tap()
                val out = 24.dp.toPx()
                back?.cancel()
                back = scope.launch {
                    springTo(x, out, speed, give) { v, s -> x = v; speed = s }
                    springTo(x, 0f, speed, home) { v, s -> x = v; speed = s }
                }
            }
        }
        .pointerInput(Unit) {
            fun release() {
                speed = 0f
                if (x >= room * .82f) { x = room; go() }
                val from = x
                back = scope.launch { if (calm) x = 0f else animate(260) { x = from * (1 - glide(it)) } }
            }
            var step = 0
            detectHorizontalDragGestures(onDragStart = { back?.cancel(); speed = 0f; step = 0 }, onDragEnd = ::release, onDragCancel = ::release) { change, by ->
                change.consume()
                x = (x + by).coerceIn(0f, room)
                val s = (x / room * 6).toInt()
                if (s != step) { step = s; haptics.detent(.3f + s * .1f) }
            }
        }, Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().graphicsLayer { alpha = (1 - x / room).coerceIn(0f, 1f) }, Alignment.Center) { Bold("Slide to start", 18, c.text2) }
        Box(Modifier.offset { IntOffset(x.roundToInt(), 0) }.padding(5.dp).size(52.dp).clip(CircleShape).background(c.accent), Alignment.Center) { Ico(Glyphs.next, 24.dp, c.onAccent, width = 2.4f) }
    }
}

@Composable
private fun Stats() {
    val engine = V.engine
    val prefs = V.prefs
    val live = engine.live
    val unit = prefs.unit
    val time by tripTime()
    val alt = engine.last?.fix?.alt
    Column {
        Rule()
        Row { Stat("Distance", unit.distance(live.dist), unit.dist, Modifier.weight(1f)); Stat("Average", unit.speed(averageSpeed(live.dist, time)), "", Modifier.weight(1f)) }
        Rule()
        Row { Stat("Top speed", unit.speed(live.max), "", Modifier.weight(1f)); Stat("Altitude", alt?.let { Math.round(it * unit.perM).toString() } ?: "—", unit.alt, Modifier.weight(1f)) }
    }
}
@Composable
fun Stat(name: String, value: String, unit: String, modifier: Modifier = Modifier) = Column(modifier.padding(start = 4.dp, top = 11.dp, bottom = 9.dp, end = 6.dp)) {
    Cap(name)
    Num(value, 38, unit, modifier = Modifier.padding(top = 3.dp))
}

/** Moving time with auto pause, otherwise the time since Start. */
@Composable
private fun tripTime(): State<Double> {
    val engine = V.engine
    val prefs = V.prefs
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(engine.tracking) { while (engine.tracking) { now.longValue = System.currentTimeMillis(); delay(1000 - now.longValue % 1000) } }
    return remember { derivedStateOf { if (prefs.autoPause) engine.live.moving else (now.longValue - engine.live.start).toDouble().coerceAtLeast(0.0) } }
}

/** Hold to stop, so a stray tap while driving can't end the trip. */
@Composable
private fun StopButton(modifier: Modifier) {
    val engine = V.engine
    val haptics = V.haptics
    val c = V.c
    val scope = rememberCoroutineScope()
    var hold by remember { mutableFloatStateOf(0f) }
    val held by remember { derivedStateOf { hold > .02f } }
    val time by tripTime()
    val paused = V.prefs.autoPause && engine.live.moving > 0 && engine.live.known && engine.live.speed == 0.0
    fun stop() { haptics.stop(); engine.stop() }
    val ink = if (held) c.onAccent else c.text
    Row(modifier.height(62.dp).clip(V.inner).background(c.raised)
        .drawBehind { drawRect(c.accent, size = Size(size.width * hold, size.height)) }
        .semantics(mergeDescendants = true) { onClick("Stop the trip") { stop(); true } }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown().consume()
                haptics.detent(.4f)
                val began = System.nanoTime()
                var step = 0
                val filling = scope.launch {
                    while (hold < 1f) withFrameNanos {
                        hold = ((System.nanoTime() - began) / 7e8f).coerceAtMost(1f)
                        val q = (hold * 4).toInt()
                        if (q > step && q < 4) { step = q; haptics.detent(.4f + q * .2f) }
                    }
                    stop()
                }
                do { val e = awaitPointerEvent(); e.changes.forEach { it.consume() } } while (e.changes.any { it.pressed })
                if (hold < 1f) {
                    filling.cancel()
                    if (System.nanoTime() - began < 3e8) engine.note = Note("Press and hold to stop the trip")
                    hold = 0f
                }
            }
        }.padding(horizontal = 20.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val pulse = if (V.calm || paused) 1f else rememberInfiniteTransition().animateFloat(1f, .3f, infiniteRepeatable(tween(900), RepeatMode.Reverse)).value
            Canvas(Modifier.size(11.dp, 13.dp)) {
                if (paused) for (x in listOf(.15f, .85f)) drawLine(if (held) ink else c.text2, Offset(size.width * x, 0f), Offset(size.width * x, size.height), 3.5.dp.toPx(), StrokeCap.Butt)
                else drawCircle(if (held) ink else c.accent, 4.5.dp.toPx(), alpha = if (held) 1f else pulse)
            }
            Bold("Hold to stop", 18, ink, Modifier.padding(start = 11.dp), 1)
        }
        Num(clock(time), 28, color = if (held) ink else if (paused) c.text2 else c.text)
    }
}

/* ── Head-up display ── */

/** The speed mirrored, to read as a reflection in the windshield. */
@Composable
fun Hud(motion: DialMotion, exit: () -> Unit) {
    val prefs = V.prefs
    val engine = V.engine
    val haptics = V.haptics
    var bar by remember { mutableStateOf(true) }
    var touched by remember { mutableStateOf(0) }
    LaunchedEffect(bar, touched) { if (bar) { delay(6000); bar = false } }
    val number by remember { derivedStateOf { if (engine.live.known) motion.needle.roundToInt().toString() else NO_SPEED } }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).press("Controls", shrink = 1f) { bar = !bar }.semantics { contentDescription = "HUD speed " + if (number == NO_SPEED) "unknown" else number }, Alignment.Center) {
        val size = min(maxWidth * .58f, maxHeight * .76f)
        Column(Modifier.padding(bottom = if (bar) 64.dp else 0.dp).graphicsLayer { scaleY = if (prefs.mirror) -1f else 1f }, horizontalAlignment = Alignment.CenterHorizontally) {
            // The font keeps much empty room around its digits, which would push the line below them off the screen
            BasicText(number, Modifier.height(size * .8f).wrapContentHeight(unbounded = true).offset(y = size * -.05f), numberStyle(with(density) { size.toSp() }).copy(lineHeight = .84.em, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)), overflow = TextOverflow.Visible, color = { Color.White }, maxLines = 1, softWrap = false)
            // It says so when the speed can't be trusted
            if (engine.over) OverTag(26.sp, 16.dp)
            else T(if (engine.status.gps == Gps.LOCK) prefs.unit.label else engine.status.text, 28, Color(0xFFC9C8C3), FontWeight.SemiBold)
        }
        if (bar) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xE0000000)).padding(18.dp), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            T("Lay the phone flat under the windshield, screen up", 16, Color(0xFFA6A5A0), modifier = Modifier.weight(1f, false))
            HudButton(if (prefs.mirror) "Mirrored" else "Not mirrored", false) { prefs.mirror = !prefs.mirror; touched++; haptics.select() }
            HudButton("Exit", true, exit)
        }
    }
}
@Composable
private fun HudButton(text: String, solid: Boolean, onClick: () -> Unit) = Box(Modifier.press(onClick = onClick).clip(V.inner).background(if (solid) Color(0xFFF4F3F0) else Color(0xFF2A2A29)).padding(PaddingValues(20.dp, 12.dp))) {
    Bold(text, 16, if (solid) Palette.INK else Color(0xFFF4F3F0), lines = 1)
}

/** The small window over other apps. */
@Composable
fun Small(motion: DialMotion) {
    val engine = V.engine
    val prefs = V.prefs
    val c = V.c
    val number by remember { derivedStateOf { if (engine.live.known) motion.needle.roundToInt().toString() else NO_SPEED } }
    val over = engine.over
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().background(c.bg), Alignment.Center) {
        val h = min(maxHeight, maxWidth / 2)
        Row {
            BasicText(number, Modifier.alignByBaseline(), numberStyle(with(density) { (h * .84f).toSp() }), color = { c.text }, maxLines = 1)
            BasicText(if (over) "over " + prefs.unit.speed(prefs.limit.toDouble()) else prefs.unit.label, Modifier.alignByBaseline().padding(start = h * .06f), TextStyle(fontFamily = BARLOW, fontWeight = FontWeight.SemiBold, fontSize = with(density) { (h * .22f).toSp() }), color = { if (over) c.bad else c.text2 }, maxLines = 1)
        }
    }
}
