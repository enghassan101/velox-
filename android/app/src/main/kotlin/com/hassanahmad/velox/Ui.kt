package com.hassanahmad.velox

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt

/** Which screens are open. Kept by the activity, so a turn of the phone changes nothing. */
class Ui {
    var ready by mutableStateOf(false)
    var tab by mutableStateOf("drive")
    var customize by mutableStateOf(false)
    var trip by mutableStateOf<TripMeta?>(null)
    var sheet by mutableStateOf("")
    var hud by mutableStateOf(false)
    var small by mutableStateOf(false) // picture in picture
    var returns by mutableIntStateOf(0) // counts up when the app comes back, to look at permissions again
    var haptics: Haptics? = null
    val motion = DialMotion()

    fun open(t: TripMeta) { haptics?.open(); hud = false; sheet = ""; trip = t }
    /** Closes the top screen. False when only the drive screen is left. */
    fun back(): Boolean {
        when {
            hud -> hud = false
            sheet.isNotEmpty() -> sheet = ""
            trip != null -> trip = null
            customize -> customize = false
            tab != "drive" -> tab = "drive"
            else -> return false
        }
        haptics?.close()
        return true
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VeloxApp(ui: Ui, activity: MainActivity, sky: Sky) {
    val c = V.c
    val prefs = V.prefs
    val engine = V.engine
    ui.haptics = V.haptics
    LaunchedEffect(c, prefs.theme) { activity.themed(c) }
    LaunchedEffect(ui.hud) { activity.hudChanged(ui.hud) }
    LaunchedEffect(engine.tracking, prefs.wake, ui.hud) { activity.keepAwake(engine.tracking && prefs.wake || ui.hud) }
    LaunchedEffect(engine.tracking) { activity.pinChanged(); if (!engine.tracking) ui.hud = false }
    BackHandler { if (!ui.back()) activity.leave() }
    if (!ui.ready) { Box(Modifier.fillMaxSize().background(c.bg)); return }
    MoveNeedle(ui.motion)
    if (ui.small) { Small(ui.motion); return }

    // The status bar is hidden but its space stays free: it comes back on a swipe, and the camera sits there
    val dir = LocalLayoutDirection.current
    val safe = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout).asPaddingValues()
    val left = safe.calculateStartPadding(dir) + 20.dp
    val right = safe.calculateEndPadding(dir) + 20.dp
    val top = safe.calculateTopPadding() + 12.dp
    val bottom = safe.calculateBottomPadding()
    val haptics = V.haptics
    val act = DriveActions(activity::start, { haptics.open(); ui.hud = true }, { haptics.open(); ui.sheet = "gps" }, ui::open)
    var bar by remember { mutableStateOf(true) }
    LaunchedEffect(ui.tab, ui.trip, ui.customize) { bar = true }
    /* The bar slides away while a page scrolls down and returns on the way up */
    val hide = remember { object : NestedScrollConnection {
        var run = 0f
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            val d = consumed.y
            if (d != 0f) run = if (d * run < 0) d else run + d // distance since the last change of direction
            if (run > 30 || available.y > 0) bar = true
            else if (run < -50 && !activity.screenReader) bar = false
            return Offset.Zero
        }
    } }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.bg)) {
        val wide = maxWidth > maxHeight && maxHeight < 600.dp
        val rail = if (wide) 78.dp else 0.dp
        val foot = bottom + if (wide) 12.dp else 82.dp
        val side = max(0f, (maxWidth.value - 560f) / 2).dp // pages stay readable on tablets
        val page = PaddingValues(left + side, top, right + side + rail, foot + 16.dp)
        val detail = PaddingValues(left + side, top, right + side, bottom + 28.dp)

        Box(Modifier.fillMaxSize().padding(PaddingValues(left, top, right + rail, foot))) { Drive(ui.motion, act) }
        Tab(ui.tab == "trips") { Box(Modifier.fillMaxSize().background(c.bg).nestedScroll(hide)) { Trips(page, ui::open) } }
        Tab(ui.tab == "settings") {
            val scroll = rememberScrollState()
            Box(Modifier.fillMaxSize().background(c.bg).nestedScroll(hide)) {
                // Drawn anew when the app comes back: permissions may have changed in the phone's settings
                key(ui.returns) { Settings(scroll, page, activity, { haptics.open(); ui.customize = true }, { haptics.open(); ui.sheet = "pill" }) }
            }
        }
        val covered = ui.trip != null || ui.customize || ui.sheet.isNotEmpty() || ui.hud
        val fade = ui.motion
        Nav(ui.tab, wide, maxWidth >= 320.dp && !wide, bar || ui.tab == "drive", if (wide) Modifier.align(Alignment.CenterEnd).padding(end = right - 10.dp) else Modifier.align(Alignment.BottomCenter).padding(bottom = bottom + 10.dp), { part(fade.intro, .4f, 1f) }, !covered) {
            if (it != ui.tab) { haptics.select(); ui.tab = it }
        }
        Side(ui.customize) { Customize(detail) { ui.back() } }
        val trip = remember { mutableStateOf<TripMeta?>(null) }
        ui.trip?.let { trip.value = it } // kept while it slides out
        Side(ui.trip != null) { trip.value?.let { key(it.id) { TripPage(it, detail, activity::export) { ui.back() } } } }

        val sheet = remember { mutableStateOf("") }
        if (ui.sheet.isNotEmpty()) sheet.value = ui.sheet
        Sheet(ui.sheet.isNotEmpty(), bottom, { ui.back() }) {
            if (sheet.value == "gps") GpsSheet(activity, sky, { activity.precise }) { ui.sheet = ""; activity.start() }
            else {
                LaunchedEffect(ui.returns) { if (activity.pinState("float") == "ok") ui.sheet = "" }
                PillSheet(activity)
            }
        }
        AnimatedVisibility(ui.hud, enter = fadeIn(soft()), exit = fadeOut(soft())) { Hud(ui.motion) { ui.back() } }
    }
}

