package io.github.byjoelsamuel.drivesanity

import kotlin.math.PI

/**
 * The car's g-force worked out from the car itself, not the phone's motion sensor:
 *
 * - braking and speeding up from how fast the speed changes: the car's own speed over OBD2 (several readings a
 *   second), or GPS speed (once a second) without an adapter;
 * - cornering from speed × how fast the direction of travel turns, from the GPS heading.
 *
 * The phone's sensor depends on how it sits in its mount and picks up every bump, so it's only used when neither of
 * these is available (see [DriveEngine]). Pure: feed it readings with the time in milliseconds.
 */
class CarMotion {
    enum class Source(val label: String) { CAR("from the car's speed"), GPS("from GPS"), PHONE("from the phone's sensor") }

    private val obd = ArrayDeque<Pair<Long, Float>>()
    private val gps = ArrayDeque<Pair<Long, Float>>()
    private var lastHeading: Float? = null
    private var lastHeadingMs = 0L
    private var latG = 0f
    private var latAtMs = 0L

    /** The car's speed from OBD2, m/s. */
    fun obdSpeed(ms: Long, mps: Float) = add(obd, ms, mps, OBD_WINDOW_MS)

    /** A GPS fix: speed (m/s) and, when moving, the direction of travel (degrees). */
    fun gpsFix(ms: Long, mps: Float, bearing: Float?) {
        add(gps, ms, mps, GPS_WINDOW_MS)
        val prev = lastHeading
        val dt = (ms - lastHeadingMs) / 1000f
        val turning = bearing != null && mps >= MIN_TURN_MPS
        if (turning && prev != null && dt in 0.3f..3f) {
            var turn = bearing!! - prev
            if (turn > 180f) turn -= 360f
            if (turn < -180f) turn += 360f
            val rate = turn / dt * (PI.toFloat() / 180f) // radians a second; positive is turning right
            // A heading that jumps more than a car can turn is GPS noise.
            latG = if (kotlin.math.abs(mps * rate / G) <= MAX_LAT_G) mps * rate / G else latG
            latAtMs = ms
        } else if (mps < MIN_TURN_MPS) {
            latG = 0f
            latAtMs = ms
        }
        if (turning) {
            lastHeading = bearing
            lastHeadingMs = ms
        } else {
            lastHeading = null
        }
    }

    /** Where the braking and speeding-up figure comes from right now, or null if nothing is fresh. */
    fun source(now: Long): Source? = when {
        fresh(obd, now, OBD_STALE_MS) && obd.size >= 3 -> Source.CAR
        fresh(gps, now, GPS_STALE_MS) && gps.size >= 2 -> Source.GPS
        else -> null
    }

    /** The g-force now, or null if neither the car's speed nor GPS is coming in. */
    fun current(now: Long): CarG? {
        val lon = when (source(now)) {
            Source.CAR -> slope(obd)
            Source.GPS -> slope(gps)
            else -> return null
        } / G
        val lat = if (now - latAtMs <= GPS_STALE_MS) latG else 0f
        return CarG(lon.coerceIn(-MAX_LON_G, MAX_LON_G), lat)
    }

    fun reset() {
        obd.clear()
        gps.clear()
        lastHeading = null
        latG = 0f
    }

    private fun add(q: ArrayDeque<Pair<Long, Float>>, ms: Long, v: Float, window: Long) {
        if (q.isNotEmpty() && ms < q.last().first) q.clear() // the clock went back: start over
        q.addLast(ms to v)
        while (q.size > 2 && ms - q.first().first > window) q.removeFirst()
    }

    private fun fresh(q: ArrayDeque<Pair<Long, Float>>, now: Long, stale: Long) = q.isNotEmpty() && now - q.last().first <= stale

    /** The straight line through the speeds in the window: its slope is the acceleration, m/s². */
    private fun slope(q: ArrayDeque<Pair<Long, Float>>): Float {
        if (q.size < 2) return 0f
        val t0 = q.first().first
        val n = q.size
        var st = 0.0
        var sv = 0.0
        for ((t, v) in q) {
            st += (t - t0) / 1000.0
            sv += v
        }
        val mt = st / n
        val mv = sv / n
        var num = 0.0
        var den = 0.0
        for ((t, v) in q) {
            val dt = (t - t0) / 1000.0 - mt
            num += dt * (v - mv)
            den += dt * dt
        }
        return if (den > 1e-6) (num / den).toFloat() else 0f
    }

    companion object {
        /** About a second of the car's speed: enough readings to smooth out its 1 km/h steps without lagging much. */
        const val OBD_WINDOW_MS = 1_000L
        const val GPS_WINDOW_MS = 2_500L
        const val OBD_STALE_MS = 1_500L
        const val GPS_STALE_MS = 2_500L
        private const val MIN_TURN_MPS = 4f
        private const val MAX_LAT_G = 1.3f
        private const val MAX_LON_G = 1.3f
    }
}
