package com.hassanahmad.velox

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
    val at = remember(options.size) { Animatable(chosen.coerceAtLeast(0).toFloat()) }
    val slide = soft<Float>(150)
    LaunchedEffect(at, chosen) { if (chosen >= 0) at.animateTo(chosen.toFloat(), slide) }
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
                val p = at.value.coerceIn(0f, marks.lastIndex.toFloat())
                val i = p.toInt()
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
