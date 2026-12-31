package com.hassanahmad.velox

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibrationEffect.Composition
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants as H
import android.view.View

/** Named moments on the phone's haptic engine. Newer phones play their tuned primitives. */
class Haptics(private val view: View, private val prefs: Prefs) {
    private val sdk = Build.VERSION.SDK_INT
    private val vibrator = if (sdk >= 31) (view.context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else @Suppress("DEPRECATION") (view.context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
    private var lastAt = 0L

    fun tap() = feel(H.CLOCK_TICK)
    fun select() = feel(if (sdk >= 34) H.SEGMENT_TICK else H.CLOCK_TICK)
    fun toggle(on: Boolean) = feel(if (sdk >= 34) (if (on) H.TOGGLE_ON else H.TOGGLE_OFF) else if (on && sdk >= 30) H.CONFIRM else H.CLOCK_TICK)
    fun open() = feel(if (sdk >= 30) H.GESTURE_START else H.CLOCK_TICK)
    fun close() = feel(if (sdk >= 30) H.GESTURE_END else H.CLOCK_TICK)
    fun lock() = feel(if (sdk >= 30) H.CONFIRM else H.VIRTUAL_KEY)
    /** Light ticks as the hand passes a number or a slider moves. */
    fun detent(strength: Float = 0.5f) {
        val now = SystemClock.uptimeMillis()
        if (now - lastAt < 35) return // never smear ticks together
        lastAt = now
        if (!play(Composition.PRIMITIVE_TICK to strength * 0.7f)) feel(if (sdk >= 34) H.SEGMENT_FREQUENT_TICK else H.CLOCK_TICK)
    }
    fun start() { if (!play(Composition.PRIMITIVE_QUICK_RISE to 0.5f, Composition.PRIMITIVE_CLICK to 1f, gap = 40)) feel(if (sdk >= 30) H.CONFIRM else H.LONG_PRESS) }
    fun stop() { if (!play(Composition.PRIMITIVE_QUICK_FALL to 0.6f, thud to 1f, gap = 30)) feel(H.LONG_PRESS) }

    private val thud get() = if (sdk >= 31) Composition.PRIMITIVE_THUD else Composition.PRIMITIVE_CLICK
    private fun feel(constant: Int) { if (prefs.haptics) view.performHapticFeedback(constant) }
    /** False if this phone's motor can't play all of them. */
    private fun play(vararg parts: Pair<Int, Float>, gap: Int = 0): Boolean {
        if (!prefs.haptics) return true
        if (sdk < 30 || !vibrator.hasVibrator() || !vibrator.areAllPrimitivesSupported(*parts.map { it.first }.toIntArray())) return false
        val c = VibrationEffect.startComposition()
        parts.forEachIndexed { i, (primitive, strength) -> c.addPrimitive(primitive, strength.coerceIn(0.05f, 1f), if (i == 0) 0 else gap) }
        return try { vibrator.vibrate(c.compose()); true } catch (e: RuntimeException) { false }
    }

    companion object {
        /** The speed alert: two long buzzes to feel through a phone mount, also with another app in front or the phone on silent. */
        fun warn(context: Context) {
            val sdk = Build.VERSION.SDK_INT
            val vibrator = if (sdk >= 31) (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                else @Suppress("DEPRECATION") (context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
            val buzz = VibrationEffect.createWaveform(longArrayOf(0, 260, 140, 260), -1)
            try {
                if (sdk >= 33) vibrator.vibrate(buzz, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
                else @Suppress("DEPRECATION") vibrator.vibrate(buzz, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            } catch (e: RuntimeException) { }
        }
    }
}
