package io.github.byjoelsamuel.drivesanity.car

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.car.app.HandshakeInfo
import androidx.car.app.OnDoneCallback
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.testing.TestCarContext
import androidx.car.app.testing.TestScreenManager
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.map.LatLon
import io.github.byjoelsamuel.drivesanity.map.MapCamera
import io.github.byjoelsamuel.drivesanity.media.MediaWatcher
import io.github.byjoelsamuel.drivesanity.media.NowPlaying
import io.github.byjoelsamuel.drivesanity.nav.Nav
import io.github.byjoelsamuel.drivesanity.nav.Place
import io.github.byjoelsamuel.drivesanity.nav.Places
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
        MediaWatcher.holdForTest = true
        MediaWatcher.now = null
    }

    @After
    fun tearDown() {
        MediaWatcher.holdForTest = false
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

    private fun stripOf(t: Template): List<Action> = (t as NavigationTemplate).actionStrip!!.actions

    @Test
    fun everyScreenFillsTheDisplayAndHasAScreensButton() {
        for (layout in Prefs.Layout.entries) {
            val t = screen(layout)
            assertTrue("$layout fills the display", t is NavigationTemplate)
            assertEquals("$layout", "ic_screens", titles(stripOf(t)).last())
        }
    }

    @Test
    fun theAppDoesntAskForPermissionsItNoLongerNeeds() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertFalse("the entry beside Google Maps is gone", manifest.contains("MAP_TEMPLATES"))
        assertFalse("the car's microphone went with in-car search", manifest.contains("RECORD_AUDIO"))
    }

    @Test
    fun everyScreenHasRecordAsAnIconBeforeScreens() {
        for (layout in Prefs.Layout.entries) {
            val t = titles(stripOf(screen(layout)))
            assertTrue("$layout: two or three buttons: $t", t.size in 2..3)
            assertEquals("$layout", "ic_record", t[t.size - 2])
            assertTrue("$layout: words are short enough to read at a glance: $t", t.all { it.length <= 12 })
        }
    }

    @Test
    fun theFirstButtonFitsTheScreenAndCalibrateStaysOnThePhone() {
        assertEquals(listOf("ic_record", "ic_screens"), titles(stripOf(screen(Prefs.Layout.GAUGES))))
        assertEquals(listOf("ic_where_to", "ic_record", "ic_screens"), titles(stripOf(screen(Prefs.Layout.MAP))))
        assertEquals("ic_lyrics", titles(stripOf(screen(Prefs.Layout.MUSIC))).first())
        assertEquals("Read codes", titles(stripOf(screen(Prefs.Layout.DIAG))).first())
        assertEquals("Clear run", titles(stripOf(screen(Prefs.Layout.LAUNCH))).first())
    }

    @Test
    fun recordIsARedDot() {
        val rec = stripOf(screen(Prefs.Layout.GAUGES)).first()
        assertEquals(CarColor.RED, rec.icon!!.tint)
    }

    private fun titlesOf(t: Template) = (t as ListTemplate).singleList!!.items.map { (it as Row).title.toString() }

    private fun picker(more: Boolean = false) = ScreenPickerScreen(car, more).onGetTemplate()

    @Test
    fun theListNeverHoldsMoreRowsThanTheCarShows() {
        // Android Auto drops rows past its limit without a word, so what doesn't fit has to be on a page of its own.
        val limit = car.getCarService(ConstraintManager::class.java).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        for (now in Prefs.Layout.entries) {
            Prefs.setLayout(ctx, now)
            val first = titlesOf(picker())
            val second = titlesOf(picker(more = true))
            assertTrue("$now: $first", first.size <= limit && second.size <= limit)
            assertTrue("$now is on one of them", now.title in first + second)
            assertEquals("$now: every screen can be reached", ScreenList.shown(now).map { it.title }.toSet(), (first + second).toSet())
        }
    }

    @Test
    fun zeroToSixtyIsOnlyListedWhileItsTheOneShowing() {
        assertFalse(Prefs.Layout.LAUNCH in ScreenList.shown(Prefs.Layout.GAUGES))
        assertTrue(Prefs.Layout.LAUNCH in ScreenList.shown(Prefs.Layout.LAUNCH))
    }

    @Test
    fun theListSaysWhichScreenIsShowing() {
        Prefs.setLayout(ctx, Prefs.Layout.MAP)
        val rows = (picker() as ListTemplate).singleList!!.items.map { it as Row }
        assertEquals(listOf("Map"), rows.filter { it.texts.any { t -> t.toString() == "Showing now" } }.map { it.title.toString() })
    }

    @Test
    fun theScreensButtonOpensTheListAndPickingGoesBackToTheDashboard() {
        Prefs.setLayout(ctx, Prefs.Layout.GAUGES)
        car.lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED
        val screens = car.getCarService(TestScreenManager::class.java)
        val dash = DashScreen(car)
        screens.push(dash)
        val strip = (dash.onGetTemplate() as NavigationTemplate).actionStrip!!.actions
        strip.first { titles(listOf(it)) == listOf("ic_screens") }.onClickDelegate!!.sendClick(done)
        val picker = screens.top
        assertTrue(picker is ScreenPickerScreen)
        val list = (picker.onGetTemplate() as ListTemplate).singleList!!
        list.items.map { it as Row }.first { it.title.toString() == "Clock" }.onClickDelegate!!.sendClick(done)
        assertEquals(Prefs.Layout.CLOCK, Prefs.layout(ctx))
        assertEquals("back on the dashboard", dash, screens.top)
    }

    @Test
    fun theExtrasPageGoesStraightBackToTheDashboardToo() {
        Prefs.setLayout(ctx, Prefs.Layout.GAUGES)
        car.lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED
        val screens = car.getCarService(TestScreenManager::class.java)
        val dash = DashScreen(car)
        screens.push(dash)
        screens.push(ScreenPickerScreen(car))
        val extras = ScreenPickerScreen(car, more = true)
        screens.push(extras)
        val rows = (extras.onGetTemplate() as ListTemplate).singleList!!.items.map { it as Row }
        rows.first { it.title.toString() == "Retro" }.onClickDelegate!!.sendClick(done)
        assertEquals(Prefs.Layout.RETRO, Prefs.layout(ctx))
        assertEquals("back on the dashboard", dash, screens.top)
    }

    @Test
    fun androidAutoListsOneEntry() {
        val found = ctx.packageManager.queryIntentServices(
            Intent("androidx.car.app.CarAppService").setPackage(ctx.packageName),
            PackageManager.GET_RESOLVED_FILTER,
        )
        val byName = found.associate { it.serviceInfo.name.substringAfterLast('.') to it.filter.categoriesIterator().asSequence().toList() }
        // The class name is how Android Auto knows it's the same app after an update, so it must not change.
        assertEquals(mapOf("DriveFullCarAppService" to listOf("androidx.car.app.category.NAVIGATION")), byName)
    }

    private fun cornerIcons(t: Template): Int = (t as NavigationTemplate).mapActionStrip?.actions?.size ?: 0

    @Test
    fun musicHasPreviousPlayPauseAndNextAtTheCorner() {
        MediaWatcher.now = song(playing = true)
        val corner = (screen(Prefs.Layout.MUSIC) as NavigationTemplate).mapActionStrip!!.actions
        assertEquals(3, corner.size)
        assertTrue("icons only, so they fit at the corner", corner.all { it.icon != null && it.title == null })
        corner.forEach { it.onClickDelegate!!.sendClick(done) } // pressing them with nothing to control must not crash
    }

    private fun corner(t: Template) = titles((t as NavigationTemplate).mapActionStrip!!.actions)

    private fun press(t: Template, icon: String) =
        (t as NavigationTemplate).mapActionStrip!!.actions[corner(t).indexOf(icon)].onClickDelegate!!.sendClick(done)

    @Test
    fun theMapZoomsAndGoesBackToTheCar() {
        MapCamera.car.follow()
        Prefs.setLayout(ctx, Prefs.Layout.MAP)
        val dash = DashScreen(car)
        assertEquals(listOf("ic_zoom_in", "ic_zoom_out"), corner(dash.onGetTemplate()))
        press(dash.onGetTemplate(), "ic_zoom_out")
        assertEquals(-1, MapCamera.car.step)
        press(dash.onGetTemplate(), "ic_follow")
        assertTrue(MapCamera.car.following)
    }

    @Test
    fun theMapSwapsItsButtonsForTheMusicsWhileSomethingIsPlaying() {
        MapCamera.car.follow()
        Prefs.setLayout(ctx, Prefs.Layout.MAP)
        MediaWatcher.now = song(playing = true)
        val dash = DashScreen(car)
        assertEquals(listOf("ic_zoom_in", "ic_zoom_out", "ic_music"), corner(dash.onGetTemplate()))
        press(dash.onGetTemplate(), "ic_music")
        assertEquals(listOf("ic_skip_previous", "ic_pause", "ic_skip_next", "ic_where_to"), corner(dash.onGetTemplate()))
        press(dash.onGetTemplate(), "ic_where_to")
        assertEquals("ic_zoom_in", corner(dash.onGetTemplate()).first())
    }

    @Test
    fun whereToListsSavedPlacesAndStartsARoute() {
        Nav.stop()
        Prefs.setPlaces(ctx, "")
        assertEquals("an empty list says what to do", 0, titlesOf(WhereToScreen(car).onGetTemplate()).size)
        val home = Place("1 Main St, Springfield", LatLon(40.0, -75.0))
        Places.setHome(ctx, home)
        for (i in 1..9) Places.used(ctx, Place("Place $i, Springfield", LatLon(41.0 + i, -75.0)))
        val limit = car.getCarService(ConstraintManager::class.java).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        val t = WhereToScreen(car).onGetTemplate()
        assertEquals(listOf("Home", "Place 9", "Place 8"), titlesOf(t).take(3))
        assertTrue(titlesOf(t).size <= limit)
        ((t as ListTemplate).singleList!!.items.first() as Row).onClickDelegate!!.sendClick(done)
        assertEquals(home.at, Nav.destination!!.at)
        assertEquals("End route", titlesOf(WhereToScreen(car).onGetTemplate()).first())
        Nav.stop()
        Prefs.setPlaces(ctx, "")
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
    fun aTouchOnTheMusicPictureTurnsLyricsOnAndOffAndIsIgnoredElsewhere() {
        MediaWatcher.now = song(playing = true)
        Prefs.setLyrics(ctx, false)
        Prefs.setLayout(ctx, Prefs.Layout.MUSIC)
        val dash = DashScreen(car)
        dash.onSurfaceAvailable(androidx.car.app.SurfaceContainer(android.view.Surface(android.graphics.SurfaceTexture(0)), 1600, 640, 160))
        dash.onClick(300f, 320f) // the cover
        assertEquals(false, Prefs.lyrics(ctx))
        val x = (1300..1590 step 10).map { it.toFloat() }.first { dash.onClick(it, 100f); Prefs.lyrics(ctx) }
        Prefs.setLayout(ctx, Prefs.Layout.GAUGES)
        dash.onClick(x, 100f)
        assertEquals("another screen has nothing to touch", true, Prefs.lyrics(ctx))
        Prefs.setLyrics(ctx, false)
    }

    @Test
    fun aTouchOnTheSongOnADrivingScreenOpensMusic() {
        MediaWatcher.now = song(playing = true)
        Prefs.setLayout(ctx, Prefs.Layout.GAUGES)
        val dash = DashScreen(car)
        dash.onSurfaceAvailable(androidx.car.app.SurfaceContainer(android.view.Surface(android.graphics.SurfaceTexture(0)), 800, 480, 160))
        dash.onClick(200f, 200f) // the speed
        assertEquals(Prefs.Layout.GAUGES, Prefs.layout(ctx))
        dash.onClick(200f, 430f)
        assertEquals(Prefs.Layout.MUSIC, Prefs.layout(ctx))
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
