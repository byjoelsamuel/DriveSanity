package io.github.byjoelsamuel.drivesanity

import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Currency
import java.util.Locale
import org.json.JSONObject

/**
 * One drive, summed up: when, how far, how long, fuel and what it cost, and the hardest moments. Saved next to the
 * recording as a small file with the same name, so the Trips list doesn't have to read every recording to show it.
 */
data class TripSummary(
    val startMs: Long,
    val endMs: Long,
    val distanceM: Double,
    val movingSec: Double,
    /** Fuel used, estimated from the adapter's air flow reading; null without an adapter or for a diesel. */
    val fuelL: Double?,
    /** The fuel price per litre when the drive ended; null if none was entered. */
    val pricePerL: Double?,
    val topKmh: Float,
    val hardBrakes: Int,
    val hardLaunches: Int,
    val hardTurns: Int,
    val peakBrakeG: Float,
    val peakAccelG: Float,
    val peakTurnG: Float,
    val auto: Boolean,
) {
    val cost: Double? get() = if (fuelL != null && pricePerL != null) fuelL * pricePerL else null

    /** Average fuel use, litres per 100 km; null when there's no fuel figure or the drive was under half a kilometre. */
    val litresPer100: Double? get() = if (fuelL != null && distanceM >= 500.0) fuelL / distanceM * 100_000.0 else null

    fun toJson(): String = JSONObject().apply {
        put("start", startMs)
        put("end", endMs)
        put("distance_m", distanceM)
        put("moving_s", movingSec)
        fuelL?.let { put("fuel_l", it) }
        pricePerL?.let { put("price_per_l", it) }
        put("top_kmh", topKmh.toDouble())
        put("hard_brakes", hardBrakes)
        put("hard_launches", hardLaunches)
        put("hard_turns", hardTurns)
        put("peak_brake_g", peakBrakeG.toDouble())
        put("peak_accel_g", peakAccelG.toDouble())
        put("peak_turn_g", peakTurnG.toDouble())
        put("auto", auto)
    }.toString()

    /** Watches a recording while it runs and sums it up at the end. Distance, time and counts come from the trip numbers. */
    class Builder(val startMs: Long, private val stats: TripStats, private val economy: Economy, val auto: Boolean) {
        private val d0 = stats.distanceM
        private val m0 = stats.movingSec
        private val l0 = economy.litres
        private val b0 = stats.hardBrakes.count
        private val a0 = stats.hardLaunches.count
        private val t0 = stats.hardTurns.count
        private var top = 0f
        private var brake = 0f
        private var accel = 0f
        private var turn = 0f

        /** How far this recording has gone so far, in metres. */
        val distanceM get() = (stats.distanceM - d0).coerceAtLeast(0.0)

        fun speed(mps: Float) {
            if (mps * 3.6f > top) top = mps * 3.6f
        }

        fun g(g: CarG) {
            brake = maxOf(brake, g.brake)
            accel = maxOf(accel, g.lon)
            turn = maxOf(turn, kotlin.math.abs(g.lat))
        }

        fun finish(endMs: Long, pricePerL: Double?): TripSummary {
            val fuel = (economy.litres - l0).takeIf { it > 0.0 }
            return TripSummary(
                startMs = startMs,
                endMs = endMs,
                distanceM = distanceM,
                movingSec = (stats.movingSec - m0).coerceAtLeast(0.0),
                fuelL = fuel,
                pricePerL = pricePerL,
                topKmh = top,
                hardBrakes = (stats.hardBrakes.count - b0).coerceAtLeast(0),
                hardLaunches = (stats.hardLaunches.count - a0).coerceAtLeast(0),
                hardTurns = (stats.hardTurns.count - t0).coerceAtLeast(0),
                peakBrakeG = brake,
                peakAccelG = accel,
                peakTurnG = turn,
                auto = auto,
            )
        }
    }

    companion object {
        /** The summary file that goes with a recording: drive-….csv → drive-….json. */
        fun fileFor(recording: File) = File(recording.parentFile, recording.name.removeSuffix(".csv") + ".json")

        fun save(recording: File, s: TripSummary) {
            runCatching { fileFor(recording).writeText(s.toJson()) }
        }

        fun delete(recording: File) {
            fileFor(recording).delete()
        }

        fun parse(json: String): TripSummary? = runCatching {
            val o = JSONObject(json)
            TripSummary(
                startMs = o.getLong("start"),
                endMs = o.getLong("end"),
                distanceM = o.getDouble("distance_m"),
                movingSec = o.getDouble("moving_s"),
                fuelL = if (o.has("fuel_l")) o.getDouble("fuel_l") else null,
                pricePerL = if (o.has("price_per_l")) o.getDouble("price_per_l") else null,
                topKmh = o.optDouble("top_kmh", 0.0).toFloat(),
                hardBrakes = o.optInt("hard_brakes"),
                hardLaunches = o.optInt("hard_launches"),
                hardTurns = o.optInt("hard_turns"),
                peakBrakeG = o.optDouble("peak_brake_g", 0.0).toFloat(),
                peakAccelG = o.optDouble("peak_accel_g", 0.0).toFloat(),
                peakTurnG = o.optDouble("peak_turn_g", 0.0).toFloat(),
                auto = o.optBoolean("auto"),
            )
        }.getOrNull()

        /** When a recording started, from its name (drive-20261111-193600.csv). */
        fun startOf(recording: File): Long? = runCatching {
            SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).parse(recording.name.removePrefix("drive-").removeSuffix(".csv"))!!.time
        }.getOrNull()

        /**
         * The summary for a recording: its saved file, or, for recordings made before summaries existed, one worked out
         * from the recording itself (without fuel, since that wasn't kept). Worked-out ones are saved for next time.
         */
        fun load(recording: File): TripSummary? {
            val f = fileFor(recording)
            if (f.exists()) parse(runCatching { f.readText() }.getOrDefault(""))?.let { return it }
            val start = startOf(recording) ?: recording.lastModified()
            val ses = Session.read(recording)
            if (ses.points.isEmpty()) return null
            val moving = ses.points.zipWithNext().sumOf { (a, b) -> if ((b.kmh ?: 0f) > 3f && b.t - a.t in 0.0..30.0) b.t - a.t else 0.0 }
            val s = TripSummary(
                startMs = start,
                endMs = start + (ses.durationS * 1000).toLong(),
                distanceM = ses.distanceM,
                movingSec = moving,
                fuelL = null,
                pricePerL = null,
                topKmh = ses.topKmh,
                hardBrakes = ses.points.count { it.brakeG >= 0.40f },
                hardLaunches = ses.points.count { it.accelG >= 0.35f },
                hardTurns = ses.points.count { it.latG >= 0.40f },
                peakBrakeG = ses.peakBrakeG,
                peakAccelG = ses.peakAccelG,
                peakTurnG = ses.peakLatG,
                auto = false,
            )
            save(recording, s)
            return s
        }

        /** "$4.20", or "4.20" where the phone's region has no currency. */
        fun money(amount: Double, locale: Locale = Locale.getDefault()): String {
            val symbol = runCatching { Currency.getInstance(locale).symbol }.getOrNull()
            return if (symbol == null) "%.2f".format(amount) else "$symbol%.2f".format(amount)
        }
    }
}

