package com.hassanahmad.velox

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/** An accent in its shade for dark and for light screens. */
class Accent(val key: String, val name: String, val dark: Color, val light: Color)
val ACCENTS = listOf(
    Accent("orange", "Orange", Color(0xFFFF6A2B), Color(0xFFE04A0A)),
    Accent("lime", "Lime", Color(0xFFC6F24E), Color(0xFF5A7D00)),
    Accent("white", "Mono", Color(0xFFF1F1EC), Color(0xFF1B1B19)),
    Accent("blue", "Blue", Color(0xFF7CC8FF), Color(0xFF0B72C0)),
    Accent("pink", "Pink", Color(0xFFFF8DB6), Color(0xFFCE2F72)),
    Accent("purple", "Purple", Color(0xFFB8A3FF), Color(0xFF6A47D8)),
    Accent("mint", "Mint", Color(0xFF7DF0C9), Color(0xFF0B825C)),
    Accent("yellow", "Yellow", Color(0xFFF6D25B), Color(0xFF936800)),
)

private fun contrast(a: Color, b: Color): Float {
    val x = a.luminance() + .05f
    val y = b.luminance() + .05f
    return max(x, y) / min(x, y)
}
/** Moves a colour toward white or black until it stands out from the background. */
private fun readable(c: Color, bg: Color): Color {
    val to = if (bg.luminance() < .5f) Color.White else Color.Black
    var mix = 0f
    while (mix < 1f && contrast(lerp(c, to, mix), bg) < 3.4f) mix += .05f
    return lerp(c, to, mix)
}

/** The accent marks what is live or chosen. Red is kept for the speed alert. */
@Immutable
class Palette(
    val dark: Boolean, val bg: Color, val card: Color, val raised: Color, val line: Color,
    val text: Color, val text2: Color, val text3: Color, val accent: Color, val ok: Color, val warn: Color, val bad: Color,
) {
    val onAccent = on(accent)
    val onBad = on(bad)
    val track = lerp(bg, text, if (dark) .27f else .10f)
    /** Colours a route from slow, 0, to fast, 4. */
    fun ramp(level: Int) = lerp(lerp(bg, text, .42f), accent, level / 4f)
    companion object {
        val INK = Color(0xFF0C0C0B)
        private fun on(c: Color) = if (contrast(c, INK) >= contrast(c, Color.White)) INK else Color.White
    }
}

fun accentOf(prefs: Prefs, key: String, dark: Boolean) =
    if (key == "custom") Color.hsv(prefs.hue % 360f, prefs.tone / 100f, 1f) else (ACCENTS.firstOrNull { it.key == key } ?: ACCENTS[0]).let { if (dark) it.dark else it.light }

/** Three backgrounds, each with a dark and a light side. */
fun palette(prefs: Prefs, dark: Boolean, background: String = prefs.background): Palette {
    val (bg, card, raised) = if (dark) when (background) {
        "carbon" -> Triple(Color(0xFF101011), Color(0xFF19191B), Color(0xFF27272A))
        "ink" -> Triple(Color(0xFF05080F), Color(0xFF0D131E), Color(0xFF1A2230))
        else -> Triple(Color.Black, Color(0xFF0D0D0C), Color(0xFF1C1C1B))
    } else when (background) {
        "carbon" -> Triple(Color(0xFFF5F3EE), Color(0xFFFDFCFA), Color(0xFFEAE7E0))
        "ink" -> Triple(Color(0xFFEFF3F9), Color(0xFFFBFCFE), Color(0xFFE1E8F2))
        else -> Triple(Color.White, Color(0xFFF7F7F5), Color(0xFFE9E9E6))
    }
    val accent = readable(accentOf(prefs, prefs.accent, dark), bg)
    return if (dark) Palette(true, bg, card, raised, Color.White.copy(alpha = .09f), Color(0xFFF4F3F0), Color(0xFFA5A49F), Color(0xFF83827D), accent, Color(0xFF5CD6A0), Color(0xFFE8B85A), Color(0xFFFF3049))
    else Palette(false, bg, card, raised, Palette.INK.copy(alpha = .11f), Palette.INK, Color(0xFF57564F), Color(0xFF6B6A64), accent, Color(0xFF12875A), Color(0xFF9A6A05), Color(0xFFD3122C))
}
fun backgroundName(key: String, dark: Boolean) = when (key) {
    "carbon" -> if (dark) "Carbon" else "Paper"
    "ink" -> if (dark) "Ink" else "Mist"
    else -> if (dark) "Black" else "White"
}

val BARLOW = FontFamily(Font(R.font.barlow_500, FontWeight.Medium), Font(R.font.barlow_600, FontWeight.SemiBold))
val BEBAS = FontFamily(Font(R.font.bebas, FontWeight.Normal))

private val LocalPalette = staticCompositionLocalOf<Palette> { error("No theme") }
private val LocalPrefs = staticCompositionLocalOf<Prefs> { error("No theme") }
val LocalHaptics = staticCompositionLocalOf<Haptics> { error("No theme") }
/** The phone's own "remove animations" setting. */
val LocalStill = staticCompositionLocalOf { false }

/** Short names for what nearly every composable needs. */
object V {
    val c: Palette @Composable get() = LocalPalette.current
    val prefs: Prefs @Composable get() = LocalPrefs.current
    val engine: Engine @Composable get() = LocalContext.current.velox.engine
    val haptics: Haptics @Composable get() = LocalHaptics.current
    val calm: Boolean @Composable get() = prefs.calm || LocalStill.current
    val corner: Dp @Composable get() = prefs.corner.dp
    val card: RoundedCornerShape @Composable get() = RoundedCornerShape(corner)
    /** For things inside a card, a little tighter than the card. */
    val inner: RoundedCornerShape @Composable get() = RoundedCornerShape(corner * .72f)
}

@Composable
fun Prefs.isDark() = when (theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }

@Composable
fun VeloxTheme(prefs: Prefs, haptics: Haptics, still: Boolean, content: @Composable () -> Unit) {
    val dark = prefs.isDark()
    val colors = remember(dark, prefs.background, prefs.accent, prefs.hue, prefs.tone) { palette(prefs, dark) }
    val base = LocalDensity.current
    val text = when (prefs.textSize) { "small" -> .9f; "large" -> 1.15f; "larger" -> 1.3f; else -> 1f }
    CompositionLocalProvider(
        LocalPalette provides colors, LocalPrefs provides prefs, LocalHaptics provides haptics, LocalStill provides still,
        LocalDensity provides Density(base.density * prefs.scale / 100f, base.fontScale * text),
        content = content,
    )
}
