package io.github.byjoelsamuel.drivesanity.nav

import io.github.byjoelsamuel.drivesanity.map.Geo
import io.github.byjoelsamuel.drivesanity.map.LatLon

/**
 * How far along a route the car is, in metres of road. Measuring along the road, not in a straight line, gives the
 * real distance to a turn round a bend, and a turn passed between two GPS fixes at speed still counts as passed.
 */
class RouteTrack(private val route: Route) {
    /** Metres of road from the start to each point of the line. */
    private val upTo = DoubleArray(route.points.size).also { a ->
        for (i in 1 until a.size) a[i] = a[i - 1] + Geo.distanceM(route.points[i - 1], route.points[i])
    }

    val lengthM: Double = upTo.lastOrNull() ?: 0.0

    /** Metres of road from the start to each manoeuvre. */
    val stepAt: DoubleArray = DoubleArray(route.steps.size).also { a ->
        var sum = 0.0
        for (i in a.indices) {
            a[i] = sum
            sum += route.steps[i].distanceM
        }
        // The two measures differ by a hair; stretch the steps' to fit the line's.
        if (sum > 0) for (i in a.indices) a[i] *= lengthM / sum
    }

    /** A place on the route: [alongM] from its start, with the car [offM] to the side of it. */
    data class Spot(val alongM: Double, val offM: Double)

    /**
     * The nearest place on the route to [p]. After the first time it looks around [lastM], where the car was, so a
     * route that crosses or doubles back on itself doesn't throw it onto the wrong stretch.
     */
    fun locate(p: LatLon, lastM: Double?): Spot {
        if (route.points.size < 2) return Spot(0.0, route.points.firstOrNull()?.let { Geo.distanceM(p, it) } ?: 0.0)
        if (lastM != null) nearest(p, lastM - BACK_M, lastM + AHEAD_M)?.takeIf { it.offM <= Nav.OFF_ROUTE_M }?.let { return it }
        return nearest(p, 0.0, lengthM) ?: Spot(0.0, Double.MAX_VALUE)
    }

    private fun nearest(p: LatLon, fromM: Double, toM: Double): Spot? {
        var best: Spot? = null
        for (i in 0 until route.points.size - 1) {
            if (upTo[i + 1] < fromM) continue
            if (upTo[i] > toM) break
            val a = route.points[i]
            val b = route.points[i + 1]
            val off = Geo.distanceToSegmentM(p, a, b)
            if (best != null && off >= best.offM) continue
            best = Spot(upTo[i] + (upTo[i + 1] - upTo[i]) * Geo.shareAlong(p, a, b), off)
        }
        return best
    }

    private companion object {
        const val BACK_M = 150.0
        const val AHEAD_M = 1500.0
    }
}