/** The drives in one week or month, added up. */
data class TripTotals(val trips: Int, val distanceM: Double, val movingSec: Double, val fuelL: Double?, val cost: Double?) {
    companion object {
        fun of(list: List<TripSummary>): TripTotals = TripTotals(
            trips = list.size,
            distanceM = list.sumOf { it.distanceM },
            movingSec = list.sumOf { it.movingSec },
            fuelL = list.mapNotNull { it.fuelL }.takeIf { it.isNotEmpty() }?.sum(),
            cost = list.mapNotNull { it.cost }.takeIf { it.isNotEmpty() }?.sum(),
        )

        /**
         * The drives in one calendar month: [back] 0 is this month up to [now], 1 is last month, and so on. Returns the
         * month's first moment too, for naming it.
         */
        fun month(list: List<TripSummary>, now: Long, back: Int = 0, locale: Locale = Locale.getDefault()): Pair<Long, List<TripSummary>> {
            val cal = Calendar.getInstance(locale).apply {
                timeInMillis = now
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                add(Calendar.MONTH, -back)
            }
            val start = cal.timeInMillis
            val end = cal.apply { add(Calendar.MONTH, 1) }.timeInMillis
            return start to list.filter { it.startMs >= start && it.startMs < end && it.startMs <= now }.sortedBy { it.startMs }
        }

        /** This week (from the first day of the week where the phone is set up) and this calendar month. */
        fun weekAndMonth(list: List<TripSummary>, now: Long, locale: Locale = Locale.getDefault()): Pair<TripTotals, TripTotals> {
            val week = Calendar.getInstance(locale).apply {
                timeInMillis = now
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                while (get(Calendar.DAY_OF_WEEK) != firstDayOfWeek) add(Calendar.DAY_OF_MONTH, -1)
            }.timeInMillis
            val month = Calendar.getInstance(locale).apply {
                timeInMillis = now
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            return of(list.filter { it.startMs in week..now }) to of(list.filter { it.startMs in month..now })
        }
    }
}
