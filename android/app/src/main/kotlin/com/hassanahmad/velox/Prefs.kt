package com.hassanahmad.velox

import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.roundToLong
import kotlin.reflect.KProperty

/** Every setting, saved as it changes. Reading one in a composable keeps that composable current. */
class Prefs(context: Context) {
    private val saved = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val all = ArrayList<Pref<*>>()

    inner class Pref<T : Any>(private val key: String, private val default: T, private val valid: (T) -> Boolean) {
        private var state by mutableStateOf(read())
        init { all.add(this) }
        @Suppress("UNCHECKED_CAST")
        private fun read() = (saved.all[key] as? T)?.takeIf { it::class == default::class && valid(it) } ?: default
        operator fun getValue(owner: Any?, property: KProperty<*>) = state
        operator fun setValue(owner: Any?, property: KProperty<*>, value: T) {
            if (!valid(value)) return
            state = value
            saved.edit().apply {
                when (value) {
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    is Float -> putFloat(key, value)
                    else -> putString(key, value.toString())
                }
            }.apply()
        }
        fun reset() { state = default }
    }
    private fun choice(key: String, default: String, vararg others: String) = Pref(key, default) { it == default || it in others }
    private fun flag(key: String, default: Boolean) = Pref(key, default) { true }
    private fun number(key: String, default: Int, range: IntRange) = Pref(key, default) { it in range }

    var unitKey by choice("unit", "kmh", "mph", "ms"); private set
    var range by choice("range", "full", "city", "bike")
    /** Speed alert in m/s, 0 for off. */
    var limit by Pref("limit", 0f) { it >= 0f }
    var autoPause by flag("autopause", true)
    /** Speed outside the app: in the status bar, floating, or off. Empty until chosen. */
    var pinChoice by choice("pin", "", "off", "chip", "float")
    var mirror by flag("mirror", true)

    var theme by choice("theme", "system", "light", "dark")
    var accent by choice("accent", "orange", *(ACCENTS.map { it.key } + "custom").toTypedArray())
    var hue by number("hue", 18, 0..360)
    var tone by number("tone", 80, 0..100)
    var background by choice("background", "black", "carbon", "ink")
    var glow by flag("glow", false)
    var glowStrength by number("glow-strength", 60, 0..100)
    var corner by number("corner", 20, 0..40)
    var dial by choice("dial", "classic", "arc", "ticks", "minimal")
    var lastDial by choice("last-dial", "classic", "arc", "ticks")
    var start by choice("start", "ring", "pill", "slide")
    var stats by flag("stats", true)
    var compass by flag("compass", true)
    var lastTrip by flag("last", true)
    var font by choice("font", "velox", "system")

    var textSize by choice("text-size", "normal", "small", "large", "larger")
    var scale by number("scale", 100, 50..200)
    var calm by flag("calm", false)
    var intro by flag("intro", true)
    var haptics by flag("haptics", true)
    var wake by flag("wake", true)

    val unit get() = SpeedUnit.of(unitKey)
    fun setUnit(u: SpeedUnit) {
        if (u == unit) return
        unitKey = u.key
        // Keep the alert on a round number in the new unit
        if (limit > 0) limit = (max(u.step.toLong(), (limit * u.perMs / u.step).roundToLong() * u.step) / u.perMs).toFloat()
    }
    val pin get() = when {
        pinChoice == "off" || pinChoice == "float" -> pinChoice
        Build.VERSION.SDK_INT >= 36 -> "chip"
        else -> "off"
    }

    fun reset() {
        saved.edit().clear().apply()
        all.forEach { it.reset() }
    }

    /** Takes over the settings of Velox 4, a web page that kept them as text. */
    fun importWeb(s: JSONObject) {
        fun text(key: String, set: (String) -> Unit) { if (s.has("velox-$key")) set(s.getString("velox-$key")) }
        fun bool(key: String, set: (Boolean) -> Unit) = text(key) { set(it == "1") }
        text("unit") { unitKey = it }
        text("range") { range = it }
        text("limit") { limit = it.toFloatOrNull() ?: 0f }
        text("pin") { pinChoice = it }
        text("theme") { theme = it }
        text("font") { font = it }
        text("size") { textSize = mapOf("s" to "small", "l" to "large")[it] ?: "normal" }
        text("view") { if (it == "minimal") dial = "minimal" }
        text("amoled") { if (it == "0") background = "carbon" }
        bool("mirror") { mirror = it }
        bool("autopause") { autoPause = it }
        bool("stats") { stats = it }
        bool("compass") { compass = it }
        bool("last") { lastTrip = it }
        bool("calm") { calm = it }
        bool("intro") { intro = it }
        bool("haptics") { haptics = it }
        bool("wake") { wake = it }
    }
}
