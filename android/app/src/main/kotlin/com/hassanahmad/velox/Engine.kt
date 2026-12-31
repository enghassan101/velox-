package com.hassanahmad.velox

import android.app.Application
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

class App : Application() {
    lateinit var prefs: Prefs; private set
    lateinit var store: TripStore; private set
    lateinit var engine: Engine; private set
    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        store = TripStore(File(filesDir, "trips"))
        engine = Engine(this)
    }
}
val Context.velox get() = applicationContext as App

enum class Gps { OFF, SEARCH, WEAK, LOCK, ERROR }
data class Status(val gps: Gps, val text: String)
data class Note(val text: String, val error: Boolean = false)
/** What the drive screen shows of the trip, renewed with each fix. */
data class Live(val start: Long = 0, val speed: Double = 0.0, val dist: Double = 0.0, val max: Double = 0.0, val moving: Double = 0.0, val heading: Double? = null,
    /** False while there is no recent position, so the speed is anyone's guess. */
    val known: Boolean = false)
class Seen(val fix: Fix, val at: Long)

/** Follows the trip in progress and looks after the saved ones. Lives as long as the app, with or without a screen. */
class Engine(private val app: App) {
    private val main = Handler(Looper.getMainLooper())
    private val disk = Executors.newSingleThreadExecutor() // one thread, so file work happens in order
    val log = TripLog(File(app.filesDir, "trip.log"))

    var tracking by mutableStateOf(false); private set
    var live by mutableStateOf(Live()); private set
    var status by mutableStateOf(Status(Gps.OFF, "GPS off")); private set
    var note by mutableStateOf(Note(""))
    var last by mutableStateOf<Seen?>(null); private set
    var fixes by mutableIntStateOf(0); private set
    var gap = 0.0; private set
    var source = "—"; private set
    /** Saved trips, newest first. Null while they load. */
    var trips by mutableStateOf<List<TripMeta>?>(null); private set
    /** Counts up when a trip gets its first good position. */
    var locks by mutableIntStateOf(0); private set
    var onSaved: ((TripMeta) -> Unit)? = null
    /** True while Velox is on screen. */
    var visible = false
        set(value) { field = value; TripService.refreshPin() }

    private var trip = Trip(0)
    private var locked = false
    private var alert = SpeedAlert()
    private val lost = Runnable(::onLost)
    private val stale = Runnable(::onStale)

    /** The speed as text, for everywhere it is shown outside the dial. */
    val speed get() = if (live.known) app.prefs.unit.speed(live.speed) else NO_SPEED
    val over get() = live.known && app.prefs.unit.over(live.speed, app.prefs.limit.toDouble())

    init {
        disk.execute {
            // A trip cut short by a crash or a closed app
            val saved = try { log.read()?.let { app.store.finish(it, it.lastT) } } catch (e: IOException) { null }
            log.clear()
            val list = app.store.list()
            main.post {
                trips = list
                if (saved != null && !tracking) note = Note("Your last trip was cut short. It is saved in Trips.")
            }
        }
    }
    private fun reload() { val list = app.store.list(); main.post { trips = list } }
    fun refreshTrips() = disk.execute(::reload)
    fun rename(m: TripMeta, name: String) = disk.execute { try { app.store.save(m.copy(name = name)) } catch (e: IOException) { }; reload() }
    fun delete(m: TripMeta) = disk.execute { app.store.delete(m.id); reload() }
    fun route(m: TripMeta, then: (List<Pt>) -> Unit) = disk.execute { val p = app.store.points(m.id); main.post { then(p) } }

    val locationOn get() = (app.getSystemService(Context.LOCATION_SERVICE) as LocationManager).let {
        if (android.os.Build.VERSION.SDK_INT >= 28) it.isLocationEnabled else it.isProviderEnabled(LocationManager.GPS_PROVIDER)
    }

