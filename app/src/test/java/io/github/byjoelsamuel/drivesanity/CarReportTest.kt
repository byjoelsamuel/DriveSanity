package io.github.byjoelsamuel.drivesanity

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The car report: what a car session recorded, and the plain text that gets shared. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CarReportTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun clean() {
        CarReport.endSession(ctx)
        CarReport.clear(ctx)
        ctx.getSharedPreferences("car_health", Context.MODE_PRIVATE).edit().clear().commit()
        CarHealth.clearError(ctx)
    }

    @Test
    fun aSessionEndsUpInTheReport() {
        val t0 = 1_700_000_000_000L
        CarReport.startSession(ctx, "DriveSanity (full screen)", "com.google.android.projection.gearhead", 7, t0)
        CarReport.surface(1920, 720, 160)
        CarReport.visible("[0,0][1920,720]")
        CarReport.stable("[0,80][1920,720]")
        repeat(98) { CarReport.frame(10) }
        CarReport.frame(80)
        CarReport.frame(120)
        CarReport.sample(ctx, 4f, t0 + 31_000)
        CarReport.sample(ctx, 12f, t0 + 62_000)
        CarReport.endSession(ctx, t0 + 30 * 60_000)
        assertNull(CarReport.current)

        val text = CarReport.text(ctx, t0 + 31 * 60_000)
        for (part in listOf("== Android Auto ==", "== OBD2 ==", "== Questions for you ==")) assertTrue(part, part in text)
        assertTrue(text, "entry: DriveSanity (full screen)" in text)
        assertTrue(text, "car app level 7" in text)
        assertTrue(text, "1920x720 at 160 dpi" in text)
        assertTrue(text, "[0,80][1920,720]" in text)
        assertTrue(text, "Frames: 100" in text)
        assertTrue(text, "2 slow (2.0%), slowest 120 ms" in text)
        assertTrue(text, "Length: 30.0 min" in text)
        assertTrue(text, "No adapter has connected" in text || "demo drive" in text)
    }

    @Test
    fun keepsTheLastThreeSessionsNewestFirst() {
        for (i in 0 until 4) {
            val t = 1_700_000_000_000L + i * 3_600_000L
            CarReport.startSession(ctx, "entry $i", null, null, t)
            CarReport.endSession(ctx, t + 60_000)
        }
        val text = CarReport.text(ctx)
        assertFalse("entry 0" in text)
        assertTrue(text.indexOf("entry 3") in 0 until text.indexOf("entry 2"))
        assertTrue(text.indexOf("entry 2") < text.indexOf("entry 1"))
        assertTrue("Android Auto: unknown" in text)
        assertTrue("car app level not reported" in text)
    }

    @Test
    fun batteryAndHeatReadInPlainWords() {
        val s = CarReport.Session(0, "x", "h", null, null)
        CarReport.battery(s, 80f, 30f, charging = false, now = 0)
        CarReport.battery(s, 70f, 40f, charging = true, now = 3_600_000)
        val text = CarReport.render(s, 3_600_000)
        assertTrue(text, "80% to 70% (-10% an hour), charging from the car" in text)
        assertTrue(text, "battery averaged 35 °C, peaked at 40 °C; no heat warning" in text)
        assertTrue(text, "Frames: none drawn" in text)
        assertTrue(text, "GPS accuracy: no fixes" in text)
    }

    @Test
    fun errorsTheCarHitAreListed() {
        CarHealth.error(ctx, "Map tiles", IllegalStateException("failed"))
        val text = CarReport.text(ctx)
        assertTrue(text, "Map tiles: IllegalStateException – failed" in text)
        assertEquals(1, CarHealth.recentErrors(ctx).size)
    }

    @Test
    fun nothingRecordedYetSaysSo() {
        assertTrue("No car sessions recorded yet" in CarReport.text(ctx))
    }
}
