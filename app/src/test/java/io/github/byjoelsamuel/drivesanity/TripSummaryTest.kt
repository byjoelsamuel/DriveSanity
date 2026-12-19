package io.github.byjoelsamuel.drivesanity

import java.io.File
import java.util.Calendar
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Each drive's summary, its file next to the recording, and the weekly and monthly totals. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TripSummaryTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun summary(start: Long, km: Double, fuel: Double?, price: Double?) = TripSummary(
        startMs = start, endMs = start + 1_800_000, distanceM = km * 1000, movingSec = 1_500.0, fuelL = fuel, pricePerL = price,
        topKmh = 96f, hardBrakes = 1, hardLaunches = 0, hardTurns = 2, peakBrakeG = 0.45f, peakAccelG = 0.2f, peakTurnG = 0.5f, auto = true,
    )

    @Test
    fun costAndEconomyComeFromFuelAndPrice() {
        val s = summary(0, 20.0, 1.4, 1.5)
        assertEquals(2.1, s.cost!!, 1e-9)
        assertEquals(7.0, s.litresPer100!!, 1e-9)
        assertNull(summary(0, 20.0, null, 1.5).cost)
        assertNull(summary(0, 20.0, 1.4, null).cost)
        assertNull(summary(0, 0.3, 0.1, 1.5).litresPer100) // too short to say
    }

    @Test
    fun savesAndReadsBackNextToTheRecording() {
        val rec = File(tmp.root, "drive-20261111-193600.csv").apply { writeText("time_s\n") }
        val s = summary(1_000, 12.5, 0.9, null)
        TripSummary.save(rec, s)
        assertEquals("drive-20261111-193600.json", TripSummary.fileFor(rec).name)
        assertEquals(s, TripSummary.load(rec))
        TripSummary.delete(rec)
        assertTrue(!TripSummary.fileFor(rec).exists())
    }

    @Test
    fun anOldRecordingGetsASummaryWorkedOutFromItsRows() {
        val rec = File(tmp.root, "drive-20261111-193600.csv")
        rec.writeText(
            "time_s,lat,lon,speed_kmh,gps_accuracy_m,heading_deg,peak_brake_g,peak_accel_g,peak_lat_g,rpm\n" +
                "0.0,51.0,0.0,0,5,0,0,0,0,800\n" +
                "5.0,51.0005,0.0,40,5,0,0.10,0.38,0.0,2500\n" +
                "10.0,51.0010,0.0,60,5,0,0.50,0.0,0.1,3000\n",
        )
        val s = TripSummary.load(rec)!!
        assertEquals(TripSummary.startOf(rec), s.startMs)
        assertEquals(10_000L, s.endMs - s.startMs)
        assertEquals(111.3, s.distanceM, 1.0)
        assertEquals(60f, s.topKmh, 0.01f)
        assertEquals(1, s.hardBrakes)
        assertEquals(1, s.hardLaunches)
        assertNull(s.fuelL)
        assertTrue(TripSummary.fileFor(rec).exists()) // kept for next time
    }

    @Test
    fun theBuilderCountsOnlyWhatHappenedDuringTheRecording() {
        val stats = TripStats()
        val eco = Economy()
        stats.feedGps(10f, 500f, 50f)
        stats.feedG(CarG(-0.5f, 0f)) // a hard brake before recording
        val b = TripSummary.Builder(5_000, stats, eco, auto = false)
        stats.feedGps(20f, 1_000f, 60f)
        b.speed(25f)
        b.g(CarG(0.3f, 0.45f))
        val s = b.finish(65_000, 1.8)
        assertEquals(1_000.0, s.distanceM, 0.01)
        assertEquals(60.0, s.movingSec, 0.01)
        assertEquals(90f, s.topKmh, 0.01f)
        assertEquals(0, s.hardBrakes)
        assertEquals(0.45f, s.peakTurnG, 0.001f)
        assertNull(s.fuelL)
    }

    @Test
    fun totalsForThisWeekAndThisMonth() {
        val cal = Calendar.getInstance(Locale.UK).apply { set(2026, Calendar.NOVEMBER, 19, 12, 0, 0) } // a Thursday
        val now = cal.timeInMillis
        val day = 86_400_000L
        val list = listOf(
            summary(now - 1 * day, 10.0, 1.0, 2.0), // Wednesday: this week
            summary(now - 3 * day, 20.0, null, null), // Monday: this week
            summary(now - 10 * day, 30.0, 2.0, 2.0), // earlier this month
            summary(now - 25 * day, 40.0, 3.0, 2.0), // last month
        )
        val (week, month) = TripTotals.weekAndMonth(list, now, Locale.UK)
        assertEquals(2, week.trips)
        assertEquals(30_000.0, week.distanceM, 0.01)
        assertEquals(1.0, week.fuelL!!, 1e-9)
        assertEquals(2.0, week.cost!!, 1e-9)
        assertEquals(3, month.trips)
        assertEquals(60_000.0, month.distanceM, 0.01)
        assertEquals(6.0, month.cost!!, 1e-9)
        assertNotNull(TripTotals.of(emptyList()))
        assertNull(TripTotals.of(emptyList()).fuelL)
    }

    @Test
    fun moneyUsesThePhonesCurrency() {
        assertEquals("£4.20", TripSummary.money(4.2, Locale.UK))
        assertEquals("$4.20", TripSummary.money(4.2, Locale.US))
        assertEquals("4.20", TripSummary.money(4.2, Locale("en")))
    }
}
