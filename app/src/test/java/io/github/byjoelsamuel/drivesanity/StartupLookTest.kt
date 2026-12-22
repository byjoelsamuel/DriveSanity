package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The startup animation (an old TV switching on), and the Sparkle sound. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class StartupLookTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private fun frame(t: Float, w: Int = 1280, h: Int = 480): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        StartupPainter(ctx).draw(Canvas(bmp), RectF(0f, 0f, w.toFloat(), h.toFloat()), t)
        return bmp
    }

    private fun bright(b: Bitmap) = (0 until b.height step 4).sumOf { y ->
        (0 until b.width step 4).count { x -> b.getPixel(x, y).let { Color.red(it) + Color.green(it) + Color.blue(it) } > 120 }
    }

    @Test
    fun `it draws something in the middle and fades to black at the end`() {
        assertTrue("shows something halfway", bright(frame(StartupPainter.DURATION * 0.7f)) > 200)
        assertEquals("gone by the end", 0, bright(frame(StartupPainter.DURATION)))
    }

    @Test
    fun `the sparkle sound is in the app`() {
        assertTrue(StartupSoundMode.entries.contains(StartupSoundMode.SPARKLE))
        assertNotNull(ctx.resources.openRawResource(R.raw.sparkle_chime).use { it.readBytes() }.takeIf { it.size > 10_000 })
    }

    /** With SHOTS_DIR set, a strip of frames to look at. */
    @Test
    fun `save frames to look at`() {
        val dir = System.getenv("SHOTS_DIR") ?: return
        File(dir).mkdirs()
        for (i in 0 until 6) {
            frame(StartupPainter.DURATION * (0.08f + i * 0.15f)).compress(Bitmap.CompressFormat.PNG, 100, File(dir, "startup-$i.png").outputStream())
        }
    }
}
