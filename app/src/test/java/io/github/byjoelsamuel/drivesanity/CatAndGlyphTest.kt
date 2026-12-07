package io.github.byjoelsamuel.drivesanity

import io.github.byjoelsamuel.drivesanity.nav.WeatherGlyph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatAndGlyphTest {

    @Test
    fun `the cat keeps its shape`() {
        val rows = AsciiCat.lines(0L, 14)
        assertEquals("four lines, every one the same width", 1, rows.map { it.length }.distinct().size)
        assertTrue("a face", rows[1].contains("o.o") || rows[1].contains("-.-"))
    }

    @Test
    fun `a higher rate really is smoother`() {
        // The four tail shapes can't show a rate apart, so the breathing is what the rate is read from.
        fun steps(fps: Int) = (0 until 2000 step 5).map { AsciiCat.breath(it.toLong(), fps) }.distinct().size
        assertTrue("60 fps moves in more steps than 14 (${steps(60)} vs ${steps(14)})", steps(60) > steps(14) * 2)
        assertTrue("14 fps still moves", steps(14) > 10)
    }

    @Test
    fun `the cat blinks, and opens its eyes again`() {
        val second = 1000
        val eyes = (0 until 8 * second step 20).map { AsciiCat.lines(it.toLong(), 60)[1] }
        assertTrue("it blinks", eyes.any { it.contains("-.-") })
        assertTrue("and spends most of its time looking", eyes.count { it.contains("o.o") } > eyes.size / 2)
    }

    @Test
    fun `weather codes become the right picture`() {
        assertEquals(WeatherGlyph.Kind.CLEAR, WeatherGlyph.kind(0))
        assertEquals(WeatherGlyph.Kind.PARTLY, WeatherGlyph.kind(2))
        assertEquals(WeatherGlyph.Kind.FOG, WeatherGlyph.kind(45))
        assertEquals(WeatherGlyph.Kind.RAIN, WeatherGlyph.kind(65))
        assertEquals(WeatherGlyph.Kind.RAIN, WeatherGlyph.kind(81))
        assertEquals(WeatherGlyph.Kind.SNOW, WeatherGlyph.kind(86))
        assertEquals(WeatherGlyph.Kind.STORM, WeatherGlyph.kind(95))
        // Anything unexpected still draws something.
        assertEquals(WeatherGlyph.Kind.CLOUD, WeatherGlyph.kind(1234))
    }
}
