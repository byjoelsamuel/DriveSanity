package io.github.byjoelsamuel.drivesanity.map

import org.junit.Assert.assertEquals
import org.junit.Test

class GeoTest {
    @Test
    fun `distances`() {
        // One degree of latitude is about 111.2 km.
        assertEquals(111_195.0, Geo.distanceM(LatLon(0.0, 0.0), LatLon(1.0, 0.0)), 50.0)
        // A point 10 m north of the middle of an east-west segment.
        val a = LatLon(40.0, -75.001)
        val b = LatLon(40.0, -74.999)
        val p = LatLon(40.0 + 10 / 111_195.0, -75.0)
        assertEquals(10.0, Geo.distanceToSegmentM(p, a, b), 0.1)
        // Past the end, it's the distance to the end point.
        val q = LatLon(40.0, -74.998)
        assertEquals(Geo.distanceM(q, b), Geo.distanceToSegmentM(q, a, b), 0.5)
    }
}
