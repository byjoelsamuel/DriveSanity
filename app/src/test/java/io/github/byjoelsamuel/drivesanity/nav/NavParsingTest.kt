package io.github.byjoelsamuel.drivesanity.nav

import io.github.byjoelsamuel.drivesanity.map.LatLon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NavParsingTest {
    @Test
    fun `bearing and offset`() {
        val a = LatLon(40.0, -75.0)
        assertEquals(0.0, io.github.byjoelsamuel.drivesanity.map.Geo.bearingDeg(a, LatLon(40.01, -75.0)), 0.01)
        assertEquals(90.0, io.github.byjoelsamuel.drivesanity.map.Geo.bearingDeg(a, LatLon(40.0, -74.99)), 0.1)
        val moved = io.github.byjoelsamuel.drivesanity.map.Geo.offset(a, 90.0, 100.0)
        assertEquals(100.0, io.github.byjoelsamuel.drivesanity.map.Geo.distanceM(a, moved), 0.5)
    }

    @Test
    fun `speed limit tags`() {
        assertEquals(Limit(35, mph = true), SpeedLimit.parseMaxspeed("35 mph"))
        assertEquals(Limit(50, mph = false), SpeedLimit.parseMaxspeed("50"))
        assertEquals(Limit(100, mph = false), SpeedLimit.parseMaxspeed("100 km/h"))
        assertNull(SpeedLimit.parseMaxspeed("none"))
        assertNull(SpeedLimit.parseMaxspeed("RU:urban"))
        assertEquals(55, Limit(90, mph = false).inMph())
        assertEquals(40, Limit(25, mph = true).inKmh())
    }

    @Test
    fun `matches the road the car is on`() {
        // A north-south avenue at 45 mph crossed by an east-west street at 25 mph.
        val json = """{"elements":[
            {"tags":{"maxspeed":"45 mph"},"geometry":[{"lat":40.000,"lon":-75.000},{"lat":40.010,"lon":-75.000}]},
            {"tags":{"maxspeed":"25 mph"},"geometry":[{"lat":40.005,"lon":-75.005},{"lat":40.005,"lon":-74.995}]},
            {"tags":{"maxspeed":"none"},"geometry":[{"lat":40.0,"lon":-75.1},{"lat":40.1,"lon":-75.1}]}]}"""
        val roads = SpeedLimit.parseRoads(json)
        assertEquals(2, roads.size)
        val junction = LatLon(40.005, -75.00005)
        // Same spot, two headings: the road you're driving along wins.
        assertEquals(Limit(45, mph = true), SpeedLimit.match(roads, junction, 2f))
        assertEquals(Limit(25, mph = true), SpeedLimit.match(roads, junction, 268f))
        // Southbound counts the same as northbound.
        assertEquals(Limit(45, mph = true), SpeedLimit.match(roads, junction, 181f))
        // Far from every mapped road: unknown.
        assertNull(SpeedLimit.match(roads, LatLon(40.02, -75.02), 0f))
    }
}
