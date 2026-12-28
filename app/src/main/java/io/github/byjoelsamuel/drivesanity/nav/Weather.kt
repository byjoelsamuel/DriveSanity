package io.github.byjoelsamuel.drivesanity.nav

import io.github.byjoelsamuel.drivesanity.map.LatLon
import java.util.Locale
import org.json.JSONObject

/**
 * The weather where the car is, for the Clock screen: now, today's high and low, and the next six hours.
 * From Open-Meteo, which needs no account or key. The position sent is rounded to two decimal places (about
 * 1 km), and it's asked for at most every half hour while the Clock screen is showing.
 */
object Weather {
    data class Hour(val hour: Int, val tempC: Float, val code: Int)

    data class Forecast(val tempC: Float, val code: Int, val highC: Float?, val lowC: Float?, val hours: List<Hour>, val fetchedMs: Long)

    @Volatile var current: Forecast? = null
        private set

    /** True when the last try failed (no internet, say) and nothing older is there to show. */
    @Volatile var failed = false
        private set

    @Volatile private var busy = false

    @Volatile private var triedMs = 0L

    private const val EVERY_MS = 30 * 60_000L
    private const val RETRY_MS = 10 * 60_000L

    fun url(at: LatLon): String = String.format(
        Locale.US,
        "%s?latitude=%.2f&longitude=%.2f" +
            "&current=temperature_2m,weather_code&hourly=temperature_2m,weather_code" +
            "&daily=temperature_2m_max,temperature_2m_min&forecast_days=2&timezone=auto",
        Services.url(Services.Kind.WEATHER), at.lat, at.lon,
    )

    /** Asks for the weather in the background if what's held is older than half an hour. Cheap to call every frame. */
    fun want(at: LatLon?, nowMs: Long = System.currentTimeMillis()) {
        if (at == null || busy) return
        val have = current
        if (have != null && nowMs - have.fetchedMs < EVERY_MS) return
        if (nowMs - triedMs < RETRY_MS) return
        busy = true
        triedMs = nowMs
        Thread {
            try {
                val f = parse(String(Http.get(url(at))), System.currentTimeMillis())
                if (f != null) current = f
                failed = f == null && current == null
            } catch (_: Exception) {
                failed = current == null
            } finally {
                busy = false
            }
        }.apply { isDaemon = true; name = "weather" }.start()
    }

    /** Open-Meteo's answer → a forecast; null if it isn't one. */
    fun parse(json: String, nowMs: Long): Forecast? = runCatching {
        val o = JSONObject(json)
        val now = o.getJSONObject("current")
        val nowTime = now.getString("time") // local time, "2026-12-01T14:15"
        val hourly = o.getJSONObject("hourly")
        val times = hourly.getJSONArray("time")
        val temps = hourly.getJSONArray("temperature_2m")
        val codes = hourly.getJSONArray("weather_code")
        val thisHour = nowTime.take(13) // "2026-12-01T14"
        var start = (0 until times.length()).indexOfFirst { times.getString(it).startsWith(thisHour) }
        if (start < 0) start = 0
        val hours = (start + 1..minOf(start + 6, times.length() - 1)).map {
            Hour(times.getString(it).substring(11, 13).toInt(), temps.getDouble(it).toFloat(), codes.getInt(it))
        }
        val daily = o.optJSONObject("daily")
        Forecast(
            tempC = now.getDouble("temperature_2m").toFloat(),
            code = now.getInt("weather_code"),
            highC = daily?.optJSONArray("temperature_2m_max")?.optDouble(0)?.takeIf { !it.isNaN() }?.toFloat(),
            lowC = daily?.optJSONArray("temperature_2m_min")?.optDouble(0)?.takeIf { !it.isNaN() }?.toFloat(),
            hours = hours,
            fetchedMs = nowMs,
        )
    }.getOrNull()

    /** The WMO weather code in a word or two. */
    fun words(code: Int): String = when (code) {
        0 -> "Clear"
        1 -> "Mostly clear"
        2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67 -> "Rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Showers"
        85, 86 -> "Snow showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "–"
    }

    /** Lets a test put a forecast in place. */
    internal fun setForTest(f: Forecast?) {
        current = f
        failed = false
    }
}
