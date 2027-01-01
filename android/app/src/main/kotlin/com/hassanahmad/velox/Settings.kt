package com.hassanahmad.velox

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

/** What the settings need from the phone. */
interface Phone {
    /** Whether a way of showing the speed outside the app works now: "ok", "pip" (small window instead), "ask" or "unsupported". */
    fun pinState(mode: String): String
    fun askPin(mode: String)
    fun pinChanged()
    fun openAppInfo()
    fun openLocation()
}

@Composable
fun Settings(scroll: ScrollState, padding: PaddingValues, phone: Phone, customize: () -> Unit, pillHelp: () -> Unit) = Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(padding)) {
    val prefs = V.prefs
    val haptics = V.haptics
    val c = V.c
    Heading("Settings")

    // The page padding is 20 and these rows, rules and the scale stand at 24. Headings add their own 4
    Column(Modifier.padding(horizontal = 4.dp)) {
        AlertRow(phone)
        Rule()
        ChooseRow("Units", SpeedUnit.entries.map { it.key to it.label }, prefs.unitKey) { prefs.setUnit(SpeedUnit.of(it)); phone.pinChanged() }
        Rule()
        SwitchLine("Auto pause", "Leaves stops out of time and average", prefs.autoPause) { prefs.autoPause = it }
        Rule()
        OtherApps(phone, pillHelp)
        Rule()
        CustomizeRow(customize)
    }

    Section("Text and display")
    Display()

    Section("Phone")
    Card {
        SwitchLine("Haptics", "Vibrate on taps and speed alerts", prefs.haptics) { prefs.haptics = it }
        Rule()
        SwitchLine("Keep screen on", "While tracking", prefs.wake) { prefs.wake = it }
        Rule()
        SwitchLine("Start animation", "", prefs.intro) { prefs.intro = it }
        Rule()
        var sure by remember { mutableStateOf(false) }
        LaunchedEffect(sure) { if (sure) { delay(3000); sure = false } }
        val tracking = V.engine.tracking
        Line("Reset settings", if (tracking) "Stop the trip first" else if (sure) "Tap again to reset" else "Trips are kept", Modifier.press(enabled = !tracking) {
            haptics.tap()
            if (sure) { prefs.reset(); phone.pinChanged() }
            sure = !sure
        }, if (sure) c.bad else c.text2)
    }
    T("Version 5.1. Trips are stored only on this phone.", 15, c.text3, modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 20.dp))
}

