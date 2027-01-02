package com.hassanahmad.velox

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Calendar

/** The point at [t] seconds, between the stored ones. */
private fun along(list: List<Pt>, t: Double): Pt {
    val found = list.binarySearchBy(t) { it.t }
    if (found >= 0) return list[found]
    val i = -found - 1
    if (i == 0) return list.first()
    if (i == list.size) return list.last()
    val a = list[i - 1]
    val b = list[i]
    val k = (t - a.t) / (b.t - a.t)
    return Pt(t, a.lat + (b.lat - a.lat) * k, a.lon + (b.lon - a.lon) * k, a.v + (b.v - a.v) * k, null)
}

/** Everything about a route that is worked out once. */
private class TripData(meta: TripMeta, val points: List<Pt>) {
    val drawn = points.size >= 2
    val end = max(meta.total / 1000, 1.0)
    private val went = breakdown(points, meta.total / 1000)
    val stretches = went.stretches
    val stops = went.stops
    val longest = stops.indices.maxByOrNull { stops[it].to - stops[it].from } ?: -1
    val places = stops.map { along(points, it.from) }
    val gaps = stretches.filter { it.kind == Kind.NO_SIGNAL }
    val seconds = Kind.entries.map { went.seconds(it) } // in the order of Kind
    val inSeconds = meta.total / 1000 < 600
    val counts = shares(seconds, if (inSeconds) 1 else 60)
    val top = points.mapNotNull { it.alt }.maxOrNull()
    val runs = if (drawn) runs() else emptyList()
    val curve = if (drawn) curve() else emptyList()

    fun stopAt(t: Double) = stops.indexOfFirst { t >= it.from && t <= it.to }
    fun kindAt(t: Double) = stretches.lastOrNull { it.from <= t }?.kind ?: Kind.FLOWING

    /** The route in pieces of one kind. A stop is drawn like what led to it. */
    private fun runs(): List<Pair<Kind, List<Pt>>> {
        val out = ArrayList<Pair<Kind, ArrayList<Pt>>>()
        var j = 0
        for (i in 1 until points.size) {
            val mid = (points[i - 1].t + points[i].t) / 2
            while (j < stretches.lastIndex && stretches[j].to <= mid) j++
            var kind = stretches.getOrNull(j)?.kind ?: Kind.FLOWING
            if (kind == Kind.STOPPED) kind = out.lastOrNull()?.first?.takeIf { it != Kind.NO_SIGNAL } ?: Kind.FLOWING
            if (out.lastOrNull()?.first == kind) out.last().second.add(points[i])
            else out.add(kind to arrayListOf(points[i - 1], points[i]))
        }
        return out.map { (kind, run) -> kind to if (kind == Kind.NO_SIGNAL) run else thin(run, max(2, (run.size * 1500L / points.size).toInt())) }
    }

    /** Speed over time: nothing is stored while standing still, so the line is held at zero. */
    private fun curve(): List<Pt> {
        val held = ArrayList<Pt>()
        for (p in thin(points, 700)) {
            val q = held.lastOrNull()
            if (q != null && q.v == 0.0 && p.t - q.t > 3) held.add(Pt(p.t - 1, q.lat, q.lon, 0.0, q.alt))
            held.add(p)
        }
        val q = held.last()
        if (q.v == 0.0 && q.t < end) held.add(Pt(end, q.lat, q.lon, 0.0, q.alt))
        val cut = stops + gaps
        val out = held.filterTo(ArrayList()) { p -> cut.none { p.t >= it.from && p.t <= it.to } }
        for (s in stops) for (t in listOf(s.from, s.to)) out.add(Pt(t, 0.0, 0.0, 0.0, null))
        for (s in gaps) for (t in listOf(s.from, s.to)) if (stopAt(t) < 0) out.add(Pt(t, 0.0, 0.0, along(points, t).v, null))
        return out.sortedBy { it.t }
    }
}

