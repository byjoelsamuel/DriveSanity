package io.github.byjoelsamuel.drivesanity.car

import android.content.Context
import android.os.SystemClock
import androidx.car.app.HandshakeInfo
import androidx.car.app.OnDoneCallback
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.GridItem
import androidx.car.app.model.GridTemplate
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.testing.TestCarContext
import androidx.car.app.testing.TestScreenManager
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.media.MediaWatcher
import io.github.byjoelsamuel.drivesanity.media.NowPlaying
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The car screens, built against a stand-in Android Auto: what buttons each one has, and that they do something. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CarScreensTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var car: TestCarContext

    private val done = object : OnDoneCallback {}

    @Before
    fun setUp() {
        car = TestCarContext.createCarContext(ctx)
        newAndroidAuto(7)
        MediaWatcher.now = null
    }

    @After
    fun tearDown() {
        MediaWatcher.now = null
        Prefs.setLayout(ctx, Prefs.Layout.GAUGES)
    }

    private fun newAndroidAuto(level: Int) = car.updateHandshakeInfo(HandshakeInfo("com.test.host", level))

    private fun screen(layout: Prefs.Layout): Template {
        Prefs.setLayout(ctx, layout)
        return DashScreen(car).onGetTemplate()
    }

    private fun song(playing: Boolean) = NowPlaying(
        title = "Song", artist = "Artist", album = "", art = null, accent = 0, appIcon = null, appName = "Player",
        playing = playing, positionMs = 0, durationMs = 100_000, basedAtMs = SystemClock.elapsedRealtime(), speed = 1f,
        canPrev = true, canNext = true, pkg = "p",
    )

    /** Each button as its words, or as its icon's name ("ic_record") when it's an icon. */
    private fun titles(actions: List<Action>) = actions.map { a ->
        a.title?.toString() ?: car.resources.getResourceEntryName(a.icon!!.icon!!.resId)
    }

    private fun stripOf(t: Template): List<Action> = when (t) {
        is NavigationTemplate -> t.actionStrip!!.actions
        else -> error("unexpected ${t.javaClass.simpleName}")
    }

    @Test
    fun everyScreenHasRecordAndScreensAsIconsAtTheEnd() {
        for (layout in Prefs.Layout.entries) {
            val t = titles(stripOf(screen(layout)))
            assertTrue("$layout: two or three buttons: $t", t.size in 2..3)
            assertEquals("$layout", listOf("ic_record", "ic_screens"), t.takeLast(2))
            assertTrue("$layout: words are short enough to read at a glance: $t", t.all { it.length <= 12 })
        }
    }

    @Test
    fun theFirstButtonFitsTheScreenAndCalibrateStaysOnThePhone() {
        assertEquals(listOf("ic_record", "ic_screens"), titles(stripOf(screen(Prefs.Layout.GAUGES))))
        assertEquals("ic_search", titles(stripOf(screen(Prefs.Layout.MAP))).first())
        assertEquals("ic_lyrics", titles(stripOf(screen(Prefs.Layout.MUSIC))).first())
        assertEquals("Read codes", titles(stripOf(screen(Prefs.Layout.DIAG))).first())
        assertEquals("Clear run", titles(stripOf(screen(Prefs.Layout.LAUNCH))).first())
    }

    @Test
    fun recordIsARedDot() {
        val rec = stripOf(screen(Prefs.Layout.GAUGES)).first()
        assertEquals(CarColor.RED, rec.icon!!.tint)
    }

    @Test
    fun screensOpensThePickerAndSearchOpensWhereTo() {
        val manager = car.getCarService(TestScreenManager::class.java)
        stripOf(screen(Prefs.Layout.GAUGES)).last().onClickDelegate!!.sendClick(done)
        assertTrue(manager.screensPushed.last() is ScreenPickerScreen)
        stripOf(screen(Prefs.Layout.MAP)).first().onClickDelegate!!.sendClick(done)
        assertTrue(manager.screensPushed.last() is SearchScreen)
    }

    private fun cornerIcons(t: Template): Int = (t as NavigationTemplate).mapActionStrip?.actions?.size ?: 0

    @Test
    fun musicHasPreviousPlayPauseAndNextAtTheCorner() {
        MediaWatcher.now = song(playing = true)
        val t = screen(Prefs.Layout.MUSIC)
        assertTrue("one plain template, with no panel taking half the screen", t is NavigationTemplate)
        val corner = (t as NavigationTemplate).mapActionStrip!!.actions
        assertEquals(3, corner.size)
        assertTrue("icons only, so they fit at the corner", corner.all { it.icon != null && it.title == null })
        corner.forEach { it.onClickDelegate!!.sendClick(done) } // pressing them with nothing to control must not crash
    }

    @Test
    fun theMapGetsSearchAndMusicButtonsOnlyWhileSomethingIsPlaying() {
        MediaWatcher.now = null
        assertEquals(1, cornerIcons(screen(Prefs.Layout.MAP)))
        MediaWatcher.now = song(playing = true)
        assertEquals(4, cornerIcons(screen(Prefs.Layout.MAP)))
    }

    @Test
    fun playingAndPausingChangesOnlyTheIconNotTheShapeOfTheScreen() {
        MediaWatcher.now = song(playing = true)
        val a = (screen(Prefs.Layout.MUSIC) as NavigationTemplate).mapActionStrip!!.actions.size
        MediaWatcher.now = song(playing = false)
        val b = (screen(Prefs.Layout.MUSIC) as NavigationTemplate).mapActionStrip!!.actions.size
        assertEquals(a, b)
    }

    @Test
    fun theOtherScreensAreUnchanged() {
        for (layout in listOf(Prefs.Layout.GAUGES, Prefs.Layout.RETRO, Prefs.Layout.DIAG, Prefs.Layout.LAUNCH)) {
            assertTrue("$layout", screen(layout) is NavigationTemplate)
        }
    }

    @Test
    fun aFrameThatFailsIsRecordedAndTheCarScreenKeepsGoing() {
        ctx.getSharedPreferences("car_health", Context.MODE_PRIVATE).edit().clear().commit()
        io.github.byjoelsamuel.drivesanity.CarHealth.clearError(ctx)
        val dash = DashScreen(car)
        dash.faultForTest = { throw IllegalStateException("bad frame") }
        val surface = android.view.Surface(android.graphics.SurfaceTexture(0))
        // Neither of these may throw: Android Auto calls both, and a throw would end the app.
        dash.onSurfaceAvailable(androidx.car.app.SurfaceContainer(surface, 800, 480, 160))
        dash.onVisibleAreaChanged(android.graphics.Rect(0, 0, 800, 480))
        val err = io.github.byjoelsamuel.drivesanity.CarHealth.read(ctx).lastError
        assertTrue("the error should be recorded, was $err", err != null && err.contains("bad frame"))
        // And with the fault gone, the screen draws again without recording anything new.
        dash.faultForTest = null
        io.github.byjoelsamuel.drivesanity.CarHealth.clearError(ctx)
        dash.onVisibleAreaChanged(android.graphics.Rect(0, 0, 800, 480))
        assertEquals(null, io.github.byjoelsamuel.drivesanity.CarHealth.read(ctx).lastError)
    }
}
