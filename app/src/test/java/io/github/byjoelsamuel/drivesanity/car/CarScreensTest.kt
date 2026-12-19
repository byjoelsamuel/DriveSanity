package io.github.byjoelsamuel.drivesanity.car

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.car.app.HandshakeInfo
import androidx.car.app.OnDoneCallback
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.testing.TestCarContext
import androidx.car.app.testing.TestScreenManager
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.media.MediaWatcher
import io.github.byjoelsamuel.drivesanity.media.NowPlaying
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private fun stripOf(t: Template): List<Action> = (t as MapWithContentTemplate).actionStrip!!.actions

    @Test
    fun everyScreenIsAMapWithAPanelNotANavigationScreen() {
        // Android Auto runs one navigation app at a time, and opening one ends Google Maps' route. So never that.
        for (layout in Prefs.Layout.entries) {
            val t = screen(layout)
            assertTrue("$layout", t is MapWithContentTemplate)
            assertTrue("$layout: the panel is the list of screens", (t as MapWithContentTemplate).contentTemplate is ListTemplate)
        }
    }

    @Test
    fun theDefaultScreenIsTheOneBesideGoogleMaps() {
        // DashScreen on its own is the "+ Maps" entry; only the full-screen entry is a navigation screen.
        assertTrue(screen(Prefs.Layout.GAUGES) is MapWithContentTemplate)
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("androidx.car.app.MAP_TEMPLATES"))
        assertFalse("the car's microphone went with in-car search", manifest.contains("RECORD_AUDIO"))
    }

    @Test
    fun everyScreenHasRecordAsAnIconAtTheEnd() {
        for (layout in Prefs.Layout.entries) {
            val t = titles(stripOf(screen(layout)))
            assertTrue("$layout: one or two buttons: $t", t.size in 1..2)
            assertEquals("$layout", "ic_record", t.last())
            assertTrue("$layout: words are short enough to read at a glance: $t", t.all { it.length <= 12 })
        }
    }

    @Test
    fun theFirstButtonFitsTheScreenAndCalibrateStaysOnThePhone() {
        assertEquals(listOf("ic_record"), titles(stripOf(screen(Prefs.Layout.GAUGES))))
        assertEquals(listOf("ic_record"), titles(stripOf(screen(Prefs.Layout.MAP))))
        assertEquals("ic_lyrics", titles(stripOf(screen(Prefs.Layout.MUSIC))).first())
        assertEquals("Read codes", titles(stripOf(screen(Prefs.Layout.DIAG))).first())
        assertEquals("Clear run", titles(stripOf(screen(Prefs.Layout.LAUNCH))).first())
    }

    @Test
    fun recordIsARedDot() {
        val rec = stripOf(screen(Prefs.Layout.GAUGES)).last()
        assertEquals(CarColor.RED, rec.icon!!.tint)
    }

    private fun panel(t: Template) = ((t as MapWithContentTemplate).contentTemplate as ListTemplate).singleList!!

    @Test
    fun thePanelListsEveryScreenButZeroToSixtyWithTheCurrentOnePicked() {
        val list = panel(screen(Prefs.Layout.DIAG))
        // Driving screens first, the parked ones last.
        val expected = listOf(Prefs.Layout.GAUGES, Prefs.Layout.MAP, Prefs.Layout.MUSIC, Prefs.Layout.CLOCK, Prefs.Layout.RETRO, Prefs.Layout.DIAG)
        assertEquals(expected.map { it.title }, list.items.map { (it as Row).title.toString() })
        assertEquals(expected.indexOf(Prefs.Layout.DIAG), list.selectedIndex)
        val launch = panel(screen(Prefs.Layout.LAUNCH))
        assertEquals("0–60 is listed while it's the one showing", Prefs.Layout.entries.size, launch.items.size)
    }

    @Test
    fun theFullScreenEntryIsANavigationScreenWithAScreensButton() {
        for (layout in Prefs.Layout.entries) {
            Prefs.setLayout(ctx, layout)
            val t = DashScreen(car, fullScreen = true).onGetTemplate()
            assertTrue("$layout fills the display", t is NavigationTemplate)
            val buttons = titles((t as NavigationTemplate).actionStrip!!.actions)
            assertTrue("$layout: $buttons", "ic_screens" in buttons && "ic_record" in buttons)
        }
    }

    @Test
    fun theScreensButtonOpensTheListAndPickingGoesBackToTheDashboard() {
        Prefs.setLayout(ctx, Prefs.Layout.GAUGES)
        car.lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED
        val screens = car.getCarService(TestScreenManager::class.java)
        val dash = DashScreen(car, fullScreen = true)
        screens.push(dash)
        val strip = (dash.onGetTemplate() as NavigationTemplate).actionStrip!!.actions
        strip.first { titles(listOf(it)) == listOf("ic_screens") }.onClickDelegate!!.sendClick(done)
        val picker = screens.top
        assertTrue(picker is ScreenPickerScreen)
        val list = (picker.onGetTemplate() as ListTemplate).singleList!!
        list.onSelectedDelegate!!.sendSelected(ScreenList.shown(Prefs.Layout.GAUGES).indexOf(Prefs.Layout.CLOCK), done)
        assertEquals(Prefs.Layout.CLOCK, Prefs.layout(ctx))
        assertEquals("back on the dashboard", dash, screens.top)
    }

    @Test
    fun androidAutoListsTwoEntriesOneFullScreenOneBesideMaps() {
        val found = ctx.packageManager.queryIntentServices(
            Intent("androidx.car.app.CarAppService").setPackage(ctx.packageName),
            PackageManager.GET_RESOLVED_FILTER,
        )
        val byName = found.associate { it.serviceInfo.name.substringAfterLast('.') to it.filter.categoriesIterator().asSequence().toList() }
        assertEquals(listOf("androidx.car.app.category.NAVIGATION"), byName["DriveFullCarAppService"])
        assertEquals(listOf("androidx.car.app.category.WEATHER"), byName["DriveCarAppService"])
    }

    @Test
    fun pickingInThePanelSwitchesScreenAndKeepsTheSameRows() {
        Prefs.setLayout(ctx, Prefs.Layout.GAUGES)
        val dash = DashScreen(car)
        val before = panel(dash.onGetTemplate())
        val shown = ScreenList.shown(Prefs.Layout.GAUGES)
        before.onSelectedDelegate!!.sendSelected(shown.indexOf(Prefs.Layout.CLOCK), done)
        assertEquals(Prefs.Layout.CLOCK, Prefs.layout(ctx))
        val after = panel(dash.onGetTemplate())
        // Same rows, only the pick moved: Android Auto counts that as a refresh, not one of its five steps.
        assertEquals(before.items.map { (it as Row).title.toString() }, after.items.map { (it as Row).title.toString() })
        assertEquals(shown.indexOf(Prefs.Layout.CLOCK), after.selectedIndex)
    }

    private fun cornerIcons(t: Template): Int = (t as MapWithContentTemplate).mapController?.mapActionStrip?.actions?.size ?: 0

    @Test
    fun musicHasPreviousPlayPauseAndNextAtTheCorner() {
        MediaWatcher.now = song(playing = true)
        val corner = (screen(Prefs.Layout.MUSIC) as MapWithContentTemplate).mapController!!.mapActionStrip!!.actions
        assertEquals(3, corner.size)
        assertTrue("icons only, so they fit at the corner", corner.all { it.icon != null && it.title == null })
        corner.forEach { it.onClickDelegate!!.sendClick(done) } // pressing them with nothing to control must not crash
    }

    @Test
    fun theMapGetsMusicButtonsOnlyWhileSomethingIsPlaying() {
        MediaWatcher.now = null
        assertEquals(0, cornerIcons(screen(Prefs.Layout.MAP)))
        MediaWatcher.now = song(playing = true)
        assertEquals(3, cornerIcons(screen(Prefs.Layout.MAP)))
    }

    @Test
    fun playingAndPausingChangesOnlyTheIconNotTheShapeOfTheScreen() {
        MediaWatcher.now = song(playing = true)
        val a = cornerIcons(screen(Prefs.Layout.MUSIC))
        MediaWatcher.now = song(playing = false)
        val b = cornerIcons(screen(Prefs.Layout.MUSIC))
        assertEquals(a, b)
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
