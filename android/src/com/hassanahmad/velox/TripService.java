package com.hassanahmad.velox;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/**
 * Records GPS while a trip runs, also with the screen off. Every fix goes to a log file at once,
 * so a trip survives the app being killed. Log: the start time on line one, then one JSON array per
 * fix: [time ms, lat, lon, accuracy, speed, altitude, bearing], with null for what is missing.
 */
public final class TripService extends Service implements LocationListener {
    static volatile boolean running;
    /** Called on the main thread after each fix while the app is on screen. */
    static volatile Runnable onFix;
    private static final Object LOCK = new Object();
    private static final ArrayList<String> fixes = new ArrayList<>();
    private static long start;
    private static boolean loaded;
    private LocationManager locations;
    private FileOutputStream log;

    // Pinned speed. The page sets how to show it; the service keeps it current while Velox is not on screen.
    private static final String DISMISSED = "dismissed";
    private static TripService self;
    private static String pinMode = "off", pinUnit = "km/h";
    private static double perMs = 3.6, limitMs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable stale = () -> { speedMs = -1; updatePin(); };
    private double speedMs = -1; // below zero: no current fix
    private boolean dismissed;
    private String posted = "";
    private SpeedPill pill;

    static void setPin(String mode, String unit, double unitPerMs, double limit) {
        pinMode = mode; pinUnit = unit; perMs = unitPerMs; limitMs = limit;
        refreshPin();
    }
    /** Call on the main thread when the settings or the app's visibility change. */
    static void refreshPin() { if (self != null) self.updatePin(); }

    private void updatePin() {
        if (!running) return;
        String speed = speedMs < 0 ? "--" : String.valueOf(Math.round(speedMs * perMs));
        boolean over = limitMs > 0 && speedMs > limitMs;
        boolean screenOn = ((PowerManager) getSystemService(POWER_SERVICE)).isInteractive();
        if (pinMode.equals("float") && onFix == null && android.provider.Settings.canDrawOverlays(this)) {
            if (pill == null) pill = SpeedPill.show(this);
            if (pill != null && screenOn) pill.set(speed, pinUnit, over);
        } else hidePill();
        String text = pinMode.equals("chip") ? speed : "";
        // Nobody sees the chip while the screen is off, and a swiped away notification stays away
        if (text.equals(posted) || dismissed || !(screenOn || text.isEmpty())) return;
        posted = text;
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(1, notification(text));
    }
    private void hidePill() { if (pill != null) { pill.hide(); pill = null; } }

    /** With a speed, Android 16 and later lift it into the status bar as a live chip. */
    private Notification notification(String speed) {
        Notification.Builder b = new Notification.Builder(this, "trip")
            .setSmallIcon(R.drawable.ic_trip)
            .setContentTitle(speed.isEmpty() ? "Recording your trip" : speed + " " + pinUnit)
            .setContentText(speed.isEmpty() ? "Tap to open Velox" : "Recording your trip")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setDeleteIntent(PendingIntent.getService(this, 1, new Intent(this, TripService.class).setAction(DISMISSED), PendingIntent.FLAG_IMMUTABLE))
            .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        if (Build.VERSION.SDK_INT >= 36 && !speed.isEmpty()) {
            b.setShortCriticalText(speed);
            Bundle live = new Bundle();
            live.putBoolean("android.requestPromotedOngoing", true); // the setter only exists from 16 QPR1 on
            b.addExtras(live);
        }
        return b.build();
    }

    private static File file(Context c) { return new File(c.getFilesDir(), "trip.log"); }

    /** Starts a new, empty log. */
    static void begin(Context c, long startMs) throws IOException {
        synchronized (LOCK) {
            fixes.clear();
            start = startMs;
            loaded = true;
            try (FileOutputStream out = new FileOutputStream(file(c))) {
                out.write((startMs + "\n").getBytes(StandardCharsets.UTF_8));
            }
        }
    }
    static void clear(Context c) {
        synchronized (LOCK) {
            fixes.clear();
            start = 0;
            loaded = true;
            file(c).delete();
        }
    }
    /** Reads back the log of a trip that an earlier process left behind. */
    private static void load(Context c) {
        if (loaded) return;
        loaded = true;
        if (!file(c).exists()) return;
        try (BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(file(c)), StandardCharsets.UTF_8))) {
            String line = in.readLine();
            start = line == null ? 0 : Long.parseLong(line);
            // The last line can be cut short if the phone died while writing it
            while ((line = in.readLine()) != null) if (line.startsWith("[") && line.endsWith("]")) fixes.add(line);
        } catch (IOException | NumberFormatException e) { start = 0; fixes.clear(); }
    }
    static long startTime(Context c) {
        synchronized (LOCK) { load(c); return start; }
    }
    /** Up to 2000 fixes from an index on, as a JSON array. */
    static String from(Context c, int index) {
        synchronized (LOCK) {
            load(c);
            StringBuilder out = new StringBuilder("[");
            for (int i = Math.max(0, index), end = Math.min(fixes.size(), i + 2000); i < end; i++) {
                if (out.length() > 1) out.append(',');
                out.append(fixes.get(i));
            }
            return out.append(']').toString();
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent != null && DISMISSED.equals(intent.getAction())) {
            dismissed = true;
            if (!running) stopSelf();
            return START_NOT_STICKY;
        }
        if (running) return START_NOT_STICKY;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel("trip", "Trip recording", NotificationManager.IMPORTANCE_LOW));
        Notification n = notification("");
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            else startForeground(1, n);
            log = new FileOutputStream(file(this), true);
            locations = (LocationManager) getSystemService(LOCATION_SERVICE);
            locations.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this, Looper.getMainLooper());
            running = true;
            self = this;
            updatePin();
        } catch (IOException | RuntimeException e) { stopSelf(); }
        return START_NOT_STICKY;
    }

    @Override public void onLocationChanged(Location l) {
        String fix = "[" + l.getTime() + "," + l.getLatitude() + "," + l.getLongitude()
            + "," + (l.hasAccuracy() ? num(l.getAccuracy()) : "null")
            + "," + (l.hasSpeed() ? num(l.getSpeed()) : "null")
            + "," + (l.hasAltitude() ? num(l.getAltitude()) : "null")
            + "," + (l.hasBearing() ? num(l.getBearing()) : "null") + "]";
        synchronized (LOCK) { fixes.add(fix); }
        try { log.write((fix + "\n").getBytes(StandardCharsets.UTF_8)); } catch (IOException ignored) { }
        // Same rules as the page: vague fixes don't count, and a loose one can't fake a slow crawl
        float acc = l.hasAccuracy() ? l.getAccuracy() : 0;
        if (acc <= 35 && l.hasSpeed()) {
            double v = l.getSpeed();
            speedMs = v < 0.5 || (acc > 20 && v < 2.5) ? 0 : v;
            main.removeCallbacks(stale);
            main.postDelayed(stale, 15000);
        }
        updatePin();
        Runnable r = onFix;
        if (r != null) r.run();
    }
    private static String num(double v) {
        return Double.isNaN(v) || Double.isInfinite(v) ? "null" : String.valueOf(Math.round(v * 100) / 100.0);
    }
    // Abstract before Android 11, so older phones need them
    @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
    @Override public void onProviderEnabled(String provider) { }
    @Override public void onProviderDisabled(String provider) { }

    @Override public void onDestroy() {
        running = false;
        self = null;
        main.removeCallbacks(stale);
        hidePill();
        if (locations != null) locations.removeUpdates(this);
        try { if (log != null) log.close(); } catch (IOException ignored) { }
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
