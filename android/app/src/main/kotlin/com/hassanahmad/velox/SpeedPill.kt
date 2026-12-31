package com.hassanahmad.velox

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.TextView
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/** A tiny speed readout over other apps. Drag it anywhere, tap it to open Velox. */
@SuppressLint("ClickableViewAccessibility")
class SpeedPill private constructor(c: Context) {
    private val wm = c.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val saved = c.getSharedPreferences("pill", Context.MODE_PRIVATE)
    private val d = c.resources.displayMetrics.density
    private fun px(dp: Int) = (dp * d).roundToInt()

    private val view = TextView(c).apply {
        typeface = c.resources.getFont(R.font.barlow_600)
        textSize = 18f
        includeFontPadding = false
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        minWidth = px(64)
        setPadding(px(12), px(6), px(12), px(6))
        background = GradientDrawable().apply {
            setColor(0xF2000000.toInt())
            cornerRadius = 100 * d
            setStroke(max(1, px(1)), 0x40FFFFFF)
        }
    }
    private val at = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
        LayoutParams.TYPE_APPLICATION_OVERLAY, LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
        title = "Velox speed"
        // Starts centred just below the camera and status bar
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        x = saved.getInt("x", 0)
        y = saved.getInt("y", px(4))
    }
    private var downX = 0f
    private var downY = 0f
    private var fromX = 0
    private var fromY = 0
    private var dragged = false

    init {
        val slop = ViewConfiguration.get(c).scaledTouchSlop
        view.setOnClickListener { c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        view.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; fromX = at.x; fromY = at.y; dragged = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (dragged || hypot(dx, dy) >= slop) {
                        dragged = true
                        // Stay on screen, so the pill can always be grabbed again
                        val screen = c.resources.displayMetrics
                        val side = max(0, (screen.widthPixels - v.width) / 2)
                        at.x = (fromX + dx.roundToInt()).coerceIn(-side, side)
                        at.y = (fromY + dy.roundToInt()).coerceIn(0, max(0, screen.heightPixels - v.height))
                        wm.updateViewLayout(v, at)
                    }
                }
                MotionEvent.ACTION_UP -> if (dragged) saved.edit().putInt("x", at.x).putInt("y", at.y).apply() else v.performClick()
            }
            true
        }
    }

    /** Above the speed alert the limit takes the place of the unit, in red. */
    fun set(speed: String, unit: String, limit: String?) {
        val s = SpannableString("$speed ${limit ?: unit}")
        s.setSpan(RelativeSizeSpan(0.65f), speed.length, s.length, 0)
        if (limit != null) s.setSpan(ForegroundColorSpan(0xFFFF5A6E.toInt()), speed.length, s.length, 0)
        view.text = s
        view.contentDescription = "Velox speed $s"
    }
    fun hide() { try { wm.removeView(view) } catch (e: RuntimeException) { } }

    companion object {
        /** Returns null if the phone refuses the window. */
        fun show(c: Context): SpeedPill? {
            val p = SpeedPill(c)
            return try { p.wm.addView(p.view, p.at); p } catch (e: RuntimeException) { null }
        }
    }
}
