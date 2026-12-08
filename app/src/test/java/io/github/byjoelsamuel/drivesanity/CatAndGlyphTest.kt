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
    fun `it smiles now and then, but mostly just looks`() {
        val eyes = (0 until 20_000 step 20).map { AsciiCat.lines(it.toLong(), 60)[1] }
        assertTrue("a smile", eyes.any { it.contains("^.^") })
        assertTrue("mostly looking", eyes.count { it.contains("o.o") } > eyes.size / 2)
    }

    @Test
    fun `every walking frame is the same width, and turning round mirrors it`() {
        val frames = (0 until 4).flatMap { listOf(AsciiCat.walking(it, true), AsciiCat.walking(it, false)) }
        assertEquals(setOf(AsciiCat.WALK_W), frames.flatten().map { it.length }.toSet())
        assertEquals(AsciiCat.walking(0, true), AsciiCat.walking(0, false).map(AsciiCat::mirror))
        assertTrue("its face is on the right when it walks right", AsciiCat.walking(0, true)[1].trimEnd().endsWith("( o.o )"))
        assertTrue("and on the left when it walks left", AsciiCat.walking(0, false)[1].trimStart().startsWith("( o.o )"))
    }

    @Test
    fun `the cat wanders the whole floor, sits, naps, and never leaves it`() {
        val walk = CatWalk(kotlin.random.Random(7))
        val room = 1000f
        val seen = mutableSetOf<CatWalk.Mode>()
        var min = room
        var max = 0f
        var t = 0L
        repeat(60 * 60 * 10) { // ten minutes at 60 frames a second
            walk.step(t, room, 80f)
            seen += walk.mode
            min = minOf(min, walk.x)
            max = maxOf(max, walk.x)
            assertTrue("inside the room: ${walk.x}", walk.x in 0f..room)
            t += 16
        }
        assertEquals("it walks, sits and sleeps", CatWalk.Mode.entries.toSet(), seen)
        assertTrue("it gets near both ends ($min to $max)", min < room * 0.15f && max > room * 0.85f)
    }

    @Test
    fun `when the screen shrinks, the cat stays on it`() {
        val walk = CatWalk(kotlin.random.Random(1))
        walk.step(0, 1000f, 80f)
        walk.step(16, 100f, 80f)
        assertTrue(walk.x in 0f..100f)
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
