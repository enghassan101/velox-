package com.hassanahmad.velox

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val HUES = List(7) { Color.hsv((it * 60f) % 360f, .75f, 1f) }
private val STYLES = listOf("classic" to "Classic", "arc" to "Arc", "ticks" to "Ticks", "minimal" to "Minimal")
/** Where the preview's hand stands, as a part of the dial's range. */
private const val STILL = .41f

@Composable
fun Customize(padding: PaddingValues, back: () -> Unit) {
    val prefs = V.prefs
    val c = V.c
    val density = LocalDensity.current
    val dir = LocalLayoutDirection.current
    val start = padding.calculateStartPadding(dir)
    val end = padding.calculateEndPadding(dir)
    val scroll = rememberScrollState()
    val strength = (if (prefs.glow) prefs.glowStrength / 100f else 0f) * if (c.dark) 1f else .6f
    val light = Modifier.drawBehind { glow(c.accent, center, size.width * .62f, strength) }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.bg)) {
        val width = maxWidth - start - end - 8.dp
        // Sideways it never takes more than 70% of the height
        val large = min(min(286.dp, width), maxHeight * .7f * DIAL_RATIO)
        // Less than half of the large dial is left once the page has moved this far
        val half = with(density) { (16.dp + large / DIAL_RATIO / 2f).toPx() }
        val past by remember(half) { derivedStateOf { scroll.value > half } }
        val small = animateFloatAsState(if (past) 1f else 0f, soft(150))

        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = start, top = (padding.calculateTopPadding() - 4.dp).coerceAtLeast(0.dp), end = end).defaultMinSize(minHeight = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Glyphs.back, "Back", Modifier.offset(x = (-16).dp), back)
                T("Customize", 32, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f).offset(x = (-16).dp), lines = 1)
                StillDial(prefs.dial, c, 56.dp, Modifier.padding(end = 4.dp).fadeBy { small.value }.clearAndSetSemantics {}.then(light))
            }
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(start = start, end = end, bottom = padding.calculateBottomPadding())) {
                Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 16.dp, end = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    StillDial(prefs.dial, c, large, light, full = true)
                    Gap(8)
                    Styles(width)
                    if (prefs.dial == "minimal") T("Tap the speed while driving to switch back", 16, c.text2, modifier = Modifier.padding(top = 8.dp))
                    Gap(16)
                    Rule()
                    Accents(width)
                }
                Column(Modifier.padding(horizontal = 4.dp)) {
                    Rule()
                    ChooseRow("Theme", listOf("system" to "System", "light" to "Light", "dark" to "Dark"), prefs.theme) { prefs.theme = it }
                    Rule()
                    ChooseRow("Background", listOf("black", "carbon", "ink").map { it to backgroundName(it, c.dark) }, prefs.background) { prefs.background = it }
                    Rule()
                    ChooseRow("Font", listOf("velox" to "Velox", "system" to "System"), prefs.font) { prefs.font = it }
                    Rule()
                    Corners()
                    Rule()
                    SwitchLine("Glow", "Soft light behind the dial", prefs.glow) { prefs.glow = it }
                    if (prefs.glow) {
                        Rule()
                        GlowStrength()
                    }
                }
                Section("Drive screen")
                Column(Modifier.padding(horizontal = 4.dp)) {
                    Rule()
                    val unit = prefs.unit
                    ChooseRow("Dial up to", listOf("bike", "city", "full").map { it to unit.marks(it).last().toString() }, prefs.range) { prefs.range = it }
                    Rule()
                    ChooseRow("Start", listOf("ring" to "Ring", "pill" to "Pill", "slide" to "Slide"), prefs.start) { prefs.start = it }
                    Rule()
                    SwitchLine("Trip stats", on = prefs.stats) { prefs.stats = it }
                    Rule()
                    SwitchLine("Compass", on = prefs.compass) { prefs.compass = it }
                    Rule()
                    SwitchLine("Last trip", on = prefs.lastTrip) { prefs.lastTrip = it }
                }
            }
        }
    }
}

