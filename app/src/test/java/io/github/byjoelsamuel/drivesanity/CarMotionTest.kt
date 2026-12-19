package io.github.byjoelsamuel.drivesanity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CarMotionTest {
    @Test
    fun `braking from the car's speed gives the right g`() {
        val m = CarMotion()
        // 25 m/s, slowing by 4.9 m/s² (half a g), read every 250 ms.
        for (i in 0..8) m.obdSpeed(i * 250L, 25f - 4.903f * i * 0.25f)
        assertEquals(CarMotion.Source.CAR, m.source(2_000))
        assertEquals(-0.5f, m.current(2_000)!!.lon, 0.01f)
    }

    @Test
    fun `whole km per hour steps still average out`() {
        val m = CarMotion()
        // Speeding up at 2 m/s² but the car only reports whole km/h.
        for (i in 0..8) {
            val kmh = Math.round((10f + 2f * i * 0.25f) * 3.6f)
            m.obdSpeed(i * 250L, kmh / 3.6f)
        }
        assertEquals(2f / G, m.current(2_000)!!.lon, 0.04f)
    }

    @Test
    fun `GPS speed is used when the car's isn't coming in`() {
        val m = CarMotion()
        for (i in 0..3) m.gpsFix(i * 1_000L, 20f + i, null)
        assertEquals(CarMotion.Source.GPS, m.source(3_000))
        assertEquals(1f / G, m.current(3_000)!!.lon, 0.01f)
        // OBD2 takes over once it has a few readings.
        for (i in 0..3) m.obdSpeed(3_000L + i * 200, 23f)
        assertEquals(CarMotion.Source.CAR, m.source(3_600))
        assertEquals(0f, m.current(3_600)!!.lon, 0.001f)
    }

    @Test
    fun `cornering from speed and how fast the heading turns`() {
        val m = CarMotion()
        // 20 m/s, turning right at 10° a second: 20 × 0.1745 / 9.81 ≈ 0.356 g.
        for (i in 0..3) m.gpsFix(i * 1_000L, 20f, (350f + i * 10f) % 360f)
        val g = m.current(3_000)!!
        assertEquals(0.356f, g.lat, 0.01f)
        // Across north (350° → 0° → 10°) counts as the same right turn, not a 340° swing.
        val left = CarMotion()
        for (i in 0..3) left.gpsFix(i * 1_000L, 20f, (380f - i * 10f) % 360f)
        assertEquals(-0.356f, left.current(3_000)!!.lat, 0.01f)
    }

    @Test
    fun `heading jumps a car can't make are ignored`() {
        val m = CarMotion()
        m.gpsFix(0, 25f, 0f)
        m.gpsFix(1_000, 25f, 10f)
        val before = m.current(1_000)!!.lat
        m.gpsFix(2_000, 25f, 100f) // 90° in a second at 90 km/h would be about 4 g
        assertEquals(before, m.current(2_000)!!.lat, 0.0001f)
    }

    @Test
    fun `nothing fresh means no figure, so the phone or the overlay takes over`() {
        val m = CarMotion()
        assertNull(m.current(0))
        for (i in 0..4) m.obdSpeed(i * 200L, 10f)
        assertNull(m.current(800 + CarMotion.OBD_STALE_MS + 1))
        m.reset()
        assertNull(m.source(0))
    }
}
