package io.github.byjoelsamuel.drivesanity

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.byjoelsamuel.drivesanity.demo.Demo
import io.github.byjoelsamuel.drivesanity.demo.RawRecorder
import io.github.byjoelsamuel.drivesanity.map.Geo
import io.github.byjoelsamuel.drivesanity.map.LatLon
import io.github.byjoelsamuel.drivesanity.map.Tiles
import io.github.byjoelsamuel.drivesanity.nav.GoogleHandoff
import io.github.byjoelsamuel.drivesanity.nav.Nav
import io.github.byjoelsamuel.drivesanity.nav.Services
import io.github.byjoelsamuel.drivesanity.nav.SpeedLimit
import io.github.byjoelsamuel.drivesanity.obd.Obd
import io.github.byjoelsamuel.drivesanity.obd.Pid
import io.github.byjoelsamuel.drivesanity.track.Launch
import io.github.byjoelsamuel.drivesanity.track.LaunchView
import java.io.File

/** What the screens draw, taken in one go. */
data class Snapshot(
    val speedMps: Float?,
    val accuracyM: Float?,
    val g: CarG?,
    val trail: List<CarG>,
    val calibrated: Boolean,
    val calibrating: Boolean,
    val recording: Boolean,
    val gpsOn: Boolean,
    /** The recording running now was started by the app itself, not the Record button. */
    val autoRecording: Boolean = false,
    /** There's a g-force to show: from the car's speed, GPS, or a calibrated phone. */
    val gReady: Boolean = false,
    /** Where the g-force comes from, in a few words ("from the car's speed"); null when there's none. */
    val gSource: String? = null,
    // From OBD2; null until an adapter is connected and the car answers.
    val rpm: Float? = null,
    val coolantC: Float? = null,
    val intakeC: Float? = null,
    val oilC: Float? = null,
    val ambientC: Float? = null,
    val volts: Float? = null,
    val fuelPct: Float? = null,
    val obdLive: Boolean = false,
    /** Whether the car reports fuel level at all (known once connected). */
    val fuelSupported: Boolean = true,
    val tripM: Double = 0.0,
    // For the map screen.
    val position: LatLon? = null,
    /** Direction of travel, degrees from north; null when stopped or unknown. */
    val headingDeg: Float? = null,
    /** Learned from speed and RPM; null until it knows. */
    val gear: Int? = null,
    val throttlePct: Float? = null,
    /** Engine load, 0–100: how hard the engine is working. */
    val loadPct: Float? = null,
    /** Tire pressures in PSI (front left, front right, rear left, rear right); null until the car can tell us. */
    val tires: List<Float?> = listOf(null, null, null, null),
    /** The commanded air/fuel ratio as a multiple of ideal (1.0 = 14.7 : 1 for petrol). */
    val lambda: Float? = null,
    /** Fuel use right now: litres per hour, and per 100 km when moving; and this trip's average. */
    val fuelLph: Float? = null,
    val fuelLper100: Float? = null,
    val tripLper100: Float? = null,
    /** Petrol engine: the air/fuel and economy readings mean something. */
    val petrol: Boolean = true,
    /** The 0–60 timer. */
    val launch: LaunchView? = null,
    /** Playing the built-in or a recorded session instead of the real car. */
    val demo: Boolean = false,
) {
    /** What to show for the gear. */
    val gearText: String get() = when {
        gear != null -> gear.toString()
        else -> "–"
    }
}

/**
 * Reads GPS and the accelerometer and keeps the numbers both screens show, the phone and
 * Android Auto. It runs while anything holds it (the phone screen, the car screen, or a
 * recording) and stops when the last one lets go. Everything runs on the main thread.
 */
@SuppressLint("StaticFieldLeak") // only ever holds the application context
object DriveEngine : SensorEventListener, LocationListener {
    const val PHONE = "phone"
    const val CAR = "car"
    private const val BACKGROUND = "background"
    private const val IDLE_STOP_MS = 3 * 60_000L
    private const val REC = "rec"
    private const val RAW = "raw"

    private const val CALIBRATION_NS = 1_500_000_000L
    private const val TRAIL_EVERY_NS = 50_000_000L   // 20 Hz
    private const val TRAIL_POINTS = 40              // 2 s
    private const val STALE_FIX_MS = 3_000L

