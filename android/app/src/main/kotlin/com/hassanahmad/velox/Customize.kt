package com.hassanahmad.velox

import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
                Section("Colour")
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { ThemeCard(); BackgroundCard(); GlowCard() }
                Section("Shape")
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { CornerCard(); FontCard() }
                Section("Drive")
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { RangeCard(); StartCard(); ShowCard() }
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
    val labels = remember(marks, width, density, style, full) {
        if (full) marks.mapIndexed { i, m -> measurer.measure(if (style != "arc" || i % 2 == 0) m.toString() else "", numberStyle(textOf(19f))) } else emptyList()
    }
    val look = DialLook(style, marks.size, labels, null, false, if (marks[1] == 20 || marks[1] == 2) 4 else 5)
    val big = style == "minimal"
    val digits = if (big) 210f else if (full) 130f else 140f
    Box(modifier.size(width, width / DIAL_RATIO).drawBehind { dial(look, colors, STILL, 1f, 1f) }, Alignment.Center) {
        Column(Modifier.offset(y = k * (if (!full) 2f else if (big) 8f else 14f)), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText((marks.last() * STILL).roundToInt().toString(), style = numberStyle(textOf(digits)).copy(letterSpacing = 0.em, lineHeight = .86.em), color = { colors.text }, maxLines = 1, softWrap = false)
            // In a thumbnail the dial's own size would leave the unit too small to read
            val letters = if (full) textOf(19f) else with(density) { 12.dp.toSp() }
            if (full || preview && big) Box(Modifier.offset(y = k * if (big) -26f else 0f).defaultMinSize(minHeight = if (full) 40.dp else 0.dp), Alignment.TopCenter) {
                BasicText(unit.label, style = TextStyle(fontFamily = BARLOW, fontWeight = FontWeight.SemiBold, fontSize = letters), color = { colors.text2 })
            }
        }
    }
}

/**
 * Choices in columns, with one mark that slides to the chosen one, also from line to line. The columns
 * share the width, or with [edge] the outer ones stand that far in. No choice is wider than [reach].
 */
@Composable
private fun Marked(count: Int, chosen: Int, columns: Int, modifier: Modifier = Modifier, edge: Dp? = null, reach: Dp = 400.dp, item: @Composable (Int) -> Unit) {
    val accent = V.c.accent
    val at = remember(count) { Animatable(chosen.toFloat()) }
    val slide = soft<Float>(150)
    LaunchedEffect(at, chosen) { at.animateTo(chosen.toFloat(), slide) }
    var marks by remember { mutableStateOf(emptyList<Rect>()) }
    Layout(
        content = { repeat(count) { Box(propagateMinConstraints = true) { item(it) } } },
        modifier = modifier.fillMaxWidth().selectableGroup().drawWithContent {
            drawContent()
            if (marks.size == count) {
                val p = at.value.coerceIn(0f, count - 1f)
                val i = p.toInt()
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
            val bottom = (it / columns + 1f) * tall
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
        val held by remember(down) { derivedStateOf { down.value > 0f } }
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
    Marked(keys.size, keys.indexOf(prefs.accent), columns, edge = 14.dp, reach = least) { i ->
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

@Composable
private fun CardTitle(text: String, end: String = "") = Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Bold(text, 19)
    if (end.isNotEmpty()) T(end, 16, V.c.text2)
}

@Composable
private fun ThemeCard() = Card {
    val prefs = V.prefs
    val phoneDark = androidx.compose.foundation.isSystemInDarkTheme()
    CardTitle("Theme")
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        val dark = remember(prefs.accent, prefs.background, prefs.hue, prefs.tone) { palette(prefs, true) }
        val light = remember(prefs.accent, prefs.background, prefs.hue, prefs.tone) { palette(prefs, false) }
        for ((key, name) in listOf("system" to "System", "light" to "Light", "dark" to "Dark")) Preview(name, prefs.theme == key, Modifier.weight(1f), 1.35f, onPick = { prefs.theme = key }) {
            Canvas(Modifier.fillMaxSize()) {
                screen(if (key == "light" || key == "system") light else dark)
                // System is half light, half dark
                if (key == "system") drawContext.canvas.run {
                    save()
                    clipRect(size.width / 2, 0f, size.width, size.height)
                    screen(dark)
                    restore()
                }
            }
        }
    }
    T(when (prefs.theme) {
        "system" -> "Follows your phone, which is ${if (phoneDark) "dark" else "light"} right now."
        "light" -> "Always light, whatever your phone does."
        else -> "Always dark, whatever your phone does."
    }, 16, V.c.text2, modifier = Modifier.padding(top = 12.dp, bottom = 18.dp))
}
/** A tiny Velox screen in the given colours. */
private fun DrawScope.screen(p: Palette) {
    drawRect(p.bg)
    val u = size.width / 100
    drawRoundRect(p.card, Offset(14 * u, 13 * u), Size(72 * u, 24 * u), androidx.compose.ui.geometry.CornerRadius(7 * u))
    drawRoundRect(p.line, Offset(14 * u, 13 * u), Size(72 * u, 24 * u), androidx.compose.ui.geometry.CornerRadius(7 * u), Stroke(1f))
    drawLine(p.text, Offset(24 * u, 25 * u), Offset(54 * u, 25 * u), 5 * u, StrokeCap.Round)
    drawCircle(p.accent, 6 * u, Offset(27 * u, 51 * u))
    drawLine(p.track, Offset(43 * u, 51 * u), Offset(80 * u, 51 * u), 5 * u, StrokeCap.Round)
}

@Composable
private fun BackgroundCard() = Card {
    val prefs = V.prefs
    val dark = V.c.dark
    CardTitle("Background")
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        for (key in listOf("black", "carbon", "ink")) {
            val p = remember(dark, prefs.accent, prefs.hue, prefs.tone) { palette(prefs, dark, key) }
            Preview(backgroundName(key, dark), prefs.background == key, Modifier.weight(1f), 1.5f, p.bg, { prefs.background = key }) { Canvas(Modifier.fillMaxSize()) { screen(p) } }
        }
    }
    Gap(18)
}

@Composable
private fun GlowCard() = Card {
    val prefs = V.prefs
    SwitchLine("Glow", "Soft light behind the dial", prefs.glow) { prefs.glow = it }
    if (prefs.glow) {
        Rule()
        CardTitle("Glow strength", "${prefs.glowStrength}%")
        Slider("Glow strength", prefs.glowStrength, 0..100, step = 5, onChange = { prefs.glowStrength = it })
        Gap(10)
    }
}

@Composable
private fun CornerCard() = Card {
    val prefs = V.prefs
    val c = V.c
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.SpaceBetween) {
        Column {
            Bold("Corner rounding", 19)
            Row { T("${prefs.corner}", 52, weight = FontWeight.SemiBold, modifier = Modifier.alignByBaseline(), lines = 1); T("dp", 20, c.text3, modifier = Modifier.alignByBaseline().padding(start = 7.dp)) }
        }
        Canvas(Modifier.size(78.dp).padding(6.dp)) {
            val r = (prefs.corner * 1.55f).dp.toPx().coerceAtMost(size.width * .95f)
            drawLine(c.line, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())
            drawLine(c.line, Offset.Zero, Offset(0f, size.height), 1.dp.toPx())
            val path = androidx.compose.ui.graphics.Path().apply { moveTo(0f, size.height); lineTo(0f, r); quadraticTo(0f, 0f, r, 0f); lineTo(size.width, 0f) }
            drawPath(path, c.accent, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(10.dp)) {
        Row(Modifier.weight(1f).height(74.dp).clip(V.card).background(c.raised).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(c.accent))
            Column(Modifier.padding(start = 14.dp), Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(92.dp, 8.dp).clip(CircleShape).background(c.text)); Box(Modifier.size(58.dp, 7.dp).clip(CircleShape).background(c.text3))
            }
        }
        Box(Modifier.size(74.dp).clip(V.card).background(c.raised), Alignment.Center) { Box(Modifier.size(15.dp).clip(CircleShape).background(c.accent)) }
    }
    Slider("Corner rounding", prefs.corner, 0..40, Modifier.padding(top = 8.dp, bottom = 10.dp), onChange = { prefs.corner = it })
}

@Composable
private fun FontCard() = Card {
    val prefs = V.prefs
    CardTitle("Font")
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Preview("Velox", prefs.font == "velox", Modifier.weight(1f), 2.1f, onPick = { prefs.font = "velox" }) { T("Aa 120", 34, weight = FontWeight.SemiBold, family = BARLOW, lines = 1) }
        Preview("System", prefs.font == "system", Modifier.weight(1f), 2.1f, onPick = { prefs.font = "system" }) { T("Aa 120", 28, weight = FontWeight.SemiBold, family = FontFamily.Default, lines = 1) }
    }
    Gap(18)
}

