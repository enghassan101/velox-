package com.hassanahmad.velox

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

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

    fun open(t: TripMeta) { haptics?.open(); show(t) }
    /** Opens a trip without a tick, so the buzz of a stopped trip is not cut short. */
    fun show(t: TripMeta) { hud = false; sheet = ""; trip = t }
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
    // 0 closed, 1 open
    val customAt = rememberPosition(ui.customize)
    val tripAt = rememberPosition(ui.trip != null)
    val sheetAt = rememberPosition(ui.sheet.isNotEmpty())
    // The page or sheet that back closes next
    fun top() = when {
        ui.hud -> null
        ui.sheet.isNotEmpty() -> sheetAt
        ui.trip != null -> tripAt
        ui.customize -> customAt
        else -> null
    }
    BackHandler(top() == null) { if (!ui.back()) activity.leave() }
    val scope = rememberCoroutineScope()
    val home = settleSpring<Float>(.001f)
    // A back swipe takes it along, by half its size at the most
    PredictiveBackHandler(top() != null) { progress ->
        val at = top()
        var from: Float? = null // where it stood when the swipe first moved it
        fun putBack() {
            val open = at === sheetAt && ui.sheet.isNotEmpty() || at === tripAt && ui.trip != null || at === customAt && ui.customize
            if (at != null && from != null && open) scope.launch { at.animateTo(1f, home) }
        }
        try {
            progress.collect { event ->
                if (at != null && top() === at) {
                    val start = from ?: at.value.also { from = it }
                    at.snapTo((start - event.progress / 2).coerceAtLeast(0f))
                }
            }
            // The movement to closed starts where the finger left it
            if (top() === at) ui.back() else putBack()
        } catch (e: CancellationException) {
            putBack()
            throw e
        }
    }
    // Kept here, so a tab is found as it was left
    val settings = rememberScrollState()
    val trips = rememberLazyListState()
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
        val rail = if (wide) RAIL else 0.dp
        // How far the bar floats above the lower edge or Android's own bar
        val lift = max(bottom.value + 10f, 18f).dp
        val foot = if (wide) bottom + 12.dp else lift + BAR + 4.dp
        val side = max(0f, (maxWidth.value - 560f) / 2).dp // pages stay readable on tablets
        val page = PaddingValues(left + side, top, right + side + rail, foot + 16.dp)
        val detail = PaddingValues(left + side, top, right + side, bottom + 28.dp)

        val covered = ui.trip != null || ui.customize || ui.sheet.isNotEmpty() || ui.hud
        val at = TABS.indexOfFirst { it.first == ui.tab }
        val way = remember { arrayOf(TabSlide.resting(at)) }
        val here = remember { arrayOfNulls<State<Float>>(1) }
        if (way[0].target != at) way[0] = way[0].to(at, Snapshot.withoutReadObservation { here[0]?.value } ?: way[0].goal)
        val slide = way[0]
        val position = animateFloatAsState(slide.goal, pageSpring(.001f))
        here[0] = position
        // A covered page is not read out
        val hidden = if (covered) Modifier.clearAndSetSemantics {} else Modifier
        val room = maxWidth
        // The tabs and the nav move and darken as one page under Customize and the trip page
        Box(Modifier.fillMaxSize().stacked({ 1f }) { max(customAt.value, tripAt.value).coerceIn(0f, 1f) }) {
            TabPages(slide, position, wide) { tab, seen ->
                when (tab) {
                    // Drive stays composed below every other screen: a screen reader must not reach it there.
                    // While another tab hides it, its own animations stand still
                    0 -> CompositionLocalProvider(LocalStill provides (LocalStill.current || !seen)) {
                        Box(Modifier.fillMaxSize().padding(PaddingValues(left, top, right + rail, foot)).then(hidden)) { Drive(ui.motion, act) }
                        SkipOpening(ui.motion)
                    }
                    1 -> Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} }.nestedScroll(hide).then(hidden)) { Trips(trips, page, ui::open) }
                    else -> Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} }.nestedScroll(hide).then(hidden)) {
                        // Drawn anew when the app comes back: permissions may have changed in the phone's settings
                        key(ui.returns) { Settings(settings, page, activity, { haptics.open(); ui.customize = true }, { haptics.open(); ui.sheet = "pill" }) }
                    }
                }
            }
            val fade = ui.motion
            Nav(ui.tab, wide, bar || ui.tab == "drive", if (wide) right - 20.dp else lift, room, Modifier.align(if (wide) Alignment.CenterEnd else Alignment.BottomCenter), { part(fade.intro, .4f, 1f) }, !covered) {
                if (it != ui.tab) { haptics.select(); ui.tab = it }
            }
            if (ui.customize || ui.trip != null) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} })
        }
        Side(ui.customize, customAt, ui.trip != null || ui.sheet.isNotEmpty(), { tripAt.value.coerceIn(0f, 1f) }) { Customize(detail) { ui.back() } }
        val trip = remember { mutableStateOf<TripMeta?>(null) }
        ui.trip?.let { trip.value = it } // kept while it slides out
        Side(ui.trip != null, tripAt, false, { 0f }) { trip.value?.let { key(it.id) { TripPage(it, detail, activity::export) { ui.back() } } } }

        val sheet = remember { mutableStateOf("") }
        if (ui.sheet.isNotEmpty()) sheet.value = ui.sheet
        Sheet(ui.sheet.isNotEmpty(), sheetAt, bottom, { ui.back() }) {
            if (sheet.value == "gps") GpsSheet(activity, sky, { activity.precise }) { ui.sheet = ""; activity.start() }
            else {
                LaunchedEffect(ui.returns) { if (activity.pinState("float") == "ok") ui.sheet = "" }
                PillSheet(activity)
            }
        }
        AnimatedVisibility(ui.hud, enter = fadeIn(soft(150)), exit = fadeOut(soft(150))) { Hud(ui.motion) { ui.back() } }
    }
}