/** The chosen stop and the finger on the graph. */
private class Pick {
    var chosen by mutableIntStateOf(-1)
    var drag by mutableStateOf<Double?>(null) // seconds from the start
    var said by mutableStateOf("")
    fun stop(data: TripData) = if (chosen in data.stops.indices) chosen else data.longest
}

private fun length(s: Stretch) = timeFigure((s.to - s.from).roundToInt(), true)
private fun clockAt(meta: TripMeta, t: Double) = hour(meta.start + (t * 1000).toLong())

@Composable
fun TripPage(meta: TripMeta, padding: PaddingValues, export: (TripMeta, List<Pt>) -> Unit, back: () -> Unit) {
    val engine = V.engine
    val haptics = V.haptics
    val c = V.c
    val unit = V.prefs.unit
    var data by remember { mutableStateOf<TripData?>(null) }
    LaunchedEffect(meta.id) {
        val points = suspendCoroutine<List<Pt>> { then -> engine.route(meta) { then.resume(it) } }
        data = withContext(Dispatchers.Default) { TripData(meta, points) }
    }
    val pick = remember { Pick() }
    val loaded = data
    // The saved thumbnail tells before loading whether there is a route to show
    val expected = remember(meta.mini) { meta.mini.trim().split(" ").size >= 2 }
    val hasRoute = loaded?.drawn ?: expected
    val appear = animateFloatAsState(if (loaded != null) 1f else 0f, soft(150))
    var routeY by remember { mutableFloatStateOf(0f) }
    var graphY by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.bg)) {
        val upright = maxHeight > maxWidth
        val covered = with(LocalDensity.current) { (padding.calculateTopPadding() + 121.dp).toPx() }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            val focus = LocalFocusManager.current
            val field = remember { FocusRequester() }
            var name by remember { mutableStateOf(TextFieldValue(meta.name, TextRange(meta.name.length))) }
            var focused by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                RoundButton(Glyphs.back, "Back", onClick = back)
                // The pencil says that the name can be changed, the check that it is done
                Box(Modifier.press(if (focused) "Save the name" else "Rename", shrink = .92f) { if (focused) focus.clearFocus() else { name = name.copy(selection = TextRange(name.text.length)); field.requestFocus() } }
                    .size(48.dp).semantics { contentDescription = if (focused) "Save the name" else "Rename" }, Alignment.Center) { Ico(if (focused) Glyphs.check else Glyphs.pencil, 24.dp, if (focused) c.text else c.text2) }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                BasicTextField(name, { if (it.text.length <= 60) name = it }, Modifier.fillMaxWidth().padding(top = 8.dp).focusRequester(field).semantics { contentDescription = "Trip name. Tap to rename" }.onFocusChanged {
                    if (focused && !it.isFocused) { name = TextFieldValue(name.text.trim().ifEmpty { tripName(meta.start) }); engine.rename(meta, name.text) }
                    focused = it.isFocused
                }, singleLine = true, textStyle = TextStyle(fontFamily = if (V.prefs.font == "system") FontFamily.Default else BARLOW, fontSize = 32.sp, fontWeight = FontWeight.SemiBold, color = c.text), cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { focus.clearFocus() })
                T("${dated(meta.start, "EEEdMMM")}, ${hour(meta.start)} to ${hour(meta.start + meta.total.toLong())}", 16, c.text2)
                Gap(16)

                if (hasRoute) {
                    val shown = if (loaded == null) Modifier.clearAndSetSemantics {} else Modifier.semantics { contentDescription = "Route of the trip" }
                    Route(loaded, pick, Modifier.fillMaxWidth().height(160.dp).onGloballyPositioned { routeY = it.positionInRoot().y }.fadeBy { appear.value }.then(shown))
                    Gap(16)
                    Rule()
                    Gap(24)
                    Bold(timeHeading(meta.total / 1000), 18, modifier = Modifier.semantics { heading() })
                    Gap(12)
                    TimeFigures(meta, loaded, Modifier.fadeBy { appear.value })
                    Gap(16)
                    val held = if (loaded == null) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier.fadeBy { appear.value }
                    Column(held.onGloballyPositioned { graphY = it.positionInRoot().y }) { Graph(meta, loaded, pick) }
                    Gap(16)
                } else {
                    T("No route was recorded for this trip", 16, c.text2)
                    Gap(16)
                }
                Rule()
                Gap(16)
                Columns(3) {
                    val stats = listOf(
                        Triple("Distance", unit.distance(meta.dist), unit.dist),
                        Triple("Average", unit.speed(averageSpeed(meta.dist, meta.moving)), unit.label),
                        Triple("Top speed", unit.speed(meta.max), unit.label),
                    )
                    for ((label, value, u) in stats) Box(Modifier.clearAndSetSemantics {}) { Figure(label, value, u) }
                    for ((label, value, u) in stats) Figure(label, value, u)
                }
                Gap(16)
                Rule()
                Gap(16)
                Columns(3) {
                    val moving = clock(meta.moving)
                    val total = clock(meta.total)
                    Box(Modifier.clearAndSetSemantics {}) { Figure("Highest point", "8888", unit.alt) }
                    Box(Modifier.clearAndSetSemantics {}) { Figure("Moving", moving, "") }
                    Box(Modifier.clearAndSetSemantics {}) { Figure("Total", total, "") }
                    val high = loaded?.top
                    Figure("Highest point", high?.let { Math.round(it * unit.perM).toString() } ?: "--", if (high != null) unit.alt else "")
                    if (!hasRoute) Figure("Moving", moving, "") // else told above, where stops are judged more closely
                    Figure("Total", total, "")
                }
                Gap(24)

                var sure by remember { mutableStateOf(false) }
                LaunchedEffect(sure) { if (sure) { delay(3000); sure = false } }
                Rule()
                Action("Export GPX", loaded != null, c.text) { haptics.tap(); loaded?.let { export(meta.copy(name = name.text), it.points) } }
                Rule()
                Action(if (sure) "Tap again to delete" else "Delete trip", true, if (sure) c.bad else c.text) {
                    if (!sure) { sure = true; haptics.tap() } else { haptics.toggle(false); engine.delete(meta); back() }
                }
            }
        }
        // While the finger is on the graph and the route is scrolled away, a copy of it stands at the top
        val pinned by remember(upright, covered) { derivedStateOf { upright && pick.drag != null && routeY < 0f && graphY > covered } }
        if (pinned) {
            val dir = LocalLayoutDirection.current
            Column(Modifier.fillMaxWidth().background(c.bg).clearAndSetSemantics {}
                .padding(start = padding.calculateStartPadding(dir), end = padding.calculateEndPadding(dir), top = padding.calculateTopPadding())) {
                Route(loaded, pick, Modifier.fillMaxWidth().padding(horizontal = 4.dp).height(120.dp))
                Rule()
            }
        }
    }
}

