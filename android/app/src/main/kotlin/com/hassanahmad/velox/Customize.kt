package com.hassanahmad.velox

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private class Option(val words: String, val draw: @Composable () -> Unit)

private val HUES = List(7) { Color.hsv((it * 60f) % 360f, .75f, 1f) }

@Composable
fun Customize(padding: PaddingValues, back: () -> Unit) {
    val prefs = V.prefs
    val c = V.c
    var query by remember { mutableStateOf("") }
    val sections = listOf(
        "Colour" to listOf(
            Option("theme system light dark mode auto phone colour") { ThemeCard() },
            Option("accent colour orange lime mono white blue pink purple mint yellow custom hue") { AccentCard() },
            Option("background black carbon ink white paper mist amoled grey") { BackgroundCard() },
            Option("glow strength light") { GlowCard() },
        ),
        "Shape" to listOf(
            Option("corner rounding radius shape cards") { CornerCard() },
            Option("font text system velox letters") { FontCard() },
        ),
        "Drive" to listOf(
            Option("dial style classic arc ticks minimal speed number") { DialCard() },
            Option("dial range top speed city road bike cycling") { RangeCard() },
            Option("start control ring pill slide button") { StartCard() },
            Option("drive screen trip stats compass last trip card show hide") { ShowCard() },
        ),
    )
    val words = query.trim().lowercase().split(" ").filter { it.isNotEmpty() }
    Column(Modifier.fillMaxSize().background(c.bg).imePadding().verticalScroll(rememberScrollState()).padding(padding)) {
        RoundButton(Glyphs.back, "Back", onClick = back)
        Column(Modifier.padding(start = 6.dp, top = 12.dp)) {
            T("Customize", 44, weight = FontWeight.SemiBold, lines = 1)
            T("Every part of Velox, your way", 17, c.text2, modifier = Modifier.padding(top = 2.dp))
        }
        Gap(18)
        val focus = LocalFocusManager.current
        Row(Modifier.fillMaxWidth().height(56.dp).clip(CircleShape).background(c.card).border(1.dp, c.line, CircleShape).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Ico(Glyphs.search, 20.dp, c.text2)
            Box(Modifier.weight(1f).padding(start = 14.dp), Alignment.CenterStart) {
                if (query.isEmpty()) T("Search options", 18, c.text3)
                BasicTextField(query, { query = it }, Modifier.fillMaxWidth().semantics { contentDescription = "Search options" }, singleLine = true,
                    textStyle = TextStyle(fontFamily = if (prefs.font == "system") FontFamily.Default else BARLOW, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = c.text), cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { focus.clearFocus() })
            }
            if (query.isNotEmpty()) Box(Modifier.press("Clear") { query = "" }.size(36.dp).semantics { contentDescription = "Clear search" }, Alignment.Center) { Ico(Glyphs.close, 18.dp, c.text2) }
        }
        var any = false
        sections.forEachIndexed { i, (name, options) ->
            val hits = options.filter { o -> words.all { it in o.words || it in name.lowercase() } }
            if (hits.isNotEmpty()) {
                any = true
                Section(name, "0${i + 1}")
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { hits.forEach { it.draw() } }
            }
        }
        if (!any) T("Nothing here matches \"${query.trim()}\"", 17, c.text2, modifier = Modifier.padding(start = 6.dp, top = 28.dp))
    }
}

