package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.CarKit.Pane
import io.github.byjoelsamuel.drivesanity.map.Geo
import io.github.byjoelsamuel.drivesanity.map.LatLon
import io.github.byjoelsamuel.drivesanity.map.MapPainter
import io.github.byjoelsamuel.drivesanity.media.MediaWatcher
import io.github.byjoelsamuel.drivesanity.media.NowPlaying
import io.github.byjoelsamuel.drivesanity.nav.Limit
import io.github.byjoelsamuel.drivesanity.nav.Nav
import io.github.byjoelsamuel.drivesanity.nav.Place
import io.github.byjoelsamuel.drivesanity.nav.Route
import io.github.byjoelsamuel.drivesanity.nav.SpeedLimit
import io.github.byjoelsamuel.drivesanity.nav.Step
import io.github.byjoelsamuel.drivesanity.ui.SettingsDraft
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The car screens on displays of every shape, in a split-screen pane, and with a song playing. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CarLayoutsTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val sizes = listOf(800 to 480, 960 to 540, 1280 to 720, 1920 to 720, 1280 to 480, 520 to 440, 480 to 480, 720 to 1280)
    private val reading = DashView.EXAMPLE.copy(speedMps = 88f) // three digits, the widest it gets

    private fun song(playing: Boolean = true) = NowPlaying(
        "A song with quite a long name", "A band with a long name too", "Album", null, Color.GRAY, null, "Player", playing, 30_000, 200_000,
        SystemClock.elapsedRealtime(), 1f, true, true, "x",
    )

    private fun draw(w: Int, h: Int, layout: Prefs.Layout, s: Snapshot = reading, day: Boolean = false, painter: DashPainter = DashPainter(ctx)): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        painter.draw(Canvas(bmp), RectF(0f, 0f, w.toFloat(), h.toFloat()), s, Units.MPH, layout, day = day)
        return bmp
    }

    @Before
    fun quiet() {
        MediaWatcher.holdForTest = true
        MediaWatcher.now = null
        Nav.stop()
        Prefs.setAlerts(ctx, false)
        Prefs.setSongOnScreens(ctx, true)
    }

    @After
    fun tidy() {
        quiet()
        MediaWatcher.holdForTest = false
        SpeedLimit.current = null
        Prefs.setAlerts(ctx, true)
        Prefs.setLyrics(ctx, false)
        Prefs.setDayMap(ctx, true)
    }

    @Test
    fun aScreensShapeDecidesItsLayout() {
        val shapes = mapOf((800 to 480) to Pane.NORMAL, (1280 to 720) to Pane.NORMAL, (1920 to 720) to Pane.WIDE, (1280 to 480) to Pane.WIDE, (520 to 440) to Pane.SPLIT, (720 to 1280) to Pane.TALL)
        for ((size, pane) in shapes) assertEquals("$size", pane, Pane.of(RectF(0f, 0f, size.first.toFloat(), size.second.toFloat())))
    }

    @Test
    fun aReadingThatsWrongAlwaysGetsAPlaceAndOneThatsMissingGivesItsUp() {
        fun names(s: Snapshot, n: Int) = Readings.pick(Readings.all(s, Units.KMH), n).map { it.name }
        assertEquals(listOf("OIL", "WATER", "FUEL"), names(DashView.EXAMPLE, 3))
        assertEquals("a flat battery pushes the fuel out", listOf("OIL", "WATER", "BATTERY"), names(DashView.EXAMPLE.copy(volts = 11.2f), 3))
        assertEquals("low fuel shows even where there are only two", listOf("OIL", "FUEL"), names(DashView.EXAMPLE.copy(fuelPct = 8f), 2))
        assertEquals("a car without an oil reading shows the next one", listOf("WATER", "FUEL", "INTAKE"), names(DashView.EXAMPLE.copy(oilC = null), 3))
        assertEquals("OIL COLD", names(DashView.EXAMPLE.copy(oilC = 20f), 1).single())
    }

    @Test
    fun nothingRunsOffTheEdgeOfGaugesOrTheClusterOnAnyDisplay() {
        SpeedLimit.current = Limit(110, false)
        MediaWatcher.now = song()
        for (layout in listOf(Prefs.Layout.GAUGES, Prefs.Layout.CLUSTER)) for ((w, h) in sizes) {
            val bmp = draw(w, h, layout, reading.copy(volts = 11.2f, oilC = 20f, recording = true))
            val edge = (minOf(w, h) * 0.05f).toInt() - 2 // the margin every screen keeps clear
            for (x in 0 until w step 2) for (y in listOf(1, edge - 1, h - edge, h - 2)) assertEquals("$layout ${w}x$h at $x,$y", Colors.BG, bmp.getPixel(x, y))
            for (y in 0 until h step 2) for (x in listOf(1, edge - 1, w - edge, w - 2)) assertEquals("$layout ${w}x$h at $x,$y", Colors.BG, bmp.getPixel(x, y))
        }
    }

    @Test
    fun everyScreenDrawsItselfAtEverySizeAndNotTheGaugesInstead() {
        MediaWatcher.now = song()
        for ((w, h) in sizes) {
            val seen = Prefs.Layout.entries.associateWith { l -> draw(w, h, l).let { b -> IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }.contentHashCode() } }
            assertEquals("${w}x$h: ten different pictures", Prefs.Layout.entries.size, seen.values.toSet().size)
        }
    }

    @Test
    fun theMusicButtonsCanBePressedOnEveryDisplay() {
        MediaWatcher.now = song()
        for (lyrics in listOf(false, true)) for ((w, h) in sizes) {
            Prefs.setLyrics(ctx, lyrics)
            val painter = DashPainter(ctx)
            draw(w, h, Prefs.Layout.MUSIC, painter = painter)
            val found = (0 until w step 8).flatMap { x -> (0 until h step 8).mapNotNull { y -> painter.musicHit(x.toFloat(), y.toFloat()) } }.toSet()
            assertEquals("${w}x$h", if (lyrics) setOf(MusicTouch.LYRICS) else MusicTouch.entries.toSet(), found)
        }
    }

    private fun songShown(w: Int, h: Int, layout: Prefs.Layout): Boolean {
        val painter = DashPainter(ctx)
        draw(w, h, layout, painter = painter)
        return (0 until w step 10).any { x -> (0 until h step 10).any { y -> painter.songHit(layout, x.toFloat(), y.toFloat()) } }
    }

    @Test
    fun theSongShowsWhileItPlaysExceptBesideAndroidAutosOwnCard() {
        val driving = listOf(Prefs.Layout.GAUGES, Prefs.Layout.CLUSTER, Prefs.Layout.MAP)
        for (l in driving) assertFalse("$l with nothing playing", songShown(800, 480, l))
        MediaWatcher.now = song()
        for (l in driving) {
            assertTrue("$l", songShown(800, 480, l))
            assertTrue("$l wide", songShown(1920, 720, l))
            assertFalse("$l in a split screen", songShown(520, 440, l))
        }
        MediaWatcher.now = song(playing = false)
        for (l in driving) assertEquals("$l paused: the map keeps its bar", l == Prefs.Layout.MAP, songShown(800, 480, l))
        MediaWatcher.now = song()
        Prefs.setSongOnScreens(ctx, false)
        for (l in driving) assertFalse("$l switched off", songShown(800, 480, l))
    }

    @Test
    fun theMapIsLightByDayAndItsFiguresStayDark() {
        val here = reading.copy(position = null)
        fun light(b: Bitmap, x: Int, y: Int) = Color.luminance(b.getPixel(x, y))
        val night = draw(1280, 720, Prefs.Layout.MAP, here)
        val day = draw(1280, 720, Prefs.Layout.MAP, here, day = true)
        assertTrue(light(night, 640, 100) < 0.05f)
        assertTrue(light(day, 640, 100) > 0.6f)
        assertEquals("the corners are the same day and night", CarKit.PLATTER, day.getPixel(60, 540))
    }

    @Test
    fun theLastTwentySecondsScrollAndLeaveGapsWhereNothingWasRead() {
        val t = DriveTrace()
        assertNull(t.throttle(DriveTrace.COUNT - 1))
        for (i in 0..4) t.add(i * DriveTrace.STEP_MS, i * 10f, i.toFloat())
        assertEquals(40f, t.throttle(DriveTrace.COUNT - 1))
        assertEquals(30f, t.throttle(DriveTrace.COUNT - 2))
        assertNull("before it started", t.throttle(0))
        assertEquals(4f, t.fastest())
        t.add(7 * DriveTrace.STEP_MS, 70f, null)
        assertNull("a gap, not a guess", t.throttle(DriveTrace.COUNT - 2))
        assertNull(t.speed(DriveTrace.COUNT - 1))
        assertNotNull(t.speed(DriveTrace.COUNT - 4))
        t.add(10_000 * DriveTrace.STEP_MS, 5f, 5f)
        assertEquals("away too long starts again", 1, (0 until DriveTrace.COUNT).count { t.throttle(it) != null })
    }

    @Test
    fun theTwoSwitchesWaitForApplyLikeTheRest() {
        val draft = SettingsDraft(ctx)
        draft.edit { it.copy(songOnScreens = false, dayMap = false) }
        assertEquals(listOf("Song on the driving screens", "Light map by day"), draft.changes().map { it.label })
        assertTrue(Prefs.songOnScreens(ctx) && Prefs.dayMap(ctx))
        draft.resetStaged(SettingsDraft.Group.SCREEN)
        assertFalse(draft.dirty)
    }

    @Test
    fun theNextTurnTakesTheStrip() {
        assertFalse(MapPainter.hasDirections)
        val before = draw(520, 440, Prefs.Layout.GAUGES)
        val here = LatLon(34.0, -118.0)
        val corner = Geo.offset(here, 0.0, 400.0)
        val end = Geo.offset(corner, 90.0, 3000.0)
        val steps = listOf(Step(here, "depart", "", "Main Street", 0, 400.0, 30.0), Step(corner, "turn", "right", "Oak Avenue", 0, 3000.0, 200.0), Step(end, "arrive", "", "", 0, 0.0, 0.0))
        Nav.start(Place("There", end))
        Nav.take(Route(listOf(here, corner, end), steps, 3400.0, 230.0))
        assertTrue(MapPainter.hasDirections)
        val after = draw(520, 440, Prefs.Layout.GAUGES)
        assertFalse("the bottom row changes", before.getPixel(40, 400) == after.getPixel(40, 400) && before.sameAs(after))
    }
}