@Composable
private fun Action(title: String, enabled: Boolean, color: Color, onClick: () -> Unit) {
    val c = V.c
    val source = remember { MutableInteractionSource() }
    val down by pressed(source)
    val focus by source.collectIsFocusedAsState()
    Line(title, modifier = Modifier.clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
        .pressFill({ down }, c.raised, V.inner, 12.dp, focused = { focus }), titleColor = if (enabled) color else color.copy(alpha = .38f))
}

/**
 * Three columns, then two, then one, as the text grows. The first [sizers] children are the widest that can come:
 * they decide the columns and the heights and are not shown, so nothing moves when the real ones arrive.
 */
@Composable
private fun Columns(sizers: Int, content: @Composable () -> Unit) = Layout(content, Modifier.fillMaxWidth()) { items, space ->
    val gap = 12.dp.roundToPx()
    val wide = space.maxWidth
    val widest = items.take(sizers)
    val need = widest.maxOf { it.maxIntrinsicWidth(Constraints.Infinity) }
    var n = sizers
    while (n > 1 && need > (wide - gap * (n - 1)) / n) n--
    val cell = (wide - gap * (n - 1)) / n
    val limit = Constraints(maxWidth = cell)
    val rows = widest.map { it.measure(limit).height }.chunked(n).map { it.max() }
    val placed = items.drop(sizers).map { it.measure(limit) }
    val down = 16.dp.roundToPx()
    layout(wide, rows.sum() + down * (rows.size - 1)) {
        placed.forEachIndexed { i, it -> it.placeRelative(i % n * (cell + gap), rows.take(i / n).sum() + down * (i / n)) }
    }
}

