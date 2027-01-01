package com.hassanahmad.velox

import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/* Speeds are in m/s, distances in km and times in ms unless a name says otherwise. */

/** Dial marks go up in even steps, as on a car. */
enum class SpeedUnit(
    val key: String, val label: String, val perMs: Double,
    val full: List<Int>, val city: List<Int>, val bike: List<Int>,
    val dist: String, val perKm: Double, val alt: String, val perM: Double, val step: Int, val first: Int,
) {
    KMH("kmh", "km/h", 3.6, steps(240, 20), steps(120, 10), steps(60, 5), "km", 1.0, "m", 1.0, 10, 60),
    MPH("mph", "mph", 2.23694, steps(160, 20), steps(80, 10), steps(40, 5), "mi", 0.621371, "ft", 3.28084, 5, 40),
    MS("ms", "m/s", 1.0, steps(70, 10), steps(35, 5), steps(16, 2), "km", 1.0, "m", 1.0, 2, 16);

    fun marks(range: String) = when (range) { "city" -> city; "bike" -> bike; else -> full }
    fun speed(ms: Double) = (ms * perMs).roundToLong().toString()
    /** Above the speed alert, by the whole numbers on screen: 80 is not over 80. */
    fun over(ms: Double, limit: Double) = limit > 0 && (ms * perMs).roundToLong() > (limit * perMs).roundToLong()
    fun distance(km: Double): String { val d = km * perKm; return String.format(Locale.US, if (d < 100) "%.2f" else "%.1f", d) }
    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } ?: KMH }
}

/** The nearest stop of a scale: [min] plus whole steps, and [max] itself, so the top is reachable when the step does not divide the range. */
fun scaleValue(raw: Float, min: Int, max: Int, step: Int): Int {
    val r = raw.coerceIn(min.toFloat(), max.toFloat())
    val on = (min + ((r - min) / step).roundToInt() * step).coerceAtMost(max)
    return if (max - r < abs(on - r)) max else on
}

private fun steps(top: Int, by: Int) = (0..top step by).toList()

/** Where a value sits on the dial, 0 to 1. */
fun dialFraction(v: Double, marks: List<Int>) = (v / marks.last()).coerceIn(0.0, 1.0)

class Fix(val t: Long, val lat: Double, val lon: Double, val acc: Double?, val speed: Double?, val alt: Double?, val bearing: Double?, val altAcc: Double? = null) {
    /** One line of the trip log. The same format as in Velox 4, so either version can recover a trip. */
    override fun toString() = "[$t,$lat,$lon,$acc,$speed,$alt,$bearing]"
    companion object {
        fun parse(line: String): Fix? {
            if (!line.startsWith("[") || !line.endsWith("]")) return null
            val p = line.substring(1, line.length - 1).split(",")
            if (p.size != 7) return null
            return try { Fix(p[0].toLong(), p[1].toDouble(), p[2].toDouble(), p[3].toDoubleOrNull(), p[4].toDoubleOrNull(), p[5].toDoubleOrNull(), p[6].toDoubleOrNull()) }
            catch (e: NumberFormatException) { null }
        }
    }
}

/** A stored route point: seconds from the start, position, speed and altitude. */
class Pt(val t: Double, val lat: Double, val lon: Double, val v: Double, val alt: Int?)

enum class FixState { BAD, WEAK, GOOD }

const val STALE_MS = 15000L
/** This long without a good fix, the speed on screen is no longer true. */
const val LOST_MS = 5000L
/** Stands in for a speed nobody knows. */
const val NO_SPEED = "--"
const val MAX_ACC = 35.0
const val MIN_TRIP_KM = 0.05

private fun round(v: Double, per: Double) = Math.round(v * per) / per

/** Pure bookkeeping: the same call handles live fixes and a trip being recovered. */
class Trip(val start: Long) {
    var dist = 0.0; private set
    var max = 0.0; private set
    var moving = 0.0; private set
    var speed = 0.0
    var raw = 0.0
    var source = "—"; private set
    var lastT = 0L; private set
    val points = ArrayList<Pt>()
    private var lat = Double.NaN
    private var lon = Double.NaN
    private var anchorT = 0L
    private var goodT = 0L