    /** Needs the precise location permission. */
    fun start() {
        if (tracking) return
        val now = System.currentTimeMillis()
        trip = Trip(now)
        live = Live(now)
        last = null; fixes = 0; gap = 0.0; locked = false; alert = SpeedAlert(); source = trip.source
        tracking = true
        status = Status(Gps.SEARCH, "Searching")
        note = Note("")
        waitForFix()
        disk.execute {
            val ok = try { log.begin(now); true } catch (e: IOException) { false }
            main.post {
                if (!tracking || trip.start != now) return@post
                if (!ok) fail("Storage is full. The trip could not start.")
                else try { app.startForegroundService(Intent(app, TripService::class.java)) }
                catch (e: RuntimeException) { fail("Android did not let the trip start. Try again.") }
            }
        }
    }
    /** Ends a trip that could not begin. */
    fun fail(text: String) { stop(); status = Status(Gps.ERROR, "Blocked"); note = Note(text, true) }
    fun blocked() { status = Status(Gps.ERROR, "Blocked"); note = Note("Allow precise location for Velox in Android settings.", true) }

    fun stop() {
        if (!tracking) return
        tracking = false
        main.removeCallbacks(lost)
        main.removeCallbacks(stale)
        app.stopService(Intent(app, TripService::class.java))
        live = live.copy(speed = 0.0, heading = null)
        status = Status(Gps.OFF, "GPS off")
        val done = trip
        val end = System.currentTimeMillis()
        disk.execute {
            var failed = false
            val meta = try { app.store.finish(done, end) } catch (e: IOException) { failed = true; null }
            if (!failed) log.clear() // otherwise the next launch tries again
            val list = app.store.list()
            main.post {
                trips = list
                if (tracking) return@post
                if (failed) note = Note("This trip could not be saved. Storage may be full.", true)
                else if (meta != null) onSaved?.invoke(meta)
                else if (!note.error) note = Note("Trip stopped. Too short to save.")
            }
        }
    }

    fun onFix(f: Fix) {
        if (!tracking) return
        val state = trip.add(f)
        if (state == FixState.BAD) return
        val now = System.currentTimeMillis()
        val good = state == FixState.GOOD
        last?.let { val d = (now - it.at).toDouble(); if (d < 10000) gap = if (gap > 0) gap * 0.7 + d * 0.3 else d }
        last = Seen(f, now)
        fixes++
        source = trip.source
        if (f.acc != null) status = Status(if (good && f.acc < 33) Gps.LOCK else Gps.WEAK, (if (good) "GPS ±" else "Weak ±") + Math.round(f.acc) + " m")
        note = Note(if (good) "" else VAGUE)
        // Too vague for speed or distance. The stale timer keeps running, so an old speed clears.
        if (!good) { live = live.copy(heading = null); return }
        if (!locked) { locked = true; locks++ }
        waitForFix()
        live = Live(trip.start, trip.speed, trip.dist, trip.max, trip.moving, f.bearing?.takeIf { trip.speed > 0.5 }, true)
        // From here and not from the screen, so it also reaches you in another app
        if (alert.passes(trip.speed, app.prefs.limit.toDouble(), app.prefs.unit) && app.prefs.haptics) Haptics.warn(app)
    }
    private fun waitForFix() {
        main.removeCallbacks(lost); main.postDelayed(lost, LOST_MS)
        main.removeCallbacks(stale); main.postDelayed(stale, STALE_MS)
    }

    /** No good fix for some seconds, as in a tunnel: say so instead of showing an old speed. */
    private fun onLost() {
        if (!tracking) return
        live = live.copy(heading = null, known = false)
        val seen = last
        // Vague fixes still arriving have their own status
        if (seen != null && System.currentTimeMillis() - seen.at >= LOST_MS - 500) status = Status(Gps.SEARCH, "No signal")
        TripService.refreshPin()
    }

    /** No fix for a while: the trip carries on from a standstill. */
    private fun onStale() {
        if (!tracking) return
        trip.speed = 0.0
        trip.raw = 0.0
        live = live.copy(speed = 0.0, heading = null, known = false)
        val seen = last
        if (seen == null) note = Note("Still looking for satellites…")
        else if (System.currentTimeMillis() - seen.at < STALE_MS) {
            // Vague fixes still arriving means a weak signal, not a lost one
            status = Status(Gps.WEAK, "Weak signal")
            note = Note(VAGUE)
        } else {
            status = Status(Gps.SEARCH, "No signal")
            note = Note("Waiting for a fresh GPS fix…")
        }
        main.postDelayed(stale, STALE_MS) // look again in case things change
    }
    private companion object { const val VAGUE = "GPS is too vague to measure speed. Open sky helps." }
}
