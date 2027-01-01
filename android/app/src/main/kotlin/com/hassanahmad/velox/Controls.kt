package com.hassanahmad.velox

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The smallest hit area, 48 dp of the phone however small everything is scaled. */
private val hitSize: Dp @Composable get() = maxOf(48f, 4800f / V.prefs.scale).dp

/**
 * One choice out of a few, as words with a mark under the chosen one. The words sit beside the title,
 * under it, or in a list, whichever is the first to fit. [sample] draws an option in place of its word.
 */
@Composable
fun ChooseRow(title: String, options: List<Pair<String, String>>, value: String, modifier: Modifier = Modifier,
              helper: (@Composable () -> Unit)? = null, spoken: List<String>? = null, sample: (@Composable (Int, Boolean) -> Unit)? = null, onPick: (String) -> Unit) {
    val haptics = V.haptics
    val c = V.c
    val least = hitSize
    val chosen = options.indexOfFirst { it.first == value }
    // The mark's place counted in options, so it moves only with the choice, never with the layout
    val at = animateFloatAsState(chosen.coerceAtLeast(0).toFloat(), choiceSpring())
    var marks by remember { mutableStateOf(emptyList<Rect>()) }

    Layout(
        content = {
            Bold(title, 18, modifier = Modifier.clearAndSetSemantics {}) // the group already says it
            Box { helper?.invoke() }
            options.forEachIndexed { i, (key, name) ->
                val on = i == chosen
                val source = remember { MutableInteractionSource() }
                val down by pressed(source)
                val focus by source.collectIsFocusedAsState()
                Box(Modifier.selectable(on, source, null, role = Role.RadioButton) { if (!on) { haptics.select(); onPick(key) } }
                    .pressFill({ down }, c.raised, V.inner, focused = { focus })
                    .semantics { contentDescription = spoken?.get(i) ?: name })
                Box(Modifier.clearAndSetSemantics {}.graphicsLayer { val by = 1f - .06f * down; scaleX = by; scaleY = by }, Alignment.Center) {
                    // The unseen 600 copy holds the width, so nothing moves when the choice does
                    if (sample != null) {
                        Box(Modifier.alpha(0f)) { sample(i, true) }
                        sample(i, on)
                    } else {
                        val ink = if (on) c.text else c.text2
                        T(name, 16, ink, FontWeight.SemiBold, Modifier.alpha(0f))
                        T(name, 16, ink, if (on) FontWeight.SemiBold else FontWeight.Medium)
                    }
                }
            }
        },
        modifier = modifier.fillMaxWidth().selectableGroup().semantics { contentDescription = title }.drawWithContent {
            drawContent()
            if (chosen >= 0 && marks.size == options.size) {
                val p = at.value // a little past the end options as it springs
                val i = p.toInt().coerceIn(0, max(marks.lastIndex - 1, 0))
                val mark = lerp(marks[i], marks[minOf(i + 1, marks.lastIndex)], p - i)
                drawRect(c.accent, mark.topLeft, mark.size)
            }
        },
    ) { all, limits ->
        val width = limits.maxWidth
        val side = 12.dp.roundToPx()
        val smallest = least.roundToPx()
        val words = List(options.size) { all[3 + 2 * it] }
        val natural = words.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val wide = natural.map { maxOf(smallest, it + 2 * side) }
        val total = wide.sum()
        // How far the end targets reach past the margin, so that their words end on it
        val lead = minOf((wide.first() - natural.first()) / 2, 2 * side)
        val tail = minOf((wide.last() - natural.last()) / 2, 2 * side)
        val beside = all[0].maxIntrinsicWidth(Constraints.Infinity) + 16.dp.roundToPx() + total - tail <= width
        val list = !beside && total - lead > width + side

        val headRoom = Constraints(maxWidth = if (beside) width - total + tail - 16.dp.roundToPx() else width)
        val name = all[0].measure(headRoom)
        val help = all[1].measure(headRoom)
        val helpAt = name.height + 4.dp.roundToPx()
        val head = if (help.height > 0) helpAt + help.height else name.height
        val wordRoom = if (list) Constraints(maxWidth = (width - 20.dp.roundToPx()).coerceAtLeast(0)) else Constraints()
        val shown = words.map { it.measure(wordRoom) }

        val top = 12.dp.roundToPx()
        val targetX = IntArray(options.size)
        val targetY = IntArray(options.size)
        val wordX = IntArray(options.size)
        val wordY = IntArray(options.size)
        val sizes: List<Pair<Int, Int>>
        val places: List<Rect>
        val height: Int
        var headY = top
        val markWide = 4.dp.toPx()
        if (list) {
            sizes = shown.map { width + 2 * side to maxOf(smallest, it.height + 8.dp.roundToPx()) }
            var y = top + head
            places = shown.mapIndexed { i, word ->
                val tall = sizes[i].second
                targetX[i] = -side
                targetY[i] = y
                wordX[i] = 20.dp.roundToPx()
                wordY[i] = y + (tall - word.height) / 2
                val markTall = 16.dp.toPx()
                val markY = y + (tall - markTall) / 2
                y += tall
                Rect(0f, markY, markWide, markY + markTall)
            }
            height = y + 4.dp.roundToPx()
        } else {
            val tall = maxOf(smallest, shown.maxOf { it.height } + 28.dp.roundToPx())
            val bases = shown.map { word -> word[FirstBaseline].let { if (it == AlignmentLine.Unspecified) word.height else it } }
            // One baseline for all, set by the word that reaches lowest when centred
            val base = shown.indices.maxOf { (tall - shown[it].height) / 2 + bases[it] }
            val y: Int
            if (beside) {
                height = maxOf(64.dp.roundToPx(), head + 2 * top, tall)
                headY = (height - head) / 2
                y = (height - tall) / 2
            } else {
                y = top + head
                height = y + tall + 4.dp.roundToPx()
            }
            sizes = wide.map { it to tall }
            var x = if (beside) width - total + tail else -lead
            places = shown.mapIndexed { i, word ->
                targetX[i] = x
                targetY[i] = y
                wordX[i] = x + (wide[i] - word.width) / 2
                wordY[i] = y + base - bases[i]
                val left = x + (wide[i] - markWide) / 2
                val bottom = y + tall - 4.dp.toPx()
                x += wide[i]
                Rect(left, bottom - 8.dp.toPx(), left + markWide, bottom)
            }
        }
        val targets = sizes.mapIndexed { i, (w, h) -> all[2 + 2 * i].measure(Constraints.fixed(w, h)) }
        marks = places
        layout(width, height) {
            name.place(0, headY)
            help.place(0, headY + helpAt)
            targets.forEachIndexed { i, it -> it.place(targetX[i], targetY[i]) }
            shown.forEachIndexed { i, it -> it.place(wordX[i], wordY[i]) }
        }
    }
}

