package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.demo.Demo
import io.github.byjoelsamuel.drivesanity.map.LatLon
import io.github.byjoelsamuel.drivesanity.nav.Weather
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Clock screen, its weather, and the colour presets of the car screens' lights. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ClockAndThemesTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    // A trimmed answer from Open-Meteo, as it comes back for a place in local time.
    private val sample = """
        {"current":{"time":"2026-12-01T14:15","temperature_2m":8.4,"weather_code":2},
         "hourly":{"time":["2026-12-01T13:00","2026-12-01T14:00","2026-12-01T15:00","2026-12-01T16:00","2026-12-01T17:00","2026-12-01T18:00","2026-12-01T19:00","2026-12-01T20:00"],
                   "temperature_2m":[8.0,8.4,8.1,7.2,6.0,5.1,4.4,3.9],
                   "weather_code":[1,2,3,61,61,3,0,0]},
         "daily":{"temperature_2m_max":[9.2,7.5],"temperature_2m_min":[2.1,1.0]}}
    """.trimIndent()

    @After
    fun tidy() {
        Weather.setForTest(null)
        Prefs.setCarTheme(ctx, CarTheme.CLASSIC)
        Prefs.setLayout(ctx, Prefs.Layout.GAUGES)
        Demo.stop()
    }

    @Test
    fun theForecastIsReadFromOpenMeteo() {
        val f = Weather.parse(sample, nowMs = 1_000)
        assertNotNull(f)
        f!!
        assertEquals(8.4f, f.tempC, 0.01f)
        assertEquals("Partly cloudy", Weather.words(f.code))
        assertEquals(9.2f, f.highC!!, 0.01f)
        assertEquals(2.1f, f.lowC!!, 0.01f)
        // The next six hours start after the current one.
        assertEquals(listOf(15, 16, 17, 18, 19, 20), f.hours.map { it.hour })
        assertEquals("Rain", Weather.words(f.hours[1].code))
        assertNull("not a forecast", Weather.parse("{\"error\":true}", 1_000))
    }

    @Test
    fun onlyARoundedPositionIsSent() {
        val url = Weather.url(LatLon(34.0522342, -118.2436849))
        assertTrue(url, url.startsWith("https://api.open-meteo.com/v1/forecast?latitude=34.05&longitude=-118.24&"))
    }

    @Test
    fun thePresetsChangeTheLightsButNotTheWarnings() {
        assertEquals(CarTheme.CLASSIC, Prefs.carTheme(ctx)) // today's look until another is chosen
        Prefs.setCarTheme(ctx, CarTheme.GR86)
        assertEquals(CarTheme.GR86.light, Colors.LIGHT)
        assertEquals(CarTheme.GR86.light, Colors.revLight(Revs.REDLINE * 0.5f))
        assertEquals(Colors.RED, Colors.revLight(Revs.REDLINE)) // the redline is red in every preset
        Prefs.setCarTheme(ctx, CarTheme.ICE)
        assertEquals(CarTheme.ICE.light, Colors.revLight(Revs.REDLINE * 0.5f))
    }

    @Test
    fun yourOwnColourLightsTheScreensAndIsLightenedWhenItsTooDark() {
        val lime = android.graphics.Color.rgb(170, 255, 60)
        Prefs.setOwnLight(ctx, lime)
        Prefs.setCarTheme(ctx, CarTheme.OWN)
        assertEquals(lime, Colors.LIGHT)
        assertEquals(Colors.RED, Colors.revLight(Revs.REDLINE))
        // Pure dark blue can't be read on the near-black background, so it comes back lighter.
        Prefs.setOwnLight(ctx, android.graphics.Color.rgb(0, 0, 120))
        val got = Colors.LIGHT
        assertTrue(androidx.core.graphics.ColorUtils.calculateContrast(got, Colors.BG) >= 4.5)
        assertTrue("still blue", android.graphics.Color.blue(got) > android.graphics.Color.red(got))
        // A preset takes over again, and the mixed colour is remembered for next time.
        Prefs.setCarTheme(ctx, CarTheme.ICE)
        assertEquals(CarTheme.ICE.light, Colors.LIGHT)
        assertEquals(got, Prefs.ownLight(ctx))
    }

    @Test
    fun theNewScreensDrawAtTheRedlineWithWarningsAndWithNothingToShow() {
        val dir = System.getenv("SHOTS_DIR")?.let { File(it).apply { mkdirs() } }
        val hard = DashView.EXAMPLE.copy(rpm = 6400f, gear = 3, coolantC = 118f, oilC = 141f, volts = 11.4f, fuelPct = 6f, speedMps = 62f)
        val nothing = Snapshot(null, null, null, emptyList(), false, false, false, false)
        for (layout in listOf(Prefs.Layout.MIDNIGHT, Prefs.Layout.EIGHTIES)) {
            val seen = listOf("hard" to hard, "nothing" to nothing, "cruise" to DashView.EXAMPLE).map { (name, s) ->
                val bmp = Bitmap.createBitmap(1280, 480, Bitmap.Config.ARGB_8888)
                val r = RectF(0f, 0f, 1280f, 480f)
                val painter = DashPainter(ctx)
                repeat(40) { painter.draw(Canvas(bmp), r, s, Units.KMH, layout, r) }
                if (dir != null) {
                    File(dir, "state-${layout.name.lowercase()}-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
                (0 until bmp.height step 4).sumOf { y -> (0 until bmp.width step 4).count { x -> bmp.getPixel(x, y).let { p -> p shr 16 and 255 > 150 && p and 255 < 100 } } }
            }
            assertTrue("$layout shows more red when things are wrong: $seen", seen[0] > seen[2])
        }
    }

    @Test
    fun theAppColourCanFollowTheCarOrBeItsOwn() {
        val (light, own) = 0xFF112233.toInt() to 0xFF445566.toInt()
        assertEquals(AppColour.BLUE, Prefs.appColour(ctx)) // today's look until another is chosen
        assertEquals(AppColour.QUIET_BLUE, AppColour.BLUE.resolve(light, own))
        assertEquals(light, AppColour.MATCH.resolve(light, own))
        assertEquals(own, AppColour.OWN.resolve(light, own))
    }

    @Test
    fun theClockAndGaugesScreensDrawInEveryPresetAndSize() {
        Weather.setForTest(Weather.parse(sample, System.currentTimeMillis()))
        Demo.start(ctx)
        // Let the demo drive for a while, so the screens have revs, speed and temperatures to show.
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(40))
        val painter = DashPainter(ctx)
        for (theme in listOf(CarTheme.CLASSIC, CarTheme.GR86)) {
            Prefs.setCarTheme(ctx, theme)
            for ((w, h) in listOf(1280 to 480, 1920 to 720, 900 to 1600)) {
                for (layout in listOf(Prefs.Layout.CLOCK, Prefs.Layout.GAUGES, Prefs.Layout.MIDNIGHT, Prefs.Layout.EIGHTIES)) {
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    val r = RectF(0f, 0f, w.toFloat(), h.toFloat())
                    repeat(3) { painter.draw(Canvas(bmp), r, DriveEngine.snapshot(), Prefs.units(ctx), layout, r) }
                    System.getenv("SHOTS_DIR")?.let { dir ->
                        File(dir).mkdirs()
                        File(dir, "theme-${theme.name.lowercase()}-${layout.name.lowercase()}-${w}x$h.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                }
            }
        }
    }

    @Test
    fun theWeatherFlipBoardShowsThreeFacesAndTurnsBetweenThem() {
        Weather.setForTest(Weather.parse(sample, 1_000))
        val painter = ClockPainter(ctx)
        val (w, h) = 1280 to 480
        val r = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val snap = DriveEngine.snapshot()
        // A board on this screen has as many slats as this; the times below are picked from its cycle.
        val period = FlipBoard.HOLD_MS + FlipBoard.flipTotal(12)
        val moments = mapOf(
            "now" to 1_000L,
            "flip" to FlipBoard.HOLD_MS + FlipBoard.FLIP_MS / 2 + 120,
            "hours" to period + 1_000,
            "today" to period * 2 + 1_000,
        )
        val pictures = moments.mapValues { (name, t) ->
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            painter.draw(Canvas(bmp), r, snap, Units.KMH, r, nowMs = t)
            System.getenv("SHOTS_DIR")?.let { dir ->
                File(dir).mkdirs()
                File(dir, "clock-weather-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            // Only the weather card's half of the screen: the clock moves on its own.
            IntArray(w / 3 * (h / 2)).also { bmp.getPixels(it, 0, w / 3, w / 3, 0, w / 3, h / 2) }.toList()
        }
        assertEquals("three different faces and a frame mid-turn", 4, pictures.values.toSet().size)
    }

    @Test
    fun `the background follows the weather outside`() {
        val cold = WeatherSky.warmth(-5f)
        val hot = WeatherSky.warmth(35f)
        assertTrue("hot is warmer than cold", android.graphics.Color.red(hot) > android.graphics.Color.red(cold))
        assertTrue("cold is bluer", android.graphics.Color.blue(cold) > android.graphics.Color.blue(hot))
        assertEquals("a clear sky is just the warmth", hot, WeatherSky.sky(0, hot))
        assertTrue("rain is a different colour from sun", WeatherSky.sky(63, hot) != WeatherSky.sky(0, hot))
        assertTrue("cloud greys it", WeatherSky.sky(3, hot) != hot)
        assertEquals("no forecast, no sky colour", hot, WeatherSky.sky(null, hot))
    }
}
