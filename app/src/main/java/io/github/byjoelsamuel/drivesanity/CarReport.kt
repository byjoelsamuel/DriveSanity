package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import io.github.byjoelsamuel.drivesanity.obd.Obd
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/**
 * What the car really did, for a test drive: Android Auto's side (which entry, the screen sizes it gave, how long
 * frames took, errors), the OBD2 link (what the car supports, how often each reading came back) and the phone (GPS
 * accuracy, battery and heat). It's recorded while the car screen runs and kept for the last few sessions, so it can
 * be shared after parking. It stays on the phone until the person presses Share.
 */
object CarReport {
    private const val FILE = "car_report"
    private const val KEEP = 3
    private const val SAMPLE_MS = 30_000L

    /** A frame slower than this is counted as slow (at 30 a second, one frame is 33 ms). */
    const val SLOW_FRAME_MS = 50L

    /** One Android Auto session. */
    class Session(val startedMs: Long, val entry: String, val host: String, val hostVersion: String?, val apiLevel: Int?) {
        var surface: String? = null
        var visible: String? = null
        var stable: String? = null
        var frames = 0L
        var drawMsTotal = 0L
        var slowFrames = 0L
        var worstMs = 0L
        var lastSampleMs = 0L
        var endedMs: Long? = null
        val gpsAccuracy = ArrayList<Float>()
        var batteryStart: Float? = null
        var batteryStartMs = 0L
        var batteryNow: Float? = null
        var batteryNowMs = 0L
        var charging = false
        var tempMax: Float? = null
        var tempSum = 0f
        var tempCount = 0
        var heatMax = 0
    }

    @Volatile var current: Session? = null
        private set

    fun startSession(ctx: Context, entry: String, host: String?, apiLevel: Int?, now: Long = System.currentTimeMillis()) {
        current?.let { endSession(ctx, now) }
        val version = host?.let { PhoneCheck.versionOf(ctx, it) }
        current = Session(now, entry, host ?: "unknown", version, apiLevel)
        sample(ctx, null, now, force = true)
    }

    fun endSession(ctx: Context, now: Long = System.currentTimeMillis()) {
        val s = current ?: return
        sample(ctx, null, now, force = true)
        s.endedMs = now
        save(ctx, s)
        current = null
    }

    fun surface(width: Int, height: Int, dpi: Int) {
        current?.surface = "${width}x$height at $dpi dpi"
    }

    fun visible(area: String) {
        current?.visible = area
    }

    fun stable(area: String) {
        current?.stable = area
    }

    /** One frame drawn on the car screen, taking [ms]. */
    fun frame(ms: Long) {
        val s = current ?: return
        s.frames++
        s.drawMsTotal += ms
        if (ms > SLOW_FRAME_MS) s.slowFrames++
        if (ms > s.worstMs) s.worstMs = ms
    }