    private lateinit var app: Context
    private val holders = mutableSetOf<String>()
    private var running = false
    private var gpsOn = false
    private var serviceOn = false
    private var loaded = false

    private val smooth = LowPass3(tauSec = 0.20f)
    private var lastSensorNs = 0L
    private var calibration: Calibration? = null
    private var calSamples: MutableList<Vec3>? = null
    private var calStartNs = 0L

    /** One line for the phone screen about what's going on. */
    var status = "Not calibrated"
        private set

    private var carG: CarG? = null
    private val trail = ArrayDeque<CarG>()
    private var lastTrailNs = 0L

    private var lastFix: Location? = null
    private var lastFixAtMs = 0L
    var gpsAccelG: Float? = null
        private set

    private val gears = GearLearner()

    /** The g-force from the car's speed and the GPS heading; the phone's sensor only fills in without them. */
    private val motion = CarMotion()
    private var gSource: CarMotion.Source? = null

    /** Fuel use, estimated from air flow. */
    val economy = Economy()

    /** The car picked in Setup: how its gears work and where its red zone starts. */
    var profile: CarProfile = CarProfiles.default
        private set
    private var gear: Int? = null
    private var lastGearNs = 0L
    private var heading: Float? = null

    val stats = TripStats()
    private var log: TripLog? = null
    private var summary: TripSummary.Builder? = null
    private val autoTrip = AutoTrip()
    val recording get() = log != null

    /** When the current recording started (elapsedRealtime), or null. */
    var recordingSinceMs: Long? = null
        private set
    val recordingFile: File? get() = log?.file

    private val freshFix: Location?
        get() = lastFix?.takeIf { SystemClock.elapsedRealtime() - lastFixAtMs < STALE_FIX_MS }

    /**
     * The car's own speed (OBD2) while it's being read, since that updates several times a second
     * and starts at an honest zero; GPS otherwise, once a second.
     */
    val speedMps: Float?
        get() = Obd.speedLiveKmh?.let { it / 3.6f } ?: freshFix?.takeIf { it.hasSpeed() }?.let(::gpsSpeed)

    /**
     * GPS reports a little speed even when parked. Anything within its own error margin (or
     * under 0.5 m/s, about 1 mph) counts as standing still.
     */
    private fun gpsSpeed(l: Location): Float {
        val noise = if (Build.VERSION.SDK_INT >= 26 && l.hasSpeedAccuracy()) l.speedAccuracyMetersPerSecond else 0f
        return if (l.speed < maxOf(0.5f, noise)) 0f else l.speed
    }

    /** True once the car is actually rolling; peaks and hard-event counts only count then. */
    private val moving get() = (speedMps ?: 0f) > 2f

    /**
     * Where the car is now, not where it was at the last GPS fix: moved on along its heading at
     * its speed, for up to 1.5 s. Makes the map glide instead of jumping once a second.
     */
    private fun livePosition(): LatLon? {
        val f = lastFix?.takeIf { SystemClock.elapsedRealtime() - lastFixAtMs < 30_000 } ?: return null
        val here = LatLon(f.latitude, f.longitude)
        val v = if (f.hasSpeed()) gpsSpeed(f) else 0f
        if (!f.hasBearing() || v < 2f) return here
        val dt = ((SystemClock.elapsedRealtime() - lastFixAtMs) / 1000.0).coerceAtMost(1.5)
        return Geo.offset(here, f.bearing.toDouble(), v * dt)
    }

    fun snapshot() = Snapshot(
        speedMps = speedMps,
        accuracyM = freshFix?.accuracy,
        g = carG,
        trail = trail.toList(),
        calibrated = calibration != null || Demo.active,
        calibrating = calSamples != null,
        recording = recording,
        gpsOn = gpsOn,
        autoRecording = summary?.auto == true,
        gReady = carG != null || calibration != null || Demo.active,
        gSource = if (Demo.active) "from the demo drive" else gSource?.label,
        rpm = Obd.rpm,
        coolantC = Obd.coolantC,
        intakeC = Obd.intakeC,
        oilC = Obd.oilC,
        ambientC = Obd.ambientC,
        volts = Obd.volts,
        fuelPct = Obd.fuelPct,
        obdLive = Obd.status.link == Obd.Link.LIVE,
        fuelSupported = Obd.fuelPct != null || Obd.status.link != Obd.Link.LIVE || Pid.FUEL.code in Obd.supported,
        tripM = stats.distanceM,
        position = livePosition(),
        headingDeg = heading,
        gear = gear,
        throttlePct = Obd.pedalPct,
        loadPct = Obd.loadPct,
        tires = Obd.tirePsi,
        lambda = Obd.lambda,
        fuelLph = economy.litresPerHour,
        fuelLper100 = economy.litresPer100Km,
        tripLper100 = economy.tripLitresPer100Km,
        petrol = profile.petrol,
        launch = Launch.view(),
        demo = Demo.active,
    )