/**
 * One movement between tabs. The position is counted in tabs and runs from [begin] to [end], or back to [begin]
 * when turned around. [top] comes in over the others by the full width, they leave by a quarter and fade.
 * [x] and [a] say where each page stood, in widths, and how clear it was when the movement began.
 */
private class TabSlide(val top: Int, private val under: Int, private val begin: Float, private val end: Float, val goal: Float,
                       private val x: FloatArray, private val a: FloatArray, private val fromRest: Boolean) {
    val target get() = if (goal == end) top else under
    private fun done(p: Float) = ((p - begin) / (end - begin)).coerceIn(0f, 1f)
    fun offset(i: Int, p: Float) = if (i == top) x[i] * (1 - done(p)) else x[i] - sign(end - begin) * done(p) / 4
    fun alpha(i: Int, p: Float) = if (i == top) a[i] + (1 - a[i]) * done(p) else a[i] * (1 - done(p))
    fun seen(i: Int, p: Float) = i == target || alpha(i, p) > .002f && abs(offset(i, p)) < .999f
    fun height(i: Int) = if (i == top) 2f else if (i == under) 1f else 0f

    /** The movement to another tab from where everything is now, at position [p]. */
    fun to(tab: Int, p: Float): TabSlide {
        val moving = abs(p - goal) > .01f
        // Between two pages, back and forth is the same movement, run the other way
        if (moving && fromRest && (tab == top || tab == under)) return TabSlide(top, under, begin, end, if (tab == top) end else begin, x, a, true)
        val from = FloatArray(TABS.size)
        val clear = FloatArray(TABS.size)
        for (i in TABS.indices) if (seen(i, p)) { from[i] = offset(i, p); clear[i] = alpha(i, p) }
        val side = if (tab > target) 1f else -1f
        if (clear[tab] == 0f) { from[tab] = side; clear[tab] = 1f }
        // A third tab in mid movement takes one more step, so there is always a way to go
        val next = p + if (moving) side else (tab - target).toFloat()
        return TabSlide(tab, if (!moving) target else if (tab == top) under else top, p, next, next, from, clear, !moving)
    }

    companion object {
        fun resting(tab: Int) = TabSlide(tab, tab, tab - 1f, tab.toFloat(), tab.toFloat(), FloatArray(TABS.size), FloatArray(TABS.size), false)
    }
}

