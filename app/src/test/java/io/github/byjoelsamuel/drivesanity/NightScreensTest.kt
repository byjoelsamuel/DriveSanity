package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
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

/** The footage behind Midnight, and the dials of 80s Digital, on every shape of screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NightScreensTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun theFootagePlaysAndGoesRoundAgain() {
        val f = NightFootage(ctx)
        val still = checkNotNull(f.next(0f))
        assertEquals(960 to 480, still.width to still.height)
        assertTrue("${f.count} pictures", f.count > 200)
        val parked = still.getPixel(480, 240)
        repeat(3) { assertEquals(parked, checkNotNull(f.next(0f)).getPixel(480, 240)) }
        // Every step wants another picture; more steps than there are pictures, so it passes the join.
        val seen = HashSet<Int>()
        repeat(f.count * 2) {
            val b = checkNotNull(f.next(7f))
            seen += (0 until 960 step 60).fold(0) { h, x -> h * 31 + b.getPixel(x, 330) }
            Thread.sleep(2)
        }
        assertTrue("it moved: ${seen.size}", seen.size > 20)
    }

    @Test
    fun theFootageStopsWithTheCarAndNeverRunsAway() {
        assertEquals(0f, NightFootage.rate(null), 0f)
        assertEquals(0f, NightFootage.rate(0.2f), 0f)
        assertTrue(NightFootage.rate(10f) < NightFootage.rate(25f))
        assertEquals(28f, NightFootage.rate(90f), 0f)
    }

    @Test
    fun bothScreensDrawOnEveryShapeOfScreenInBothUnits() {
        val dir = System.getenv("SHOTS_DIR")?.let { File(it).apply { mkdirs() } }
        for ((w, h) in listOf(800 to 480, 1280 to 720, 1920 to 720, 1280 to 480, 900 to 1600, 360 to 170)) {
            for (layout in listOf(Prefs.Layout.MIDNIGHT, Prefs.Layout.EIGHTIES)) {
                val painter = DashPainter(ctx)
                for (units in Units.entries) {
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    val r = RectF(0f, 0f, w.toFloat(), h.toFloat())
                    repeat(3) { painter.draw(Canvas(bmp), r, DashView.EXAMPLE, units, layout, r) }
                    assertNotNull(bmp)
                    if (dir != null) {
                        File(dir, "night-${layout.name.lowercase()}-${w}x$h-${units.name.lowercase()}.png").outputStream()
                            .use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                }
            }
        }
    }
}
