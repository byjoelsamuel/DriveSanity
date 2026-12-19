package io.github.byjoelsamuel.drivesanity

/**
 * Decides when a drive starts and ends, so recordings happen without pressing anything.
 *
 * A drive starts when Android Auto opens the app, when the engine starts (the adapter sees revs), or when the car has been
 * moving faster than walking pace for a while. It ends once the engine has been off for a minute, or the car has stood
 * still for a few minutes (longer if the engine is still running, since that's more likely a queue than a car park).
 *
 * Stopping a recording by hand is respected: nothing starts again until the car has been parked for a while.
 * Pure logic, so it can be tested without a car: call [update] every couple of seconds.
 */
class AutoTrip(
    private val movingKmh: Float = 12f,
    private val movingForMs: Long = 20_000L,
    private val stillKmh: Float = 3f,
    private val parkedForMs: Long = 4 * 60_000L,
    private val idlingForMs: Long = 10 * 60_000L,
    private val engineOffForMs: Long = 60_000L,
) {
    enum class Action { NONE, START, STOP }

    /** The person stopped a recording by hand; wait for the car to be parked before starting again. */
    var waitingForPark = false
        private set

    private var carJustOpened = false
    private var engineWasRunning = false
    private var engineSeen = false
    private var movingSince: Long? = null
    private var stillSince: Long? = null
    private var engineOffSince: Long? = null

    /** Android Auto opened the app. */
    fun carOpened() {
        carJustOpened = true
    }

    /** The person stopped the recording themselves. */
    fun stoppedByHand(now: Long) {
        waitingForPark = true
        carJustOpened = false
        stillSince = stillSince ?: now
    }

    /** A recording has just started, whoever started it. */
    fun started(engineRunning: Boolean) {
        engineSeen = engineRunning
        engineOffSince = null
    }

    /**
     * [speedKmh] from the car or GPS (null when neither knows), [rpm] from the adapter (null without one), and whether a
     * recording is running now.
     */
    fun update(now: Long, recording: Boolean, speedKmh: Float?, rpm: Float?): Action {
        val engineRunning = rpm != null && rpm > 300f
        val engineStarted = engineRunning && !engineWasRunning
        track(now, speedKmh, engineRunning)
        val stillMs = stillSince?.let { now - it } ?: 0L
        val offMs = engineOffSince?.let { now - it } ?: 0L
        return when {
            recording -> whileRecording(engineRunning, stillMs, offMs)
            waitingForPark -> {
                if (stillMs >= parkedForMs || offMs >= engineOffForMs) waitingForPark = false
                carJustOpened = false
                Action.NONE
            }
            else -> {
                val drivingAway = movingSince?.let { now - it >= movingForMs } == true
                val start = carJustOpened || engineStarted || drivingAway
                carJustOpened = false
                if (start) Action.START else Action.NONE
            }
        }
    }

    /** Keeps track of how long the car has been moving, standing still, and off. */
    private fun track(now: Long, speedKmh: Float?, engineRunning: Boolean) {
        engineWasRunning = engineRunning
        if (engineRunning) engineSeen = true
        val moving = speedKmh != null && speedKmh > movingKmh
        movingSince = if (moving) movingSince ?: now else null
        val still = speedKmh == null || speedKmh < stillKmh
        stillSince = if (still) stillSince ?: now else null
        engineOffSince = if (engineSeen && !engineRunning) engineOffSince ?: now else null
    }

    private fun whileRecording(engineRunning: Boolean, stillMs: Long, offMs: Long): Action {
        carJustOpened = false
        val parked = stillMs >= if (engineRunning) idlingForMs else parkedForMs
        if (offMs < engineOffForMs && !parked) return Action.NONE
        engineSeen = false
        return Action.STOP
    }
}

/** Whether the engine is still cold, from the coolant and (when the car reports it) the oil. */
object WarmUp {
    /** Coolant below this is still warming up. Most petrol engines run at about 85 to 95 °C. */
    const val COOLANT_WARM_C = 70f

    /** Oil takes longer than the coolant; below this, go easy on the revs. */
    const val OIL_WARM_C = 60f

    private const val COLD_START_C = 20f

    /** How far through warming up the engine is, 0 to 1, or null when it's warm or nothing is known. */
    fun progress(coolantC: Float?, oilC: Float?): Float? {
        if (coolantC == null && oilC == null) return null
        val parts = buildList {
            coolantC?.let { add(((it - COLD_START_C) / (COOLANT_WARM_C - COLD_START_C)).coerceIn(0f, 1f)) }
            oilC?.let { add(((it - COLD_START_C) / (OIL_WARM_C - COLD_START_C)).coerceIn(0f, 1f)) }
        }
        val p = parts.min()
        return if (p >= 1f) null else p
    }
}
