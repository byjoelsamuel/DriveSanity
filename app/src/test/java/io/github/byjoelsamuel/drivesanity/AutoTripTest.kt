package io.github.byjoelsamuel.drivesanity

import io.github.byjoelsamuel.drivesanity.AutoTrip.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When drives start and stop on their own. */
class AutoTripTest {
    /** Runs [a] from [from] to [to] every 2 s with the same readings, and returns the first action that isn't NONE. */
    private fun run(a: AutoTrip, from: Long, to: Long, recording: Boolean, kmh: Float?, rpm: Float?): Pair<Long, Action>? {
        var t = from
        while (t <= to) {
            val act = a.update(t, recording, kmh, rpm)
            if (act != Action.NONE) return t to act
            t += 2_000
        }
        return null
    }

    @Test
    fun drivingAwayStartsARecordingAfterAWhile() {
        val a = AutoTrip()
        assertNull(run(a, 0, 60_000, false, 2f, null)) // walking pace
        val (at, act) = run(a, 62_000, 200_000, false, 40f, null)!!
        assertEquals(Action.START, act)
        assertEquals(82_000L, at)
    }

    @Test
    fun theCarScreenOpeningStartsOne() {
        val a = AutoTrip()
        a.carOpened()
        assertEquals(Action.START, a.update(0, false, 0f, null))
        assertEquals(Action.NONE, a.update(2_000, false, 0f, null))
    }

    @Test
    fun theEngineStartingStartsOneOnceNotAgainWhileItIdles() {
        val a = AutoTrip()
        assertEquals(Action.START, a.update(0, false, 0f, 800f))
        a.started(engineRunning = true)
        // Idling still for 10 minutes ends it, and it doesn't start again while the engine keeps idling.
        val (at, stop) = run(a, 2_000, 20 * 60_000, true, 0f, 800f)!!
        assertEquals(Action.STOP, stop)
        assertTrue(at >= 10 * 60_000)
        assertNull(run(a, at + 2_000, at + 20 * 60_000, false, 0f, 800f))
    }

    @Test
    fun theEngineGoingOffEndsItAfterAMinute() {
        val a = AutoTrip()
        a.started(engineRunning = true)
        assertNull(run(a, 0, 60_000, true, 50f, 2_000f))
        val (at, act) = run(a, 62_000, 300_000, true, null, null)!!
        assertEquals(Action.STOP, act)
        assertEquals(122_000L, at)
    }

    @Test
    fun withoutAnAdapterParkingEndsItAfterFourMinutes() {
        val a = AutoTrip()
        a.started(engineRunning = false)
        assertNull(run(a, 0, 60_000, true, 50f, null))
        // A 2-minute stop at lights doesn't end it.
        assertNull(run(a, 62_000, 182_000, true, 0f, null))
        assertNull(run(a, 184_000, 240_000, true, 30f, null))
        val (at, act) = run(a, 242_000, 900_000, true, 0f, null)!!
        assertEquals(Action.STOP, act)
        assertEquals(242_000L + 4 * 60_000, at)
    }

    @Test
    fun stoppingByHandWaitsForTheCarToBeParked() {
        val a = AutoTrip()
        a.started(engineRunning = false)
        a.stoppedByHand(0)
        assertTrue(a.waitingForPark)
        a.carOpened() // ignored too
        assertNull(run(a, 0, 120_000, false, 60f, null)) // still driving: no new recording
        assertNull(run(a, 122_000, 122_000 + 4 * 60_000, false, 0f, null))
        assertFalse(a.waitingForPark)
        assertEquals(Action.START, run(a, 400_000, 500_000, false, 60f, null)?.second)
    }

    @Test
    fun warmUpGoesByTheColderOfCoolantAndOil() {
        assertNull(WarmUp.progress(null, null))
        assertNull(WarmUp.progress(90f, 95f))
        assertEquals(0f, WarmUp.progress(10f, null)!!, 0.001f)
        assertEquals(0.5f, WarmUp.progress(45f, null)!!, 0.001f)
        // Coolant is warm but the oil isn't yet.
        assertEquals(0.5f, WarmUp.progress(80f, 40f)!!, 0.001f)
    }
}
