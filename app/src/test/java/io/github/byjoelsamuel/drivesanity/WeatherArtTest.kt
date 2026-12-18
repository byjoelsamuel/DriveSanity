package io.github.byjoelsamuel.drivesanity

import io.github.byjoelsamuel.drivesanity.nav.WeatherGlyph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherArtTest {

    @Test
    fun `every weather picture is 16 by 16 and draws something`() {
        assertEquals(WeatherGlyph.Kind.entries.toSet(), WeatherGlyph.ART.keys)
        WeatherGlyph.ART.forEach { (kind, rows) ->
            assertEquals("$kind rows", WeatherGlyph.GRID, rows.size)
            assertTrue("$kind columns", rows.all { it.length == WeatherGlyph.GRID && it.all { ch -> ch in "#+." } })
            assertTrue("$kind isn't blank", rows.any { '#' in it })
        }
    }

    @Test
    fun `the flip board holds, turns every slat, and goes round all three faces`() {
        val n = 12
        val period = FlipBoard.HOLD_MS + FlipBoard.flipTotal(n)
        assertEquals(FlipBoard.Phase(0, 1, -1), FlipBoard.phase(0, n))
        assertEquals(FlipBoard.Phase(1, 2, -1), FlipBoard.phase(period, n))
        assertEquals(FlipBoard.Phase(0, 1, -1), FlipBoard.phase(period * 3, n))
        val mid = FlipBoard.phase(FlipBoard.HOLD_MS + 10, n)
        assertTrue("turning", mid.flipMs >= 0)
        // The first slat starts before the last, and by the end every slat has turned all the way.
        assertTrue(FlipBoard.slatTurn(FlipBoard.FLIP_MS / 2, 0) > FlipBoard.slatTurn(FlipBoard.FLIP_MS / 2, n - 1))
        assertTrue((0 until n).all { FlipBoard.slatTurn(FlipBoard.flipTotal(n), it) == 1f })
        assertTrue(FlipBoard.slats(400f, 300f) in 8..28)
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