/** Tabs swap with a short fade. */
@Composable
private fun Tab(on: Boolean, content: @Composable () -> Unit) =
    AnimatedVisibility(on, enter = fadeIn(soft(240)) + slideInVertically(soft(340)) { 36 }, exit = fadeOut(soft(180))) { content() }
/** Details slide in over everything. */
@Composable
private fun Side(on: Boolean, content: @Composable () -> Unit) =
    AnimatedVisibility(on, enter = slideInHorizontally(soft(420)) { it }, exit = slideOutHorizontally(soft(360)) { it }) { content() }

@Composable
private fun BoxScope.Sheet(on: Boolean, bottom: androidx.compose.ui.unit.Dp, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = V.c
    AnimatedVisibility(on, enter = fadeIn(soft()), exit = fadeOut(soft())) {
        Box(Modifier.fillMaxSize().background(if (c.dark) Color(0xB8000000) else Color(0x570C0C0B)).clickable(remember { MutableInteractionSource() }, null, onClick = close).clearAndSetSemantics {})
    }
    AnimatedVisibility(on, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(soft(420)) { it }, exit = slideOutVertically(soft(320)) { it }) {
        var pull by remember { mutableFloatStateOf(0f) }
        val shape = RoundedCornerShape(topStart = V.corner + 4.dp, topEnd = V.corner + 4.dp)
        Column(Modifier.offset { IntOffset(0, pull.roundToInt()) }.widthIn(max = 500.dp).fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * .9f * 100 / V.prefs.scale).dp).clip(shape).background(c.card).border(1.dp, c.line, shape)) {
            // Pull the top down to close
            Box(Modifier.fillMaxWidth().height(30.dp).pointerInput(Unit) {
                detectVerticalDragGestures(onDragEnd = { if (pull > 60.dp.toPx()) close() else pull = 0f }, onDragCancel = { pull = 0f }) { p, d -> p.consume(); pull = (pull + d).coerceAtLeast(0f) }
            }, Alignment.Center) { Box(Modifier.size(38.dp, 4.dp).clip(CircleShape).background(c.track)) }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, bottom = bottom + 22.dp), content = content)
        }
    }
}

private val TABS = listOf(Triple("drive", "Drive", Glyphs.gauge), Triple("trips", "Trips", Glyphs.route), Triple("settings", "Settings", Glyphs.gear))

/** The floating bar, or a rail on the right when the phone lies sideways. */
@Composable
private fun Nav(tab: String, wide: Boolean, names: Boolean, shown: Boolean, modifier: Modifier, intro: () -> Float, usable: Boolean, pick: (String) -> Unit) {
    val c = V.c
    val away by animateFloatAsState(if (shown) 0f else 1f, soft(320))
    val density = LocalDensity.current
    val items = @Composable {
        for ((key, name, glyph) in TABS) {
            val on = key == tab
            Row(Modifier.clip(CircleShape).background(if (on) c.accent else Color.Transparent)
                .selectable(on, remember { MutableInteractionSource() }, null, usable, Role.Tab) { pick(key) }
                .semantics { contentDescription = name }
                .height(50.dp).padding(horizontal = if (names) 20.dp else 14.dp), Arrangement.Center, Alignment.CenterVertically) {
                Ico(glyph, 22.dp, if (on) c.onAccent else c.text2)
                if (names) AnimatedVisibility(on, enter = expandHorizontally(soft()) + fadeIn(soft()), exit = shrinkHorizontally(soft()) + fadeOut(soft(120))) {
                    Bold(name, 17, c.onAccent, Modifier.padding(start = 9.dp).clearAndSetSemantics {}, 1)
                }
            }
        }
    }
    val frame = modifier
        .offset { with(density) { val d = (away * 130.dp.toPx()).roundToInt(); if (wide) IntOffset(d, 0) else IntOffset(0, d) } }
        .then(Modifier.fadeBy(intro)).shadow(14.dp, CircleShape).clip(CircleShape).background(c.card).border(1.dp, c.line, CircleShape).padding(5.dp)
    if (wide) Column(frame, Arrangement.spacedBy(4.dp)) { items() } else Row(frame, Arrangement.spacedBy(4.dp)) { items() }
}