@Composable
private fun RangeCard() = Card {
    val prefs = V.prefs
    val unit = prefs.unit
    CardTitle("Dial range", unit.label)
    Choice(listOf("full", "city", "bike").map { it to unit.marks(it).last().toString() }, prefs.range) { prefs.range = it }
    T(when (prefs.range) { "city" -> "City driving"; "bike" -> "Cycling and running"; else -> "Road and motorway" }, 16, V.c.text2, modifier = Modifier.padding(top = 10.dp, bottom = 18.dp))
}

@Composable
private fun StartCard() = Card {
    val prefs = V.prefs
    val c = V.c
    CardTitle("Start control")
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Preview("Ring", prefs.start == "ring", Modifier.weight(1f), 1.35f, onPick = { prefs.start = "ring" }) { Canvas(Modifier.size(46.dp)) { drawCircle(c.accent, style = Stroke(2.5.dp.toPx())) }; Bold("Start", 13) }
        Preview("Pill", prefs.start == "pill", Modifier.weight(1f), 1.35f, onPick = { prefs.start = "pill" }) { Box(Modifier.size(66.dp, 32.dp).clip(CircleShape).background(c.accent), Alignment.Center) { Bold("Start", 14, c.onAccent) } }
        Preview("Slide", prefs.start == "slide", Modifier.weight(1f), 1.35f, onPick = { prefs.start = "slide" }) {
            Box(Modifier.size(72.dp, 32.dp).clip(CircleShape).background(c.raised).padding(4.dp)) { Box(Modifier.size(24.dp).clip(CircleShape).background(c.accent)) }
        }
    }
    Gap(18)
}

@Composable
private fun ShowCard() = Card {
    val prefs = V.prefs
    SwitchLine("Trip stats", "Distance, average, top speed, altitude", prefs.stats) { prefs.stats = it }
    Rule()
    SwitchLine("Compass", "Direction under the dial", prefs.compass) { prefs.compass = it }
    Rule()
    SwitchLine("Last trip", "On the drive screen", prefs.lastTrip) { prefs.lastTrip = it }
}
