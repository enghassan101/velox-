package com.hassanahmad.velox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** trips.txt holds random drives and what Velox 4.2.1 made of every single fix. */
class TripMathTest {
    private fun num(s: String) = if (s == "n") null else s.toDouble()

    @Test fun matchesVelox4() {
        var trip = Trip(0)
        var fixes = 0
        for (line in javaClass.getResource("/trips.txt")!!.readText().trim().lines()) {
            val p = line.split(" ")
            when (p[0]) {
                "D" -> trip = Trip(p[1].toLong())
                "F" -> {
                    val f = Fix(p[1].toLong(), p[2].toDouble(), p[3].toDouble(), num(p[4]), num(p[5]), num(p[6]), null)
                    // Through the log format and back, as when a trip is recovered
                    val state = trip.add(Fix.parse(f.toString())!!)
                    assertEquals(line, mapOf("no" to FixState.BAD, "weak" to FixState.WEAK, "good" to FixState.GOOD)[p[7]], state)
                    listOf(trip.dist, trip.max, trip.moving, trip.speed).forEachIndexed { i, v -> assertEquals(line, p[8 + i].toDouble(), v, 1e-7) }
                    assertEquals(line, p[12].toInt(), trip.points.size)
                    fixes++
                }
                "P" -> p.drop(1).forEachIndexed { i, q ->
                    val e = q.split(",")
                    val g = trip.points[i]
                    listOf(g.t, g.lat, g.lon, g.v).forEachIndexed { j, v -> assertEquals(q, e[j].toDouble(), v, if (j == 0 || j == 3) 0.1001 else 1.1e-6) }
                    assertEquals(q, num(e[4])?.toInt(), g.alt)
                }
                "M" -> miniRoute(trip.points).split(" ", ",").zip(p.drop(1).flatMap { it.split(",") }).forEach { (a, b) -> assertEquals(b.toDouble(), a.toDouble(), 0.1001) }
            }
        }
        assertEquals(9 * 260, fixes)
    }

    @Test fun helpers() {
        assertEquals(0.25, dialFraction(60.0, SpeedUnit.KMH.full), 1e-9)
        assertEquals(1.0, dialFraction(500.0, SpeedUnit.KMH.full), 1e-9)
        assertEquals("1:01:05", clock(3665000.0))
        assertEquals("00:59", clock(59999.0))
        assertEquals("2 h 05 min", duration(7500000.0))
        assertEquals("N", cardinal(359.0))
        assertNull(Fix.parse("[1,2,3"))
        assertEquals("2 km", scaleBar(0.04, false)!!.second)
    }
}
