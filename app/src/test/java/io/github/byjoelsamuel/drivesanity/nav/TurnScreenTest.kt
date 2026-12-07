package io.github.byjoelsamuel.drivesanity.nav

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.DashPainter
import io.github.byjoelsamuel.drivesanity.DriveEngine
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.Units
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TurnScreenTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    /** The setter is private: only Google Maps' notification fills this in the app. */
    private fun say(info: GoogleNav.Info?) {
        GoogleNav::class.java.getDeclaredField("info").apply { isAccessible = true }.set(null, info)
    }

    @After
    fun forget() = GoogleNav.clear()

    private fun render(w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val whole = RectF(0f, 0f, w.toFloat(), h.toFloat())
        DashPainter(ctx).draw(Canvas(bmp), whole, DriveEngine.snapshot(), Units.MPH, Prefs.Layout.MAP, whole)
        return bmp
    }

    @Test
    fun theEmptyCardSaysWhatIsWrong() {
        assertEquals("Directions off", emptyTurnText(enabled = false, hasAccess = false).first)
        assertEquals("No access", emptyTurnText(enabled = true, hasAccess = false).first)
        assertEquals("No route", emptyTurnText(enabled = true, hasAccess = true).first)
    }

    @Test
    fun theTurnShowsOnTheWideAndTheTallScreen() {
        for ((w, h) in listOf(1280 to 480, 720 to 1280)) {
            say(null)
            val empty = render(w, h)
            say(GoogleNav.parse(listOf("0.3 mi", "Turn right onto Martin Luther King Junior Boulevard", "12 min (5.2 mi) · ETA 8:49 PM")))
            val turn = render(w, h)
            assertFalse("${w}x$h: the turn changes what's drawn", empty.sameAs(turn))
            System.getenv("SHOTS_DIR")?.let { dir ->
                File(dir, "turn-${w}x$h.png").outputStream().use { turn.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }
}