    // --- who's using it ---------------------------------------------------------------------

    fun hold(context: Context, who: String) {
        app = context.applicationContext
        if (!loaded) {
            loaded = true
            calibration = Prefs.loadRest(app)?.let { Calibration.fromRest(it) }
            loadCar()
            Services.init(app)
            Tiles.init(app)
            SpeedLimit.init(app)
            Obd.onSpeed = { t, mps ->
                Launch.onSpeed(t, mps)
                summary?.speed(mps)
                mainHandler.post { motion.obdSpeed(t, mps) }
            }
            status = if (calibration != null) "Calibrated" else "Not calibrated"
        }
        if (who == CAR && CAR !in holders) autoTrip.carOpened()
        holders += who
        // Opening the app or connecting to the car means it's in use: wake the OBD2 link if it was resting.
        if (who == PHONE || who == CAR) Obd.wake()
        if (!running) start()
        // The foreground service keeps GPS going when the phone app is in the background.
        // It may only be started while the phone app is on screen.
        if (who == PHONE) ensureService()
    }

    fun release(who: String) {
        holders -= who
        // A recording started in the car, with the phone app never opened, has no foreground
        // service to keep it alive once Android Auto disconnects, so save it now.
        if (who == CAR && recording && !serviceOn && PHONE !in holders) stopRecording()
        if (holders.isEmpty() && running) {
            if (who == PHONE && serviceOn) {
                // The foreground service keeps the process alive, so keep the OBD2 link and GPS
                // going while the car is in use (switching apps, screen locking) and stop a few
                // minutes after it goes quiet.
                holders += BACKGROUND
                idleSinceMs = SystemClock.elapsedRealtime()
                mainHandler.removeCallbacks(backgroundCheck)
                mainHandler.postDelayed(backgroundCheck, 30_000)
            } else {
                stop()
            }
        }
    }

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private var idleSinceMs = 0L

    private val backgroundCheck = object : Runnable {
        override fun run() {
            if (BACKGROUND !in holders) return
            if (holders.size > 1) { // the phone app or the car has taken over again
                holders -= BACKGROUND
                return
            }
            val now = SystemClock.elapsedRealtime()
            if ((speedMps ?: 0f) > 2f || (Obd.rpm ?: 0f) > 300f) idleSinceMs = now
            if (now - idleSinceMs >= IDLE_STOP_MS) {
                holders -= BACKGROUND
                if (holders.isEmpty() && running) stop()
                return
            }
            mainHandler.postDelayed(this, 30_000)
        }
    }

    /** Call after the user answers the location permission prompt. */
    fun onPermissionsChanged() {
        if (!running) return
        startGps()
        if (PHONE in holders) ensureService()
    }