/**
 * The tabs side by side as in the nav, or one above the other as in the rail. Each page is opaque, so none shows
 * through another. A page that is not seen is not drawn, and only the one arriving or at rest takes touches.
 */
@Composable
private fun TabPages(slide: TabSlide, position: State<Float>, upright: Boolean, page: @Composable (Int, Boolean) -> Unit) {
    val c = V.c
    Layout({
        for (i in TABS.indices) {
            val seen by remember(slide, i) { derivedStateOf { slide.seen(i, position.value) } }
            val live = i == slide.target
            Box(Modifier.background(c.bg)) {
                // Drive is always composed, the others only while seen
                if (i == 0 || seen) {
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = slide.alpha(i, position.value) }.then(if (live) Modifier else Modifier.clearAndSetSemantics {})) { page(i, seen) }
                    if (!live) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} })
                }
            }
        }
    }, Modifier.fillMaxSize()) { pages, space ->
        val placed = pages.map { it.measure(space) }
        layout(space.maxWidth, space.maxHeight) {
            val p = position.value
            placed.forEachIndexed { i, it ->
                if (slide.seen(i, p)) {
                    val by = slide.offset(i, p)
                    it.placeRelativeWithLayer(if (upright) 0 else (by * it.width).roundToInt(), if (upright) (by * it.height).roundToInt() else 0, slide.height(i)) { clip = true }
                }
            }
        }
    }
}
/**
 * How far a page or sheet is open. Turned around, it keeps its speed: the movement before runs in a scope of its own,
 * so it is still going when the next one takes over.
 */
@Composable
private fun rememberPosition(open: Boolean): Animatable<Float, AnimationVector1D> {
    val at = remember { Animatable(if (open) 1f else 0f) }
    val scope = rememberCoroutineScope()
    val spec = pageSpring<Float>(.001f)
    LaunchedEffect(open) { scope.launch { at.animateTo(if (open) 1f else 0f, spec) } }
    return at
}

/** A page comes in from the right. [at] says how far it is in, [over] how far the page above it is. */
private fun Modifier.stacked(at: () -> Float, over: () -> Float) = layout { item, space ->
    val placed = item.measure(space)
    layout(placed.width, placed.height) { placed.placeWithLayer(((1 - at() - over() / 4) * placed.width).roundToInt(), 0) }
}.drawWithContent {
    drawContent()
    drawRect(Color.Black, alpha = .32f * over())
}

/** A page over the tabs, and no touch falls through it. While it closes or is covered it takes none and is not read out. */
@Composable
private fun Side(on: Boolean, at: Animatable<Float, AnimationVector1D>, covered: Boolean, over: () -> Float, content: @Composable () -> Unit) {
    val there by remember(at) { derivedStateOf { at.value > 0f } }
    if (!on && !there) return
    Box(Modifier.fillMaxSize().stacked({ at.value.coerceIn(0f, 1f) }, over).pointerInput(Unit) { detectTapGestures {} }.then(if (on && !covered) Modifier else Modifier.clearAndSetSemantics {})) {
        content()
        if (!on || covered) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} })
    }
}

/**
 * A finger on the sheet. It moves the sheet's one position, and at release says where that goes. As the content's
 * scroll parent: content first on the way down, the sheet first on the way back up.
 */
private class Finger(private val at: Animatable<Float, AnimationVector1D>, private val scope: CoroutineScope) : NestedScrollConnection {
    var on = true
    var height = 0
    var fast = 0f // pixels a second that close it
    var close = {}
    var home: FiniteAnimationSpec<Float> = snap()
    var away: FiniteAnimationSpec<Float> = snap()
    private var held: Float? = null // where the finger has the sheet
    private var caught = false // stopped in mid movement and not moved since

