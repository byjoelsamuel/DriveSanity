package io.github.byjoelsamuel.drivesanity.nav

import io.github.byjoelsamuel.drivesanity.map.Geo
import io.github.byjoelsamuel.drivesanity.map.LatLon
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Following a route: 1 km north, right for 1 km, then left for 500 m. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RouteTrackTest {
    private val a = LatLon(40.0, -75.0)
    private val b = Geo.offset(a, 0.0, 1000.0)
    private val c = Geo.offset(b, 90.0, 1000.0)
    private val d = Geo.offset(c, 0.0, 500.0)
    private val route = Route(
        listOf(a, b, c, d),
        listOf(
            Step(a, "depart", "", "Main Street", 0, 1000.0, 60.0),
            Step(b, "turn", "right", "Oak Avenue", 0, 1000.0, 60.0),
            Step(c, "turn", "left", "River Road", 0, 500.0, 30.0),
            Step(d, "arrive", "", "", 0, 0.0, 0.0),
        ),
        2500.0, 150.0,
    )

    @Before
    fun setUp() = Nav.onLocation(a)

    @After
    fun tearDown() = Nav.stop()

    @Test
    fun `distance to a turn is by road`() {
        Nav.start(Place("There", d))
        Nav.take(route)
        Nav.onLocation(Geo.offset(b, 90.0, 400.0))
        assertEquals("the left into River Road", 2, Nav.next)
        assertEquals(600.0, Nav.toNextM, 5.0)
        assertEquals(1100.0, Nav.remainingM, 5.0)
        assertEquals(66.0, Nav.remainingS, 2.0)
    }

    @Test
    fun `a turn passed between two fixes at speed still counts`() {
        Nav.start(Place("There", d))
        Nav.take(route)
        Nav.onLocation(Geo.offset(a, 0.0, 950.0))
        assertEquals(1, Nav.next)
        assertEquals(50.0, Nav.toNextM, 3.0)
        // The next fix is 60 m past the corner, never having been near it.
        Nav.onLocation(Geo.offset(b, 90.0, 60.0))
        assertEquals(2, Nav.next)
        assertEquals(940.0, Nav.toNextM, 5.0)
    }

    @Test
    fun `arriving ends the route`() {
        Nav.start(Place("There", d))
        Nav.take(route)
        Nav.onLocation(Geo.offset(c, 0.0, 250.0))
        assertTrue(Nav.active)
        Nav.onLocation(Geo.offset(c, 0.0, 485.0))
        assertFalse(Nav.active)
        assertEquals("Arrived", Nav.message)
    }

    @Test
    fun `a road driven out and back isn't mixed up`() {
        val out = Geo.offset(a, 0.0, 2000.0)
        val back = RouteTrack(Route(listOf(a, out, a), listOf(Step(a, "depart", "", "", 0, 2000.0, 1.0), Step(out, "turn", "uturn", "", 0, 2000.0, 1.0), Step(a, "arrive", "", "", 0, 0.0, 0.0)), 4000.0, 2.0))
        val p = Geo.offset(a, 0.0, 500.0)
        assertEquals("on the way out", 500.0, back.locate(p, 480.0).alongM, 5.0)
        assertEquals("on the way back", 3500.0, back.locate(p, 3400.0).alongM, 5.0)
        assertEquals(4000.0, back.lengthM, 10.0)
    }
}
