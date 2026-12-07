package io.github.byjoelsamuel.drivesanity.map

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLon(val lat: Double, val lon: Double)

/** Distances and bearings on the ground, for speed limits and the live position. */
object Geo {
    private const val EARTH_R = 6_371_000.0
    fun distanceM(a: LatLon, b: LatLon): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_R * asin(sqrt(h))
    }

    /** Metres from [p] to the segment [a]–[b]. Treats the ground as flat around [p], fine at street scale. */
    fun distanceToSegmentM(p: LatLon, a: LatLon, b: LatLon): Double {
        val ky = EARTH_R * PI / 180
        val kx = ky * cos(Math.toRadians(p.lat))
        val ax = (a.lon - p.lon) * kx
        val ay = (a.lat - p.lat) * ky
        val dx = (b.lon - p.lon) * kx - ax
        val dy = (b.lat - p.lat) * ky - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
        return hypot(ax + t * dx, ay + t * dy)
    }

    /** Compass bearing from [a] to [b], 0–360 degrees. */
    fun bearingDeg(a: LatLon, b: LatLon): Double {
        val la1 = Math.toRadians(a.lat)
        val la2 = Math.toRadians(b.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val y = sin(dLon) * cos(la2)
        val x = cos(la1) * sin(la2) - sin(la1) * cos(la2) * cos(dLon)
        return (Math.toDegrees(kotlin.math.atan2(y, x)) + 360) % 360
    }

    /** The point [meters] from [p] heading [bearingDeg]. Flat-ground maths, fine for short hops. */
    fun offset(p: LatLon, bearingDeg: Double, meters: Double): LatLon {
        val b = Math.toRadians(bearingDeg)
        val dLat = meters * cos(b) / EARTH_R
        val dLon = meters * sin(b) / (EARTH_R * cos(Math.toRadians(p.lat)))
        return LatLon(p.lat + Math.toDegrees(dLat), p.lon + Math.toDegrees(dLon))
    }
}
