package io.github.byjoelsamuel.drivesanity

import kotlin.math.abs
import kotlin.math.min

/**
 * A damped spring, the motion model behind React Spring and Framer Motion: the value is pulled towards [target] with
 * [tension] and slowed by [friction], and it keeps its speed when the target moves, so motion builds up and settles
 * instead of starting at full speed and stopping on a curve. The defaults are React Spring's (tension 170, friction 26,
 * mass 1), which is just short of critically damped: no visible bounce. Units are whatever [value] is in.
 */
class Spring(var value: Float = 0f, private val tension: Float = 170f, private val friction: Float = 26f) {
    var target = value
    var velocity = 0f
        private set

    /** Jumps straight to [to], at rest. For a seek or a new song, where gliding through everything would be wrong. */
    fun snap(to: Float) {
        value = to
        target = to
        velocity = 0f
    }

    /** Moves the spring on by [dtMs], in small steps so a slow frame can't make it overshoot. */
    fun step(dtMs: Long) {
        var left = dtMs.coerceIn(0L, 64L) / 1000f
        while (left > 0f) {
            val h = min(left, 0.004f)
            velocity += (tension * (target - value) - friction * velocity) * h
            value += velocity * h
            left -= h
        }
    }

    val settled get() = abs(target - value) < 0.5f && abs(velocity) < 0.5f
}
