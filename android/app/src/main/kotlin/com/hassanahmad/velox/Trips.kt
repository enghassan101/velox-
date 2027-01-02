package com.hassanahmad.velox

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

private fun dated(t: Long, pattern: String) = SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), pattern), Locale.getDefault()).format(Date(t))
private fun day(t: Long) = SimpleDateFormat("EEE d", Locale.getDefault()).format(Date(t))
private fun hour(t: Long) = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(t))

@Composable
fun TripRow(meta: TripMeta, sub: String, open: () -> Unit) {
    val c = V.c
    val unit = V.prefs.unit
    val source = remember { MutableInteractionSource() }
    val down by pressed(source)
    val focus by source.collectIsFocusedAsState()
    // The page pads by 20 dp, so 8 more on each side ends the fill 12 dp from the screen edge
    BoxWithConstraints { val roomy = maxWidth >= 260.dp; Row(Modifier.clickable(source, null, onClickLabel = "Open trip", role = Role.Button, onClick = open).fillMaxWidth()
        .pressFill({ down }, c.raised, V.inner, 8.dp, { focus }).padding(horizontal = 4.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        val dots = remember(meta.mini) { meta.mini.split(" ").mapNotNull { p -> p.split(",").mapNotNull { it.toFloatOrNull() }.takeIf { it.size == 2 } } }
        if (roomy) Canvas(Modifier.padding(end = 15.dp).size(48.dp)) {
            if (dots.isEmpty()) return@Canvas
            val k = size.width / 100
            val path = Path().apply { dots.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * k, y * k) else lineTo(x * k, y * k) } }
            drawPath(path, c.text, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(c.accent, 3.6.dp.toPx(), Offset(dots.last()[0] * k, dots.last()[1] * k))
        }
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Bold(meta.name, 19, lines = 1)
            T(sub, 15, c.text2, modifier = Modifier.padding(top = 2.dp), lines = 1)
        }
        Num(unit.distance(meta.dist), 31, unit.dist)
    } }
}

@Composable
fun Heading(title: String, sub: String = "", modifier: Modifier = Modifier) = Column(modifier.padding(start = 4.dp, top = 6.dp)) {
    T(title, 40, weight = FontWeight.SemiBold, lines = 1)
    if (sub.isNotEmpty()) T(sub, 17, V.c.text2, modifier = Modifier.padding(top = 2.dp))
}

@Composable
fun Trips(scroll: LazyListState, padding: PaddingValues, open: (TripMeta) -> Unit) {
    val trips = V.engine.trips
    val unit = V.prefs.unit
    if (trips != null && trips.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(padding)) {
            Heading("Trips", "No trips yet. Start one from Drive and it is saved here when you stop.")
        }
        return
    }
    val months = remember(trips) { trips.orEmpty().groupBy { dated(it.start, "MMMMyyyy") }.toList() }
    LazyColumn(Modifier.fillMaxSize(), scroll, padding) {
        item {
            val n = trips?.size ?: 0
            Heading("Trips", if (n == 0) "" else "$n ${if (n == 1) "trip" else "trips"} · ${unit.distance(trips!!.sumOf { it.dist })} ${unit.dist}")
        }
        for ((month, list) in months) {
            item(month) { Section(month) }
            items(list, { it.id }) { t ->
                Column { Rule(); TripRow(t, "${day(t.start)}, ${hour(t.start)} · ${duration(t.moving)}") { open(t) } }
            }
        }
    }
}

