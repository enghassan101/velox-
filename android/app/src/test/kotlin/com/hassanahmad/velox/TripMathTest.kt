package com.hassanahmad.velox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    /** The alert goes by the numbers on screen, so it never says over 80 at 80. */
    @Test fun overTheLimit() {
        val u = SpeedUnit.KMH
        val limit = 80 / u.perMs
        assertFalse(u.over(80 / u.perMs, limit))
        assertFalse(u.over(80.4 / u.perMs, limit))
        assertTrue(u.over(80.6 / u.perMs, limit))
        assertFalse("Off", u.over(200 / u.perMs, 0.0))
        // The limit is stored as a float
        for (unit in SpeedUnit.entries) for (n in 1..200) assertFalse("$n ${unit.label}", unit.over(n / unit.perMs, (n / unit.perMs).toFloat().toDouble()))
    }

    @Test fun warnsOncePerTime() {
        val alert = SpeedAlert()
        val u = SpeedUnit.KMH
        fun at(kmh: Double) = alert.passes(kmh / u.perMs, 80 / u.perMs, u)
        assertFalse(at(75.0))
        assertTrue("Over the limit", at(82.0))
        assertFalse("Still over", at(90.0))
        assertFalse("Hovering", at(79.0) || at(82.0))
        assertFalse(at(70.0))
        assertTrue("Over again", at(82.0))
    }

    @Test fun everyNumberOnTheDialArrives() {
        for (unit in SpeedUnit.entries) for (range in listOf("full", "city", "bike")) {
            val n = unit.marks(range).size
            for (i in 0 until n) {
                assertEquals(0f, rise(0f, i, n), 0f)
                assertEquals("${unit.label} $range, number $i", 1f, rise(1f, i, n), 1e-5f)
            }
        }
    }

    @Test fun scaleSnaps() {
        assertEquals(100, scaleValue(104f, 0, 240, 10))
        assertEquals(110, scaleValue(106f, 0, 240, 10))
        assertEquals(0, scaleValue(-9f, 0, 240, 10))
        assertEquals(200, scaleValue(999f, 50, 200, 5))
        assertEquals(50, scaleValue(52f, 50, 200, 5))
        // 25 is not a whole number of steps from 0: it is a stop of its own
        assertEquals(20, scaleValue(22f, 0, 25, 10))
        assertEquals(25, scaleValue(23f, 0, 25, 10))
        assertEquals(25, scaleValue(25f, 0, 25, 10))
        assertEquals(20, scaleValue(21f, 0, 23, 10))
        assertEquals(23, scaleValue(99f, 0, 23, 10))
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