@Composable
private fun Figure(label: String, value: String, unit: String) = Column {
    val c = V.c
    T(label, 14, c.text2)
    Row {
        BasicText(value, Modifier.alignByBaseline(), numberStyle(32.sp), color = { c.text }, maxLines = 1)
        if (unit.isNotEmpty()) Bold(unit, 16, c.text2, Modifier.alignByBaseline().padding(start = 4.dp), 1)
    }
}

/** Where the time went: a column for each kind there was. */
@Composable
private fun TimeFigures(meta: TripMeta, data: TripData?, modifier: Modifier) = Column(modifier) {
    val inSeconds = meta.total / 1000 < 600
    val all = timeFigure((meta.total / if (inSeconds) 1000 else 60000).toInt(), inSeconds)
    Columns(3) {
        listOf("Flowing", "Crawling", "88 stops").forEachIndexed { i, name ->
            Box(Modifier.clearAndSetSemantics {}) { TimeFigure(Kind.entries[i], all, name) }
        }
        if (data != null) for (i in 0..2) {
            if (data.seconds[i] <= 0) continue
            val name = when (Kind.entries[i]) {
                Kind.FLOWING -> if (data.seconds[Kind.CRAWLING.ordinal] > 0) "Flowing" else "Moving"
                Kind.CRAWLING -> "Crawling"
                else -> if (data.stops.size == 1) "1 stop" else "${data.stops.size} stops"
            }
            TimeFigure(Kind.entries[i], timeFigure(data.counts[i], data.inSeconds), name)
        }
    }
    // Its line is always kept, with or without a gap in the signal
    val gap = data != null && data.seconds[Kind.NO_SIGNAL.ordinal] > 0
    T(if (gap) "No signal ${timeFigure(data!!.counts[Kind.NO_SIGNAL.ordinal], data.inSeconds)} min" else "No signal 0 min", 16, V.c.text2,
        modifier = Modifier.padding(top = 4.dp).then(if (gap) Modifier else Modifier.alpha(0f).clearAndSetSemantics {}))
}

@Composable
private fun TimeFigure(kind: Kind, figure: String, name: String) = Column {
    val c = V.c
    Row {
        BasicText(figure, Modifier.alignByBaseline(), numberStyle(40.sp).copy(fontFeatureSettings = "tnum"), color = { c.text }, maxLines = 1)
        Bold("min", 16, c.text2, Modifier.alignByBaseline().padding(start = 4.dp), 1)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(16.dp, 12.dp)) {
            val mid = size.height / 2
            when (kind) {
                Kind.FLOWING -> drawLine(c.text, Offset(0f, mid), Offset(size.width, mid), 4.dp.toPx())
                Kind.CRAWLING -> for (x in listOf(2, 8, 14)) drawLine(c.text2, Offset(x.dp.toPx(), 0f), Offset(x.dp.toPx(), size.height), 1.5.dp.toPx())
                else -> drawCircle(c.accent, 5.dp.toPx(), style = Stroke(2.5.dp.toPx()))
            }
        }
        T(name, 16, c.text2, modifier = Modifier.padding(start = 8.dp), lines = 1)
    }
}

