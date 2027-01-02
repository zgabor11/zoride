package app.zoride

import app.zoride.route.Follower
import app.zoride.route.Height
import app.zoride.route.Route
import app.zoride.route.RoutePoint
import app.zoride.route.climbText
import app.zoride.route.climbs
import app.zoride.route.parseGpx
import app.zoride.route.routeMessage
import app.zoride.route.secondsLeft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteTest {
    // Északra kb. 1105 m, 100 m emelkedővel, majd ugyanott vissza.
    private val gpx = """<?xml version="1.0"?><gpx xmlns="http://www.topografix.com/GPX/1/1"><trk><trkseg>
        <trkpt lat="47.000" lon="19.0"><ele>100</ele></trkpt>
        <trkpt lat="47.005" lon="19.0"><ele>200</ele></trkpt>
        <trkpt lat="47.010" lon="19.0"><ele>200</ele></trkpt>
        <trkpt lat="47.005" lon="19.0"><ele>200</ele></trkpt>
        <trkpt lat="47.000" lon="19.0"><ele>100</ele></trkpt>
    </trkseg></trk></gpx>"""

    private val route = parseGpx(gpx.byteInputStream())!!

    @Test
    fun readsGpxAndMeasuresIt() {
        assertEquals(2210.8, route.length, 1.0)
        assertNull(parseGpx("nem gpx".byteInputStream()))
        assertNull(parseGpx("<gpx/>".byteInputStream()))
    }

    @Test
    fun outAndBackFollowsTheDirectionOfTravel() {
        val out = route.progress(47.0025, 19.0, 0.0)
        assertEquals(276.0, out.along, 2.0)
        assertEquals(50.0, out.ascentLeft, 1.0)
        val back = route.progress(47.0025, 19.0, 1500.0)
        assertEquals(1934.0, back.along, 2.0)
        assertEquals(0.0, back.ascentLeft, 0.1)
    }

    @Test
    fun measuresDistanceFromTheLine() {
        // 0,001 fok kelet ezen a szélességen kb. 76 m.
        val off = route.progress(47.0025, 19.001)
        assertEquals(76.0, off.off, 1.0)
        assertTrue(off.left > 0)
        assertFalse(route.progress(47.0025, 19.0).off > 1)
    }

    // Kb. 760 x 1105 m-es téglalap, a vége a rajtnál.
    private val square = parseGpx(
        """<gpx><rte><rtept lat="47.000" lon="19.000"/><rtept lat="47.010" lon="19.000"/>
        <rtept lat="47.010" lon="19.010"/><rtept lat="47.000" lon="19.010"/><rtept lat="47.000" lon="19.000"/></rte></gpx>""".byteInputStream(),
    )!!

    @Test
    fun loopJoinedInTheMiddleEndsWhereItWasJoined() {
        assertTrue(square.loop)
        assertTrue(route.loop)
        val join = square.progress(47.010, 19.005).along
        val before = square.toJoin(square.progress(47.005, 19.010, join), join, false)
        // A téglalap végéig, majd a rajttól a rátérésig.
        assertEquals(square.length - before.along + join, before.left, 1.0)
        val after = square.toJoin(square.progress(47.005, 19.000, 0.0), join, true)
        assertEquals(join - after.along, after.left, 1.0)
    }

    /** A téglalap kerülete mentén a [from]..[to] méter között, 20 méterenként. */
    private fun ride(follower: Follower, from: Int, to: Int) {
        val corners = square.points
        val sides = corners.zipWithNext().map { (a, b) ->
            Triple(a, b, Route(listOf(a, b)).length)
        }
        val range = if (to >= from) from..to step 20 else from downTo to step 20
        for (meter in range) {
            var at = ((meter % square.length) + square.length) % square.length
            val (a, b, length) = sides.first { side -> if (at <= side.third) true else { at -= side.third; false } }
            val t = at / length
            follower.update(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t, 5f, 0L)
        }
    }

    @Test
    fun backwardsFromTheStartCountsDownToTheStart() {
        val follower = Follower(square)
        ride(follower, 0, -1000)
        assertTrue(follower.reversed)
        assertEquals(square.length - 1000, follower.progress!!.left, 25.0)
        assertFalse(follower.lost)
    }

    @Test
    fun backwardsFromTheMiddleEndsWhereItWasJoined() {
        val follower = Follower(square)
        ride(follower, 1500, 500)
        assertTrue(follower.reversed)
        assertEquals(square.length - 1000, follower.progress!!.left, 25.0)
        // A rajton átgurulva tovább fogy a rátérési pontig.
        ride(follower, 500, -1000)
        assertEquals(square.length - 2500, follower.progress!!.left, 25.0)
    }

    @Test
    fun forwardsStaysForwards() {
        val follower = Follower(square)
        ride(follower, 1500, 4500)
        assertFalse(follower.reversed)
        assertEquals(square.length - 3000, follower.progress!!.left, 25.0)
    }

    @Test
    fun pointsTheWayToTheRouteAndShrinksForTheWatch() {
        // A vonaltól keletre a legközelebbi pont nyugatra van.
        assertEquals(270.0, route.progress(47.0025, 19.001).bearing, 1.0)
        val dense = Route((0..2000).map { RoutePoint(47.0 + it * 0.00002, 19.0 + 0.002 * kotlin.math.sin(it / 40.0), null) })
        val small = dense.simplified(30)
        assertTrue(small.size in 3..100)
        assertEquals(dense.points.first(), small.first())
        assertEquals(dense.points.last(), small.last())
        assertEquals(small.size * 2, (routeMessage(dense)["route"] as List<*>).size)
    }

    @Test
    fun findsClimbsAndRotatesTheProfileOfALoop() {
        // 500 m sík, 120 m emelkedő, lejtő, majd egy 20 m-es bucka, ami még nem emelkedő.
        val profile = listOf(0 to 100, 500 to 101, 900 to 160, 1000 to 155, 1700 to 221, 2500 to 120, 2700 to 140, 2900 to 120)
            .map { Height(it.first.toDouble(), it.second.toDouble()) }
        val found = climbs(profile)
        assertEquals(1, found.size)
        assertEquals(500.0, found[0].start, 0.1)
        assertEquals(1700.0, found[0].top, 0.1)
        assertEquals(120.0, found[0].gain, 0.1)
        assertNull(climbText(profile, 1800.0))
        val rotated = route.profile(1000.0)
        assertEquals(0.0, rotated.first().meters, 0.1)
        assertEquals(route.length, rotated.last().meters, 0.1)
        assertTrue(rotated.zipWithNext().all { it.first.meters <= it.second.meters })
    }

    @Test
    fun arrivalCountsTheClimbStillAhead() {
        assertNull(secondsLeft(100.0, 0.0, 60, 1000.0, 0.0))
        assertEquals(200L, secondsLeft(1000.0, 0.0, 200, 1000.0, 0.0))
        assertEquals(360L, secondsLeft(1000.0, 0.0, 200, 1000.0, 100.0))
    }

    @Test
    fun newLapStartsAfterPassingTheJoinPointAgain() {
        val follower = Follower(square)
        val ring = (square.points + square.points[1]).zipWithNext().flatMap { (a, b) ->
            (0 until 20).map { a.lat + (b.lat - a.lat) * it / 20 to a.lon + (b.lon - a.lon) * it / 20 }
        }
        val start = 30
        (ring.drop(start) + ring.drop(20).take(start + 5 - 20)).forEachIndexed { i, (lat, lon) -> follower.update(lat, lon, 5f, i * 1000L) }
        assertTrue(follower.progress!!.left > square.length * 0.8)
    }
}