    /** Every 30 seconds: GPS accuracy, battery, heat. Saved as it goes, in case the phone is unplugged mid-drive. */
    fun sample(ctx: Context, gpsAccuracyM: Float?, now: Long = System.currentTimeMillis(), force: Boolean = false) {
        val s = current ?: return
        if (!force && now - s.lastSampleMs < SAMPLE_MS) return
        s.lastSampleMs = now
        gpsAccuracyM?.let { if (s.gpsAccuracy.size < 2_000) s.gpsAccuracy += it }
        val battery = runCatching { ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        if (battery != null) {
            val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val temp = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            val plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            battery(s, if (level >= 0 && scale > 0) level * 100f / scale else null, if (temp != Int.MIN_VALUE) temp / 10f else null, plugged != 0, now)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val heat = ctx.getSystemService(PowerManager::class.java)?.currentThermalStatus ?: 0
            if (heat > s.heatMax) s.heatMax = heat
        }
        save(ctx, s)
    }

    /** Takes a battery reading: [percent] charged, [tempC] battery temperature, whether it's [charging]. */
    internal fun battery(s: Session, percent: Float?, tempC: Float?, charging: Boolean, now: Long) {
        if (percent != null) {
            if (s.batteryStart == null) {
                s.batteryStart = percent
                s.batteryStartMs = now
            }
            s.batteryNow = percent
            s.batteryNowMs = now
        }
        if (charging) s.charging = true
        if (tempC != null) {
            s.tempMax = maxOf(s.tempMax ?: tempC, tempC)
            s.tempSum += tempC
            s.tempCount++
        }
    }

    /** The whole report as plain text, newest session first, ready to paste. */
    fun text(ctx: Context, now: Long = System.currentTimeMillis()): String = buildString {
        appendLine("DriveSanity car report")
        appendLine("App ${BuildConfig.VERSION_NAME} on ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
        appendLine("Made ${stamp(now)}")
        appendLine()
        appendLine("== Android Auto ==")
        val sessions = listOfNotNull(current?.let { render(it, now) }) + saved(ctx).filter { current == null || !it.startsWith(header(current!!)) }
        if (sessions.isEmpty()) appendLine("No car sessions recorded yet. Open DriveSanity on the car screen first.")
        sessions.take(KEEP).forEach { appendLine(it) }
        val errors = CarHealth.recentErrors(ctx)
        appendLine("Errors the app caught in the car: " + if (errors.isEmpty()) "none" else "")
        errors.forEach { appendLine("  $it") }
        appendLine("Android Auto doesn't tell the app when it refuses a screen. If you saw Android Auto's own error message, say so.")
        appendLine()
        appendLine("== OBD2 ==")
        append(Obd.carReport())
        appendLine()
        appendLine("== Questions for you ==")
        appendLine("1. Did Android Auto list both DriveSanity and DriveSanity + Maps?")
        appendLine("2. Did DriveSanity (the full-screen one) fill the whole screen, with no list down the side?")
        appendLine("3. Did any screen look wrong, cut off or frozen? Which one?")
    }

    internal fun render(s: Session, now: Long): String = buildString {
        appendLine(header(s))
        val end = s.endedMs
        val minutes = ((end ?: now) - s.startedMs) / 60_000.0
        appendLine("  Length: ${"%.1f".format(minutes)} min" + if (end == null) " (still open)" else "")
        appendLine("  Android Auto: ${s.host}${s.hostVersion?.let { " $it" } ?: ""}, car app level ${s.apiLevel ?: "not reported"}")
        appendLine("  Screen given: ${s.surface ?: "not reported"}")
        appendLine("  Visible area: ${s.visible ?: "not reported"}")
        appendLine("  Stable area: ${s.stable ?: "not reported"}")
        if (s.frames > 0) {
            val avg = s.drawMsTotal.toFloat() / s.frames
            val slowPct = s.slowFrames * 100f / s.frames
            appendLine("  Frames: ${s.frames}, ${"%.1f".format(avg)} ms each on average, ${s.slowFrames} slow (${"%.1f".format(slowPct)}%), slowest ${s.worstMs} ms")
        } else {
            appendLine("  Frames: none drawn")
        }
        appendLine("  GPS accuracy: " + gpsText(s.gpsAccuracy))
        appendLine("  Phone battery: " + batteryText(s))
        appendLine("  Phone temperature: " + tempText(s))
    }

    private fun header(s: Session) = "Session ${stamp(s.startedMs)}, entry: ${s.entry}"

    private fun gpsText(acc: List<Float>): String {
        if (acc.isEmpty()) return "no fixes"
        val sorted = acc.sorted()
        val median = sorted[sorted.size / 2]
        val worst = sorted[((sorted.size - 1) * 0.9f).roundToInt()]
        return "typically ${median.roundToInt()} m, 1 in 10 worse than ${worst.roundToInt()} m (${acc.size} samples)"
    }

    internal fun batteryText(s: Session): String {
        val start = s.batteryStart ?: return "not reported"
        val now = s.batteryNow ?: start
        val hours = (s.batteryNowMs - s.batteryStartMs) / 3_600_000.0
        val change = now - start
        val rate = if (hours >= 0.05) " (${"%+.0f".format(change / hours)}% an hour)" else ""
        return "${start.roundToInt()}% to ${now.roundToInt()}%$rate" + if (s.charging) ", charging from the car" else ", not charging"
    }

    private fun tempText(s: Session): String {
        val max = s.tempMax ?: return "not reported"
        val avg = s.tempSum / s.tempCount
        val heat = when (s.heatMax) {
            0 -> "no heat warning"
            1 -> "Android said: warm (light)"
            2 -> "Android said: warm (moderate)"
            3 -> "Android said: hot (severe), it may slow the phone down"
            else -> "Android said: too hot (critical or worse)"
        }
        return "battery averaged ${"%.0f".format(avg)} °C, peaked at ${"%.0f".format(max)} °C; $heat"
    }

    private fun stamp(ms: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun saved(ctx: Context): List<String> = (0 until KEEP).mapNotNull { prefs(ctx).getString("s$it", null) }

    /** The session's text goes first; older ones move down and the oldest past [KEEP] is dropped. */
    private fun save(ctx: Context, s: Session) {
        val text = render(s, System.currentTimeMillis())
        val others = saved(ctx).filter { !it.startsWith(header(s)) }
        val all = (listOf(text) + others).take(KEEP)
        prefs(ctx).edit().apply { all.forEachIndexed { i, t -> putString("s$i", t) } }.apply()
    }

    /** Forgets every saved session. */
    fun clear(ctx: Context) {
        current = null
        prefs(ctx).edit().clear().apply()
    }
}
