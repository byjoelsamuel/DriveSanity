package io.github.byjoelsamuel.drivesanity

import kotlin.math.roundToInt

/** One figure from the car, ready to draw: its name, its value as text, how full its bar is and whether it needs attention. */
class Reading(val name: String, val value: String, val frac: Float?, val level: Level) {
    enum class Level { NONE, OK, WATCH, BAD }

    /** The bar and, when something's wrong, the number too. */
    val light: Int
        get() = when (level) {
            Level.NONE -> Colors.DIM
            Level.OK -> Colors.LIGHT
            Level.WATCH -> Colors.SAND
            Level.BAD -> Colors.RED
        }

    val ink: Int
        get() = when (level) {
            Level.NONE -> Colors.DIM
            Level.OK -> Colors.FG
            else -> light
        }
}

/** The car's readings and when each one is a warning, the same on every gauge screen. */
object Readings {
    fun oil(s: Snapshot, u: Units): Reading {
        val v = s.oilC
        val cold = v != null && v < WarmUp.OIL_WARM_C
        return Reading(if (cold) "OIL COLD" else "OIL", temp(v, u), v?.let { (it - 40f) / 100f }, level(v, bad = v != null && v >= 130f, watch = cold))
    }

    fun coolant(s: Snapshot, u: Units): Reading {
        val v = s.coolantC
        val cold = v != null && v < WarmUp.COOLANT_WARM_C
        return Reading(if (cold) "WATER COLD" else "WATER", temp(v, u), v?.let { (it - 40f) / 80f }, level(v, bad = v != null && v > 105f, watch = cold))
    }

    fun intake(s: Snapshot, u: Units): Reading {
        val v = s.intakeC
        return Reading("INTAKE", temp(v, u), v?.let { (it - 10f) / 70f }, level(v, bad = v != null && v >= 70f, watch = v != null && v >= 55f))
    }

    fun fuel(s: Snapshot): Reading {
        val v = s.fuelPct
        return Reading("FUEL", v?.let { "${it.roundToInt()}%" } ?: "–", v?.div(100f), level(v, bad = v != null && v < 12.5f, watch = v != null && v < 25f))
    }

    fun battery(s: Snapshot): Reading {
        val v = s.volts
        val bad = v != null && (v < 11.8f || v > 15.2f)
        return Reading("BATTERY", v?.let { "%.1f V".format(it) } ?: "–", v?.let { (it - 11f) / 4.5f }, level(v, bad, watch = v != null && v < 12.2f))
    }

    /** The estimated fuel use: more bar means thirstier. */
    fun economy(s: Snapshot, u: Units): Reading {
        val frac = s.fuelLper100?.div(20f) ?: s.fuelLph?.div(6f)
        return Reading("ECONOMY", u.economyText(s.fuelLper100, s.fuelLph), frac, level(frac, bad = false, watch = false))
    }

    /** Everything the gauge screens can show, the most useful first. */
    fun all(s: Snapshot, u: Units) = listOf(oil(s, u), coolant(s, u), fuel(s), intake(s, u), battery(s))

    /**
     * The [n] readings to show where there isn't room for all of them. One that's wrong always gets a place, then the
     * ones listed first, and one the car doesn't report only if nothing else is left. They stay in the order given, so
     * a reading doesn't move about.
     */
    fun pick(from: List<Reading>, n: Int): List<Reading> {
        val rank = from.indices.sortedWith(
            compareBy({ -(if (from[it].level > Reading.Level.OK) from[it].level.ordinal else 0) }, { from[it].level == Reading.Level.NONE }, { it }),
        )
        val keep = rank.take(n).toSet()
        return from.filterIndexed { i, _ -> i in keep }
    }

    private fun level(v: Float?, bad: Boolean, watch: Boolean) = when {
        v == null -> Reading.Level.NONE
        bad -> Reading.Level.BAD
        watch -> Reading.Level.WATCH
        else -> Reading.Level.OK
    }

    fun temp(cel: Float?, u: Units): String =
        cel?.let { if (u == Units.MPH) "${(it * 9 / 5 + 32).roundToInt()}°F" else "${it.roundToInt()}°C" } ?: "–"
}
