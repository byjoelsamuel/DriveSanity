package io.github.byjoelsamuel.drivesanity

import android.content.Context
import io.github.byjoelsamuel.drivesanity.obd.DtcReport
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

/** How a reading looks: fine, worth watching, or worth acting on. */
enum class Health { GOOD, WATCH, BAD }

/** A verdict in plain words. */
data class Verdict(val health: Health, val text: String)

/** One drive, as far as the car's health goes: the battery before, during and after starting, and the fuel trim. */
data class DriveHealth(
    val atMs: Long,
    /** With the engine off, before starting. */
    val restingV: Float?,
    /** The lowest voltage while the engine was starting. */
    val crankV: Float?,
    /** Typical voltage while driving, once the engine had run a minute. */
    val chargingV: Float?,
    /** Average total fuel trim (short + long) with the engine warm, in percent. */
    val trimPct: Float?,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("at", atMs)
        restingV?.let { put("rest", it.toDouble()) }
        crankV?.let { put("crank", it.toDouble()) }
        chargingV?.let { put("charge", it.toDouble()) }
        trimPct?.let { put("trim", it.toDouble()) }
    }

    companion object {
        fun fromJson(o: JSONObject) = DriveHealth(
            atMs = o.getLong("at"),
            restingV = if (o.has("rest")) o.getDouble("rest").toFloat() else null,
            crankV = if (o.has("crank")) o.getDouble("crank").toFloat() else null,
            chargingV = if (o.has("charge")) o.getDouble("charge").toFloat() else null,
            trimPct = if (o.has("trim")) o.getDouble("trim").toFloat() else null,
        )
    }
}

/**
 * Watches the adapter's voltage, the revs, the coolant and the fuel trims through a drive, and sums each drive up when
 * the engine goes off. Pure: feed it readings with the time, and it hands back a [DriveHealth] when a drive ends.
 *
 * The voltage is the adapter's own reading at the OBD2 port, usually a little under the battery's. It's taken about
 * once a second while the engine is off, so a very short dip while starting can be missed.
 */
class HealthWatch {
    private val recent = ArrayDeque<Pair<Long, Float>>()
    private var running = false
    private var driveStart = 0L
    private var offSince: Long? = null
    private var lastRunEnd: Long? = null
    private var restingBest: Float? = null
    private var resting: Float? = null
    private var crank: Float? = null
    private val charging = ArrayList<Float>()
    private var lastFeed = 0L
    private var trimSum = 0.0
    private var trimCount = 0

    /** The engine is running now, as far as the last readings go. */
    val engineRunning get() = running

    /**
     * One round of readings. [volts] may be null (not read this time); [rpm] null means the car didn't answer.
     * Returns a summary when a drive has just ended.
     */
    fun feed(now: Long, volts: Float?, rpm: Float?): DriveHealth? {
        // No readings for a long while (the link dropped, or the app was closed): the drive that was going has ended.
        val last = lastFeed
        lastFeed = now
        if (running && last != 0L && now - last > GAP_MS) {
            recent.clear()
            return end(last)
        }
        if (volts != null) {
            recent.addLast(now to volts)
            while (recent.isNotEmpty() && now - recent.first().first > CRANK_WINDOW_MS) recent.removeFirst()
        }
        val on = rpm != null && rpm >= RUNNING_RPM
        if (!running) {
            if (!on) {
                // Right after a drive the battery reads high for a while (surface charge), so only count it as
                // resting once the engine has been off a good while, or if no drive has been seen yet.
                val settled = lastRunEnd?.let { now - it >= SETTLE_MS } ?: true
                if (settled && volts != null && volts > (restingBest ?: 0f)) restingBest = volts
                return null
            }
            running = true
            driveStart = now
            offSince = null
            resting = restingBest
            restingBest = null
            crank = recent.minOfOrNull { it.second }
            charging.clear()
            trimSum = 0.0
            trimCount = 0
            return null
        }
        if (on) {
            offSince = null
            if (volts != null && now - driveStart >= CHARGE_AFTER_MS && charging.size < MAX_SAMPLES) charging += volts
            return null
        }
        // A missed answer or two isn't the engine stopping.
        val since = offSince ?: now.also { offSince = it }
        return if (now - since >= OFF_FOR_MS) end(since) else null
    }

