package com.hassanahmad.velox

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import java.io.FileOutputStream
import java.io.IOException

/** Keeps GPS running while a trip records, also with the screen off, and shows the speed outside the app. */
class TripService : Service(), LocationListener {
    private val engine get() = velox.engine
    private val prefs get() = velox.prefs
    private var log: FileOutputStream? = null
    private var pill: SpeedPill? = null
    private var posted = ""
    private var dismissed = false

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int): Int {
        if (intent?.action == DISMISSED) {
            dismissed = true
            if (self == null) stopSelf()
            return START_NOT_STICKY
        }
        if (self != null) return START_NOT_STICKY
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("trip", "Trip recording", NotificationManager.IMPORTANCE_LOW))
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, notification("", ""), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            else startForeground(1, notification("", ""))
            log = engine.log.writer()
            (getSystemService(LOCATION_SERVICE) as LocationManager).requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0f, this, Looper.getMainLooper())
            self = this
            updatePin()
        } catch (e: IOException) { engine.fail("Storage is full. The trip could not start."); stopSelf() }
        catch (e: SecurityException) { engine.fail("Allow precise location for Velox in Android settings."); stopSelf() }
        catch (e: RuntimeException) { engine.fail("This phone's GPS could not start."); stopSelf() }
        return START_NOT_STICKY
    }

    override fun onLocationChanged(l: Location) {
        fun num(has: Boolean, v: Double) = if (has && v.isFinite()) Math.round(v * 100) / 100.0 else null
        val fix = Fix(l.time, l.latitude, l.longitude, num(l.hasAccuracy(), l.accuracy.toDouble()), num(l.hasSpeed(), l.speed.toDouble()),
            num(l.hasAltitude(), l.altitude), num(l.hasBearing(), l.bearing.toDouble()), num(l.hasVerticalAccuracy(), l.verticalAccuracyMeters.toDouble()))
        try { log?.write("$fix\n".toByteArray()) } catch (e: IOException) { }
        engine.onFix(fix)
        updatePin()
    }

    private fun updatePin() {
        val speed = engine.speed
        val limit = if (engine.over) "over " + prefs.unit.speed(prefs.limit.toDouble()) else null
        val screenOn = (getSystemService(POWER_SERVICE) as PowerManager).isInteractive
        if (prefs.pin == "float" && !engine.visible && Settings.canDrawOverlays(this)) {
            if (pill == null) pill = SpeedPill.show(this)
            if (screenOn) pill?.set(speed, prefs.unit.label, limit)
        } else hidePill()
        val text = if (prefs.pin == "chip") speed else ""
        // Nobody sees the chip while the screen is off, and a swiped away notification stays away
        val title = if (text.isEmpty()) "" else listOfNotNull("$text ${prefs.unit.label}", limit).joinToString(", ")
        if (title == posted || dismissed || !(screenOn || text.isEmpty())) return
        posted = title
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(1, notification(text, title))
    }
    private fun hidePill() { pill?.hide(); pill = null }

    /** With a speed, Android 16 and later lift it into the status bar as a live chip. */
    private fun notification(speed: String, title: String): Notification {
        val b = Notification.Builder(this, "trip")
            .setSmallIcon(R.drawable.ic_trip)
            .setContentTitle(title.ifEmpty { "Recording your trip" })
            .setContentText(if (speed.isEmpty()) "Tap to open Velox" else "Recording your trip")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setDeleteIntent(PendingIntent.getService(this, 1, Intent(this, TripService::class.java).setAction(DISMISSED), PendingIntent.FLAG_IMMUTABLE))
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        if (Build.VERSION.SDK_INT >= 36 && speed.isNotEmpty()) {
            b.setShortCriticalText(speed)
            b.addExtras(Bundle().apply { putBoolean("android.requestPromotedOngoing", true) }) // the setter only exists from 16 QPR1 on
        }
        return b.build()
    }

    // Abstract before Android 11, so older phones need them
    @Deprecated("Deprecated in Java") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    override fun onDestroy() {
        self = null
        hidePill()
        (getSystemService(LOCATION_SERVICE) as LocationManager).removeUpdates(this)
        try { log?.close() } catch (e: IOException) { }
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val DISMISSED = "dismissed"
        private var self: TripService? = null
        /** Call on the main thread when the settings or the app's visibility change. */
        fun refreshPin() { self?.updatePin() }
    }
}