/** The real dial, standing still. [full] adds the numbers around it and the unit, [preview] the unit of a Minimal thumbnail. */
@Composable
private fun StillDial(style: String, colors: Palette, width: Dp, modifier: Modifier = Modifier, full: Boolean = false, preview: Boolean = false) {
    val prefs = V.prefs
    val unit = prefs.unit
    val marks = unit.marks(prefs.range)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val k = width / 360f
    fun textOf(units: Float) = with(density) { (k * units).toSp() }
    val small = textOf(19f) // in the dial's own units, as it draws its numbers
    val labels = remember(marks, width, density, style, full) {
        if (full) marks.mapIndexed { i, m -> measurer.measure(if (style != "arc" || i % 2 == 0) m.toString() else "", numberStyle(small)) } else emptyList()
    }
    val look = DialLook(style, marks.size, labels, null, false, if (marks[1] == 20 || marks[1] == 2) 4 else 5)
    val big = style == "minimal"
    val digits = if (big) 210f else if (full) 130f else 140f
    Box(modifier.size(width, width / DIAL_RATIO).drawBehind { dial(look, colors, STILL, 1f, 1f) }, Alignment.Center) {
        Column(Modifier.offset(y = k * (if (!full) 2f else if (big) 8f else 14f)), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText((marks.last() * STILL).roundToInt().toString(), style = numberStyle(textOf(digits)).copy(letterSpacing = 0.em, lineHeight = .86.em), color = { colors.text }, maxLines = 1, softWrap = false)
            // In a thumbnail the dial's own size would leave the unit too small to read
            val letters = if (full) small else with(density) { 12.dp.toSp() }
            if (full || preview && big) Box(Modifier.offset(y = k * if (big) -26f else 0f).defaultMinSize(minHeight = if (full) 40.dp else 0.dp), Alignment.TopCenter) {
                BasicText(unit.label, style = TextStyle(fontFamily = BARLOW, fontWeight = FontWeight.SemiBold, fontSize = letters), color = { colors.text2 })
            }
        }
    }
}

/**
 * Choices in columns, with one mark that slides to the chosen one, also from line to line. The columns
 * share the width, or with [edge] the outer ones stand that far in. No choice is wider than [reach].
 * [lift] brings the mark nearer to its choice.
 */
@Composable
private fun Marked(count: Int, chosen: Int, columns: Int, modifier: Modifier = Modifier, edge: Dp? = null, reach: Dp = 400.dp, lift: Dp = 0.dp, item: @Composable (Int) -> Unit) {
    val accent = V.c.accent
    val at = animateFloatAsState(chosen.coerceAtLeast(0).toFloat(), choiceSpring())
    var marks by remember { mutableStateOf(emptyList<Rect>()) }
    Layout(
        content = { repeat(count) { Box(propagateMinConstraints = true) { item(it) } } },
        modifier = modifier.fillMaxWidth().selectableGroup().drawWithContent {
            drawContent()
            if (marks.size == count) {
                val p = at.value // a little past the end choices as it springs
                val i = p.toInt().coerceIn(0, maxOf(count - 2, 0))
                val mark = lerp(marks[i], marks[minOf(i + 1, count - 1)], p - i)
                drawRect(accent, mark.topLeft, mark.size)
            }
        },
    ) { all, limits ->
        val first = edge?.toPx() ?: (limits.maxWidth / (2f * columns))
        val pitch = (limits.maxWidth - 2 * first) / (columns - 1)
        val wide = minOf(pitch.toInt(), reach.roundToPx())
        val placed = all.map { it.measure(Constraints.fixedWidth(wide)) }
        val tall = placed.maxOf { it.height }
        val across = 4.dp.toPx()
        marks = List(count) {
            val left = first + it % columns * pitch - across / 2
            val bottom = (it / columns + 1f) * tall - lift.toPx()
            Rect(left, bottom - 8.dp.toPx(), left + across, bottom)
        }
        layout(limits.maxWidth, (count + columns - 1) / columns * tall) {
            placed.forEachIndexed { i, it -> it.place((first + i % columns * pitch - wide / 2f).roundToInt(), i / columns * tall) }
        }
    }
}

/** The four dial styles, drawn as they are. Only the chosen one has the accent. */
@Composable
private fun Styles(width: Dp) {
    val prefs = V.prefs
    val haptics = V.haptics
    val c = V.c
    val plain = remember(c) { Palette(c.dark, c.bg, c.card, c.raised, c.line, c.text, c.text2, c.text3, c.text, c.ok, c.warn, c.bad) }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val words = TextStyle(fontFamily = if (prefs.font == "system") FontFamily.Default else BARLOW, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .01.em)
    // Two per line on a narrow screen, or when large text leaves no room for four names
    val longest = remember(words, density) { with(density) { STYLES.maxOf { measurer.measure(it.second, words, maxLines = 1).size.width }.toDp() } }
    val columns = if (width + 48.dp < 340.dp || longest > width / 4) 2 else 4
    Marked(STYLES.size, STYLES.indexOfFirst { it.first == prefs.dial }, columns) { i ->
        val (style, name) = STYLES[i]
        val on = prefs.dial == style
        val source = remember { MutableInteractionSource() }
        val down = pressed(source)
        val held by remember(down) { derivedStateOf { down.value > .05f } } // above the small bounce on the way back
        Column(Modifier.selectable(on, source, null, role = Role.RadioButton) {
            if (!on) {
                haptics.select()
                if (style == "minimal") prefs.lastDial = prefs.dial
                prefs.dial = style
            }
        }.semantics { contentDescription = name }.graphicsLayer { val by = 1f - .06f * down.value; scaleX = by; scaleY = by }.padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            StillDial(style, if (on) c else plain, 68.dp, Modifier.clearAndSetSemantics {}, preview = true)
            T(name, 16, if (on || held) c.text else c.text2, if (on) FontWeight.SemiBold else FontWeight.Medium, Modifier.padding(top = 8.dp).clearAndSetSemantics {}, lines = 1)
        }
    }
}