/** The speed alert: its figure, and the scale that sets it. */
@Composable
private fun AlertRow(phone: Phone) {
    val prefs = V.prefs
    val haptics = V.haptics
    val c = V.c
    val unit = prefs.unit
    val top = unit.full.last()
    val saved = if (prefs.limit > 0) (prefs.limit * unit.perMs).roundToInt() else 0
    // Follows the scale, which saves only once it has settled
    var shown by remember(saved, unit) { mutableStateOf(saved) }
    fun keep(v: Int) {
        shown = v
        prefs.limit = (v / unit.perMs).toFloat()
        phone.pinChanged()
    }
    fun nudge(dir: Int): Boolean {
        if (shown <= 0 && dir < 0) return true
        val v = if (shown <= 0) unit.first else ((shown.toFloat() / unit.step).roundToInt() * unit.step + dir * unit.step).coerceIn(0, top)
        if (v > 0) haptics.detent() else haptics.toggle(false)
        keep(v)
        return true
    }

    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val digits = numberStyle(64.sp)
    val small = TextStyle(fontFamily = if (prefs.font == "system") FontFamily.Default else BARLOW, fontSize = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = .01.em)
    // The room of the widest value and its unit, so nothing moves while the scale does
    val room = remember(unit, small, density) {
        val figure = (0..top step unit.step).maxOf { measurer.measure(it.toString(), digits, maxLines = 1).size.width }
        with(density) { (figure + measurer.measure(unit.label, small, maxLines = 1).size.width).toDp() + 8.dp }
    }

    Layout(
        content = {
            Column {
                Bold("Speed alert", 18, modifier = Modifier.clearAndSetSemantics {}) // the scale says it
                T("Vibrates and warns above it", 16, c.text2, modifier = Modifier.padding(top = 4.dp))
            }
            Row(Modifier.widthIn(min = room), Arrangement.End) {
                if (shown > 0) {
                    BasicText(shown.toString(), Modifier.alignByBaseline(), digits, color = { c.text }, maxLines = 1)
                    T(unit.label, 16, c.text2, modifier = Modifier.alignByBaseline().padding(start = 8.dp), lines = 1)
                } else BasicText("Off", Modifier.press { haptics.select(); keep(unit.first) }, digits, color = { c.text2 }, maxLines = 1)
            }
        },
        modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
    ) { (words, number), limits ->
        val width = limits.maxWidth
        val gap = 16.dp.roundToPx()
        val figure = number.measure(Constraints())
        val beside = words.maxIntrinsicWidth(Constraints.Infinity) + gap + figure.width <= width
        val text = words.measure(Constraints(maxWidth = if (beside) width - gap - figure.width else width))
        // Side by side they share the bottom line, else the figure goes under the helper line
        val base = maxOf(text[LastBaseline], figure[FirstBaseline])
        val textY = if (beside) base - text[LastBaseline] else 0
        val figureY = if (beside) base - figure[FirstBaseline] else text.height + 4.dp.roundToPx()
        layout(width, maxOf(textY + text.height, figureY + figure.height)) {
            text.place(0, textY)
            figure.place(width - figure.width, figureY)
        }
    }
    Gap(20)
    FlatScale("Speed alert", shown, 0, top, unit.step, 24.dp,
        tickEvery = when (unit) { SpeedUnit.KMH -> 5f; SpeedUnit.MPH -> 2.5f; SpeedUnit.MS -> 1f },
        majorEvery = when (unit) { SpeedUnit.KMH -> 20; SpeedUnit.MPH -> 10; SpeedUnit.MS -> 4 },
        tickLabel = { if (it == 0) "Off" else it.toString() },
        state = if (shown > 0) "$shown ${unit.label}" else "Off",
        actions = listOf(
            CustomAccessibilityAction("Lower alert") { nudge(-1) },
            CustomAccessibilityAction("Raise alert") { nudge(1) },
            CustomAccessibilityAction("Turn off") { haptics.toggle(false); keep(0); true },
        ),
        onChange = { shown = it }, onDone = ::keep)
    Gap(12)
}

/** Where the speed shows outside Velox, and what that still needs from the phone. */
@Composable
private fun OtherApps(phone: Phone, pillHelp: () -> Unit) {
    val prefs = V.prefs
    val c = V.c
    val chip = phone.pinState("chip") != "unsupported"
    val state = if (prefs.pin == "off") "ok" else phone.pinState(prefs.pin)
    val hint = when {
        state == "ask" -> if (prefs.pin == "chip") "Allow live notifications" else "Allow display over apps"
        prefs.pin == "chip" && chip -> "In the status bar"
        prefs.pin == "float" -> if (state == "pip") "In a small window" else "Over other apps"
        else -> null
    }
    val helper: (@Composable () -> Unit)? = if (hint == null) null else @Composable {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(hint, 16, if (state == "ask") c.text else c.text2, modifier = Modifier.weight(1f, fill = false))
            if (state == "ask") TextAction("Allow") { phone.askPin(prefs.pin) }
        }
    }
    ChooseRow("Speed in other apps", listOfNotNull("off" to "Off", if (chip) "chip" to "Bar" else null, "float" to "Float"), prefs.pin, helper = helper) {
        prefs.pinChoice = it
        phone.pinChanged()
        if (it != "off" && phone.pinState(it) == "ask") phone.askPin(it)
    }
    if (prefs.pin == "float" && state != "ok") {
        Rule()
        BoxWithConstraints {
            val roomy = maxWidth >= 270.dp
            Column {
                Line("Smaller pill", "Needs an extra permission") { if (roomy) TextAction("Set up", Modifier.offset(x = 12.dp), pillHelp) }
                if (!roomy) TextAction("Set up", Modifier.offset(x = (-12).dp).padding(bottom = 12.dp), pillHelp)
            }
        }
    }
}

