package com.hassanahmad.velox

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun dated(t: Long, pattern: String) = SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), pattern), Locale.getDefault()).format(Date(t))
private fun day(t: Long) = SimpleDateFormat("EEE d", Locale.getDefault()).format(Date(t))
internal fun hour(t: Long) = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(t))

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
    if (sub.isNotEmpty()) T(sub, 16, V.c.text2, modifier = Modifier.padding(top = 2.dp))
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