@Composable
fun TripPage(meta: TripMeta, padding: PaddingValues, export: (TripMeta, List<Pt>) -> Unit, back: () -> Unit) {
    val engine = V.engine
    val haptics = V.haptics
    val c = V.c
    val unit = V.prefs.unit
    var points by remember { mutableStateOf<List<Pt>?>(null) }
    var at by remember { mutableStateOf<Pt?>(null) }
    LaunchedEffect(meta.id) { engine.route(meta) { points = it } }
    val route = points.orEmpty()
    Column(Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(padding)) {
        RoundButton(Glyphs.back, "Back", onClick = back)
        val focus = LocalFocusManager.current
        val field = remember { FocusRequester() }
        var name by remember { mutableStateOf(TextFieldValue(meta.name, TextRange(meta.name.length))) }
        var focused by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(name, { if (it.text.length <= 60) name = it }, Modifier.weight(1f).focusRequester(field).semantics { contentDescription = "Trip name. Tap to rename" }.onFocusChanged {
                if (focused && !it.isFocused) { name = TextFieldValue(name.text.trim().ifEmpty { tripName(meta.start) }); engine.rename(meta, name.text) }
                focused = it.isFocused
            }, singleLine = true, textStyle = TextStyle(fontFamily = if (V.prefs.font == "system") FontFamily.Default else BARLOW, fontSize = 36.sp, fontWeight = FontWeight.SemiBold, color = c.text), cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { focus.clearFocus() })
            // The pencil says that the name can be changed, the check that it is done
            Box(Modifier.press(if (focused) "Save the name" else "Rename", shrink = .92f) { if (focused) focus.clearFocus() else { name = name.copy(selection = TextRange(name.text.length)); field.requestFocus() } }
                .size(48.dp).semantics { contentDescription = if (focused) "Save the name" else "Rename" }, Alignment.Center) { Ico(if (focused) Glyphs.check else Glyphs.pencil, 20.dp, if (focused) c.text else c.text2) }
        }
        T("${dated(meta.start, "EEEdMMM")}, ${hour(meta.start)} to ${hour(meta.end)}", 17, c.text2, modifier = Modifier.padding(start = 4.dp, top = 2.dp))

        Gap(18)
        Card(padding = 0.dp) {
            Route(route, meta.max, at)
            Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                T("0", 14, c.text2)
                Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(Brush.horizontalGradient(List(5) { c.ramp(it) })))
                T("${unit.speed(meta.max)} ${unit.label}", 14, c.text2)
            }
        }
        Gap(12)
        val top = remember(route) { route.mapNotNull { it.alt }.maxOrNull() }
        Column {
            Row { Stat("Distance", unit.distance(meta.dist), unit.dist, Modifier.weight(1f)); Stat("Average", unit.speed(averageSpeed(meta.dist, meta.moving)), unit.label, Modifier.weight(1f)) }
            Rule()
            Row { Stat("Top speed", unit.speed(meta.max), unit.label, Modifier.weight(1f)); Stat("Highest", top?.let { Math.round(it * unit.perM).toString() } ?: "—", unit.alt, Modifier.weight(1f)) }
            Rule()
            Row { Stat("Moving", clock(meta.moving), "", Modifier.weight(1f)); Stat("Total", clock(meta.total), "", Modifier.weight(1f)) }
        }
        if (route.size >= 2) { Rule(); Graph(route, meta) { at = it } }

        var sure by remember { mutableStateOf(false) }
        LaunchedEffect(sure) { if (sure) { delay(3000); sure = false } }
        Row(Modifier.padding(top = 20.dp), Arrangement.spacedBy(10.dp)) {
            Button("Export GPX", Modifier.weight(1f), true, enabled = points != null) { haptics.tap(); export(meta.copy(name = name.text), route) }
            Button(if (sure) "Tap again to delete" else "Delete", Modifier.weight(1f), color = c.bad) {
                if (!sure) { sure = true; haptics.tap() } else { haptics.toggle(false); engine.delete(meta); back() }
            }
        }
    }
}

