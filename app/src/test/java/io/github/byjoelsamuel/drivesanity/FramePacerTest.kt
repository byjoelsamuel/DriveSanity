package io.github.byjoelsamuel.drivesanity

import org.junit.Assert.assertEquals
import org.junit.Test

class FramePacerTest {
    private fun snap(speed: Float? = null, rpm: Float? = null, g: CarG? = null) =
        Snapshot(speed, null, g, emptyList(), false, false, false, true, rpm = rpm)

    @Test
    fun `thirty a second while moving, ten once still for two seconds`() {
        val p = FramePacer()
        var t = 0L
        // Driving: 30 a second.
        repeat(20) { assertEquals(FramePacer.ACTIVE_MS, p.next(t, snap(speed = 15f, rpm = 2000f))); t += 33 }
        // Parked, engine idling steadily: still 30 a second while the numbers settle, then 10.
        val parked = snap(speed = 0f, rpm = 750f)
        p.next(t, parked)
        val stopAt = t
        while (t - stopAt < FramePacer.SETTLE_MS) {
            assertEquals(FramePacer.ACTIVE_MS, p.next(t, parked))
            t += 33
        }
        assertEquals(FramePacer.IDLE_MS, p.next(t, parked))
        // A blip of the throttle wakes it straight away.
        assertEquals(FramePacer.ACTIVE_MS, p.next(t + 100, snap(speed = 0f, rpm = 1500f)))
    }

    @Test
    fun `animations and screen changes count as moving`() {
        val p = FramePacer()
        val still = snap(speed = 0f)
        p.next(0, still)
        assertEquals(FramePacer.IDLE_MS, p.next(5_000, still))
        assertEquals(FramePacer.ACTIVE_MS, p.next(5_100, still, busy = true))
        assertEquals(FramePacer.IDLE_MS, p.next(8_000, still))
        assertEquals(FramePacer.ACTIVE_MS, p.next(8_100, still, key = 7))
        assertEquals(FramePacer.ACTIVE_MS, p.next(8_200, snap(speed = 0f, g = CarG(-0.3f, 0f))))
    }

    @Test
    fun `never faster than thirty a second`() {
        val p = FramePacer()
        for (i in 0 until 100) {
            val ms = p.next(i * 10L, snap(speed = i.toFloat(), rpm = i * 100f), busy = true, key = i)
            assertEquals(true, ms >= FramePacer.ACTIVE_MS)
        }
    }
}