/** The route: solid where it flowed, dashed where it crawled, a ring for each stop. */
@Composable
private fun Route(data: TripData?, pick: Pick, modifier: Modifier) {
    val c = V.c
    val miles = V.prefs.unit == SpeedUnit.MPH
    val measurer = rememberTextMeasurer()
    Spacer(modifier.drawWithCache {
        if (data == null || !data.drawn) return@drawWithCache onDrawBehind {}
        val d = density
        val pr = Projection(data.points, (size.width / d).toDouble(), (size.height / d).toDouble(), 16.0)
        fun place(p: Pt) = Offset(pr.x(p).toFloat() * d, pr.y(p).toFloat() * d)
        val lines = data.runs.map { (kind, run) ->
            kind to Path().apply { run.forEachIndexed { i, p -> place(p).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }
        }
        val flowing = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val crawling = Stroke(4.dp.toPx(), join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
        val lost = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx())))
        val rings = data.stops.map { (4f + sqrt(it.to - it.from).toFloat() / 2.1f).coerceIn(5f, 14f).dp.toPx() }
        val spots = data.places.map { place(it) }
        val large = rings.indices.sortedByDescending { rings[it] }
        val start = place(data.points.first())
        val finish = place(data.points.last())
        val bar = scaleBar(pr.pxPerM, miles)
        val words = bar?.let { measurer.measure(it.second, TextStyle(fontFamily = BARLOW, fontSize = 14.sp)) }
        onDrawBehind {
            for ((kind, path) in lines) when (kind) {
                Kind.CRAWLING -> drawPath(path, c.text3, style = crawling)
                Kind.NO_SIGNAL -> drawPath(path, c.text3, style = lost)
                else -> drawPath(path, c.text, style = flowing)
            }
            val chosen = pick.stop(data)
            fun ring(i: Int) {
                drawCircle(c.bg, rings[i], spots[i])
                drawCircle(c.accent, rings[i], spots[i], style = Stroke(2.5.dp.toPx()))
            }
            for (i in large) if (i != chosen) ring(i)
            drawCircle(c.bg, 5.dp.toPx(), start)
            drawCircle(c.text, 5.dp.toPx(), start, style = Stroke(2.5.dp.toPx()))
            drawCircle(c.text, 6.dp.toPx(), finish)
            if (chosen >= 0) {
                ring(chosen)
                drawCircle(c.accent, rings[chosen] + 5.dp.toPx(), spots[chosen], style = Stroke(2.dp.toPx()))
                drawCircle(c.accent, rings[chosen] - 1.dp.toPx(), spots[chosen])
            }
            if (bar != null && words != null) {
                val y = size.height - 4.dp.toPx()
                val tick = 4.dp.toPx()
                val long = bar.first.toFloat() * d
                drawPath(Path().apply { moveTo(0f, y - tick); lineTo(0f, y); lineTo(long, y); lineTo(long, y - tick) }, c.text2, style = Stroke(1.5.dp.toPx()))
                drawText(words, c.text2, Offset(0f, y - tick - words.size.height))
            }
            pick.drag?.let {
                val here = place(along(data.points, it))
                drawCircle(c.accent, 7.dp.toPx(), here)
                drawCircle(c.bg, 7.dp.toPx(), here, style = Stroke(2.5.dp.toPx()))
            }
        }
    })
}