/** An action that is only a word until a finger is on it. */
@Composable
fun TextAction(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val down by pressed(source)
    val focus by source.collectIsFocusedAsState()
    Box(modifier.clickable(source, null, role = Role.Button, onClick = onClick).defaultMinSize(hitSize, hitSize)
        .pressFill({ down }, V.c.raised, V.inner, focused = { focus }).padding(horizontal = 12.dp), Alignment.Center) {
        Bold(text, 16, modifier = Modifier.graphicsLayer { val by = 1f - .06f * down; scaleX = by; scaleY = by }, lines = 1)
    }
}

/**
 * A number set on a dial's scale laid flat, sliding under a fixed hand. [tickEvery] and [majorEvery] are in
 * units of the value. onChange follows the finger step by step, onDone comes once for each choice, at the latest
 * when the scale has settled and never more than 400 ms after the finger lets go.
 */
@Composable
fun FlatScale(label: String, value: Int, min: Int, max: Int, step: Int, perStep: Dp, tickEvery: Float, majorEvery: Int, tickLabel: (Int) -> String?, state: String,
              modifier: Modifier = Modifier, actions: List<CustomAccessibilityAction> = emptyList(), onChange: (Int) -> Unit = {}, onDone: (Int) -> Unit = {}) {
    val c = V.c
    val haptics = V.haptics
    val least = hitSize
    // Where the hand points, in units of the value. Only the draw block and the hand of the user read it
    var at by remember { mutableFloatStateOf(value.toFloat()) }
    var notch by remember { mutableIntStateOf(value) } // the step last heard of
    var held by remember { mutableStateOf(false) }
    var owed by remember { mutableStateOf(false) } // onDone is still to come
    var snap by remember { mutableStateOf<Job?>(null) }
    var aim by remember { mutableStateOf<Int?>(null) } // where a tap is taking the scale
    val scope = rememberCoroutineScope()
    val glide by rememberUpdatedState(settleSpring<Float>())
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val current by rememberUpdatedState(value)
    // The choice still under way, by the range as it is now
    val report by rememberUpdatedState { done(aim ?: scaleValue(at, min, max, step)) }
    LaunchedEffect(value) {
        if (!held && value != notch) { snap?.cancel(); owed = false; at = value.toFloat(); notch = value }
    }
    // Leaving the page in mid snap must not lose the choice
    DisposableEffect(Unit) { onDispose { if (owed) report() } }

    fun heard(n: Int): Boolean = (n != notch).also { if (it) { notch = n; change(n) } }
    fun move(to: Float) {
        val next = to.coerceIn(min.toFloat(), max.toFloat())
        at = next
        val n = scaleValue(next, min, max, step)
        if (heard(n)) if (n == min || n == max) haptics.tap() else haptics.detent(.35f)
    }
    fun tell(n: Int) { if (owed) { owed = false; done(n) } }
    fun settle(n: Int, tapped: Boolean = false) {
        aim = if (tapped) n else null
        owed = true
        heard(n)
        snap = scope.launch {
            // The spring's tail can be long, and the choice is certain well before its end
            val late = launch { delay(350); tell(n) }
            // It may bounce, but not past an end
            animate(at, n.toFloat(), animationSpec = glide) { v, _ -> at = v.coerceIn(min.toFloat(), max.toFloat()) }
            late.cancel()
            tell(n)
        }
    }
    /** For keys and screen readers: there at once. */
    fun jump(n: Int) {
        if (n == notch && !owed) return
        snap?.cancel()
        owed = false
        at = n.toFloat()
        heard(n)
        done(n)
    }

    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = TextStyle(fontFamily = if (V.prefs.font == "system") FontFamily.Default else BARLOW, fontSize = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = .01.em)
    val majors = (min..max).filter { it % majorEvery == 0 }
    val names = majors.map(tickLabel)
    val words = remember(names, style, density) { names.map { name -> name?.let { measurer.measure(it, style, maxLines = 1) } } }
    // The labels' baseline under the top of the ticks, lower when large text needs the room
    val base = with(density) { maxOf(40.dp.toPx(), 24.dp.toPx() + (words.maxOfOrNull { it?.firstBaseline ?: 0f } ?: 0f)) }
    val tall = with(density) { maxOf(56.dp.toPx(), base + (words.maxOfOrNull { word -> word?.let { it.size.height - it.firstBaseline } ?: 0f } ?: 0f)) }

    val grip = remember { MutableInteractionSource() }
    val grown by pressed(grip)
    val focusing = remember { MutableInteractionSource() }
    val focus by focusing.collectIsFocusedAsState()

    Canvas(modifier
        // 24 past the column on each side, without moving anything beside it
        .layout { item, space ->
            val wide = minOf(space.maxWidth + 48.dp.roundToPx(), 608.dp.roundToPx())
            val high = maxOf(least.roundToPx(), 64.dp.roundToPx(), (tall + 8.dp.toPx()).toInt())
            val placed = item.measure(Constraints.fixed(wide, high))
            layout(space.maxWidth, high) { placed.place((space.maxWidth - wide) / 2, 0) }
        }
        .semantics {
            contentDescription = label
            stateDescription = state
            progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat().coerceIn(min.toFloat(), max.toFloat()), min.toFloat()..max.toFloat(), ((max - min + step - 1) / step - 1).coerceAtLeast(0))
            setProgress { v -> jump(scaleValue(v, min, max, step)); true }
            customActions = actions
        }
        .onKeyEvent {
            val by = when (it.key) { Key.DirectionLeft -> -step; Key.DirectionRight -> step; else -> 0 }
            if (by != 0 && it.type == KeyEventType.KeyDown) jump(scaleValue((scaleValue(notch.toFloat(), min, max, step) + by).toFloat(), min, max, step))
            by != 0
        }
        .focusable(interactionSource = focusing)
        .pressFill({ 0f }, c.raised, V.inner, focused = { focus })
        .pointerInput(min, max, step, perStep) {
            val unit = perStep.toPx() / step
            awaitEachGesture {
                val down = awaitFirstDown()
                val moving = owed && snap?.isActive == true // once told, a tap counts from where it stands
                val from = if (moving) aim else null // a further tap counts on from here
                val caught = moving && from == null // a let-go drag, which a finger only stops
                snap?.cancel()
                held = true
                val touch = PressInteraction.Press(down.position)
                grip.tryEmit(touch)
                var tapped = false
                var dragged = false
                var kept = caught
                try {
                    // Sideways moves are the scale's, up and down still scrolls the page
                    var over = 0f
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { p, past -> p.consume(); over = past }
                    if (drag != null) {
                        kept = true
                        dragged = true
                        aim = null
                        owed = true
                        move(at - over / unit)
                        horizontalDrag(drag.id) { move(at - (it.position.x - it.previousPosition.x) / unit); it.consume() }
                    } else if (!caught && currentEvent.changes.none { it.pressed || it.isConsumed }) {
                        tapped = currentEvent.changes.any { it.id == down.id && (it.position - down.position).getDistance() <= viewConfiguration.touchSlop }
                        kept = tapped
                    }
                } finally {
                    held = false
                    grip.tryEmit(if (kept) PressInteraction.Release(touch) else PressInteraction.Cancel(touch))
                    if (tapped) {
                        haptics.tap()
                        settle(scaleValue((from?.toFloat() ?: at) + (down.position.x - size.width / 2f) / unit, min, max, step), true)
                    } else if (from != null && !dragged) settle(from, true) // the page took the finger: the tap stands
                    else if (owed) settle(scaleValue(at, min, max, step))
                    else { at = current.toFloat(); notch = current } // the value may have changed under the finger
                }
            }
        }) {
        val mid = size.width / 2
        val unit = perStep.toPx() / step
        val top = (size.height - tall) / 2
        val now = at
        fun edge(from: Float) = (1f - (abs(from) / mid).pow(2.2f)).coerceIn(0f, 1f)
        for (i in 0..((max - min) / tickEvery).toInt()) {
            val v = min + i * tickEvery
            val from = (v - now) * unit
            if (abs(from) >= mid) continue
            val major = v % majorEvery == 0f
            val w = (if (major) 2f else 1.3f).dp.toPx()
            drawRect(c.text, Offset(mid + from - w / 2, top), Size(w, (if (major) 20 else 10).dp.toPx()), (if (major) .95f else .42f) * edge(from))
        }
        // Too close for large text: every second label
        val crowded = (words.maxOfOrNull { it?.size?.width ?: 0 } ?: 0) + 12.dp.toPx() > majorEvery * unit
        majors.forEachIndexed { i, v ->
            val word = words[i] ?: return@forEachIndexed
            val from = (v - now) * unit
            if (abs(from) >= mid || abs(from) < word.size.width / 2f + 6.dp.toPx() || (crowded && v / majorEvery % 2 != 0)) return@forEachIndexed
            drawText(word, c.text2, Offset(mid + from - word.size.width / 2f, top + base - word.firstBaseline), edge(from))
        }
        val hand = (3.5f + 1.5f * grown).dp.toPx()
        drawRect(c.accent, Offset(mid - hand / 2, top - 4.dp.toPx()), Size(hand, 34.dp.toPx()))
    }
}
