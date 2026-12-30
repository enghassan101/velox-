package com.hassanahmad.velox

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.Instant

data class TripMeta(
    val id: Long, val start: Long, val end: Long, val name: String,
    val dist: Double, val max: Double, val moving: Double, val total: Double, val mini: String,
)

/** Saved trips, on this phone only. Each has a small <id>.json for the list and an <id>.csv with its route. */
class TripStore(private val dir: File) {
    init { dir.mkdirs() }
    private fun info(id: Long) = File(dir, "$id.json")
    private fun route(id: Long) = File(dir, "$id.csv")

    /** The old file stays whole until the new one is safely on disk. */
    private fun write(file: File, text: String) {
        val temp = File(dir, file.name + ".new")
        FileOutputStream(temp).use { it.write(text.toByteArray()); it.fd.sync() }
        if (!temp.renameTo(file)) throw IOException("Could not write ${file.name}")
    }

    fun has(id: Long) = info(id).exists()
    fun save(meta: TripMeta, points: List<Pt>) {
        write(route(meta.id), points.joinToString("\n") { "${it.t},${it.lat},${it.lon},${it.v},${it.alt ?: ""}" })
        save(meta)
    }
    fun save(m: TripMeta) = write(info(m.id), JSONObject().put("id", m.id).put("start", m.start).put("end", m.end).put("name", m.name)
        .put("dist", m.dist).put("max", m.max).put("moving", m.moving).put("total", m.total).put("mini", m.mini).toString())

    fun list() = dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull {
        try { meta(JSONObject(it.readText())) } catch (e: IOException) { null } catch (e: JSONException) { null }
    }.sortedByDescending { it.start }

    fun points(id: Long): List<Pt> = try {
        route(id).readLines().mapNotNull { line ->
            val p = line.split(",")
            if (p.size == 5) Pt(p[0].toDouble(), p[1].toDouble(), p[2].toDouble(), p[3].toDouble(), p[4].toIntOrNull()) else null
        }
    } catch (e: IOException) { emptyList() } catch (e: NumberFormatException) { emptyList() }

    fun delete(id: Long) { info(id).delete(); route(id).delete() }

    /** Saves a finished trip. Returns null when it was too short to keep. */
    fun finish(t: Trip, end: Long): TripMeta? {
        if (t.points.size < 2 || t.dist < MIN_TRIP_KM) return null
        val total = maxOf(end - t.start, 0L).toDouble()
        return TripMeta(t.start, t.start, end, tripName(t.start), t.dist, t.max, minOf(t.moving, total), total, miniRoute(t.points)).also { save(it, t.points) }
    }

    companion object {
        fun meta(o: JSONObject) = TripMeta(o.getLong("id"), o.getLong("start"), o.getLong("end"), o.getString("name"),
            o.getDouble("dist"), o.getDouble("max"), o.getDouble("moving"), o.getDouble("total"), o.optString("mini"))
        fun points(a: JSONArray) = List(a.length()) { i ->
            val p = a.getJSONArray(i)
            Pt(p.getDouble(0), p.getDouble(1), p.getDouble(2), p.getDouble(3), if (p.isNull(4)) null else p.getInt(4))
        }
        fun gpx(meta: TripMeta, points: List<Pt>): String {
            val name = meta.name.replace(Regex("[<>&\"']")) { "&#${it.value[0].code};" }
            return buildString {
                append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<gpx version=\"1.1\" creator=\"Velox\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n<trk><name>$name</name><trkseg>\n")
                for (p in points) {
                    append("<trkpt lat=\"${p.lat}\" lon=\"${p.lon}\">")
                    if (p.alt != null) append("<ele>${p.alt}</ele>")
                    append("<time>${Instant.ofEpochMilli(meta.start + (p.t * 1000).toLong())}</time></trkpt>\n")
                }
                append("</trkseg></trk>\n</gpx>\n")
            }
        }
    }
}

/** The trip in progress: every fix goes to a file at once, so a trip survives the app being killed. */
class TripLog(private val file: File) {
    fun begin(start: Long) = file.writeText("$start\n")
    fun writer() = FileOutputStream(file, true)
    fun clear() { file.delete() }
    /** The trip an earlier run left behind, if any. */
    fun read(): Trip? {
        if (!file.exists()) return null
        val lines = file.readLines()
        val trip = Trip(lines.firstOrNull()?.toLongOrNull() ?: return null)
        // The last line can be cut short if the phone died while writing it
        for (line in lines.drop(1)) Fix.parse(line)?.let(trip::add)
        return trip
    }
}