/** The line over the graph: the chosen stop, or what is under the finger. */
@Composable
private fun Readout(meta: TripMeta, data: TripData?, pick: Pick) {
    val c = V.c
    val unit = V.prefs.unit
    val late = remember { Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 22); set(Calendar.MINUTE, 44) }.timeInMillis }
    var text = ""
    var color = c.text
    var centre: Double? = null // 0 to 1 across the graph
    if (data != null && data.drawn) {
        val t = pick.drag
        val chosen = pick.stop(data)
        if (t != null) {
            centre = t / data.end
            val kind = data.kindAt(t)
            val time = clockAt(meta, t)
            val speed = "${unit.speed(min(along(data.curve, t).v, meta.max))} ${unit.label}"
            val stop = data.stopAt(t)
            text = if (stop >= 0) "Stopped ${length(data.stops[stop])} · $time"
                else if (kind == Kind.NO_SIGNAL) "No signal · $time"
                else if (kind == Kind.CRAWLING) "Crawling · $time · $speed"
                else "$time · $speed"
        } else if (chosen >= 0) {
            val s = data.stops[chosen]
            centre = (s.from + s.to) / 2 / data.end
            text = "${if (chosen == data.longest) "Longest stop" else "Stopped"} ${length(s)}"
        } else {
            text = "Drag to explore"
            color = c.text3
        }
    }
    Box(Modifier.fillMaxWidth().heightIn(min = 24.dp)) {
        // The longest it can get, unseen: large text may take two lines, and then always does
        T("Crawling · ${hour(late)} · ${unit.speed(meta.max)} ${unit.label}", 18, weight = FontWeight.SemiBold, modifier = Modifier.alpha(0f).clearAndSetSemantics {})
        T(text, 18, color, FontWeight.SemiBold, Modifier.layout { item, space ->
            val placed = item.measure(space)
            val at = centre
            layout(space.maxWidth, placed.height) {
                placed.place(if (at == null) 0 else (at * space.maxWidth - placed.width / 2).roundToInt().coerceIn(0, max(0, space.maxWidth - placed.width)), 0)
            }
        })
    }
}

