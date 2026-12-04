package io.github.byjoelsamuel.drivesanity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The spring the lyrics move on: it settles without bouncing, and keeps its speed when the target moves. */
class SpringTest {
    @Test
    fun itSettlesOnTheTargetWithoutBouncing() {
        val s = Spring(0f)
        s.target = 100f
        var most = 0f
        var t = 0
        while (t < 1200) {
            s.step(16)
            most = maxOf(most, s.value)
            t += 16
        }
        assertEquals(100f, s.value, 0.5f)
        assertTrue("overshoot was ${most - 100f}", most < 101f)
        assertTrue(s.settled)
    }

    @Test
    fun itStartsGentlyAndCarriesItsSpeedThroughANewTarget() {
        val s = Spring(0f)
        s.target = 100f
        s.step(16)
        assertTrue("the first frame moves only a little: ${s.value}", s.value < 5f) // builds up, no jump
        repeat(10) { s.step(16) }
        val v = s.velocity
        s.target = 200f // the next line comes while it's still moving
        s.step(16)
        assertTrue("it keeps moving the same way", s.velocity >= v * 0.8f)
    }

    @Test
    fun aLongFrameDoesNotThrowItOff() {
        val s = Spring(0f)
        s.target = 100f
        s.step(5_000) // a frame that took far too long counts as 64 ms
        assertTrue(s.value in 0f..101f)
    }
}
