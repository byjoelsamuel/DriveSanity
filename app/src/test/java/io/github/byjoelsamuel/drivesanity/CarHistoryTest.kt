package io.github.byjoelsamuel.drivesanity

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.obd.DtcReport
import io.github.byjoelsamuel.drivesanity.obd.Pid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The battery, fuel trim and fault-code history, maintenance reminders, and the alerts they send. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CarHistoryTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun clean() {
        CarHistory.clear(ctx)
        Maintenance.clear(ctx)
        ctx.getSharedPreferences("health_alerts", Context.MODE_PRIVATE).edit().clear().commit()
        HealthAlerts.sent.clear()
    }

    /** Parked at 12.6 V, dips to 9.9 V starting, runs at 14.2 V with the trims at +6% and +5%, then stops. */
    private fun aDrive(w: HealthWatch, t0: Long): DriveHealth? {
        var t = t0
        var out: DriveHealth? = null
        fun feed(v: Float?, rpm: Float?) {
            w.feed(t, v, rpm)?.let { out = it }
            t += 1_000
        }
        repeat(10) { feed(12.6f, null) }
        feed(11.0f, 150f) // cranking
        feed(9.9f, 200f)
        feed(13.1f, 900f) // running
        repeat(120) {
            feed(if (it % 2 == 0) 14.2f else null, 1_500f)
            if (it % 10 == 0) w.trim(6f, 5f, if (it < 20) 50f else 88f) // cold readings don't count
        }
        repeat(30) { feed(12.9f, null) }
        return out
    }

    @Test
    fun aDriveIsSummedUpWhenTheEngineGoesOff() {
        val w = HealthWatch()
        val d = aDrive(w, 1_000_000)!!
        assertEquals(12.6f, d.restingV!!, 0.01f)
        assertEquals(9.9f, d.crankV!!, 0.01f)
        assertEquals(14.2f, d.chargingV!!, 0.01f)
        assertEquals(11f, d.trimPct!!, 0.01f)
        assertTrue(!w.engineRunning)
    }

    @Test
    fun aMissedAnswerIsntTheEngineStopping() {
        val w = HealthWatch()
        w.feed(0, 12.5f, null)
        w.feed(1_000, 13.5f, 900f)
        for (t in 2_000L..10_000L step 1_000) assertNull(w.feed(t, null, null)) // 9 s with no answer
        w.feed(11_000, 14f, 900f)
        assertTrue(w.engineRunning)
    }

    @Test
    fun rightAfterADriveTheVoltageIsntCountedAsParked() {
        val w = HealthWatch()
        aDrive(w, 0)
        // Ten minutes later it starts again: still surface charge, so no parked reading.
        var t = 20 * 60_000L
        repeat(5) { w.feed(t, 12.9f, null); t += 1_000 }
        w.feed(t, 13.5f, 900f)
        t += 1_000
        repeat(30) { w.feed(t, null, null); t += 1_000 }
        val d = w.feed(t, null, null) ?: w.finish(t)
        assertNull(d?.restingV)
    }

    @Test
    fun aLongGapEndsTheDriveThatWasGoing() {
        val w = HealthWatch()
        w.feed(0, 12.6f, null)
        w.feed(1_000, 14f, 900f)
        val d = w.feed(1_000 + 10 * 60_000, 14f, 900f)
        assertNotNull(d)
        assertEquals(0L + 1_000, d!!.atMs)
    }

    @Test
    fun verdictsUseTheGeneralLimits() {
        assertEquals(Health.GOOD, HealthRules.resting(12.6f).health)
        assertEquals(Health.WATCH, HealthRules.resting(12.3f).health)
        assertEquals(Health.BAD, HealthRules.resting(12.0f).health)
        assertEquals(Health.GOOD, HealthRules.crank(10.4f).health)
        assertEquals(Health.WATCH, HealthRules.crank(9.8f).health)
        assertEquals(Health.BAD, HealthRules.crank(9.2f).health)
        assertEquals(Health.GOOD, HealthRules.charging(14.1f).health)
        assertEquals(Health.WATCH, HealthRules.charging(12.8f).health)
        assertEquals(Health.BAD, HealthRules.charging(12.3f).health)
        assertEquals(Health.BAD, HealthRules.charging(15.4f).health)
        assertEquals(Health.GOOD, HealthRules.trim(-4f).health)
        assertTrue(HealthRules.trim(14f).text.contains("lean"))
        assertTrue(HealthRules.trim(-14f).text.contains("rich"))
        assertEquals(Health.BAD, HealthRules.trim(22f).health)
    }

    @Test
    fun fuelTrimDriftCompareslastThreeDrivesWithTheOnesBefore() {
        fun d(i: Int, trim: Float) = DriveHealth(i.toLong(), null, null, null, trim)
        assertNull(HealthRules.trimDrift(List(5) { d(it, 2f) }))
        assertTrue(HealthRules.trimDrift(List(6) { d(it, 2f) })!!.startsWith("Steady"))
        assertTrue(HealthRules.trimDrift(List(5) { d(it, 2f) } + List(3) { d(10 + it, 9f) })!!.startsWith("Drifting towards lean"))
        assertTrue(HealthRules.trimDrift(List(5) { d(it, 2f) } + List(3) { d(10 + it, -5f) })!!.startsWith("Drifting towards rich"))
    }

    @Test
    fun drivesAreKeptAndBadOnesSendAnAlert() {
        CarHistory.addDrive(ctx, DriveHealth(1, 12.6f, 10.2f, 14.1f, 3f))
        assertTrue(HealthAlerts.sent.isEmpty())
        val bad = DriveHealth(2, 11.9f, 9.1f, 14.0f, null)
        CarHistory.addDrive(ctx, bad)
        HealthAlerts.drive(ctx, bad)
        CarHistory.addDrive(ctx, DriveHealth(3, null, null, null, null)) // nothing measured: not kept
        assertEquals(listOf(1L, 2L), CarHistory.drives(ctx).map { it.atMs })
        assertEquals(1, HealthAlerts.sent.size)
        assertTrue(HealthAlerts.sent[0], HealthAlerts.sent[0].contains("11.9 V") && HealthAlerts.sent[0].contains("9.1 V"))
    }

    @Test
    fun faultCodesKeepFirstAndLastSeenAndOnlyNewOnesAlert() {
        fun report(stored: List<String>, pending: List<String> = emptyList()) = DtcReport(true, stored.size, stored, pending, emptyList(), 0)
        assertEquals(listOf("P0420"), CarHistory.recordCodes(ctx, report(listOf("P0420")), 1_000))
        assertEquals(listOf("P0171"), CarHistory.recordCodes(ctx, report(listOf("P0420"), listOf("P0171")), 5_000))
        assertEquals(emptyList<String>(), CarHistory.recordCodes(ctx, report(emptyList()), 9_000))
        val seen = CarHistory.codes(ctx).associateBy { it.code }
        assertEquals(1_000L, seen["P0420"]!!.firstMs)
        assertEquals(5_000L, seen["P0420"]!!.lastMs)
        assertEquals(2, seen["P0420"]!!.times)
        assertEquals(setOf("pending"), seen["P0171"]!!.kinds)
        HealthAlerts.newCodes(ctx, listOf("P0420"))
        HealthAlerts.newCodes(ctx, listOf("P0420")) // the same code again: no second alert
        assertEquals(1, HealthAlerts.sent.size)
        assertTrue(HealthAlerts.sent[0].startsWith("New fault code P0420"))
    }

    @Test
    fun maintenanceCountsDistanceAndTime() {
        val day = 86_400_000L
        assertNull(Maintenance.status(10_000.0, null, null, 12_000, 12, 0)) // never done: nothing to count from
        val fresh = Maintenance.status(10_000.0, 9_000.0, 0, 12_000, 12, 30 * day)!!
        assertEquals(11_000.0, fresh.kmLeft!!, 0.01)
        assertEquals(Health.GOOD, fresh.health)
        assertEquals(Health.WATCH, Maintenance.status(20_700.0, 9_000.0, 0, 12_000, 12, 30 * day)!!.health)
        val late = Maintenance.status(21_200.0, 9_000.0, 0, 12_000, 12, 30 * day)!!
        assertEquals(Health.BAD, late.health)
        assertEquals("Overdue by 200 km", Maintenance.describe(late, Units.KMH))
        // By time alone: 12 months is up even though the distance isn't.
        assertEquals(Health.BAD, Maintenance.status(10_000.0, 9_000.0, 0, 12_000, 12, 380 * day)!!.health)
        assertEquals("Due in 11,000 km or 11 months", Maintenance.describe(fresh, Units.KMH))
    }

    @Test
    fun theOdometerAddsMeasuredDistanceAndPrefersTheCars() {
        assertNull(Maintenance.odometerKm(ctx))
        Maintenance.setOdometer(ctx, 30_000.0)
        Maintenance.addMeasured(ctx, 300.0)
        Maintenance.addMeasured(ctx, 400.0) // saved once past half a kilometre
        assertEquals(30_000.7, Maintenance.odometerKm(ctx)!!, 0.01)
        Maintenance.markDone(ctx, Maintenance.Item.OIL, 0)
        assertEquals(30_000.7, Maintenance.lastDone(ctx, Maintenance.Item.OIL).first!!, 0.01)
        Maintenance.carOdometer(ctx, 30_123.4f)
        assertTrue(Maintenance.fromCar(ctx))
        assertEquals(30_123.4, Maintenance.odometerKm(ctx)!!, 0.05)
    }

    @Test
    fun aServiceComingDueAlertsOnce() {
        Maintenance.setOdometer(ctx, 20_800.0)
        Maintenance.setInterval(ctx, Maintenance.Item.OIL, 12_000, 12)
        ctx.getSharedPreferences("maintenance", Context.MODE_PRIVATE).edit()
            .putFloat("OIL_last_km", 9_000f).putLong("OIL_last_at", System.currentTimeMillis()).commit()
        HealthAlerts.maintenance(ctx, Units.KMH)
        HealthAlerts.maintenance(ctx, Units.KMH)
        assertEquals(1, HealthAlerts.sent.size)
        assertTrue(HealthAlerts.sent[0], HealthAlerts.sent[0].startsWith("Oil change: Due in 200 km"))
    }

    @Test
    fun theOdometerReadingDecodes() {
        // 0x0004A2B1 = 303793 tenths of a km.
        assertEquals(30_379.3f, Pid.ODOMETER.value(intArrayOf(0x00, 0x04, 0xA2, 0xB1))!!, 0.05f)
    }
}
