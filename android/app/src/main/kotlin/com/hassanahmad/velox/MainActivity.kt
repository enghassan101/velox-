package com.hassanahmad.velox

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.NotificationManager
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.location.GnssStatus
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Rational
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The satellites in view, for the GPS sheet. */
class Sky(private val activity: MainActivity) {
    var seen by mutableIntStateOf(0); private set
    var used by mutableIntStateOf(0); private set
    var signal by mutableFloatStateOf(0f); private set
    var systems by mutableStateOf(""); private set
    var bars by mutableStateOf<List<Pair<Float, Boolean>>>(emptyList()); private set
    private var listener: GnssStatus.Callback? = null

    fun watch() {
        if (listener != null || !activity.precise) return
        val l = object : GnssStatus.Callback() {
            override fun onSatelliteStatusChanged(s: GnssStatus) {
                val all = List(s.satelliteCount) { Triple(s.getCn0DbHz(it), s.usedInFix(it), s.getConstellationType(it)) }
                val fixed = all.filter { it.second }
                seen = all.size
                used = fixed.size
                signal = if (fixed.isEmpty()) 0f else fixed.map { it.first }.average().toFloat()
                systems = fixed.groupBy { NAMES[it.third] ?: "Other" }.map { "${it.key} ${it.value.size}" }.joinToString(" · ")
                bars = all.sortedByDescending { it.first }.take(40).map { it.first to it.second }
            }
            override fun onStopped() { seen = 0; bars = emptyList(); systems = "" }
        }
        try { activity.locations.registerGnssStatusCallback(l, Handler(Looper.getMainLooper())); listener = l } catch (e: SecurityException) { }
    }
    fun rest() { listener?.let(activity.locations::unregisterGnssStatusCallback); listener = null }
    private companion object { val NAMES = mapOf(1 to "GPS", 2 to "SBAS", 3 to "GLONASS", 4 to "QZSS", 5 to "BeiDou", 6 to "Galileo", 7 to "NavIC") }
}

class MainActivity : ComponentActivity(), Phone {
    private val prefs get() = velox.prefs
    private val engine get() = velox.engine
    val locations by lazy { getSystemService(LOCATION_SERVICE) as LocationManager }
    private val notifications by lazy { getSystemService(NOTIFICATION_SERVICE) as NotificationManager }
    private val sky = Sky(this)
    private val ui = Ui()