    fun touch() {
        held = null
        caught = on && at.isRunning
        if (caught) scope.launch { at.stop() }
    }
    fun lift() { if (caught && on) scope.launch { at.animateTo(1f, home) } }
    /** Takes the sheet [dy] pixels down, and says how much of that it used. */
    fun move(dy: Float): Float {
        if (!on || height == 0) return 0f
        val from = held ?: at.value.coerceIn(0f, 1f)
        val to = (from - dy / height).coerceIn(0f, 1f)
        if (to == from) return 0f
        held = to
        caught = false
        scope.launch { at.snapTo(to) }
        return (from - to) * height
    }
    /** The finger left at [speed] pixels a second, downward. True when it left the sheet pulled down. */
    fun release(speed: Float): Boolean {
        val left = held ?: return false
        held = null
        if (!on || left >= 1f) return false
        val shut = 1 - left > 1f / 3 || speed > fast
        scope.launch { at.animateTo(if (shut) 0f else 1f, if (shut) away else home, -speed / height) }
        if (shut) close()
        return true
    }

    // A fling of the content is a side effect, and never moves the sheet
    override fun onPreScroll(available: Offset, source: NestedScrollSource) =
        if (source == NestedScrollSource.UserInput && available.y < 0) Offset(0f, move(available.y)) else Offset.Zero
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        if (source == NestedScrollSource.UserInput && available.y > 0) Offset(0f, move(available.y)) else Offset.Zero
    override suspend fun onPreFling(available: Velocity) = if (release(available.y)) available else Velocity.Zero
}

@Composable
private fun Sheet(on: Boolean, at: Animatable<Float, AnimationVector1D>, bottom: Dp, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val there by remember(at) { derivedStateOf { at.value > 0f } }
    if (!on && !there) return
    val c = V.c
    val scope = rememberCoroutineScope()
    val finger = remember(at) { Finger(at, scope) }
    finger.on = on
    finger.close = close
    finger.fast = with(LocalDensity.current) { 800.dp.toPx() }
    finger.home = settleSpring(.001f)
    finger.away = pageSpring(.001f)
    // A closing sheet still covers the page until its scrim is all but gone
    val solid by remember(at) { derivedStateOf { at.value > .05f } }
    Box(Modifier.fillMaxSize()) {
        val outside = remember { MutableInteractionSource() }
        Box(Modifier.fillMaxSize().fadeBy { at.value.coerceIn(0f, 1f) }.background(if (c.dark) Color(0xB8000000) else Color(0x570C0C0B))
            .then(if (on) Modifier.clickable(outside, null, onClick = close) else if (solid) Modifier.pointerInput(Unit) { detectTapGestures {} } else Modifier).clearAndSetSemantics {})
        Box(Modifier.align(Alignment.BottomCenter).layout { item, space ->
            val placed = item.measure(space)
            finger.height = placed.height
            layout(placed.width, placed.height) { placed.placeWithLayer(0, ((1 - at.value.coerceIn(0f, 1f)) * placed.height).roundToInt()) }
        }.then(if (on) Modifier else Modifier.clearAndSetSemantics {})
            // Sees every finger first: one that lands on a moving sheet stops it there
            .pointerInput(finger) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    finger.touch()
                    while (awaitPointerEvent(PointerEventPass.Final).changes.any { it.pressed }) {}
                    finger.lift()
                }
            }
            // For the handle and whatever the content does not take for its scroll
            .draggable(rememberDraggableState { finger.move(it) }, Orientation.Vertical, onDragStopped = { finger.release(it) })) {
            val shape = RoundedCornerShape(topStart = V.corner + 4.dp, topEnd = V.corner + 4.dp)
            val grip = remember { MutableInteractionSource() }
            val held by pressed(grip)
            Column(Modifier.widthIn(max = 500.dp).fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * .9f * 100 / V.prefs.scale).dp).clip(shape).background(c.card).border(1.dp, c.line, shape)) {
                Box(Modifier.fillMaxWidth().height(30.dp), Alignment.Center) { Box(Modifier.size(38.dp, 4.dp).clip(CircleShape).drawBehind { drawRect(lerp(c.track, c.text3, held.coerceIn(0f, 1f))) }) }
                Column(Modifier.nestedScroll(finger).verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, bottom = bottom + 22.dp), content = content)
            }
            // The handle's touch area lies over the top of the content, so it moves the sheet however far that is scrolled
            Box(Modifier.matchParentSize()) {
                Box(Modifier.fillMaxWidth().height(maxOf(48f, 4800f / V.prefs.scale).dp).pointerInput(Unit) {
                    awaitEachGesture {
                        val touch = PressInteraction.Press(awaitFirstDown(requireUnconsumed = false).position)
                        grip.tryEmit(touch)
                        try { while (awaitPointerEvent().changes.any { it.pressed }) {} } finally { grip.tryEmit(PressInteraction.Release(touch)) }
                    }
                })
            }
            if (!on) Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures {} })
        }
    }
}

