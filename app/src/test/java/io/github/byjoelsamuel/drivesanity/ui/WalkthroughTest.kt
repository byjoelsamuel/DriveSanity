package io.github.byjoelsamuel.drivesanity.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Looper
import android.os.SystemClock
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.DashPainter
import io.github.byjoelsamuel.drivesanity.DriveEngine
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.StartupSoundMode
import io.github.byjoelsamuel.drivesanity.demo.Demo
import io.github.byjoelsamuel.drivesanity.media.MediaWatcher
import io.github.byjoelsamuel.drivesanity.media.NowPlaying
import java.io.File
import java.lang.reflect.Proxy
import java.time.Duration
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A walk through the app with the demo drive running: every phone tab and every car screen is drawn, and
 * the main buttons are pressed. With SHOTS_DIR set, each screen is saved as a picture to look at.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class WalkthroughTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val looper get() = shadowOf(Looper.getMainLooper())

    @Before
    fun setUp() {
        Prefs.setStartupAnim(ctx, false)
        Prefs.setStartupSound(ctx, StartupSoundMode.OFF)
        Prefs.setAutoUpdateCheck(ctx, false)
        Prefs.setGuideHidden(ctx, false)
        MediaWatcher.holdForTest = true
        MediaWatcher.access = true
        MediaWatcher.now = song()
    }

    /** Recording is a toggle; this says which way, so one test can't leave the next one upside down. */
    private fun record(on: Boolean) {
        if (DriveEngine.recording != on) DriveEngine.toggleRecording(ctx)
    }

    @After
    fun tearDown() {
        record(false)
        Demo.stop()
        MediaWatcher.holdForTest = false
        MediaWatcher.now = null
        MapSearch.open = false
        MapSearch.clear()
    }

    private fun cover(): Bitmap {
        val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(Color.rgb(40, 20, 60))
        p.color = Color.rgb(230, 80, 160)
        c.drawCircle(110f, 120f, 80f, p)
        p.color = Color.rgb(60, 180, 220)
        c.drawRect(170f, 180f, 300f, 300f, p)
        return b
    }

    private fun song() = NowPlaying(
        title = "interruptor (Slowed) with a title that keeps going", artist = "zero pill", album = "", art = cover(),
        accent = Color.rgb(230, 80, 160), appIcon = null, appName = "YouTube Music", playing = true,
        positionMs = 61_000, durationMs = 185_000, basedAtMs = SystemClock.elapsedRealtime(), speed = 1f,
        canPrev = true, canNext = true, pkg = "test",
    )

    /** The phone's actions, wired to the real engine wherever that doesn't need an activity. */

    /** Every action a screen asked for, by name, so a test can check a button did something. */
    private val asked = ArrayList<String>()

    private fun actions(): PhoneActions = Proxy.newProxyInstance(PhoneActions::class.java.classLoader, arrayOf(PhoneActions::class.java)) { p, m, a ->
        if (m.declaringClass == PhoneActions::class.java) asked += m.name
        when (m.name) {
            "calibrate" -> DriveEngine.calibrate()
            "toggleRecording" -> DriveEngine.toggleRecording(ctx)
            "swapUnits" -> Prefs.toggleUnits(ctx)
            "setCarLayout" -> Prefs.setLayout(ctx, a[0] as Prefs.Layout)
            "setCar" -> DriveEngine.setCar(ctx, a[0] as String)
            "setRedline" -> DriveEngine.setRedline(ctx, a[0] as Float)
            "setAlerts" -> Prefs.setAlerts(ctx, a[0] as Boolean)
            "setDemo" -> if (a[0] as Boolean) Demo.start(ctx) else Demo.stop()
            "delete" -> (a[0] as File).delete()
            "equals" -> return@newProxyInstance p === a[0]
            "hashCode" -> return@newProxyInstance 0
            "toString" -> return@newProxyInstance "Actions"
        }
        if (m.returnType == java.lang.Boolean.TYPE) false else null
    } as PhoneActions

    private fun shot(name: String, heightDp: Int = 891) {
        val dir = System.getenv("SHOTS_DIR") ?: return
        // Let the screen's own ten-times-a-second refresh run, so it shows what the engine has now.
        rule.mainClock.advanceTimeBy(300)
        rule.waitForIdle()
        val view = rule.activity.findViewById<View>(android.R.id.content)
        val w = 411 * 2
        val h = heightDp * 2
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
        rule.waitForIdle()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun drive(seconds: Int) = repeat(seconds) { looper.idleFor(Duration.ofSeconds(1)) }

    /**
     * Steps the clock until [text] is on screen. A recording is read off the main thread, so on a slow machine its page
     * can still say "Reading…" when the next button is looked for. Fails with what is on screen instead.
     */
    private fun awaitText(text: String) {
        repeat(200) {
            if (rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()) return
            // The loaded recording comes back as a task on the main thread; run it, then let a frame draw it.
            Thread.sleep(20)
            looper.idle()
            rule.mainClock.advanceTimeBy(100)
        }
        throw AssertionError("\"$text\" never showed. On screen:\n" + rule.onRoot().printToString())
    }

    @Test
    fun phoneTabsWithTheDemoRunning() {
        // First look, before anything is set up.
        rule.setContent { DriveTheme { PhoneApp(actions(), startTab = 0) } }
        shot("phone-1-drive-first-open")
        shot("phone-1-drive-first-open-full", 2300)

        Demo.start(ctx)
        drive(45)
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("Demo drive").assertExists()
        rule.onNodeWithText("Off").assertDoesNotExist()
        shot("phone-2-drive-demo")
        shot("phone-2-drive-demo-full", 2300)

        // Three tabs; the 0–60 timer opens from its card on Home.
        rule.onNodeWithTag("tab:0–60").assertDoesNotExist()
        rule.onNodeWithText("Open the Timer").performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(300)
        shot("phone-3-launch")
        // The 0–60 result can be turned into a picture.
        rule.onNodeWithText("Make a Picture").performClick()
        rule.mainClock.advanceTimeBy(800)
        shot("phone-3-launch-full", 2600)

        rule.onNodeWithTag("tab:Trips").performClick()
        shot("phone-4-trips-empty")

        // Record a short trip, then look at Trips and open it.
        rule.onNodeWithTag("tab:Home").performClick()
        rule.waitForIdle()
        record(true)
        drive(70)
        rule.mainClock.advanceTimeBy(300)
        // The button has to say it's recording, and count up, while it is.
        rule.onNodeWithText("Stop Recording", substring = true).assertExists()
        shot("phone-5-drive-recording")
        record(false)
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("Start Recording").assertExists()
        drive(2)
        rule.onNodeWithTag("tab:Settings").performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Tap to check the car").assertExists() // codes are only read when asked for
        rule.onNodeWithTag("tab:Trips").performClick()
        drive(2)
        shot("phone-6-trips-one")
        shot("phone-6-trips-one-full", 1800)

        // Open the trip, then its picture maker.
        rule.onAllNodesWithTag("recording").onFirst().performScrollTo().performClick()
        drive(2)
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithContentDescription("Back").assertExists()
        shot("phone-7-trip-detail-full", 2600)
    }

    @Test
    fun carScreensWithTheDemoRunning() {
        Demo.start(ctx)
        drive(50)
        val dir = System.getenv("SHOTS_DIR")
        for ((label, w, h) in listOf(Triple("wide", 1280, 480), Triple("tall", 1920, 900), Triple("ultra", 1920, 620))) {
            run {
                for (layout in Prefs.Layout.entries) {
                    val pw = w
                    val painter = DashPainter(ctx)
                    val bmp = Bitmap.createBitmap(pw, h, Bitmap.Config.ARGB_8888)
                    val c = Canvas(bmp)
                    c.drawColor(if (layout == Prefs.Layout.RETRO) io.github.byjoelsamuel.drivesanity.RetroPainter.BG else Color.rgb(18, 20, 22)) // as DashScreen does
                    // A few frames, so the smoothed numbers settle.
                    // The way Android Auto hands it over: the whole surface, and a smaller area it says is clear
                    // (not the strip at the right or the bottom edge).
                    val whole = RectF(0f, 0f, pw.toFloat(), h.toFloat())
                    val clear = RectF(pw * 0.03f, 0f, pw * 0.9f, h * 0.94f)
                    repeat(40) { painter.draw(c, clear, DriveEngine.snapshot(), Prefs.units(ctx), layout, whole) }
                    if (dir != null) {
                        File(dir).mkdirs()
                        val name = "car-$label-${layout.name.lowercase()}.png"
                        File(dir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                }
            }
        }
    }

    @Test
    fun everyButtonOnTheDriveAndLaunchAndTripsTabsDoesSomething() {
        rule.setContent { DriveTheme { PhoneApp(actions(), startTab = 0) } }
        rule.mainClock.advanceTimeBy(300)

        // Drive, before anything is set up.
        rule.onNodeWithText("Navigate").performSemanticsAction(SemanticsActions.OnClick) // a direct press: scrolling it into view can park it under the Record bar
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("Speak").performClick()
        rule.onNodeWithText("Set Home").performClick()
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("Address of Home").assertExists()
        rule.onNodeWithText("Cancel").performClick()
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithContentDescription("Back").performClick()
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("Off").performSemanticsAction(SemanticsActions.OnClick) // a direct press: scrolling it into view can park it under the Record bar
        // G-force comes from the car's speed and GPS now, so Home doesn't ask for calibration at all.
        rule.onNodeWithText("Calibrate").assertDoesNotExist()
        rule.onNodeWithText("Not calibrated").assertDoesNotExist()
        // A test build can't tell how it was installed, so the Android Auto step counts as done.
        rule.onNodeWithText("Getting started · 1 of 3 done").assertExists()
        rule.onNodeWithText("Allow Location").performSemanticsAction(SemanticsActions.OnClick) // a direct press: scrolling it into view can park it under the Record bar
        rule.onNodeWithText("Not connected").performSemanticsAction(SemanticsActions.OnClick) // a direct press: scrolling it into view can park it under the Record bar
        rule.onNodeWithText("Start Recording").performClick()
        rule.mainClock.advanceTimeBy(300)
        org.junit.Assert.assertEquals(listOf("speak", "askLocation", "askLocation", "pickObd", "toggleRecording"), asked)
        // The card's own adapter button, and putting the card away for good.
        asked.clear()
        rule.onAllNodesWithText("Connect Adapter").onFirst().performSemanticsAction(SemanticsActions.OnClick)
        org.junit.Assert.assertEquals(listOf("pickObd"), asked)
        rule.onNodeWithText("Hide").performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("Getting started", substring = true).assertDoesNotExist()
        org.junit.Assert.assertTrue(Prefs.guideHidden(ctx))
        rule.onNodeWithTag("tab:Settings").performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Everyday", ignoreCase = true).assertExists()

        // 0–60, from its card on Home: the countdown switch brings up the Start button, and both buttons press.
        rule.onNodeWithTag("tab:Home").performClick()
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("Open the Timer").performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Countdown before a run").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(300)
        org.junit.Assert.assertTrue(Prefs.launchCountdown(ctx))
        rule.onNodeWithText("Start 3-2-1").performScrollTo().performClick()
        rule.onNodeWithText("Clear Run").performScrollTo().performClick()
        rule.onNodeWithText("Countdown before a run").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(300)
        org.junit.Assert.assertFalse(Prefs.launchCountdown(ctx))

        // Trips: a recording can be opened, and deleting asks first.
        Demo.start(ctx)
        record(false) // the Start Recording press above began one with nothing in it
        record(true)
        drive(20) // long enough to be kept
        rule.onNodeWithTag("tab:Trips").performClick()
        drive(2)
        val before = rule.onAllNodesWithTag("recording").fetchSemanticsNodes().size
        record(false) // it joins the list once it's finished
        drive(2)
        rule.mainClock.advanceTimeBy(1200)
        org.junit.Assert.assertEquals(before + 1, rule.onAllNodesWithTag("recording").fetchSemanticsNodes().size)
        drive(2)
        rule.mainClock.advanceTimeBy(1200)
        rule.onNodeWithText("Reset Trip").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("Cancel").performClick()
        rule.mainClock.advanceTimeBy(300)
        asked.clear()
        // Two recordings are listed (the Start Recording press made a short one); open the first. Share and Delete are inside.
        rule.onAllNodesWithTag("recording").onFirst().performScrollTo().performClick()
        drive(2)
        rule.mainClock.advanceTimeBy(500)
        awaitText("Share Spreadsheet")
        // The share picture is drawn a moment after the page opens. It must not push the buttons under it down.
        fun shareTop() = rule.onNodeWithText("Share Spreadsheet").getUnclippedBoundsInRoot().top
        val top = shareTop()
        repeat(200) {
            if (rule.onAllNodesWithContentDescription("The picture that will be shared").fetchSemanticsNodes().isEmpty()) {
                Thread.sleep(20)
                looper.idle()
                rule.mainClock.advanceTimeBy(100)
            }
        }
        rule.onNodeWithContentDescription("The picture that will be shared").assertExists()
        org.junit.Assert.assertEquals("the button stays put while the picture is made", top, shareTop())
        rule.onNodeWithText("Share Spreadsheet").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(300)
        rule.waitForIdle()
        awaitText("Delete Recording")
        rule.onNodeWithText("Delete Recording").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(300)
        awaitText("Delete this recording?")
        org.junit.Assert.assertEquals("nothing is deleted until it's confirmed", listOf("share"), asked)
        rule.onNodeWithText("Delete").performClick()
        rule.mainClock.advanceTimeBy(300)
        org.junit.Assert.assertEquals(listOf("share", "delete"), asked)
    }

    @Test
    fun theMapScreensInstrumentsSitInBothBottomCornersInsideTheClearArea() {
        Demo.start(ctx)
        drive(40)
        for ((w, h) in listOf(1280 to 480, 1920 to 720, 1920 to 900)) {
            val painter = DashPainter(ctx)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val whole = RectF(0f, 0f, w.toFloat(), h.toFloat())
            val clear = RectF(w * 0.03f, 0f, w * 0.9f, h * 0.94f)
            c.drawColor(Color.rgb(18, 20, 22))
            repeat(30) { painter.draw(c, clear, DriveEngine.snapshot(), Prefs.units(ctx), Prefs.Layout.MAP, whole) }
            // The corner platters sit just inside the clear area's margin, on both sides, whatever the map shows
            // behind them (CI downloads real map tiles; offline there are none).
            val margin = kotlin.math.min(clear.width(), clear.height()) * 0.05f
            val y = (clear.top + clear.height() * 0.72f).toInt()
            fun isPlatter(x: Float): Boolean {
                val p = bmp.getPixel(x.toInt(), y)
                val q = io.github.byjoelsamuel.drivesanity.CarKit.PLATTER
                return kotlin.math.abs(Color.red(p) - Color.red(q)) + kotlin.math.abs(Color.green(p) - Color.green(q)) + kotlin.math.abs(Color.blue(p) - Color.blue(q)) < 6
            }
            org.junit.Assert.assertTrue("${w}x$h: revs in the bottom-left corner", isPlatter(clear.left + margin + 3))
            org.junit.Assert.assertTrue("${w}x$h: speed in the bottom-right corner", isPlatter(clear.right - margin - 3))
        }
    }
}
