package io.github.byjoelsamuel.drivesanity

import android.content.Context
import androidx.core.content.edit

/**
 * Service reminders by distance and by time. The owner types the odometer in once; the app then adds the distance it
 * measures while it runs (or uses the car's own odometer, on cars that report it), and the owner can correct it any time.
 * The intervals are common ones, not Mazda's schedule: check the owner's manual and set your own.
 */
object Maintenance {
    private const val FILE = "maintenance"

    /** Warn this far ahead. */
    const val SOON_KM = 500.0
    const val SOON_DAYS = 14

    private const val DAY_MS = 86_400_000L
    private const val MONTH_MS = 30.44 * DAY_MS

    enum class Item(val title: String, val defaultKm: Int, val defaultMonths: Int) {
        OIL("Oil change", 12_000, 12),
        TIRES("Tire rotation", 12_000, 0),
    }

    /** Where an item stands. Null distances or days mean that side isn't known or isn't set. */
    data class Status(val kmLeft: Double?, val daysLeft: Int?, val health: Health) {
        val overdue get() = (kmLeft ?: 1.0) < 0 || (daysLeft ?: 1) < 0
    }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    // Distance measured since the odometer was last set, held in memory and saved now and then. Added to from the main
    // thread and saved from the OBD2 thread, so everything that changes it is synchronized.
    @Volatile private var unsavedM = 0.0

    /** The odometer now, in km: the car's own if it reports one, else what was entered plus what's been measured. */
    fun odometerKm(ctx: Context): Double? {
        carOdometerKm(ctx)?.let { return it }
        val p = prefs(ctx)
        if (!p.contains("base_km")) return null
        return p.getFloat("base_km", 0f) + (p.getFloat("measured_m", 0f) + unsavedM) / 1000.0
    }

    /** Whether the odometer comes from the car itself. */
    fun fromCar(ctx: Context) = carOdometerKm(ctx) != null

    private fun carOdometerKm(ctx: Context): Double? = prefs(ctx).getFloat("car_km", 0f).takeIf { it > 0f }?.toDouble()

    /** The owner typed in (or corrected) the odometer. */
    @Synchronized
    fun setOdometer(ctx: Context, km: Double) {
        unsavedM = 0.0
        prefs(ctx).edit { putFloat("base_km", km.toFloat()).putFloat("measured_m", 0f) }
    }

    /** The car reported its odometer (PID A6). */
    fun carOdometer(ctx: Context, km: Float) {
        if (km > 0f) prefs(ctx).edit { putFloat("car_km", km) }
    }

    /** Distance the app measured; saved every half kilometre or so. */
    @Synchronized
    fun addMeasured(ctx: Context, metres: Double) {
        if (metres <= 0.0) return
        unsavedM += metres
        if (unsavedM >= 500.0) flush(ctx)
    }

    @Synchronized
    fun flush(ctx: Context) {
        val m = unsavedM
        if (m <= 0.0) return
        unsavedM = 0.0
        val p = prefs(ctx)
        p.edit { putFloat("measured_m", p.getFloat("measured_m", 0f) + m.toFloat()) }
    }

    fun intervalKm(ctx: Context, item: Item): Int = prefs(ctx).getInt("${item.name}_km", item.defaultKm)

    fun intervalMonths(ctx: Context, item: Item): Int = prefs(ctx).getInt("${item.name}_months", item.defaultMonths)

    fun setInterval(ctx: Context, item: Item, km: Int, months: Int) = prefs(ctx).edit {
        putInt("${item.name}_km", km.coerceIn(0, 100_000)).putInt("${item.name}_months", months.coerceIn(0, 60))
    }

    /** When it was last done, if ever: the odometer then (km) and the time. */
    fun lastDone(ctx: Context, item: Item): Pair<Double?, Long?> {
        val p = prefs(ctx)
        val km = if (p.contains("${item.name}_last_km")) p.getFloat("${item.name}_last_km", 0f).toDouble() else null
        val at = if (p.contains("${item.name}_last_at")) p.getLong("${item.name}_last_at", 0L) else null
        return km to at
    }

    /** Done today, at the odometer reading now. */
    fun markDone(ctx: Context, item: Item, now: Long = System.currentTimeMillis()) = prefs(ctx).edit {
        odometerKm(ctx)?.let { putFloat("${item.name}_last_km", it.toFloat()) } ?: remove("${item.name}_last_km")
        putLong("${item.name}_last_at", now)
    }

    fun status(ctx: Context, item: Item, now: Long = System.currentTimeMillis()): Status? {
        val (lastKm, lastAt) = lastDone(ctx, item)
        return status(odometerKm(ctx), lastKm, lastAt, intervalKm(ctx, item), intervalMonths(ctx, item), now)
    }

    /** Pure: how far and how long until it's due. Null if it's never been marked done (so there's nothing to count from). */
    fun status(odoKm: Double?, lastKm: Double?, lastAt: Long?, intervalKm: Int, months: Int, now: Long): Status? {
        if (lastAt == null) return null
        val kmLeft = if (odoKm != null && lastKm != null && intervalKm > 0) lastKm + intervalKm - odoKm else null
        val daysLeft = if (months > 0) ((lastAt + months * MONTH_MS - now) / DAY_MS).toInt() else null
        val health = when {
            (kmLeft != null && kmLeft < 0) || (daysLeft != null && daysLeft < 0) -> Health.BAD
            (kmLeft != null && kmLeft <= SOON_KM) || (daysLeft != null && daysLeft <= SOON_DAYS) -> Health.WATCH
            else -> Health.GOOD
        }
        return Status(kmLeft, daysLeft, health)
    }

    /** "Due in 1,240 km or 3 months", "Overdue by 200 km", in the app's units. */
    fun describe(s: Status, units: Units): String {
        fun dist(km: Double) = "%,d %s".format(kotlin.math.abs(units.distance(km * 1000)).toInt(), units.distanceLabel)
        fun time(days: Int): String {
            val d = kotlin.math.abs(days)
            return if (d >= 60) "${d / 30} months" else if (d == 1) "1 day" else "$d days"
        }
        if (s.overdue) {
            val parts = listOfNotNull(s.kmLeft?.takeIf { it < 0 }?.let { dist(it) }, s.daysLeft?.takeIf { it < 0 }?.let { time(it) })
            return "Overdue by " + parts.joinToString(" and ")
        }
        val parts = listOfNotNull(s.kmLeft?.let { dist(it) }, s.daysLeft?.let { time(it) })
        return if (parts.isEmpty()) "Set the odometer to count distance" else "Due in " + parts.joinToString(" or ")
    }

    @Synchronized
    fun clear(ctx: Context) {
        unsavedM = 0.0
        prefs(ctx).edit { clear() }
    }
}
