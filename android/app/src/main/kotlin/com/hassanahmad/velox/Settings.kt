package com.hassanahmad.velox

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
    val unit = prefs.unit
    Heading("Settings", "Driving, display and phone")

    Gap(18)
    Row(Modifier.press("Customize", onClick = customize).fillMaxWidth().clip(V.card).background(c.card).border(1.dp, c.line, V.card).padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Bold("Customize", 22)
            T("Theme, accent, dial and shape", 16, c.text2, modifier = Modifier.padding(top = 3.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy((-9).dp)) {
            for (key in listOf("blue", "lime", prefs.accent).let { l -> if (prefs.accent in listOf("blue", "lime")) listOf("pink", "yellow", prefs.accent) else l })
                Box(Modifier.size(26.dp).clip(CircleShape).background(c.card).padding(2.dp).clip(CircleShape).background(if (key == prefs.accent) c.accent else accentOf(prefs, key, c.dark)))
        }
        Ico(Glyphs.next, 20.dp, c.text3, Modifier.padding(start = 10.dp))
    }

    Section("Driving")
    Card {
        Column(Modifier.padding(vertical = 16.dp)) {
            Bold("Units", 19, modifier = Modifier.padding(bottom = 12.dp))
            Choice(SpeedUnit.entries.map { it.key to it.label }, prefs.unitKey) { prefs.setUnit(SpeedUnit.of(it)); phone.pinChanged() }
        }
        Rule()
        WideLine("Speed alert", "When you go over") {
            fun step(dir: Int) {
                val old = (prefs.limit * unit.perMs / unit.step).roundToInt() * unit.step
                val v = if (prefs.limit <= 0) (if (dir < 0) return else unit.first) else (old + dir * unit.step).coerceIn(0, unit.full.last())
                prefs.limit = (v / unit.perMs).toFloat()
                if (v > 0) haptics.detent() else haptics.toggle(false)
                phone.pinChanged()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Step("−", "Lower alert") { step(-1) }
                Box(Modifier.width(80.dp), Alignment.Center) { if (prefs.limit > 0) Num(unit.speed(prefs.limit.toDouble()), 26, unit.label) else Bold("Off", 18, c.text2) }
                Step("+", "Raise alert") { step(1) }
            }
        }
        Rule()
        SwitchLine("Auto pause", "Time and average skip stops", prefs.autoPause) { prefs.autoPause = it }
    }

    Section("When you leave Velox")
    Card {
        val chip = phone.pinState("chip") != "unsupported"
        val state = if (prefs.pin == "off") "ok" else phone.pinState(prefs.pin)
        val hint = when {
            state == "ask" -> if (prefs.pin == "chip") "Allow live notifications" else "Allow display over apps"
            prefs.pin == "chip" -> "In the status bar"
            prefs.pin == "float" -> if (state == "pip") "In a small window" else "Over other apps"
            else -> "The speed is not shown"
        }
        Column(Modifier.padding(vertical = 16.dp)) {
            Bold("Pin speed", 19)
            T(hint, 16, c.accent, modifier = Modifier.padding(top = 3.dp, bottom = 12.dp))
            Choice(listOfNotNull("off" to "Off", if (chip) "chip" to "Bar" else null, "float" to "Float"), prefs.pin) {
                prefs.pinChoice = it
                phone.pinChanged()
                if (it != "off" && phone.pinState(it) == "ask") phone.askPin(it)
            }
        }
        if (prefs.pin == "float" && state != "ok") {
            Rule()
            WideLine("Smaller pill", "Needs an extra permission") { Button("Set up", onClick = pillHelp) }
        }
    }

    Section("Text and display")
    Display()

    Section("Phone")
    Card {
        SwitchLine("Haptics", "Light taps you can feel", prefs.haptics) { prefs.haptics = it }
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
    T("Velox 5.0 · Trips stay on this phone", 15, c.text3, align = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 20.dp))
}

@Composable
private fun Step(sign: String, label: String, onClick: () -> Unit) =
    Box(Modifier.press(shrink = .9f, onClick = onClick).size(44.dp).clip(CircleShape).background(V.c.raised).semantics { contentDescription = label }, Alignment.Center) { Bold(sign, 22) }

