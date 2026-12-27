package io.github.byjoelsamuel.drivesanity.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapMovesTest {
    private val a = LatLon(40.0, -75.0)

    @Test
    fun theMapGlidesToANewFixAndTurnsTheShortWay() {
        val g = Glide()
        assertEquals(a to 350f, g.next(a, 350f, 1_000))
        val b = Geo.offset(a, 0.0, 20.0)
        val (p, h) = g.next(b, 10f, 1_033)
        assertTrue("part of the way", Geo.distanceM(a, p) in 0.1..5.0)
        assertTrue("through north, not round the south: $h", h > 350f || h < 10f)
        var last = p to h
        for (i in 2..90) last = g.next(b, 10f, 1_000L + i * 33)
        assertTrue("there within three seconds", Geo.distanceM(last.first, b) < 0.1)
        assertEquals(10f, last.second, 0.1f)
    }

    @Test
    fun aJumpOrAPauseGoesStraightThere() {
        val g = Glide()
        g.next(a, 0f, 1_000)
        val far = Geo.offset(a, 90.0, 5_000.0)
        assertEquals(far, g.next(far, 0f, 1_033).first)
        val near = Geo.offset(far, 90.0, 20.0)
        assertEquals("the map wasn't showing for a while", near, g.next(near, 0f, 9_000).first)
    }

    @Test
    fun theButtonsMoveTheZoomAndFollowPutsItBack() {
        val c = MapCamera()
        assertEquals(listOf(17, 16, 15), listOf(10f, 60f, 110f).map(c::zoom))
        c.closer(); assertEquals(18, c.zoom(10f)); assertFalse(c.following)
        repeat(9) { c.further() }
        assertEquals(13, c.zoom(10f)); assertEquals(11, c.zoom(110f))
        c.toggleOverview(); assertTrue(c.overview)
        c.closer(); assertFalse("zooming goes back to the car", c.overview)
        c.follow(); assertTrue(c.following); assertEquals(17, c.zoom(10f))
    }

    @Test
    fun theWholeRouteFitsInTheRoomThereIs() {
        for (km in listOf(1.0, 12.0, 300.0)) {
            val pts = listOf(a, Geo.offset(a, 70.0, km * 1000))
            val v = MapPainter.overview(pts, 400f, 200f)
            for (p in pts) {
                assertTrue(kotlin.math.abs(Geo.worldX(p.lon, v.zoom) - v.x) <= 200.5)
                assertTrue(kotlin.math.abs(Geo.worldY(p.lat, v.zoom) - v.y) <= 100.5)
            }
        }
    }
}