    private fun start() {
        running = true
        val sm = app.getSystemService(SensorManager::class.java)
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        } ?: run { status = "This phone has no accelerometer" }
        startGps()
        Obd.start(app)
        mainHandler.removeCallbacks(autoCheck)
        mainHandler.postDelayed(autoCheck, AUTO_EVERY_MS)
    }

    /** Whether the phone's own location switch is on. */
    fun locationOn(ctx: Context): Boolean =
        runCatching { ctx.getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(true)

    private fun startGps() {
        if (gpsOn || !hasLocationPermission(app)) return
        try {
            app.getSystemService(LocationManager::class.java)
                .requestLocationUpdates(LocationManager.GPS_PROVIDER, 0L, 0f, this, Looper.getMainLooper())
            gpsOn = true
        } catch (_: SecurityException) {
        } catch (_: IllegalArgumentException) { // no GPS on this device
        }
    }

    private fun stop() {
        running = false
        mainHandler.removeCallbacks(backgroundCheck)
        mainHandler.removeCallbacks(autoCheck)
        holders.remove(BACKGROUND)
        Obd.stop()
        Maintenance.flush(app)
        Prefs.saveGears(app, profile.id, gears.save())
        app.getSystemService(SensorManager::class.java).unregisterListener(this)
        if (gpsOn) {
            app.getSystemService(LocationManager::class.java).removeUpdates(this)
            gpsOn = false
        }
        if (serviceOn) {
            DriveService.stop(app)
            serviceOn = false
        }
        smooth.reset()
        motion.reset()
        gSource = null
        lastSensorNs = 0L
        calSamples = null
        carG = null
        trail.clear()
        lastFix = null
        gpsAccelG = null
        gear = null
        heading = null
    }

    private fun ensureService() {
        if (!serviceOn && hasLocationPermission(app)) {
            serviceOn = DriveService.start(app)
        }
    }

    // --- controls ---------------------------------------------------------------------------

    // --- the car -----------------------------------------------------------------------------

    /** Starts the trip numbers over: distance, peaks, hard events and fuel use. */
    fun resetTrip() {
        stats.reset()
        economy.reset()
    }

    private fun loadCar() {
        profile = CarProfiles.byId(Prefs.carId(app))
        gears.load(Prefs.gears(app, profile.id))
        applyRevs()
    }

    private fun applyRevs() {
        val (redline, max) = profile.revScale(Prefs.redline(app, profile.id))
        Revs.REDLINE = redline
        Revs.MAX = max
    }

    /** Switches to another car: its own gears, learned ones included, and its own rev scale. */
    fun setCar(context: Context, id: String) {
        app = context.applicationContext
        Prefs.saveGears(app, profile.id, gears.save())
        Prefs.setCarId(app, id)
        gear = null
        loadCar()
    }

    /** Moves the red zone to match the tachometer. */
    fun setRedline(context: Context, rpm: Float) {
        app = context.applicationContext
        Prefs.setRedline(app, profile.id, rpm.coerceIn(3_000f, 9_000f))
        applyRevs()
    }

    /** Puts the red zone back to the car profile's own value. */
    fun resetRedline(context: Context) {
        app = context.applicationContext
        Prefs.clearRedline(app, profile.id)
        applyRevs()
    }

    /** Starts a 1.5 s calibration. The car has to be stopped and the phone in its mount. */
    fun calibrate() {
        if (!running) return
        val speed = speedMps
        if (speed != null && speed > 1.5f) {
            status = "Stop the car first, then calibrate"
            return
        }
        calSamples = mutableListOf()
        carG = null
        trail.clear()
        status = "Hold still… calibrating"
    }

    /** Whether the recording that was just stopped was long enough to keep. */
    var lastRecordingKept = true
        private set

    private const val MIN_RECORDING_MS = 15_000L

    /** An automatic recording that never got this far was the car being started and parked again, not a drive. */
    private const val MIN_AUTO_DISTANCE_M = 200.0
    private const val AUTO_EVERY_MS = 2_000L

    /** The Record button: starts a recording, or stops the one running (and holds off automatic ones until parked). */
    fun toggleRecording(context: Context) {
        if (log != null) {
            autoTrip.stoppedByHand(SystemClock.elapsedRealtime())
            stopRecording()
        } else {
            startRecording(context, auto = false)
        }
    }

    private fun startRecording(context: Context, auto: Boolean) {
        hold(context, REC)
        log = try {
            TripLog.open(app.filesDir)
        } catch (_: java.io.IOException) {
            status = "Couldn't start recording: no space left on the phone?"
            release(REC)
            return
        }
        summary = TripSummary.Builder(System.currentTimeMillis(), stats, economy, auto)
        autoTrip.started((Obd.rpm ?: 0f) > 300f)
        recordingSinceMs = SystemClock.elapsedRealtime()
        status = if (auto) "Recording (started on its own)" else "Recording"
    }

    private fun stopRecording() {
        val current = log ?: return
        val ranMs = SystemClock.elapsedRealtime() - (recordingSinceMs ?: 0L)
        val sum = summary
        current.close()
        log = null
        summary = null
        recordingSinceMs = null
        // A few seconds is a mis-tap, not a drive, and would only clutter the list. An automatic one that never left
        // the driveway isn't a drive either.
        val tooShort = ranMs < MIN_RECORDING_MS || (sum?.auto == true && sum.distanceM < MIN_AUTO_DISTANCE_M)
        lastRecordingKept = !tooShort
        if (tooShort) {
            current.file.delete()
        } else if (sum != null) {
            TripSummary.save(current.file, sum.finish(System.currentTimeMillis(), Prefs.fuelPricePerL(app)))
        }
        status = when {
            !lastRecordingKept -> "Too short to keep"
            current.failed -> "Saved ${current.file.name}, but the phone ran out of space partway"
            else -> "Saved ${current.file.name}"
        }
        release(REC)
    }

    /** Every two seconds while running: whether a drive has started or ended. */
    private val autoCheck = object : Runnable {
        override fun run() {
            if (!running) return
            val action = autoTrip.update(SystemClock.elapsedRealtime(), recording, speedMps?.let { it * 3.6f }, if (Obd.status.link == Obd.Link.LIVE) Obd.rpm else null)
            if (Prefs.autoRecord(app) && !Demo.active) {
                when (action) {
                    AutoTrip.Action.START -> if (!recording) startRecording(app, auto = true)
                    AutoTrip.Action.STOP -> if (recording) stopRecording()
                    AutoTrip.Action.NONE -> {}
                }
            }
            if (running) mainHandler.postDelayed(this, AUTO_EVERY_MS)
        }
    }

    // --- demo and raw recordings -----------------------------------------------------------

    /** A demo pass is starting (or starting over): the trip begins from nothing. */
    fun demoRestarted() {
        stats.reset()
        economy.reset()
        Launch.reset()
    }

    fun demoStopped() {
        Launch.reset()
        carG = null
        trail.clear()
        lastFix = null
        gpsAccelG = null
    }

    /** The car's g-force, from a recording rather than the phone's sensor. */
    fun demoG(lon: Float, lat: Float) {
        val g = CarG(lon, lat)
        carG = g
        if (moving) stats.feedG(g)
        val now = SystemClock.elapsedRealtimeNanos()
        if (now - lastTrailNs >= TRAIL_EVERY_NS) {
            trail.addLast(g)
            if (trail.size > TRAIL_POINTS) trail.removeFirst()
            lastTrailNs = now
        }
        feedLog(g)
    }

    private fun feedLog(g: CarG) {
        summary?.g(g)
        val l = log ?: return
        l.feed(g)
        val kmh = speedMps?.let { it * 3.6f }
        if (l.policy.due(SystemClock.elapsedRealtime(), kmh, heading, g.total)) {
            l.write(freshFix, speedMps, heading)
        }
    }

    /** Starts or stops writing a raw session for support or a demo. */
    fun setRawRecording(context: Context, on: Boolean) {
        app = context.applicationContext
        if (on && !RawRecorder.on) {
            RawRecorder.start(app.filesDir)
            hold(app, RAW)
        } else if (!on && RawRecorder.on) {
            RawRecorder.stop()
            release(RAW)
        }
    }

    // --- sensors ----------------------------------------------------------------------------

    override fun onSensorChanged(e: SensorEvent) {
        val raw = Vec3(e.values[0], e.values[1], e.values[2])
        val dt = if (lastSensorNs == 0L) 0f else (e.timestamp - lastSensorNs) / 1e9f
        lastSensorNs = e.timestamp
        val v = smooth.feed(raw, dt)

        val samples = calSamples
        if (samples != null) {
            if (samples.isEmpty()) calStartNs = e.timestamp
            samples += raw
            if (e.timestamp - calStartNs >= CALIBRATION_NS) finishCalibration(samples)
            return
        }

        // Gear, from the car's own speed and RPM, five times a second.
        if (e.timestamp - lastGearNs >= 200_000_000L) {
            lastGearNs = e.timestamp
            val rpm = Obd.rpm
            val kmh = Obd.speedKmh
            val car = profile
            gear = when {
                rpm == null || kmh == null -> null
                car.gears != null -> car.gears.gearFor(kmh, rpm)
                else -> gears.feed(kmh, rpm)
            }
            economy.update(
                SystemClock.elapsedRealtime(),
                if (car.petrol) Obd.maf else null,
                Obd.lambda,
                speedMps,
            )
        }

        if (Demo.active) return // the demo supplies its own g-force
        // The car's own speed (or GPS) first; the phone's sensor only when neither is coming in and it's calibrated.
        val now = SystemClock.elapsedRealtime()
        val fromCar = motion.current(now)
        val g = fromCar ?: calibration?.toCar(v)
        if (g == null) {
            carG = null
            gSource = null
            return
        }
        gSource = if (fromCar != null) motion.source(now) else CarMotion.Source.PHONE
        carG = g
        RawRecorder.g(g.lon, g.lat)
        // Parked, the phone gets picked up and bumped; only driving counts towards the trip.
        if (moving) stats.feedG(g)
        if (e.timestamp - lastTrailNs >= TRAIL_EVERY_NS) {
            trail.addLast(g)
            if (trail.size > TRAIL_POINTS) trail.removeFirst()
            lastTrailNs = e.timestamp
        }
        feedLog(g)
    }

    private fun finishCalibration(samples: List<Vec3>) {
        calSamples = null
        val rest = Vec3.mean(samples)
        val cal = if (Calibration.isSteady(samples)) Calibration.fromRest(rest) else null
        if (cal == null) {
            status = "Calibration failed: keep the phone still and try again"
            return
        }
        calibration = cal
        smooth.reset()
        Prefs.saveRest(app, rest)
        status = "Calibrated"
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    // --- GPS --------------------------------------------------------------------------------

    /** GPS speed and heading for the car's g-force, see [CarMotion]. */
    private fun feedMotion(loc: Location) {
        if (!loc.hasSpeed()) return
        motion.gpsFix(loc.elapsedRealtimeNanos / 1_000_000, gpsSpeed(loc), loc.bearing.takeIf { loc.hasBearing() })
    }

    override fun onLocationChanged(loc: Location) {
        // While a demo is playing, only its own fixes count.
        if (Demo.active && loc.provider != "demo") return
        if (!Demo.active) RawRecorder.fix(loc.latitude, loc.longitude, if (loc.hasSpeed()) loc.speed else 0f, if (loc.hasBearing()) loc.bearing else 0f, loc.accuracy)
        val prev = lastFix
        if (prev != null && loc.hasSpeed() && prev.hasSpeed()) {
            val dt = (loc.elapsedRealtimeNanos - prev.elapsedRealtimeNanos) / 1e9f
            if (dt in 0.2f..3f) {
                gpsAccelG = (loc.speed - prev.speed) / dt / G
                // Below walking pace GPS drift adds fake distance, so it doesn't count.
                val moving = loc.speed >= 1f
                val dist = if (moving && loc.accuracy <= 25f) prev.distanceTo(loc) else 0f
                stats.feedGps(gpsSpeed(loc), dist, if (moving) dt else 0f)
                // The demo's made-up miles don't go on the real car's odometer.
                if (!Demo.active) Maintenance.addMeasured(app, dist.toDouble())
            }
        } else if (loc.hasSpeed()) {
            stats.feedGps(gpsSpeed(loc), 0f, 0f)
        }
        feedMotion(loc)
        lastFix = loc
        lastFixAtMs = SystemClock.elapsedRealtime()
        speedMps?.let { summary?.speed(it) }
        // Below walking pace GPS bearing wanders; keep the last good one.
        if (loc.hasBearing() && loc.hasSpeed() && loc.speed > 2f) heading = loc.bearing
        // The 0–60 timer, from GPS when there's no speed from the car.
        if (Obd.speedLiveKmh == null) Launch.onSpeed(loc.elapsedRealtimeNanos / 1_000_000, if (loc.hasSpeed()) gpsSpeed(loc) else 0f)
        // Driving off means the car is in use, so the OBD2 link can stop resting.
        if (loc.hasSpeed() && loc.speed > 3f) Obd.wake()
        val p = LatLon(loc.latitude, loc.longitude)
        Nav.onLocation(p)
        GoogleHandoff.onLocation(p)
        SpeedLimit.onLocation(p, heading)
    }

    // Older Android versions (before 11) call these and crash if they're missing.
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
}