    private var pendingFile: String? = null
    private val saveFile = registerForActivityResult(CreateDocument("application/gpx+xml")) { uri ->
        val text = pendingFile
        pendingFile = null
        if (uri != null && text != null) try {
            contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }
            toast("Trip exported")
        } catch (e: IOException) { toast("Could not save the file") } catch (e: RuntimeException) { toast("Could not save the file") }
    }
    private val askLocation = registerForActivityResult(RequestMultiplePermissions()) {
        getPreferences(MODE_PRIVATE).edit().putBoolean("asked-notifications", true).apply()
        if (precise) start() else engine.blocked()
    }
    private val askNotifications = registerForActivityResult(RequestMultiplePermissions()) { pinChanged() }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.navigationBarColor = Color.TRANSPARENT
        window.statusBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)

        if (Build.VERSION.SDK_INT >= 30) window.decorView.setOnApplyWindowInsetsListener { v, insets ->
            if (insets.isVisible(WindowInsets.Type.statusBars())) checkBars()
            v.onApplyWindowInsets(insets)
        }
        // Before the first frame, so the window opens without a status bar. The line above created the view this needs.
        window.decorView.let { applyBars() }

        // Trips from the web version come over before the first screen shows
        val import = WebImport(velox) { ok ->
            engine.refreshTrips()
            if (!ok) engine.note = Note("Your older trips are not here yet. Velox tries again next time you open it.")
            ui.ready = true
        }
        if (import.needed) import.start(this) else ui.ready = true
        holdFirstFrame()

        engine.onSaved = { ui.open(it) }
        val still = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        val haptics = Haptics(window.decorView, prefs)
        setContent {
            VeloxTheme(prefs, haptics, still) { VeloxApp(ui, this, sky) }
        }
    }

    /** Keeps the launch screen up until the settings and trips are in. */
    private fun holdFirstFrame() {
        val view = findViewById<View>(android.R.id.content)
        val limit = SystemClock.uptimeMillis() + 5000
        view.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if ((!ui.ready || engine.trips == null) && SystemClock.uptimeMillis() < limit) { view.postInvalidateDelayed(16); return false }
                view.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
        if (Build.VERSION.SDK_INT >= 31) splashScreen.setOnExitAnimationListener { it.remove() }
    }

    /* ── Window: called whenever the matching state changes ── */

    private var lightBars = false
    /** Bars and launch screen match the theme in use. */
    fun themed(p: Palette) {
        window.setBackgroundDrawable(ColorDrawable(p.bg.toArgb()))
        lightBars = !p.dark
        applyBars()
        if (Build.VERSION.SDK_INT >= 31) splashScreen.setSplashScreenTheme(when (prefs.theme) { "light" -> R.style.Velox_Light; "dark" -> R.style.Velox_Dark; else -> R.style.Velox })
    }
    /** Hides the status bar. The navigation bar stays, or going home would take two swipes; only HUD hides it too. */
    private fun applyBars() {
        val hud = ui.hud
        if (Build.VERSION.SDK_INT >= 30) {
            val c = window.insetsController ?: return
            c.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsets.Type.statusBars())
            if (hud) c.hide(WindowInsets.Type.navigationBars()) else c.show(WindowInsets.Type.navigationBars())
            val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            c.setSystemBarsAppearance(if (lightBars && !hud) light else 0, light)
        } else @Suppress("DEPRECATION") {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                (if (hud) View.SYSTEM_UI_FLAG_HIDE_NAVIGATION else 0) or (if (lightBars && !hud) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0) or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }
    override fun onWindowFocusChanged(focus: Boolean) { super.onWindowFocusChanged(focus); if (focus) { hideTries = 0; applyBars(); checkBars() } }
    /** Android can lose the request to hide the bar while a window opens. Look at what is really there and ask again. */
    private var hideTries = 0
    private val hideAgain = Runnable {
        if (Build.VERSION.SDK_INT >= 30 && hasWindowFocus() && hideTries < 6 && window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.statusBars()) == true) {
            hideTries++
            // Asking twice for the same thing does nothing, so take the request back first
            window.insetsController?.show(WindowInsets.Type.statusBars())
            window.decorView.postDelayed({ applyBars(); checkBars() }, 60)
        }
    }
    private fun checkBars() { window.decorView.removeCallbacks(hideAgain); window.decorView.postDelayed(hideAgain, 350) }
    /** Full brightness for the windshield, and one fixed direction, since a phone lying flat can't tell. */
    fun hudChanged(on: Boolean) {
        window.attributes = window.attributes.apply { screenBrightness = if (on) 1f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        requestedOrientation = if (on) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        applyBars()
    }
    fun keepAwake(on: Boolean) { if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    /** Screen readers explore by touch, so nothing may slide away from under them. */
    val screenReader get() = (getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager).isTouchExplorationEnabled

    /* ── Recording ── */

    val precise get() = checkSelfPermission(ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun start() {
        if (engine.tracking) return
        if (!engine.locationOn) { engine.note = Note("Turn on location, then tap Start."); openLocation(); return }
        if (LocationManager.GPS_PROVIDER !in locations.allProviders) { engine.note = Note("This phone has no GPS.", true); return }
        if (!precise) {
            askLocation.launch(listOfNotNull(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION, if (Build.VERSION.SDK_INT >= 33) POST_NOTIFICATIONS else null).toTypedArray())
            return
        }
        ui.haptics?.start()
        engine.start()
        // Recording works without notifications, so ask a single time
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !getPreferences(MODE_PRIVATE).getBoolean("asked-notifications", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("asked-notifications", true).apply()
            askNotifications.launch(arrayOf(POST_NOTIFICATIONS))
        }
    }
    fun export(meta: TripMeta, points: List<Pt>) {
        pendingFile = TripStore.gpx(meta, points)
        try { saveFile.launch("velox-" + SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date(meta.start)) + ".gpx") }
        catch (e: RuntimeException) { toast("No app can save files on this phone") }
    }

    /* ── Speed outside the app ── */

    override fun pinState(mode: String) = when {
        mode == "float" -> if (Settings.canDrawOverlays(this)) "ok" else if (packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) "pip" else "ask"
        Build.VERSION.SDK_INT < 36 -> "unsupported"
        else -> if (notifications.areNotificationsEnabled() && notifications.canPostPromotedNotifications()) "ok" else "ask"
    }
    override fun askPin(mode: String) {
        val app = Uri.parse("package:$packageName")
        val ask = if (mode == "float") Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app)
            else Intent(if (notifications.areNotificationsEnabled() && Build.VERSION.SDK_INT >= 36) Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS else Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        try { startActivity(ask) } catch (e: RuntimeException) { openAppInfo() }
    }
    /** Without the overlay permission, Float is a picture in picture window. */
    private val wantPip get() = engine.tracking && prefs.pin == "float" && pinState("float") == "pip"
    override fun pinChanged() {
        try { setPictureInPictureParams(pipParams()) } catch (e: RuntimeException) { }
        TripService.refreshPin()
    }
    private fun pipParams() = PictureInPictureParams.Builder().setAspectRatio(Rational(2, 1)).apply {
        if (Build.VERSION.SDK_INT >= 31) { setAutoEnterEnabled(wantPip); setSeamlessResizeEnabled(false) }
    }.build()
    private fun enterPip() = try { enterPictureInPictureMode(pipParams()) } catch (e: RuntimeException) { false }
    override fun onUserLeaveHint() { super.onUserLeaveHint(); if (Build.VERSION.SDK_INT < 31 && wantPip) enterPip() } // newer versions enter on their own
    override fun onPictureInPictureModeChanged(on: Boolean, config: Configuration) { super.onPictureInPictureModeChanged(on, config); ui.small = on; if (!on) pinChanged() }
    /** Back on the drive screen leaves the app running. */
    fun leave() { if (!(wantPip && enterPip())) moveTaskToBack(true) }

    /* ── Phone settings ── */

    override fun openAppInfo() = open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    override fun openLocation() = open(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    private fun open(intent: Intent) { try { startActivity(intent) } catch (e: RuntimeException) { toast("This phone has no such settings page") } }
    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    override fun onStart() { super.onStart(); engine.visible = true; ui.returns++; pinChanged() }
    override fun onStop() { engine.visible = false; sky.rest(); super.onStop() }
}