    /** A fuel trim reading (short and long term, percent) with the coolant temperature, while driving. */
    fun trim(shortPct: Float?, longPct: Float?, coolantC: Float?) {
        val warm = running && (coolantC ?: 0f) >= WarmUp.COOLANT_WARM_C
        if (!warm || shortPct == null || longPct == null) return
        trimSum += shortPct + longPct
        trimCount++
    }

    /** The link has ended: sums up a drive that was still going. */
    fun finish(now: Long): DriveHealth? = if (running) end(offSince ?: now) else null

    private fun end(at: Long): DriveHealth {
        running = false
        lastRunEnd = at
        offSince = null
        val sorted = charging.sorted()
        return DriveHealth(
            atMs = driveStart,
            restingV = resting,
            crankV = crank,
            chargingV = if (sorted.size >= MIN_CHARGE_SAMPLES) sorted[sorted.size / 2] else null,
            trimPct = if (trimCount >= MIN_TRIM_SAMPLES) (trimSum / trimCount).toFloat() else null,
        )
    }

    companion object {
        const val RUNNING_RPM = 400f
        const val CRANK_WINDOW_MS = 15_000L
        const val OFF_FOR_MS = 20_000L
        const val GAP_MS = 5 * 60_000L
        const val SETTLE_MS = 30 * 60_000L
        const val CHARGE_AFTER_MS = 60_000L
        private const val MAX_SAMPLES = 4_000
        private const val MIN_CHARGE_SAMPLES = 3
        private const val MIN_TRIM_SAMPLES = 6
    }
}

/**
 * What the numbers mean, using the general rules of thumb for a 12-volt car battery. These are not Mazda's own figures,
 * and the adapter reads a little lower than the battery itself.
 */
object HealthRules {
    fun resting(v: Float) = when {
        v >= 12.4f -> Verdict(Health.GOOD, "Healthy for a parked battery (12.4 V or more).")
        v >= 12.2f -> Verdict(Health.WATCH, "A bit low. A charged battery usually rests at 12.4 to 12.7 V. Lots of short trips, or a car that sits for days, can do this.")
        else -> Verdict(Health.BAD, "Low. Under about 12.2 V a battery is around half charged or less. A long drive or a charger may bring it back; if it keeps happening, have the battery tested.")
    }

    fun crank(v: Float) = when {
        v >= 10.0f -> Verdict(Health.GOOD, "Held up well while starting.")
        v >= 9.6f -> Verdict(Health.WATCH, "Dipped close to the usual limit while starting. Battery testers generally want it to stay above 9.6 V.")
        else -> Verdict(Health.BAD, "Dipped below 9.6 V while starting. That's the usual sign of a weak battery, especially in the cold.")
    }

    fun charging(v: Float) = when {
        v > 15.0f -> Verdict(Health.BAD, "Higher than usual while driving (over 15 V). Worth having the charging system checked.")
        v >= 13.0f -> Verdict(Health.GOOD, "Charging normally while driving.")
        v >= 12.6f -> Verdict(Health.WATCH, "Lower than most alternators run. Many recent cars, Mazdas included, ease off the charging at times to save fuel, so one drive like this is no worry; drive after drive is worth a check.")
        else -> Verdict(Health.BAD, "It looks like the battery isn't being charged while driving.")
    }

    fun trim(pct: Float): Verdict {
        val n = abs(pct).toInt()
        val lean = pct > 0
        val what = if (lean) {
            "The engine is adding about $n% more fuel than its base setting, so it's seeing more air than it expects (running lean). Common causes: a small air leak, a dirty air flow sensor, or a tired fuel pump."
        } else {
            "The engine is taking out about $n% of its base fuel, so it's getting more fuel than the air needs (running rich). Common causes: a leaking injector, a dirty air filter or air flow sensor, or a sticking purge valve."
        }
        return when {
            abs(pct) < 10f -> Verdict(Health.GOOD, "Normal. The engine is mixing fuel as expected (within 10%).")
            abs(pct) < 20f -> Verdict(Health.WATCH, "$what Worth watching; if it grows, have it checked.")
            else -> Verdict(Health.BAD, "$what That's a lot: at around 25% the car usually sets a fault code (P0171 lean or P0172 rich).")
        }
    }