@Composable
private fun CustomizeRow(open: () -> Unit) = BoxWithConstraints {
    val prefs = V.prefs
    val c = V.c
    val source = remember { MutableInteractionSource() }
    val down by pressed(source)
    val focus by source.collectIsFocusedAsState()
    val value = prefs.dial.replaceFirstChar { it.uppercase() } + ", " + (ACCENTS.firstOrNull { it.key == prefs.accent }?.name ?: "Custom")
    val roomy = maxWidth >= 270.dp
    val touch = Modifier.clickable(source, null, onClickLabel = "Customize", role = Role.Button, onClick = open).pressFill({ down }, c.raised, V.inner, 12.dp, focused = { focus })
    Line("Customize", if (roomy) "" else value, touch) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (roomy) T(value, 16, c.text2, lines = 1)
            Ico(Glyphs.next, 20.dp, c.text2, Modifier.padding(start = 12.dp))
        }
    }
}

private val SIZES = listOf("small" to "Small", "normal" to "Normal", "large" to "Large", "larger" to "Extra large")

@Composable
private fun Display() = Card {
    val prefs = V.prefs
    val haptics = V.haptics
    val c = V.c
    var menu by remember { mutableStateOf(false) }
    Box {
        Line("Text size", SIZES.first { it.first == prefs.textSize }.second, Modifier.press("Choose") { haptics.open(); menu = true }) { Ico(Glyphs.choose, 20.dp, c.text3) }
        if (menu) Popup(Alignment.TopEnd, onDismissRequest = { menu = false }, properties = PopupProperties(focusable = true)) {
            Column(Modifier.width(210.dp).clip(V.inner).background(c.raised).border(1.dp, c.line, V.inner).padding(vertical = 6.dp)) {
                for ((key, name) in SIZES) Row(Modifier.press { haptics.select(); prefs.textSize = key; menu = false }.fillMaxWidth().defaultMinSize(minHeight = 48.dp).padding(horizontal = 18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    val on = key == prefs.textSize
                    Bold(name, 17, if (on) c.text else c.text2)
                    if (on) Ico(Glyphs.check, 18.dp, width = 2.4f)
                }
            }
        }
    }
    Rule()

    // The page only changes size once the finger is off, or the slider would move away from under it
    var shown by remember(prefs.scale) { mutableStateOf(prefs.scale) }
    fun apply(v: Int) { prefs.scale = v.coerceIn(50, 200) }
    BoxWithConstraints(Modifier.padding(top = 18.dp, bottom = 4.dp)) {
        val title = @Composable { Bold("Scale everything", 19) }
        val percent = @Composable { T("$shown%", 32, weight = FontWeight.SemiBold, lines = 1) }
        if (maxWidth >= 230.dp) Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { title(); percent() }
        else Column { title(); percent() }
    }
    Slider("Scale in percent", prefs.scale, 50..200, step = 5, onChange = { shown = it }, onDone = ::apply)
    val chips = @Composable { list: List<Int> -> Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
        for (v in list) {
            val on = v == prefs.scale
            Box(Modifier.weight(1f).press { haptics.select(); apply(v) }.clip(CircleShape).background(if (on) c.text else c.raised).defaultMinSize(minHeight = 48.dp).padding(horizontal = 4.dp), Alignment.Center) {
                Bold("$v%", 17, if (on) c.bg else c.text, lines = 1)
            }
        }
    } }
    BoxWithConstraints {
        if (maxWidth >= 230.dp) chips(listOf(85, 100, 115, 130)) else Column { chips(listOf(85, 100)); chips(listOf(115, 130)) }
    }
    T("Cards, buttons, icons and text grow or shrink together. Text size above still applies on top.", 15, c.text2, modifier = Modifier.padding(top = 12.dp, bottom = 18.dp))
    Rule()
    SwitchLine("Reduce motion", "Calms background animations across the app", prefs.calm) { prefs.calm = it }
}

/* ── Sheets ── */