    fun add(f: Fix): FixState {
        if (f.t <= lastT || !f.lat.isFinite() || !f.lon.isFinite()) return FixState.BAD
        lastT = f.t
        val acc = f.acc
        if (acc != null && acc > MAX_ACC) return FixState.WEAK

        // Distance: count a step only once it is bigger than the position noise
        var segM = 0.0
        var dtS = 0.0
        var stepped = false
        if (!lat.isNaN()) {
            segM = haversine(lat, lon, f.lat, f.lon) * 1000
            if (segM > max(3.0, acc ?: 0.0) || ((f.speed ?: 0.0) > 0.8 && segM > 3)) {
                dtS = (f.t - anchorT) / 1000.0
                stepped = true
                if (segM / max(dtS, 1.0) < 90) dist += segM / 1000 else segM = 0.0 // ignore jumps over 324 km/h
            } else segM = 0.0
        } else stepped = true
        if (stepped) { lat = f.lat; lon = f.lon; anchorT = f.t }

        val sensor = f.speed != null && f.speed >= 0 && f.speed < 120
        var v = if (sensor) f.speed else if (dtS > 0) segM / dtS else 0.0
        source = if (sensor) "GPS Doppler" else "From distance"
        // Indoors a loose fix can report a few km/h while you stand still
        if (acc != null && acc > 20 && v < 2.5) v = 0.0
        if (v < 0.5) v = 0.0

        // Moving time. After a gap, such as a tunnel, the distance covered decides.
        val gap = if (goodT != 0L) f.t - goodT else 0L
        if (sensor && gap <= STALE_MS) { if (v > 0) moving += gap }
        else if (dtS > 0 && segM / dtS > 0.5) moving += dtS * 1000
        goodT = f.t

        // Top speed needs two fixes in a row, so a single glitch can't set it
        max = max(max, min(v, raw))
        val stopped = v == 0.0 && speed > 0
        raw = v
        speed = v
        if (stepped || stopped) points.add(Pt(max(0.0, round((f.t - start) / 1000.0, 10.0)), round(f.lat, 1e6), round(f.lon, 1e6), round(v, 10.0), f.alt?.let { Math.round(it).toInt() }))
        return FixState.GOOD
    }
}

/** Warns once each time the speed goes over the limit. Hovering around the limit is not a new time. */
class SpeedAlert {
    private var warned = false
    fun passes(ms: Double, limit: Double, unit: SpeedUnit): Boolean {
        if (unit.over(ms, limit)) { val first = !warned; warned = true; return first }
        if (ms < limit - 0.8 || limit <= 0) warned = false
        return false
    }
}

fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = Math.PI / 180
    val a = sin((lat2 - lat1) * r / 2).let { it * it } + cos(lat1 * r) * cos(lat2 * r) * sin((lon2 - lon1) * r / 2).let { it * it }
    return 6371 * 2 * atan2(sqrt(a), sqrt(1 - a))
}

/** Flat projection of a route into a w x h box. */
class Projection(points: List<Pt>, w: Double, h: Double, pad: Double) {
    private val top = points.maxOf { it.lat }
    private val left = points.minOf { it.lon }
    private val k: Double
    private val s: Double
    private val ox: Double
    private val oy: Double
    init {
        val bottom = points.minOf { it.lat }
        k = cos((bottom + top) / 2 * Math.PI / 180)
        val dx = (points.maxOf { it.lon } - left) * k
        val dy = top - bottom
        s = min((w - 2 * pad) / max(dx, 1e-4), (h - 2 * pad) / max(dy, 1e-4))
        ox = (w - dx * s) / 2
        oy = (h - dy * s) / 2
    }
    fun x(p: Pt) = ox + (p.lon - left) * k * s
    fun y(p: Pt) = oy + (top - p.lat) * s
    val pxPerM get() = s / 111320
}

fun <T> thin(points: List<T>, max: Int): List<T> {
    val step = ceil(points.size / max.toDouble()).toInt()
    return if (step <= 1) points else points.filterIndexed { i, _ -> i % step == 0 || i == points.size - 1 }
}

fun miniRoute(points: List<Pt>): String {
    val pr = Projection(points, 100.0, 100.0, 6.0)
    return thin(points, 60).joinToString(" ") { String.format(Locale.US, "%.1f,%.1f", pr.x(it), pr.y(it)) }
}

fun tripName(start: Long): String {
    val h = Calendar.getInstance().apply { timeInMillis = start }.get(Calendar.HOUR_OF_DAY)
    return (if (h < 5) "Night" else if (h < 12) "Morning" else if (h < 17) "Afternoon" else if (h < 21) "Evening" else "Night") + " trip"
}

fun averageSpeed(km: Double, ms: Double) = if (ms > 0) km * 1e6 / ms else 0.0

fun clock(ms: Double): String {
    val s = max(0.0, ms / 1000).toLong()
    val h = s / 3600
    return (if (h > 0) "$h:" else "") + String.format(Locale.US, "%02d:%02d", s / 60 % 60, s % 60)
}
fun duration(ms: Double): String {
    val min = Math.round(ms / 60000)
    return if (min < 1) "${Math.round(ms / 1000)} s" else if (min < 60) "$min min" else String.format(Locale.US, "%d h %02d min", min / 60, min % 60)
}
fun cardinal(h: Double) = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[Math.floorMod(Math.round(h / 45).toInt(), 8)]

/** The longest round distance that fits in 90 units, with its label. */
fun scaleBar(pxPerM: Double, miles: Boolean): Pair<Double, String>? {
    val all = if (miles) listOf(30.48 to "100 ft", 152.4 to "500 ft", 402.3 to "¼ mi", 804.7 to "½ mi", 1609.0 to "1 mi", 3219.0 to "2 mi", 8047.0 to "5 mi", 16093.0 to "10 mi", 32187.0 to "20 mi", 80467.0 to "50 mi", 160934.0 to "100 mi")
    else listOf(10, 20, 50, 100, 200, 500, 1000, 2000, 5000, 10000, 20000, 50000, 100000, 200000).map { it.toDouble() to if (it < 1000) "$it m" else "${it / 1000} km" }
    return all.lastOrNull { it.first * pxPerM <= 90 }?.let { it.first * pxPerM to it.second }
}

fun nearest(points: List<Pt>, t: Double) = points.minBy { abs(it.t - t) }