private val TABS = listOf(Triple("drive", "Drive", Glyphs.gauge), Triple("trips", "Trips", Glyphs.route), Triple("settings", "Settings", Glyphs.gear))

/**
 * A capsule that floats over the page, at the bottom or on the right when the phone lies sideways.
 * The open tab is filled and says its name. The fill has two edges: the one that leads is the quicker, so it
 * stretches toward a new tab and then catches up.
 */
@Composable
private fun Nav(tab: String, wide: Boolean, shown: Boolean, inset: Dp, room: Dp, modifier: Modifier, intro: () -> Float, usable: Boolean, pick: (String) -> Unit) {
    val c = V.c
    val away by animateFloatAsState(if (shown) 0f else 1f, pageSpring(.001f))
    // The edges, counted in tabs. Only layout and drawing read them
    val at = TABS.indexOfFirst { it.first == tab }
    val way = remember { intArrayOf(at, at) } // from and to
    if (way[1] != at) { way[0] = way[1]; way[1] = at }
    val forward = way[1] > way[0]
    val lead: FiniteAnimationSpec<Float> = if (V.calm) snap() else spring(.75f, 600f)
    val trail: FiniteAnimationSpec<Float> = if (V.calm) snap() else spring(.85f, 300f)
    val near = animateFloatAsState(at.toFloat(), if (forward) trail else lead)
    val far = animateFloatAsState(at.toFloat(), if (forward) lead else trail)
    fun first() = near.value
    fun last() = max(near.value, far.value) // the fill is never shorter than one tab
    // A tab is open by its share of the fill that lies over it. Together the shares are always one
    fun over(i: Int) = max(0f, min(last() + 1, i + 1f) - max(first(), i.toFloat()))
    fun open(i: Int) = over(i) / TABS.indices.fold(0f) { sum, j -> sum + over(j) }
    val capsule = Modifier.shadow(if (c.dark) 0.dp else 12.dp, CircleShape).clip(CircleShape).background(if (c.dark) c.raised else c.card).border(1.dp, c.line, CircleShape)
        // Swallows touches between the icons, so they never reach the page below
        .pointerInput(Unit) { detectTapGestures {} }.padding(5.dp)
    val sources = remember { TABS.map { MutableInteractionSource() } }
    val down = sources.map { pressed(it) }
    // A held tab shows a circle behind its icon, the open one shrinks a little
    val icon = @Composable { i: Int, place: Modifier -> Ico(TABS[i].third, ICON, c.text2,
        place.drawBehind { drawCircle(c.text, 24.dp.toPx(), alpha = (.12f * down[i].value * (1 - open(i))).coerceIn(0f, 1f)) }) }
    fun Modifier.tab(i: Int) = selectable(TABS[i].first == tab, sources[i], null, usable, Role.Tab) { pick(TABS[i].first) }.semantics { contentDescription = TABS[i].second }
        .graphicsLayer { val by = 1f - .06f * down[i].value * open(i); scaleX = by; scaleY = by }

    if (wide) {
        val step = 54.dp
        Box(modifier.fadeBy(intro).padding(end = inset + 12.dp)) {
            Column(capsule.navFill(c.accent, c.onAccent) { Rect(0f, first() * step.toPx(), size.width, (last() + 1) * step.toPx()) }) { for (i in TABS.indices) Box(Modifier.size(50.dp, step).tab(i), Alignment.Center) { icon(i, Modifier) } }
        }
        return
    }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = TextStyle(fontFamily = if (V.prefs.font == "system") FontFamily.Default else BARLOW, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .01.em)
    val words = remember(style, density) { TABS.map { with(density) { measurer.measure(it.second, style, maxLines = 1).size.width.toDp() } } }
    val word = words.maxOf { it }
    // All tabs open to the same width, so the capsule never changes size. Very large text leaves room for the icons only.
    val named = 58.dp * 2 + 17.dp + ICON + 9.dp + word + 20.dp + 10.dp <= room - 24.dp
    val shut = if (named) 58.dp else min(64.dp, (room - 34.dp) / 3)
    val side = if (named) 17.dp else (shut - ICON) / 2
    val wideOpen = if (named) side + ICON + 9.dp + word + 20.dp else shut
    Box(modifier.graphicsLayer { translationY = away * size.height; alpha = intro() }.fillMaxWidth()
        // The page fades out below the capsule
        .background(Brush.verticalGradient(listOf(c.bg.copy(alpha = 0f), c.bg.copy(alpha = .92f)))).padding(top = 28.dp, bottom = inset), Alignment.Center) {
        // Where the fill and the boundaries between the tabs fall on the same places at rest
        fun left() = shut * first()
        fun right() = shut * last() + wideOpen
        fun start(i: Int) = if (named) side + (word - words[i]) / 2 * open(i) else side // a short name stands in the middle
        Row(capsule.size(shut * 2 + wideOpen, BAR - 10.dp).navFill(c.accent, c.onAccent) { Rect(left().toPx(), 0f, right().toPx(), size.height) }) {
            for (i in TABS.indices) Box(Modifier.layout { item, space ->
                val placed = item.measure(Constraints.fixed(lerp(shut, wideOpen, open(i)).roundToPx(), space.maxHeight))
                layout(placed.width, placed.height) { placed.place(0, 0) }
            }.clipToBounds().tab(i), Alignment.CenterStart) {
                icon(i, Modifier.offset { IntOffset(start(i).roundToPx(), 0) })
                // A name shows only once all of it has room, in its own tab and on the fill, so it is never cut
                if (named) BasicText(TABS[i].second, Modifier.offset { IntOffset((start(i) + ICON + 9.dp).roundToPx(), 0) }.wrapContentWidth(Alignment.Start, unbounded = true).fadeBy {
                    val from = shut * i + (wideOpen - shut) * (0 until i).fold(0f) { sum, j -> sum + open(j) }
                    val name = from + start(i) + ICON + 9.dp
                    val spare = minOf(from + lerp(shut, wideOpen, open(i)), right()) - name - words[i]
                    (minOf(spare, name - left()) / 12.dp).coerceIn(0f, 1f)
                }.clearAndSetSemantics {}, style, color = { c.onAccent }, maxLines = 1, softWrap = false)
            }
        }
    }
}
/** The fill under the tabs. What stands on it takes its ink pixel by pixel, so it reads while an edge passes. */
private fun Modifier.navFill(fill: Color, ink: Color, area: DrawScope.() -> Rect) =
    drawBehind { val r = area(); drawRoundRect(fill, r.topLeft, r.size, CornerRadius(r.minDimension / 2)) }
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val r = area()
            drawRoundRect(ink, r.topLeft, r.size, CornerRadius(r.minDimension / 2), blendMode = BlendMode.SrcAtop)
        }
private val ICON = 23.dp
private val BAR = 62.dp
private val RAIL = 78.dp
