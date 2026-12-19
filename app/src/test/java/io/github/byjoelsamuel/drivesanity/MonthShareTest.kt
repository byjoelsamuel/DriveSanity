package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The month picture: which drives count, how the month is added up, and the picture itself. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MonthShareTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    private fun at(y: Int, m: Int, d: Int, h: Int = 12): Long = Calendar.getInstance(Locale.US).apply {
        timeZone = TimeZone.getDefault()
        clear()
        set(y, m - 1, d, h, 0)
    }.timeInMillis

    private fun drive(start: Long, km: Double, fuel: Double?, price: Double?, top: Float = 96f, brake: Float = 0.45f) = TripSummary(
        startMs = start, endMs = start + 1_800_000, distanceM = km * 1000, movingSec = 1_200.0, fuelL = fuel, pricePerL = price,
        topKmh = top, hardBrakes = 1, hardLaunches = 0, hardTurns = 2, peakBrakeG = brake, peakAccelG = 0.2f, peakTurnG = 0.5f, auto = true,
    )

    private val drives = listOf(
        drive(at(2026, 11, 30), 50.0, 4.0, 1.5), // November
        drive(at(2026, 12, 1, 0), 20.0, 1.6, 1.5), // just after midnight on the 1st
        drive(at(2026, 12, 9), 30.0, null, null, top = 131f, brake = 0.61f), // no adapter
        drive(at(2026, 12, 18), 10.0, 0.8, 2.0),
    )

    @Test
    fun thisMonthAndLastMonthHaveTheRightDrives() {
        val now = at(2026, 12, 19)
        val (start, dec) = TripTotals.month(drives, now, 0, Locale.US)
        assertEquals(at(2026, 12, 1, 0), start)
        assertEquals(3, dec.size)
        val (novStart, nov) = TripTotals.month(drives, now, 1, Locale.US)
        assertEquals(at(2026, 11, 1, 0), novStart)
        assertEquals(listOf(50_000.0), nov.map { it.distanceM })
    }

    @Test
    fun theMonthAddsUpAndFuelOnlyCountsDrivesWithTheAdapter() {
        val dec = TripTotals.month(drives, at(2026, 12, 19), 0, Locale.US).second
        val d = CardData.ofMonth(dec, "DECEMBER 2026", "Mazda3", Units.KMH)
        assertEquals(3, d.drives)
        assertEquals(60_000.0, d.distanceM!!, 1e-6)
        assertEquals(3_600.0, d.durationS!!, 1e-6)
        assertEquals(60f, d.avgKmh!!, 0.01f) // 60 km in an hour of moving
        assertEquals(131f, d.topKmh!!, 0.01f)
        assertEquals(0.61f, d.brakeG!!, 0.001f)
        assertEquals(2.4, d.fuelL!!, 1e-9)
        assertEquals(1.6 * 1.5 + 0.8 * 2.0, d.cost!!, 1e-9)
        // 2.4 L over the 30 km driven with the adapter, not over all 60 km.
        assertEquals(8.0, d.litresPer100!!, 1e-9)
        assertTrue(d.has(Block.FUEL_USED) && d.has(Block.FUEL_COST) && d.has(Block.ECONOMY) && d.has(Block.DRIVES))
        assertFalse("no revs are kept per drive", d.has(Block.REVS))
        assertFalse("no path on a month", d.has(Block.PATH) || d.has(Block.MAP))
    }

    @Test
    fun aMonthWithoutTheAdapterHasNoFuelPanel() {
        val d = CardData.ofMonth(listOf(drive(at(2026, 12, 3), 12.0, null, null)), "DECEMBER 2026", "Mazda3", Units.MPH)
        assertNull(d.fuelL)
        assertFalse(d.has(Block.FUEL_USED) || d.has(Block.FUEL_COST) || d.has(Block.ECONOMY))
    }

    @Test
    fun picturesSavedBeforeTheFuelBlocksGetThemSwitchedOn() {
        val before = Block.entries - Block.ADDED_LATER
        val saved = "${(before - Block.REVS).joinToString(",") { it.name }};0.5;GLASS;MIDDLE;${before.joinToString(",") { it.name }}"
        val c = ShareConfig.decode(saved)
        assertTrue(Block.FUEL_USED in c.blocks && Block.FUEL_COST in c.blocks && Block.ECONOMY in c.blocks)
        assertFalse("a block switched off stays off", Block.REVS in c.blocks)
    }

    @Test
    fun drawsTheMonthInBothShapes() {
        val dec = TripTotals.month(drives, at(2026, 12, 19), 0, Locale.US).second
        val d = CardData.ofMonth(dec, "DECEMBER 2026", "Mazda3 2.5 AWD (2023)", Units.MPH)
        for (f in ShareCard.Format.entries) {
            val b = ShareCard.render(ctx, d, ShareConfig(), f, null)
            assertTrue(b.width > 0 && b.height > b.width)
            System.getenv("SHOTS_DIR")?.let { dir ->
                File(dir).mkdirs()
                b.compress(Bitmap.CompressFormat.PNG, 100, File(dir, "share-month-${f.name.lowercase()}.png").outputStream())
            }
        }
    }
}
