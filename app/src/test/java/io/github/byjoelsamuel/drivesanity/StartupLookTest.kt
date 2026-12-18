package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The startup animation's three styles, and the Sparkle sound that goes with the Star. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class StartupLookTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @After
    fun back() = Prefs.setStartupLook(ctx, StartupLook.TV)

    private fun frame(look: StartupLook, t: Float, w: Int = 1280, h: Int = 480): Bitmap {
        Prefs.setStartupLook(ctx, look)
        val p = StartupPainter(ctx).apply { begin() }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        p.draw(Canvas(bmp), RectF(0f, 0f, w.toFloat(), h.toFloat()), t)
        return bmp
    }

    private fun bright(b: Bitmap) = (0 until b.height step 4).sumOf { y ->
        (0 until b.width step 4).count { x -> b.getPixel(x, y).let { Color.red(it) + Color.green(it) + Color.blue(it) } > 120 }
    }

    @Test
    fun `the style picked is the one that plays, for as long as it lasts`() {
        for (look in StartupLook.entries) {
            Prefs.setStartupLook(ctx, look)
            val p = StartupPainter(ctx).apply { begin() }
            assertEquals(look, p.look)
            assertEquals(look.duration, p.duration, 0f)
        }
    }

    @Test
    fun `every style draws something in the middle and fades to black at the end`() {
        for (look in StartupLook.entries) {
            assertTrue("$look shows something halfway", bright(frame(look, look.duration * 0.7f)) > 200)
            assertEquals("$look has gone by the end", 0, bright(frame(look, look.duration)))
        }
    }

    @Test
    fun `the expressway is a night road with orange lamps and red tail lights`() {
        val f = frame(StartupLook.EXPRESSWAY, 1.6f)
        val sky = f.getPixel(f.width / 2, 6)
        assertTrue("a dark night sky at the top", Color.red(sky) + Color.green(sky) + Color.blue(sky) < 150)
        val colours = (0 until f.height step 2).flatMap { y -> (0 until f.width step 2).map { x -> f.getPixel(x, y) } }
        assertTrue("orange lamps", colours.any { Color.red(it) > 200 && Color.green(it) in 120..220 && Color.blue(it) < 140 })
        assertTrue("red tail lights", colours.any { Color.red(it) > 180 && Color.green(it) < 90 && Color.blue(it) < 90 })
    }

    @Test
    fun `someone who had picked the old desktop look gets the expressway`() {
        Prefs.saveRawStartupLookForTest(ctx, "DESKTOP")
        assertEquals(StartupLook.EXPRESSWAY, Prefs.startupLook(ctx))
    }

    @Test
    fun `the sparkle sound is in the app`() {
        assertTrue(StartupSoundMode.entries.contains(StartupSoundMode.SPARKLE))
        assertNotNull(ctx.resources.openRawResource(R.raw.sparkle_chime).use { it.readBytes() }.takeIf { it.size > 10_000 })
    }

    /** With SHOTS_DIR set, a strip of frames from each style, to look at. */
    @Test
    fun `save frames to look at`() {
        val dir = System.getenv("SHOTS_DIR") ?: return
        File(dir).mkdirs()
        for (look in StartupLook.entries) {
            for (i in 0 until 6) {
                val t = look.duration * (0.08f + i * 0.15f)
                frame(look, t).compress(Bitmap.CompressFormat.PNG, 100, File(dir, "startup-${look.name.lowercase()}-$i.png").outputStream())
            }
        }
    }
}