    /**
     * Whether the fuel trim has moved: the last three drives against the ones before them. Null until there are at
     * least six drives with a trim reading.
     */
    fun trimDrift(drives: List<DriveHealth>): String? {
        val trims = drives.sortedBy { it.atMs }.mapNotNull { it.trimPct }
        if (trims.size < 6) return null
        val recent = trims.takeLast(3).average()
        val before = trims.dropLast(3).takeLast(10).average()
        val moved = recent - before
        return when {
            moved >= 5 -> "Drifting towards lean: up %.0f points over the last three drives.".format(moved)
            moved <= -5 -> "Drifting towards rich: down %.0f points over the last three drives.".format(-moved)
            else -> "Steady: the last three drives are within 5 points of the ones before."
        }
    }
}

/** A fault code the app has seen, and when. */
data class CodeSeen(val code: String, val firstMs: Long, val lastMs: Long, val kinds: Set<String>, val times: Int)

/** The saved history: each drive's [DriveHealth] and every fault code ever seen. Kept on the phone. */
object CarHistory {
    private const val FILE = "car_history"
    private const val KEEP_DRIVES = 60

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun drives(ctx: Context): List<DriveHealth> = runCatching {
        val a = JSONArray(prefs(ctx).getString("drives", "[]"))
        (0 until a.length()).map { DriveHealth.fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun addDrive(ctx: Context, d: DriveHealth) {
        if (listOf(d.restingV, d.crankV, d.chargingV, d.trimPct).all { it == null }) return
        val all = (drives(ctx) + d).takeLast(KEEP_DRIVES)
        prefs(ctx).edit().putString("drives", JSONArray(all.map { it.toJson() }).toString()).apply()
    }

    fun codes(ctx: Context): List<CodeSeen> = parseCodes(prefs(ctx).getString("codes", "[]") ?: "[]").values.sortedByDescending { it.lastMs }

    /** Adds a fault-code reading to the history. Returns the codes never seen before. */
    fun recordCodes(ctx: Context, report: DtcReport, now: Long = System.currentTimeMillis()): List<String> {
        val (merged, fresh) = merge(parseCodes(prefs(ctx).getString("codes", "[]") ?: "[]"), report, now)
        prefs(ctx).edit().putString("codes", codesJson(merged)).apply()
        return fresh
    }

    fun clear(ctx: Context) = prefs(ctx).edit().clear().apply()

    internal fun merge(old: Map<String, CodeSeen>, report: DtcReport, now: Long): Pair<Map<String, CodeSeen>, List<String>> {
        val out = old.toMutableMap()
        val fresh = ArrayList<String>()
        for (code in report.all) {
            val kinds = buildSet {
                if (code in report.stored) add("stored")
                if (code in report.pending) add("pending")
                if (code in report.permanent) add("permanent")
            }
            val was = out[code]
            if (was == null) fresh += code
            out[code] = CodeSeen(code, was?.firstMs ?: now, now, (was?.kinds ?: emptySet()) + kinds, (was?.times ?: 0) + 1)
        }
        return out to fresh
    }

    private fun parseCodes(json: String): Map<String, CodeSeen> = runCatching {
        val a = JSONArray(json)
        (0 until a.length()).map { a.getJSONObject(it) }.associate { o ->
            val k = o.getJSONArray("kinds")
            o.getString("code") to CodeSeen(o.getString("code"), o.getLong("first"), o.getLong("last"), (0 until k.length()).map { k.getString(it) }.toSet(), o.getInt("times"))
        }
    }.getOrDefault(emptyMap())

    private fun codesJson(m: Map<String, CodeSeen>) = JSONArray(
        m.values.map { c ->
            JSONObject().put("code", c.code).put("first", c.firstMs).put("last", c.lastMs).put("kinds", JSONArray(c.kinds.toList())).put("times", c.times)
        },
    ).toString()
}