/** The accent's name, its nine dots and, for a colour of one's own, the two sliders. */
@Composable
private fun Accents(width: Dp) {
    val prefs = V.prefs
    val haptics = V.haptics
    val c = V.c
    val keys = ACCENTS.map { it.key } + "custom"
    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Bold("Accent", 18, modifier = Modifier.weight(1f))
        T(if (prefs.accent == "custom") "Custom" else ACCENTS.first { it.key == prefs.accent }.name, 16, c.text2)
    }
    // 48 dp of the phone, however small everything is scaled
    val least = maxOf(48f, 4800f / prefs.scale).dp
    // The outer dots end on the margins. One line only if nine targets fit, else five and four
    val columns = if ((width - 28.dp) / 8 >= least) 9 else 5
    Marked(keys.size, keys.indexOf(prefs.accent), columns, edge = 14.dp, reach = least, lift = 12.dp) { i ->
        val key = keys[i]
        val on = prefs.accent == key
        val name = ACCENTS.firstOrNull { it.key == key }?.name ?: "Custom colour"
        val source = remember { MutableInteractionSource() }
        val down by pressed(source)
        Box(Modifier.padding(bottom = 16.dp).height(least)
            .selectable(on, source, null, role = Role.RadioButton) { if (!on) { haptics.select(); prefs.accent = key } }
            .semantics { contentDescription = name }, Alignment.Center) {
            Canvas(Modifier.size(28.dp).graphicsLayer { val by = 1f - .14f * down; scaleX = by; scaleY = by }) {
                if (key == "custom") drawCircle(Brush.sweepGradient(HUES)) else drawCircle(accentOf(prefs, key, c.dark))
            }
        }
    }
    if (prefs.accent == "custom") {
        T("Hue", 16, c.text2, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
        Slider("Hue", prefs.hue, 0..360, track = HUES, onChange = { prefs.hue = it })
        T("Strength", 16, c.text2, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
        val hue = prefs.hue % 360f
        Slider("Strength", prefs.tone, 0..100, track = listOf(Color.hsv(hue, 0f, 1f), Color.hsv(hue, 1f, 1f)), onChange = { prefs.tone = it })
    }
}

/** A title, its value at the far end and the scale under them. Unseen copies of [all] hold the value's room. */
@Composable
private fun Scaled(title: String, value: String, all: List<String>, scale: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 24.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Bold(title, 18, modifier = Modifier.weight(1f).clearAndSetSemantics {}) // the scale says it
        Box(contentAlignment = Alignment.CenterEnd) {
            for (other in all) T(other, 16, modifier = Modifier.alpha(0f).clearAndSetSemantics {}, lines = 1)
            T(value, 16, V.c.text2, lines = 1)
        }
    }
    Gap(20)
    scale()
    Gap(12)
}

private fun cornerWord(corner: Int) = when {
    corner == 0 -> "Square"
    corner < 15 -> "Soft"
    corner < 30 -> "Rounded"
    else -> "Round"
}

/** The corner scale and, under it, the app's two button shapes as the scale leaves them. */
@Composable
private fun Corners() {
    val prefs = V.prefs
    val c = V.c
    val word = cornerWord(prefs.corner)
    Scaled("Corners", word, listOf("Square", "Soft", "Rounded", "Round")) {
        FlatScale("Corners", prefs.corner, 0, 40, 1, 6.dp, tickEvery = 2f, majorEvery = 10,
            tickLabel = { when (it) { 0 -> "Square"; 40 -> "Round"; else -> null } },
            state = word, onChange = { prefs.corner = it })
        Gap(4)
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).clip(V.inner).background(c.text).padding(horizontal = 4.dp), Alignment.Center) {
                T("Buttons look like this", 16, c.bg, FontWeight.SemiBold, align = TextAlign.Center)
            }
            Box(Modifier.defaultMinSize(minHeight = 48.dp).clip(V.inner).background(c.raised).padding(horizontal = 16.dp), Alignment.Center) {
                T("HUD", 16, c.text, FontWeight.SemiBold, lines = 1)
            }
        }
    }
}

@Composable
private fun GlowStrength() {
    val prefs = V.prefs
    Scaled("Glow strength", "${prefs.glowStrength}%", listOf("100%")) {
        FlatScale("Glow strength", prefs.glowStrength, 0, 100, 5, 12.dp, tickEvery = 5f, majorEvery = 25,
            tickLabel = { when (it) { 0 -> "Soft"; 100 -> "Strong"; else -> null } },
            state = "${prefs.glowStrength} percent", onChange = { prefs.glowStrength = it })
    }
}