/** The route, coloured by speed. */
@Composable
private fun Route(all: List<Pt>, max: Double, at: Pt?) {
    val c = V.c
    val miles = V.prefs.unit == SpeedUnit.MPH
    val measurer = rememberTextMeasurer()
    val pr = remember(all) { if (all.size < 2) null else Projection(all, 360.0, 320.0, 34.0) }
    val pts = remember(all) { thin(all, 1500) }
    Canvas(Modifier.fillMaxWidth().aspectRatio(360f / 320f).semantics { contentDescription = "Route coloured by speed" }) {
        if (pr == null) return@Canvas
        val k = size.width / 360f
        fun place(p: Pt) = Offset(pr.x(p).toFloat() * k, pr.y(p).toFloat() * k)
        fun level(p: Pt) = (p.v / max(max, 1.0) * 5).toInt().coerceIn(0, 4)
        var i = 1
        while (i < pts.size) {
            val lv = level(pts[i])
            val from = place(pts[i - 1])
            val path = Path().apply { moveTo(from.x, from.y) }
            while (i < pts.size && level(pts[i]) == lv) { val q = place(pts[i]); path.lineTo(q.x, q.y); i++ }
            drawPath(path, c.ramp(lv), style = Stroke(4 * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        val a = place(all.first())
        drawCircle(c.card, 5 * k, a); drawCircle(c.text, 5 * k, a, style = Stroke(2.5f * k))
        drawCircle(c.text, 6 * k, place(all.last()))
        scaleBar(pr.pxPerM, miles)?.let { (w, label) ->
            val y = size.height - 12 * k
            val x = 20 * k
            drawPath(Path().apply { moveTo(x, y - 4 * k); lineTo(x, y); lineTo(x + w.toFloat() * k, y); lineTo(x + w.toFloat() * k, y - 4 * k) }, c.text2, style = Stroke(1.5f * k))
            val text = measurer.measure(label, TextStyle(fontFamily = BARLOW, fontSize = (12 * k).toSp()))
            drawText(text, c.text2, Offset(x, y - 6 * k - text.size.height))
        }
        if (at != null) { drawCircle(c.accent, 7 * k, place(at)); drawCircle(c.card, 7 * k, place(at), style = Stroke(2.5f * k)) }
    }
}

/** Speed over time. Drag across it to see where on the route it happened. */
@Composable
private fun Graph(all: List<Pt>, meta: TripMeta, mark: (Pt?) -> Unit) {
    val c = V.c
    val unit = V.prefs.unit
    // Nothing is stored while standing still, so hold the line at zero until the next point
    val end = max(max(all.last().t, meta.total / 1000), 1.0)
    val pts = remember(all) { buildList<Pt> {
        for (p in thin(all, 700)) { val q = lastOrNull(); if (q != null && q.v == 0.0 && p.t - q.t > 3) add(Pt(p.t - 1, q.lat, q.lon, 0.0, q.alt)); add(p) }
        val q = last(); if (q.v == 0.0 && q.t < end) add(Pt(end, q.lat, q.lon, 0.0, q.alt))
    } }
    // The same top speed as in the numbers above, which leaves out a single glitch
    val top = meta.max.coerceAtLeast(1.0)
    var at by remember(all) { mutableStateOf<Pt?>(null) }
    Column(Modifier.padding(horizontal = 4.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Cap("Speed")
            val p = at
            if (p == null) T("Drag to explore", 16, c.text3) else Bold("${clock(p.t * 1000)} · ${unit.speed(minOf(p.v, meta.max))} ${unit.label}", 16)
        }
        // The upper edge of the graph is the top speed, its length the whole trip
        val fastest = "${unit.speed(meta.max)} ${unit.label}"
        T(fastest, 14, c.text2, modifier = Modifier.padding(bottom = 4.dp))
        Canvas(Modifier.fillMaxWidth().height(116.dp).semantics { contentDescription = "Speed over time, up to $fastest in ${clock(end * 1000)}" }.pointerInput(all) {
            awaitEachGesture {
                fun move(x: Float) { val p = nearest(pts, (x / size.width).coerceIn(0f, 1f) * end); at = p; mark(p) }
                val down = awaitFirstDown()
                move(down.position.x)
                var sideways = false
                while (true) {
                    val p = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!p.pressed || p.isConsumed) break
                    val d = p.position - down.position
                    if (abs(d.x) > viewConfiguration.touchSlop / 2 && abs(d.x) > abs(d.y)) sideways = true
                    if (sideways) p.consume()
                    move(p.position.x)
                }
                at = null; mark(null)
            }
        }) {
            val h = size.height - 1
            fun x(p: Pt) = (p.t / end * size.width).toFloat()
            fun y(p: Pt) = (h - minOf(p.v, top) / top * (h - 1.dp.toPx())).toFloat()
            val curve = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(x(p), y(p)) else lineTo(x(p), y(p)) } }
            val area = Path().apply { addPath(curve); lineTo(x(pts.last()), h); lineTo(x(pts[0]), h); close() }
            drawPath(area, c.accent.copy(alpha = .12f))
            for (edge in listOf(0f, h)) drawLine(c.line, Offset(0f, edge), Offset(size.width, edge), 1.dp.toPx())
            drawPath(curve, c.accent, style = Stroke(1.8.dp.toPx(), join = StrokeJoin.Round))
            at?.let {
                drawLine(c.text, Offset(x(it), 0f), Offset(x(it), h), 1.5.dp.toPx())
                drawCircle(c.text, 5.dp.toPx(), Offset(x(it), y(it))); drawCircle(c.bg, 5.dp.toPx(), Offset(x(it), y(it)), style = Stroke(2.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 5.dp), Arrangement.SpaceBetween) { T("00:00", 14, c.text2); T(clock(end * 1000), 14, c.text2) }
        Gap(14)
    }
}