private val SIZES = listOf("small" to "Small", "normal" to "Normal", "large" to "Large", "larger" to "Extra large")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Display() = Card {
    val prefs = V.prefs
    val haptics = V.haptics
    val c = V.c
    var menu by remember { mutableStateOf(false) }
    Box {
        Line("Text size", SIZES.first { it.first == prefs.textSize }.second, Modifier.press("Choose") { haptics.open(); menu = true }, c.accent) { Ico(Glyphs.choose, 20.dp, c.text3) }
        if (menu) Popup(Alignment.TopEnd, onDismissRequest = { menu = false }, properties = PopupProperties(focusable = true)) {
            Column(Modifier.width(210.dp).clip(V.inner).background(c.raised).border(1.dp, c.line, V.inner).padding(vertical = 6.dp)) {
                for ((key, name) in SIZES) Row(Modifier.press { haptics.select(); prefs.textSize = key; menu = false }.fillMaxWidth().defaultMinSize(minHeight = 48.dp).padding(horizontal = 18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    val on = key == prefs.textSize
                    Bold(name, 17, if (on) c.accent else c.text)
                    if (on) Ico(Glyphs.check, 18.dp, c.accent, width = 2.4f)
                }
            }
        }
    }
    Rule()

    // The page only changes size once the finger is off, or the slider would move away from under it
    var shown by remember(prefs.scale) { mutableStateOf(prefs.scale) }
    fun apply(v: Int) { prefs.scale = v.coerceIn(50, 200) }
    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Bold("Scale everything", 19)
        T("$shown%", 32, c.accent, FontWeight.SemiBold, lines = 1)
    }
    Slider("Scale everything", prefs.scale, 50..200, step = 5, onChange = { shown = it }, onDone = ::apply)
    val chips = @Composable { list: List<Int> -> Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
        for (v in list) {
            val on = v == prefs.scale
            Box(Modifier.weight(1f).press { haptics.select(); apply(v) }.clip(CircleShape).background(if (on) c.accent else c.raised).defaultMinSize(minHeight = 46.dp).padding(horizontal = 4.dp), Alignment.Center) {
                Bold("$v%", 17, if (on) c.onAccent else c.text, lines = 1)
            }
        }
    } }
    BoxWithConstraints {
        if (maxWidth >= 230.dp) chips(listOf(85, 100, 115, 130)) else Column { chips(listOf(85, 100)); chips(listOf(115, 130)) }
    }
    FlowRow(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
        val focus = LocalFocusManager.current
        var text by remember(prefs.scale) { mutableStateOf(prefs.scale.toString()) }
        val typed = text.toIntOrNull()?.takeIf { it in 50..200 }
        val ready = typed != null && typed != prefs.scale
        fun use() { if (typed != null) { haptics.select(); focus.clearFocus(); apply(typed) } }
        Box(Modifier.weight(1f).widthIn(min = 110.dp)) {
            val shape = RoundedCornerShape(14.dp)
            Row(Modifier.padding(top = 9.dp).fillMaxWidth().clip(shape).border(1.5.dp, if (text.isNotEmpty() && typed == null) c.bad else c.track, shape).defaultMinSize(minHeight = 58.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(text, { t -> text = t.filter { it.isDigit() }.take(3) }, Modifier.weight(1f).semantics { contentDescription = "Custom size" }, singleLine = true,
                    textStyle = TextStyle(fontFamily = if (prefs.font == "system") FontFamily.Default else BARLOW, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = c.text), cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { use() })
                T("%", 20, c.text2)
            }
            // The label sits on the outline
            T("Custom size", 14, c.text2, modifier = Modifier.offset(x = 14.dp).background(c.card).padding(horizontal = 5.dp))
        }
        Box(Modifier.padding(top = 12.dp).press(enabled = ready, onClick = ::use).clip(CircleShape).background(if (ready) c.accent else c.accent.copy(alpha = .26f)).defaultMinSize(minHeight = 52.dp).padding(horizontal = 24.dp), Alignment.Center) {
            Bold("Apply", 17, if (ready) c.onAccent else c.text)
        }
    }
    T("Cards, buttons, icons and text grow or shrink together. Any value from 50% to 200%. Text size above still applies on top.", 15, c.text2, modifier = Modifier.padding(top = 12.dp, bottom = 18.dp))
    Rule()
    SwitchLine("Reduce motion", "Calms animations across the app", prefs.calm) { prefs.calm = it }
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
    Num("GPS", 38)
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
    Num(value, 25, unit, modifier = Modifier.padding(top = 2.dp))
}
@Composable
fun PillSheet(phone: Phone) {
    val c = V.c
    Num("Smaller pill", 38)
    T("Android locks this permission for apps from outside the Play Store. Only you can unlock it.", 16, c.text2, modifier = Modifier.padding(top = 8.dp))
    listOf(
        "Open App info, tap ⋮ at the top right, then Allow restricted settings.",
        "Come back, open Permission and turn it on.",
    ).forEachIndexed { i, step ->
        Row(Modifier.padding(top = 14.dp)) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(c.accent), Alignment.Center) { Bold("${i + 1}", 16, c.onAccent) }
            T(step, 18, modifier = Modifier.padding(start = 12.dp, top = 2.dp))
        }
    }
    T("No ⋮ there? Open Permission once, close Android's message, then try step 1 again. Until then, Float uses a small window.", 16, c.text2, modifier = Modifier.padding(top = 16.dp))
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.spacedBy(10.dp)) {
        Button("App info", Modifier.weight(1f), onClick = phone::openAppInfo)
        Button("Permission", Modifier.weight(1f), true) { phone.askPin("float") }
    }
}
