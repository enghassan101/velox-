package com.hassanahmad.velox;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableString;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.TextView;

/** A tiny speed readout over other apps. Drag it anywhere, tap it to open Velox. */
final class SpeedPill {
    private final TextView view;
    private final WindowManager wm;
    private final WindowManager.LayoutParams at;
    private float downX, downY;
    private int fromX, fromY;
    private boolean dragged;

    /** Returns null if the phone refuses the window. */
    static SpeedPill show(Context c) {
        SpeedPill p = new SpeedPill(c);
        try { p.wm.addView(p.view, p.at); return p; } catch (RuntimeException e) { return null; }
    }

    private SpeedPill(Context c) {
        float d = c.getResources().getDisplayMetrics().density;
        wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        SharedPreferences saved = c.getSharedPreferences("pill", Context.MODE_PRIVATE);
        view = new TextView(c);
        view.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        view.setTextSize(17);
        view.setIncludeFontPadding(false);
        view.setGravity(Gravity.CENTER);
        view.setMinWidth(Math.round(64 * d));
        view.setPadding(Math.round(12 * d), Math.round(6 * d), Math.round(12 * d), Math.round(6 * d));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0xF2000000);
        shape.setCornerRadius(100 * d);
        shape.setStroke(Math.max(1, Math.round(d)), 0x40FFFFFF);
        view.setBackground(shape);
        at = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        at.setTitle("Velox speed");
        // Starts centred just below the camera and status bar
        at.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        at.x = saved.getInt("x", 0);
        at.y = saved.getInt("y", Math.round(4 * d));
        int slop = ViewConfiguration.get(c).getScaledTouchSlop();
        view.setOnClickListener(v -> c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        view.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX(); downY = e.getRawY(); fromX = at.x; fromY = at.y; dragged = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (!dragged && Math.hypot(dx, dy) < slop) break;
                    dragged = true;
                    // Stay on screen, so the pill can always be grabbed again
                    int w = c.getResources().getDisplayMetrics().widthPixels, h = c.getResources().getDisplayMetrics().heightPixels;
                    int side = Math.max(0, (w - v.getWidth()) / 2);
                    at.x = Math.max(-side, Math.min(side, fromX + Math.round(dx)));
                    at.y = Math.max(0, Math.min(Math.max(0, h - v.getHeight()), fromY + Math.round(dy)));
                    wm.updateViewLayout(v, at);
                    break;
                case MotionEvent.ACTION_UP:
                    if (dragged) saved.edit().putInt("x", at.x).putInt("y", at.y).apply(); else v.performClick();
                    break;
                default:
            }
            return true;
        });
    }

    void set(String speed, String unit, boolean over) {
        SpannableString s = new SpannableString(speed + " " + unit);
        s.setSpan(new RelativeSizeSpan(0.65f), speed.length(), s.length(), 0);
        view.setText(s);
        view.setContentDescription("Velox speed " + s);
        view.setTextColor(over ? 0xFFFF5A6E : Color.WHITE);
    }
    void hide() { try { wm.removeView(view); } catch (RuntimeException ignored) { } }
}