/** Speed over time, with the stops and the crawling. Drag across it to see where on the route it happened. */
@Composable
private fun Graph(meta: TripMeta, data: TripData?, pick: Pick) {
    val c = V.c
    val unit = V.prefs.unit
    val haptics = V.haptics
    val top = meta.max.coerceAtLeast(1.0)
    val end = max(meta.total / 1000, 1.0)
    val spoken = remember(data, unit) {
        val up = "Speed over time, up to ${unit.speed(meta.max)} ${unit.label}"
        if (data == null || !data.drawn) up else {
            fun figure(i: Int) = timeFigure(data.counts[i], data.inSeconds).replace("<1", "under 1")
            val parts = ArrayList<String>()
            fun add(i: Int, what: String) {
                if (data.seconds[i] <= 0) return
                val of = if (parts.isEmpty() && !data.inSeconds) (if (data.counts[i] < 60) " minutes" else " min") else ""
                parts.add("${figure(i)}$of $what")
            }
            add(0, if (data.seconds[Kind.CRAWLING.ordinal] > 0) "flowing" else "moving")
            add(1, "crawling")
            add(2, "stopped in ${data.stops.size} ${if (data.stops.size == 1) "stop" else "stops"}")
            add(3, "without signal")
            "$up. ${parts.joinToString(", ")}"
        }
    }
    fun step(by: Int): Boolean {
        if (data == null || data.stops.isEmpty()) return false
        val i = (pick.stop(data) + by).mod(data.stops.size)
        pick.chosen = i
        pick.said = "Stop ${i + 1} of ${data.stops.size}, ${length(data.stops[i])}, at ${clockAt(meta, data.stops[i].from)}"
        return true
    }
    val said = pick.said // read here, so that a screen reader hears of the change
    Readout(meta, data, pick)
    Gap(8)
    Spacer(Modifier.fillMaxWidth().height(132.dp)
        .semantics {
            contentDescription = spoken
            stateDescription = said
            customActions = listOf(CustomAccessibilityAction("Next stop") { step(1) }, CustomAccessibilityAction("Previous stop") { step(-1) })
        }
        .pointerInput(data) {
            if (data == null || !data.drawn) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown()
                var ticked = -1f // where the marker last ticked
                var inside = -1
                fun move(x: Float) {
                    val at = x.coerceIn(0f, size.width.toFloat())
                    val t = at.toDouble() / size.width * data.end
                    val stop = data.stopAt(t)
                    if (ticked < 0f) ticked = at
                    else if (stop >= 0 && stop != inside) { haptics.detent(.6f); ticked = at }
                    else if (abs(at - ticked) >= 4.dp.toPx()) { haptics.detent(.3f); ticked = at }
                    inside = stop
                    pick.drag = t
                }
                // Sideways moves are the graph's, up and down still scrolls the page
                val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { p, _ -> p.consume() }
                if (drag != null) {
                    try {
                        move(drag.position.x)
                        horizontalDrag(drag.id) { it.consume(); move(it.position.x) }
                    } finally { pick.drag = null }
                } else if (currentEvent.changes.none { it.pressed || it.isConsumed } && currentEvent.changes.all { (it.position - down.position).getDistance() < viewConfiguration.touchSlop }) {
                    // A tap on a stop, or near it, chooses it
                    fun off(s: Stretch) = abs(down.position.x - ((s.from + s.to) / 2 / data.end * size.width).toFloat())
                    val near = data.stops.indices.minByOrNull { off(data.stops[it]) }
                    if (near != null && off(data.stops[near]) <= 24.dp.toPx()) pick.chosen = near
                }
            }
        }
        .drawWithCache {
            if (data == null || !data.drawn) return@drawWithCache onDrawBehind {}
            val h = size.height - 1.dp.toPx()
            fun x(t: Double) = (t / data.end * size.width).toFloat().coerceIn(0f, size.width)
            fun y(v: Double) = h - (min(v, top) / top).toFloat() * (h - 1.dp.toPx())
            // Close stops keep 2 dp between them
            var free = 0f
            val bands = data.stops.map {
                val left = max(x(it.from), free).coerceAtMost(size.width - 2.dp.toPx())
                val right = max(x(it.to), left + 2.dp.toPx())
                free = right + 2.dp.toPx()
                left to right
            }
            val curve = Path().apply {
                var last: Pt? = null
                for (p in data.curve) {
                    val q = last
                    if (q == null || data.gaps.any { q.t <= it.from && p.t >= it.to }) moveTo(x(p.t), y(p.v)) else lineTo(x(p.t), y(p.v))
                    last = p
                }
            }
            val hatch = ArrayList<Offset>()
            for (s in data.stretches) {
                if (s.kind != Kind.CRAWLING) continue
                val right = x(s.to)
                var at = x(s.from) + 2.5.dp.toPx()
                if (at >= right) at = (x(s.from) + right) / 2
                do {
                    hatch.add(Offset(at, y(along(data.curve, at.toDouble() / size.width * data.end).v)))
                    at += 5.dp.toPx()
                } while (at < right)
            }
            val dots = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx()))
            onDrawBehind {
                val chosen = pick.stop(data)
                bands.forEachIndexed { i, (left, right) ->
                    drawRect(c.accent.copy(alpha = if (i == chosen) .55f else .2f), Offset(left, 0f), Size(right - left, h))
                }
                for (p in hatch) drawLine(c.text2.copy(alpha = .8f), Offset(p.x, h), p, 1.5.dp.toPx())
                drawLine(c.line, Offset(0f, h), Offset(size.width, h), 1.dp.toPx())
                for (gap in data.gaps) {
                    drawRect(c.bg, Offset(x(gap.from), h - 1.dp.toPx()), Size(x(gap.to) - x(gap.from), 2.dp.toPx()))
                    drawLine(c.text3, Offset(x(gap.from), h), Offset(x(gap.to), h), 2.dp.toPx(), pathEffect = dots)
                }
                for ((left, right) in bands) drawRect(c.accent, Offset(left, h - 3.dp.toPx()), Size(right - left, 3.dp.toPx()))
                drawPath(curve, c.text, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
                pick.drag?.let {
                    drawLine(c.text, Offset(x(it), 0f), Offset(x(it), h), 1.5.dp.toPx())
                    if (data.kindAt(it) != Kind.NO_SIGNAL) {
                        val dot = Offset(x(it), y(along(data.curve, it).v))
                        drawCircle(c.text, 5.dp.toPx(), dot)
                        drawCircle(c.bg, 5.dp.toPx(), dot, style = Stroke(2.dp.toPx()))
                    }
                }
            }
        })
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
        T(hour(meta.start), 14, V.c.text2)
        T(clockAt(meta, end), 14, V.c.text2)
    }
}
