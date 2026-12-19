package io.github.byjoelsamuel.drivesanity

import kotlin.math.abs

/**
 * How often to redraw a dashboard. At most 30 frames a second while something on it is moving (the car, the revs, the
 * g-force, the startup animation, lyrics), and 10 a second once everything has sat still for two seconds, so a parked
 * car with the screen on isn't redrawing the same picture 30 times a second. The two seconds let the needles and
 * numbers finish easing into place before it slows down. Pure, so it can be tested without a screen.
 */
class FramePacer {
    private var lastSpeed = 0f
    private var lastRpm = 0f
    private var lastG = 0f
    private var lastKey = 0
    private var calmSinceMs = 0L

    /**
     * Milliseconds until the next frame. [busy] is true when something is animating on its own (startup, lyrics,
     * a screen switch); [key] changes whenever anything else on the screen changes, such as the layout or the time.
     */
    fun next(nowMs: Long, s: Snapshot, busy: Boolean = false, key: Int = 0): Long {
        val speed = s.speedMps ?: 0f
        val rpm = s.rpm ?: 0f
        val g = s.g?.let { abs(it.lon) + abs(it.lat) } ?: 0f
        val changed = listOf(
            busy,
            speed >= MOVING_MPS,
            abs(speed - lastSpeed) >= 0.2f,
            abs(rpm - lastRpm) >= 25f,
            abs(g - lastG) >= 0.02f,
            key != lastKey,
        ).any { it }
        lastSpeed = speed
        lastRpm = rpm
        lastG = g
        lastKey = key
        if (changed) calmSinceMs = nowMs
        return if (nowMs - calmSinceMs >= SETTLE_MS) IDLE_MS else ACTIVE_MS
    }

    companion object {
        /** 30 frames a second. */
        const val ACTIVE_MS = 33L

        /** 10 frames a second. */
        const val IDLE_MS = 100L
        const val SETTLE_MS = 2_000L
        private const val MOVING_MPS = 0.5f
    }
}