@Composable
fun GpsSheet(phone: Phone, sky: Sky, permitted: () -> Boolean, start: () -> Unit) {
    val engine = V.engine
    val c = V.c
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { sky.watch(); delay(1000); now = System.currentTimeMillis() } }
    val seen = engine.last
    val f = seen?.fix
    T("GPS", 32, weight = FontWeight.SemiBold)
    val cells = buildList {
        add(Triple("Status", engine.status.text, ""))
        add(Triple("Accuracy", f?.acc?.let { "±" + Math.round(it) } ?: "—", if (f?.acc != null) "m" else ""))
        add(Triple("Last fix", seen?.let { ((now - it.at).coerceAtLeast(0) / 1000).toString() } ?: "—", if (seen != null) "s ago" else ""))
        add(Triple("Update rate", if (engine.gap > 0) String.format(Locale.US, "%.1f", engine.gap / 1000) else "—", if (engine.gap > 0) "s" else ""))
        add(Triple("Altitude", f?.alt?.let { Math.round(it).toString() } ?: "—", if (f?.alt != null) f.altAcc?.let { "m ±" + Math.round(it) } ?: "m" else ""))
        add(Triple("Heading", engine.live.heading?.let { "${Math.round(it)}° ${cardinal(it)}" } ?: "—", ""))
        add(Triple("Speed from", engine.source, ""))
        add(Triple("Fixes", engine.fixes.toString(), ""))
        if (sky.seen > 0) {
            add(Triple("Satellites", "${sky.used} / ${sky.seen}", "used"))
            add(Triple("Signal", if (sky.signal > 0) Math.round(sky.signal).toString() else "—", if (sky.signal > 0) "dB-Hz" else ""))
        }
    }
    Gap(12)
    Column(Modifier.clip(V.inner).background(c.raised)) {
        cells.chunked(2).forEachIndexed { i, pair ->
            if (i > 0) Rule()
            Row { for ((name, value, unit) in pair) Cell(name, value, unit, Modifier.weight(1f)) }
        }
        if (sky.systems.isNotEmpty()) { Rule(); Cell("Systems in use", sky.systems, "", Modifier.fillMaxWidth()) }
        Rule()
        Cell("Position", f?.let { String.format(Locale.US, "%.5f, %.5f", it.lat, it.lon) } ?: "—", "", Modifier.fillMaxWidth())
    }
    if (sky.bars.isNotEmpty()) Canvas(Modifier.padding(top = 14.dp).fillMaxWidth().height(40.dp)) {
        val step = size.width / maxOf(sky.bars.size, 24)
        sky.bars.forEachIndexed { i, (signal, used) ->
            val h = size.height * ((signal - 10) / 40).coerceIn(.08f, 1f)
            drawRoundRect(if (used) c.accent else c.track, Offset(i * step, size.height - h), Size(step * .68f, h), CornerRadius(2.dp.toPx()))
        }
    }
    T(when {
        !engine.locationOn -> "Location is off on this phone. Tap Location settings to turn it on."
        sky.seen > 0 -> "Bars show each satellite's signal. Coloured ones are used for your position."
        else -> "Satellite details appear once the GPS chip is running."
    }, 16, c.text2, modifier = Modifier.padding(top = 12.dp))
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
        Button("Location settings", Modifier.weight(1f), !engine.locationOn, onClick = phone::openLocation)
        if (!permitted()) Button("App info", Modifier.weight(1f), true, onClick = phone::openAppInfo)
        else if (!engine.tracking) Button("Start tracking", Modifier.weight(1f), engine.locationOn, onClick = start)
    }
}
@Composable
private fun Cell(name: String, value: String, unit: String, modifier: Modifier) = Column(modifier.padding(start = 16.dp, top = 10.dp, bottom = 7.dp, end = 6.dp)) {
    Cap(name)
    Bold(if (unit.isEmpty()) value else "$value $unit", 20, modifier = Modifier.padding(top = 1.dp), lines = 1)
}
@Composable
fun PillSheet(phone: Phone) {
    val c = V.c
    T("Smaller pill", 32, weight = FontWeight.SemiBold)
    T("Android locks this permission for apps from outside the Play Store. Only you can unlock it.", 16, c.text2, modifier = Modifier.padding(top = 8.dp))
    listOf(
        "Open App info, tap ⋮ at the top right, then Allow restricted settings.",
        "Come back, open Permission and turn it on.",
    ).forEachIndexed { i, step ->
        Row(Modifier.padding(top = 14.dp)) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(c.raised), Alignment.Center) { Bold("${i + 1}", 16) }
            T(step, 18, modifier = Modifier.padding(start = 12.dp, top = 2.dp))
        }
    }
    T("No ⋮ there? Open Permission once, close Android's message, then try step 1 again. Until then, Float uses a small window.", 16, c.text2, modifier = Modifier.padding(top = 16.dp))
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.spacedBy(10.dp)) {
        Button("App info", Modifier.weight(1f), onClick = phone::openAppInfo)
        Button("Permission", Modifier.weight(1f), true) { phone.askPin("float") }
    }
}
