package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The share picture's map under the path, its start and finish marks, and the clock times of the drive. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ShareMapTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val realTiles = ShareCard.tiles
    private val asked = mutableListOf<Int>()

    /** A stand-in map tile: dark ground with a lighter street grid, in a colour nothing else on the card uses. */
    private val tile = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply {
        val c = Canvas(this)
        c.drawColor(Color.rgb(40, 30, 90))
        val street = Paint().apply { color = Color.rgb(90, 80, 160); strokeWidth = 6f }
        for (i in 0..256 step 64) {
            c.drawLine(i.toFloat(), 0f, i.toFloat(), 256f, street)
            c.drawLine(0f, i.toFloat(), 256f, i.toFloat(), street)
        }
    }

    @After
    fun back() {
        ShareCard.tiles = realTiles
    }

    /** A drive out and around, about 12 km, a point every 5 s. */
    private fun drive(): Session {
        val pts = (0..300).map { i ->
            val a = i / 300.0 * Math.PI * 1.6
            SessionPoint(i * 5.0, 34.05 + 0.04 * sin(a), -118.25 + 0.06 * (1 - cos(a)), 40f + (i % 60), null, null, 0f, 0f, 0f)
        }
        return Session(pts)
    }

    private fun card(config: ShareConfig = ShareConfig(), hideEnds: Boolean = false): Bitmap {
        ShareCard.tiles = { z, _, _ -> asked += z; tile }
        val d = CardData.ofSession(drive(), "Morning drive", "14 DEC 2026", "Mazda3 2.5 AWD (2023)", Units.MPH, hideEnds, "7:42 AM", "8:07 AM")
        return ShareCard.render(ctx, d, config, ShareCard.Format.STORY, null)
    }

    private fun mapPixels(b: Bitmap) = (0 until b.height step 3).sumOf { y ->
        (0 until b.width step 3).count { x -> b.getPixel(x, y).let { Color.blue(it) > Color.red(it) + 25 && Color.blue(it) > Color.green(it) + 25 } }
    }

    @Test
    fun theMapIsUnderThePathAtAStreetLevelZoom() {
        assertTrue("the map shows", mapPixels(card()) > 2000)
        assertTrue("close enough to see streets: ${asked.distinct()}", asked.all { it in 11..16 })
        assertEquals("no map with Map switched off", 0, mapPixels(card(ShareConfig().with(Block.MAP, false))))
    }

    @Test
    fun theStartIsMarkedInGreen() {
        // Every point of this drive is fast enough to be drawn amber or red, so green can only be the start's dot.
        val b = card()
        val colours = (0 until b.height step 2).flatMap { y -> (0 until b.width step 2).map { x -> b.getPixel(x, y) } }.toSet()
        assertTrue("a green start", Colors.GOOD in colours)
    }

    @Test
    fun theClockTimesAreThereToPick() {
        val d = CardData.ofSession(drive(), "Drive", "1 JAN", "Car", Units.MPH, false, "7:42 AM", "8:07 AM")
        assertTrue(d.has(Block.START_TIME) && d.has(Block.END_TIME) && d.has(Block.MAP))
        val none = CardData.ofSession(drive(), "Drive", "1 JAN", "Car", Units.MPH, false)
        assertFalse(none.has(Block.START_TIME))
    }

    @Test
    fun aPictureSavedBeforeTheseBlocksGetsThemSwitchedOn() {
        val old = "DISTANCE,TIME,PATH,TOP_SPEED;0.5;GLASS;MIDDLE"
        val c = ShareConfig.decode(old)
        assertTrue(Block.START_TIME in c.blocks && Block.END_TIME in c.blocks && Block.MAP in c.blocks)
        assertFalse("what was off stays off", Block.BRAKING in c.blocks)
        // Once saved with them, switching one off sticks.
        val off = ShareConfig.decode(c.with(Block.MAP, false).encode())
        assertFalse(Block.MAP in off.blocks)
    }

    @Test
    fun aShareWithoutAMapStillWorksWhenTheTilesCantBeHad() {
        ShareCard.tiles = { _, _, _ -> null }
        val d = CardData.ofSession(drive(), "Drive", "1 JAN", "Car", Units.MPH, true, "7:42 AM", "8:07 AM")
        val b = ShareCard.render(ctx, d, ShareConfig(), ShareCard.Format.POST, null)
        assertEquals(0, mapPixels(b))
    }

    /** With SHOTS_DIR set, the card with the stand-in map, to look at. */
    @Test
    fun saveTheCardToLookAt() {
        val dir = System.getenv("SHOTS_DIR") ?: return
        File(dir).mkdirs()
        card(hideEnds = true).compress(Bitmap.CompressFormat.PNG, 100, File(dir, "share-map-story.png").outputStream())
    }
}
