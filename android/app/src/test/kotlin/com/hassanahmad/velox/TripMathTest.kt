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

    // Made up places: metres north of one point
    private fun pt(t: Int, m: Int, v: Double) = Pt(t.toDouble(), 10 + m / 111195.0, 20.0, v, null)

    /** One point a second, through legs of so many seconds at so many m/s. */
    private fun drive(vararg legs: Pair<Int, Int>): List<Pt> {
        var t = 0
        var m = 0
        val out = arrayListOf(pt(0, 0, legs[0].second.toDouble()))
        for ((secs, v) in legs) repeat(secs) { t++; m += v; out.add(pt(t, m, v.toDouble())) }
        return out
    }

    private fun flowing(from: Int, to: Int) = Stretch(Kind.FLOWING, from.toDouble(), to.toDouble())
    private fun crawling(from: Int, to: Int) = Stretch(Kind.CRAWLING, from.toDouble(), to.toDouble())
    private fun stopped(from: Int, to: Int) = Stretch(Kind.STOPPED, from.toDouble(), to.toDouble())
    private fun lost(from: Int, to: Int) = Stretch(Kind.NO_SIGNAL, from.toDouble(), to.toDouble())
    private fun check(points: List<Pt>, total: Int, vararg expected: Stretch) =
        assertEquals(expected.toList(), breakdown(points, total.toDouble()).stretches)

    @Test fun stopIsAZeroPointThenSilence() {
        val points = listOf(pt(0, 0, 10.0), pt(10, 100, 10.0), pt(11, 105, 0.0), pt(51, 110, 5.0), pt(61, 210, 10.0), pt(71, 310, 10.0))
        check(points, 71, flowing(0, 11), stopped(11, 51), flowing(51, 71))
        assertEquals(listOf(stopped(11, 51)), breakdown(points, 71.0).stops)
        assertEquals(40.0, breakdown(points, 71.0).seconds(Kind.STOPPED), 1e-9)
        check(points.take(1), 71)
    }

    @Test fun underFiveSecondsIsNoStop() {
        fun light(go: Int) = listOf(pt(0, 0, 10.0), pt(10, 100, 10.0), pt(20, 200, 10.0), pt(21, 205, 0.0), pt(go, 210, 10.0), pt(go + 10, 310, 10.0), pt(go + 20, 410, 10.0))
        check(light(25), 45, flowing(0, 45))
        check(light(26), 46, flowing(0, 21), stopped(21, 26), flowing(26, 46))
    }

    @Test fun driftWhileStandingIsOneStop() {
        val points = listOf(pt(0, 0, 10.0), pt(10, 100, 10.0), pt(20, 200, 10.0), pt(21, 205, 0.0), pt(24, 209, 0.0), pt(30, 204, 0.0),
            pt(45, 210, 0.6), pt(70, 206, 0.0), pt(73, 212, 5.0), pt(83, 312, 10.0), pt(93, 412, 10.0))
        check(points, 93, flowing(0, 21), stopped(21, 73), flowing(73, 93))
    }

    @Test fun gapThatMovedIsNoSignalNeverAStop() {
        for (v in listOf(12.0, 0.0)) {
            val points = listOf(pt(0, 0, 12.0), pt(10, 120, 12.0), pt(20, 240, v), pt(140, 2240, 12.0), pt(150, 2360, 12.0), pt(160, 2480, 12.0))
            check(points, 160, flowing(0, 20), lost(20, 140), flowing(140, 160))
        }
    }

    @Test fun gapAtTheSamePlaceIsAStop() {
        for (v in listOf(12.0, 0.0)) {
            val points = listOf(pt(0, 0, 12.0), pt(10, 120, 12.0), pt(20, 240, v), pt(320, 260, 12.0), pt(330, 380, 12.0), pt(340, 500, 12.0))
            check(points, 340, flowing(0, 20), stopped(20, 320), flowing(320, 340))
        }
    }

    @Test fun slowCreepWithFewPointsIsMoving() {
        check(List(6) { pt(30 * it, 21 * it, 0.7) }, 150, flowing(0, 150))
    }

    @Test fun shortMovingStretchesJoinMovingNeighbours() {
        check(drive(60 to 10, 10 to 2, 60 to 10), 130, flowing(0, 130))
    }

    @Test fun movementBetweenStopsIsNotStopped() {
        val points = listOf(pt(0, 0, 10.0), pt(10, 100, 10.0), pt(20, 200, 0.0), pt(50, 205, 3.0), pt(58, 230, 0.0), pt(90, 233, 5.0), pt(100, 300, 10.0))
        check(points, 100, flowing(0, 20), stopped(20, 50), crawling(50, 58), stopped(58, 90), flowing(90, 100))
    }

    @Test fun crawlingIsUnderHalfTheMedian() {
        // 4 m/s is under half of 10, 6 m/s is not
        check(drive(100 to 10, 40 to 4, 100 to 10, 40 to 6, 50 to 10), 330, flowing(0, 101), crawling(101, 140), flowing(140, 330))
        check(drive(300 to 1), 300, flowing(0, 300))
    }

    @Test fun startAndEndAreCounted() {
        check(listOf(pt(15, 0, 10.0), pt(25, 100, 10.0), pt(35, 200, 10.0)), 65, lost(0, 15), flowing(15, 35), lost(35, 65))
        check(listOf(pt(3, 0, 0.0), pt(40, 4, 5.0), pt(50, 64, 10.0), pt(60, 164, 10.0), pt(61, 169, 0.0)), 100, stopped(0, 40), flowing(40, 61), stopped(61, 100))
        check(listOf(pt(4, 0, 10.0), pt(14, 100, 10.0), pt(24, 200, 10.0)), 30, flowing(0, 30))
    }

    @Test fun longBackgroundGapLikeAnImportedTrip() {
        val points = listOf(pt(0, 0, 15.0), pt(10, 150, 15.0), pt(20, 300, 15.0), pt(440, 5300, 15.0), pt(450, 5450, 15.0),
            pt(460, 5600, 15.0), pt(660, 5610, 15.0), pt(670, 5760, 15.0), pt(680, 5910, 15.0))
        check(points, 680, flowing(0, 20), lost(20, 440), flowing(440, 460), stopped(460, 660), flowing(660, 680))
    }

    /** A walk with poor accuracy: every point is stored with speed 0, 4 m and 3 s apart. */
    @Test fun walkWithPoorAccuracyIsMoving() {
        check(List(101) { pt(3 * it, 4 * it, 0.0) }, 300, flowing(0, 300))
    }

    @Test fun walkWithPoorAccuracyKeepsItsStop() {
        val points = List(101) { pt(3 * it, 4 * it, 0.0) } + List(101) { pt(363 + 3 * it, 404 + 4 * it, 0.0) }
        check(points, 663, flowing(0, 300), stopped(300, 363), flowing(363, 663))
    }

    @Test fun driftPointDoesNotSplitAStop() {
        val points = listOf(pt(0, 0, 10.0), pt(10, 100, 10.0), pt(20, 200, 10.0), pt(21, 205, 0.0), pt(50, 211, 0.6), pt(51, 205, 0.0),
            pt(81, 210, 5.0), pt(91, 310, 10.0))
        check(points, 91, flowing(0, 21), stopped(21, 81), flowing(81, 91))
    }

    @Test fun aFourSecondRollKeepsTwoStops() {
        val points = listOf(pt(0, 0, 10.0), pt(10, 100, 10.0), pt(20, 200, 10.0), pt(21, 205, 0.0), pt(51, 209, 5.0), pt(55, 229, 0.0),
            pt(85, 233, 5.0), pt(95, 333, 10.0), pt(105, 433, 10.0))
        check(points, 105, flowing(0, 21), stopped(21, 51), crawling(51, 55), stopped(55, 85), flowing(85, 105))
    }

    /** Twenty times: 3 s at a halt, then 4 m on. */
    @Test fun queueWithShortHaltsIsCrawlingNotOneStop() {
        val queue = (0 until 20).flatMap { listOf(pt(24 + 5 * it, 207 + 4 * it, 2.0), pt(26 + 5 * it, 209 + 4 * it, 0.0)) }
        val points = listOf(pt(0, 0, 10.0), pt(10, 100, 10.0), pt(20, 200, 10.0), pt(21, 205, 0.0)) + queue +
            listOf(pt(124, 287, 5.0), pt(134, 362, 10.0), pt(144, 462, 10.0))
        check(points, 144, flowing(0, 21), crawling(21, 124), flowing(124, 144))
    }

    @Test fun walkOutAndBackIsMoving() {
        check(List(201) { pt(3 * it, 4 * minOf(it, 200 - it), 0.0) }, 600, flowing(0, 600))
    }

    @Test fun walkWithALongStandKeepsBoth() {
        val points = List(101) { pt(3 * it, 4 * it, 0.0) } + List(21) { pt(1200 + 3 * it, 404 + 4 * it, 0.0) }
        check(points, 1260, flowing(0, 300), stopped(300, 1200), flowing(1200, 1260))
    }

    @Test fun pointsAfterTheEndCountAsTheEnd() {
        val b = breakdown(List(13) { pt(10 * it, 100 * it, 10.0) } + pt(121, 1210, 10.0), 119.96)
        assertEquals(listOf(Stretch(Kind.FLOWING, 0.0, 119.96)), b.stretches)
        assertEquals(119, shares(Kind.entries.map { b.seconds(it) }, 1).sum())
    }

    @Test fun sharesAddUp() {
        assertEquals("A tie goes to the first", listOf(11, 20), shares(listOf(10.5, 20.5), 1))
        assertEquals(listOf(2, 1, 1), shares(listOf(90.0, 90.0, 90.0), 60))
        assertEquals(listOf(40, 40), shares(listOf(40.1, 39.9), 1))
        assertEquals(listOf(1, 0, 0), shares(listOf(0.7, 0.2, 0.1), 1))
        assertEquals(emptyList<Int>(), shares(emptyList(), 1))
    }

    @Test fun figuresAndHeadings() {
        assertEquals("1:40", timeFigure(100, true))
        assertEquals("0:05", timeFigure(5, true))
        assertEquals("19", timeFigure(19, false))
        assertEquals("<1", timeFigure(0, false))
        assertEquals("1 h 00", timeFigure(60, false))
        assertEquals("3 h 12", timeFigure(192, false))
        assertEquals("Where 2:10 went", timeHeading(130.9))
        assertEquals("Where 9:59 went", timeHeading(599.999))
        assertEquals("Where 10 minutes went", timeHeading(600.0))
        assertEquals("Where 28 minutes went", timeHeading(1739.0))
        assertEquals("Where 5 h 06 min went", timeHeading(18365.0))
    }

    @Test fun recordedDrivesAddUp() {
        var trip = Trip(0)
        var drives = 0
        fun check() {
            if (trip.points.isEmpty()) return
            val total = (trip.lastT - trip.start) / 1000.0
            val b = breakdown(trip.points, total)
            assertEquals(0.0, b.stretches.first().from, 0.0)
            assertEquals(total, b.stretches.last().to, 1e-9)
            b.stretches.zipWithNext { x, y -> assertEquals(x.to, y.from, 0.0) }
            for (unit in listOf(1, 60)) assertEquals(((total + 1e-6) / unit).toInt(), shares(Kind.entries.map { b.seconds(it) }, unit).sum())
            drives++
        }
        for (line in javaClass.getResource("/trips.txt")!!.readText().trim().lines()) {
            val p = line.split(" ")
            if (p[0] == "D") { check(); trip = Trip(p[1].toLong()) }
            if (p[0] == "F") trip.add(Fix(p[1].toLong(), p[2].toDouble(), p[3].toDouble(), num(p[4]), num(p[5]), num(p[6]), null))
        }
        check()
        assertEquals(9, drives)
    }
}
