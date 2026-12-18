package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.RetroRoad.COLS
import io.github.byjoelsamuel.drivesanity.RetroRoad.ROWS
import io.github.byjoelsamuel.drivesanity.map.Geo
import io.github.byjoelsamuel.drivesanity.map.LatLon
import io.github.byjoelsamuel.drivesanity.nav.Arrow
import io.github.byjoelsamuel.drivesanity.nav.Route
import io.github.byjoelsamuel.drivesanity.ui.SettingsDraft
import java.io.File
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Retro screen's road panel: what it draws for a route, for Google's turn, and with no directions. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RetroRoadTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val here = LatLon(40.0, -75.0)
    private val still = Snapshot(14f, 4f, null, emptyList(), true, false, false, true)

    private fun lit(g: BooleanArray, x: Int, y: Int) = g[y * COLS + x]

    /** Lit dots in a block, not counting the car arrow at the bottom. */
    private fun anyLit(g: BooleanArray, xs: IntRange, ys: IntRange) = ys.any { y -> xs.any { x -> lit(g, x, y) } }

    @Test
    fun `a left turn bends the road off to the left and nothing goes right`() {
        val g = RetroRoad.dots(RetroRoad.View.Turn(Arrow.LEFT))
        val bend = (ROWS * 0.36f).roundToInt()
        assertTrue("road up from the car", lit(g, RetroRoad.CAR_X, RetroRoad.CAR_Y - 3))
        assertTrue("road off to the left", lit(g, 1, bend))
        assertFalse("nothing to the right", anyLit(g, RetroRoad.CAR_X + 3 until COLS, 0 until RetroRoad.CAR_Y))
        assertFalse("nothing above the turn", anyLit(g, 0 until COLS, 0 until bend - 2))
    }

    @Test
    fun `facing east, a route that runs east goes straight up the panel`() {
        val route = listOf(here, Geo.offset(here, 90.0, 300.0))
        val s = still.copy(position = here, headingDeg = 90f)
        val view = RetroRoad.viewFor(s, Route(route, emptyList(), 300.0, 30.0), null)
        assertTrue(view is RetroRoad.View.Path)
        val (x, y) = (view as RetroRoad.View.Path).points[1]
        assertEquals(0f, x, 2f)
        assertEquals(300f, y, 2f)
        val g = RetroRoad.dots(view)
        assertTrue("straight ahead is lit", lit(g, RetroRoad.CAR_X, RetroRoad.CAR_Y / 2))
        assertFalse("off to the side isn't", anyLit(g, 0 until RetroRoad.CAR_X - 4, 0 until RetroRoad.CAR_Y))
    }

    @Test
    fun `facing north, a route that runs east turns right`() {
        val route = listOf(here, Geo.offset(here, 90.0, 300.0))
        val s = still.copy(position = here, headingDeg = 0f)
        val (x, y) = (RetroRoad.viewFor(s, Route(route, emptyList(), 300.0, 30.0), null) as RetroRoad.View.Path).points[1]
        assertEquals(300f, x, 2f)
        assertEquals(0f, y, 2f)
    }

    @Test
    fun `Google's turn wins over this app's route, and with neither it's the plain road`() {
        val route = Route(listOf(here, Geo.offset(here, 0.0, 200.0)), emptyList(), 200.0, 20.0)
        val s = still.copy(position = here, headingDeg = 0f)
        assertEquals(RetroRoad.View.Turn(Arrow.RIGHT), RetroRoad.viewFor(s, route, Arrow.RIGHT))
        assertTrue(RetroRoad.viewFor(s, null, null) is RetroRoad.View.Ahead)
        assertTrue("no fix, no route drawing", RetroRoad.viewFor(still, route, null) is RetroRoad.View.Ahead)
    }

    @Test
    fun `the centre marks slide as you drive`() {
        val a = RetroRoad.dots(RetroRoad.View.Ahead(0.0))
        val b = RetroRoad.dots(RetroRoad.View.Ahead(8.0))
        val centre = { g: BooleanArray -> (0 until RetroRoad.CAR_Y).map { lit(g, RetroRoad.CAR_X, it) } }
        assertTrue(centre(a) != centre(b))
    }

    @Test
    fun `compass points`() {
        assertEquals("N", RetroPainter.compass(0f))
        assertEquals("N", RetroPainter.compass(350f))
        assertEquals("NE", RetroPainter.compass(40f))
        assertEquals("W", RetroPainter.compass(271f))
    }

    @Test
    fun `the Retro screen draws the road panel in place of the g-force scope`() {
        val painter = DashPainter(ctx)
        val s = still.copy(speedMps = 20f, headingDeg = 45f, position = here, calibrated = true)
        fun frame(panel: Prefs.RetroPanel) = Bitmap.createBitmap(1280, 480, Bitmap.Config.ARGB_8888).also {
            painter.draw(Canvas(it), RectF(0f, 0f, 1280f, 480f), s, Units.KMH, Prefs.Layout.RETRO, retroPanel = panel)
        }
        val road = frame(Prefs.RetroPanel.ROAD)
        val scope = frame(Prefs.RetroPanel.GFORCE)
        System.getenv("SHOTS_DIR")?.let { dir ->
            File(dir).mkdirs()
            File(dir, "retro-road.png").outputStream().use { road.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        // The panel sits on the right; the left of the screen is the same either way.
        var differ = 0
        var leftDiffer = 0
        for (y in 0 until 480 step 3) {
            for (x in 0 until 1280 step 3) {
                if (road.getPixel(x, y) != scope.getPixel(x, y)) if (x > 960) differ++ else leftDiffer++
            }
        }
        assertTrue("the panel changed", differ > 500)
        assertEquals("the rest didn't", 0, leftDiffer)
        // Everything on it is the screen's one green.
        val px = road.getPixel(1200, 300)
        assertTrue(Color.red(px) <= Color.green(px))
    }

    @Test
    fun `the side panel is a staged setting like the rest`() {
        Prefs.setRetroPanel(ctx, Prefs.RetroPanel.GFORCE)
        val draft = SettingsDraft(ctx)
        draft.edit { it.copy(retroPanel = Prefs.RetroPanel.ROAD) }
        assertEquals(Prefs.RetroPanel.GFORCE, Prefs.retroPanel(ctx))
        assertEquals("Retro side panel", draft.changes().single().label)
        draft.resetStaged(SettingsDraft.Group.SCREEN)
        assertFalse(draft.dirty)
    }
}
