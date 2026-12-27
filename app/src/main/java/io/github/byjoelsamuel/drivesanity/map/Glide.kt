package io.github.byjoelsamuel.drivesanity.map

import kotlin.math.exp

/** GPS gives a position about once a second. This glides the map between them, so it moves like a map and doesn't hop. */
class Glide {
    private var at: LatLon? = null
    private var heading = 0f
    private var lastMs = 0L

    /** Where to draw the car now, and which way it faces, given the newest fix. */
    fun next(to: LatLon, toHeading: Float, nowMs: Long): Pair<LatLon, Float> {
        val from = at
        val dt = nowMs - lastMs
        lastMs = nowMs
        // The first fix, a jump (a tunnel, the demo starting over) or a map that wasn't showing: go straight there.
        if (from == null || dt !in 0..GAP_MS || Geo.distanceM(from, to) > JUMP_M) {
            at = to
            heading = toHeading
            return to to toHeading
        }
        val k = 1f - exp(-dt / EASE_MS)
        val p = LatLon(from.lat + (to.lat - from.lat) * k, from.lon + (to.lon - from.lon) * k)
        val turn = ((toHeading - heading + 540f) % 360f) - 180f // the short way round
        heading = (heading + turn * k + 360f) % 360f
        at = p
        return p to heading
    }

    private companion object {
        const val EASE_MS = 450f
        const val GAP_MS = 2_000L
        const val JUMP_M = 250.0
    }
}