@Composable
private fun CardTitle(text: String, end: String = "") = Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Bold(text, 19)
    if (end.isNotEmpty()) T(end, 14, V.c.text2, family = FontFamily.Monospace)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentCard() = Card {
    val prefs = V.prefs
    val haptics = V.haptics
    val c = V.c
    val unit = prefs.unit
    val strength = if (prefs.glow) prefs.glowStrength / 100f else 0f
    // A live look at the colour on the dial
    Box(Modifier.padding(top = 20.dp).fillMaxWidth().height(158.dp).clip(V.inner).background(c.bg).drawBehind { glow(c.accent, center, size.width * .55f, strength * if (c.dark) 1f else .6f) }, Alignment.Center) {
        Canvas(Modifier.size(280.dp, 264.dp).align(Alignment.TopCenter).padding(top = 18.dp)) {
            dial(DialLook(if (prefs.dial == "minimal") "classic" else prefs.dial, 9, emptyList(), null, false), c, .62f, 1f, 1f)
        }
        Row(Modifier.padding(top = 52.dp).clip(CircleShape).background(c.accent).padding(horizontal = 20.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Ico(Glyphs.gauge, 18.dp, c.onAccent, width = 2.2f)
            Bold("88 ${unit.label}", 17, c.onAccent, Modifier.padding(start = 9.dp))
        }
    }
    CardTitle("Accent", if (prefs.accent == "custom") "Custom" else ACCENTS.first { it.key == prefs.accent }.name)
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        for (key in ACCENTS.map { it.key } + "custom") {
            val on = prefs.accent == key
            val name = ACCENTS.firstOrNull { it.key == key }?.name ?: "Custom colour"
            Canvas(Modifier.size(52.dp).selectable(on, remember { MutableInteractionSource() }, null, role = Role.RadioButton) { haptics.select(); prefs.accent = key }.semantics { contentDescription = name }) {
                if (on) drawCircle(c.text, 23.dp.toPx(), style = Stroke(2.dp.toPx()))
                val r = (if (on) 17 else 20).dp.toPx()
                if (key == "custom") drawCircle(Brush.sweepGradient(HUES), r) else {
                    drawCircle(accentOf(prefs, key, c.dark), r)
                }
            }
        }
    }
    if (prefs.accent == "custom") {
        T("Hue", 16, c.text2, modifier = Modifier.padding(top = 16.dp))
        Slider("Hue", prefs.hue, 0..360, track = HUES, onChange = { prefs.hue = it })
        T("Strength", 16, c.text2, modifier = Modifier.padding(top = 4.dp))
        val hue = prefs.hue % 360f
        Slider("Strength", prefs.tone, 0..100, track = listOf(Color.hsv(hue, 0f, 1f), Color.hsv(hue, 1f, 1f)), onChange = { prefs.tone = it })
    }
    Gap(18)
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
private fun DialCard() = Card {
    val prefs = V.prefs
    val c = V.c
    CardTitle("Dial")
    fun pick(style: String) { if (style == "minimal") prefs.lastDial = prefs.dial; prefs.dial = style }
    @Composable fun Tile(style: String, name: String, modifier: Modifier) = Preview(name, prefs.dial == style, modifier, 1.25f, onPick = { pick(style) }) {
        if (style != "minimal") Canvas(Modifier.fillMaxSize()) {
            val h = size.height * .84f
            val w = h * DIAL_RATIO
            translate((size.width - w) / 2, (size.height - h) / 2 + h * .02f) {
                val room = drawContext.size
                drawContext.size = Size(w, h)
                dial(DialLook(style, 9, emptyList(), null, false), c, .62f, 1f, 1f)
                drawContext.size = room
            }
        }
        Num("88", if (style == "minimal") 74 else 36)
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { Tile("classic", "Classic", Modifier.weight(1f)); Tile("arc", "Arc", Modifier.weight(1f)) }
    Gap(14)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { Tile("ticks", "Ticks", Modifier.weight(1f)); Tile("minimal", "Minimal", Modifier.weight(1f)) }
    T("Tap the speed while driving to switch to Minimal and back.", 16, c.text2, modifier = Modifier.padding(top = 12.dp, bottom = 18.dp))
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
    SwitchLine("Compass", "Where you are heading", prefs.compass) { prefs.compass = it }
    Rule()
    SwitchLine("Last trip", "On the drive screen", prefs.lastTrip) { prefs.lastTrip = it }
}
