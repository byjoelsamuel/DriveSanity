package io.github.byjoelsamuel.drivesanity.nav

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.IOException
import org.json.JSONObject

/**
 * The addresses of the free services the app uses. Their owners ask that an app can be moved to another server, or
 * stop asking, without everyone installing an update, so the app reads services.json from this repo once a day: a
 * changed address there is used from then on, and an empty one switches that service off.
 */
object Services {
    enum class Kind(val key: String, val address: String) {
        TILES("tiles", "https://tiles.openfreemap.org/planet"),
        SEARCH("search", "https://nominatim.openstreetmap.org/search"),
        ROUTE("route", "https://routing.openstreetmap.de/routed-car/route/v1/driving"),
        LIMITS("limits", "https://overpass-api.de/api/interpreter"),
        WEATHER("weather", "https://api.open-meteo.com/v1/forecast"),
        LYRICS("lyrics", "https://lrclib.net/api"),
    }

    /** Thrown instead of asking a service that has been switched off. */
    class Off : IOException("switched off for now")

    private const val LIST = "https://raw.githubusercontent.com/byjoelsamuel/DriveSanity/main/services.json"
    private const val DAY_MS = 24L * 3600 * 1000

    @Volatile private var prefs: SharedPreferences? = null

    @Volatile private var changed: Map<Kind, String> = emptyMap()

    @Volatile private var askedMs = 0L

    fun init(ctx: Context) {
        if (prefs != null) return
        val p = ctx.applicationContext.getSharedPreferences("services", Context.MODE_PRIVATE)
        prefs = p
        changed = parse(p.getString("list", null))
        askedMs = p.getLong("asked", 0L)
        refresh()
    }

    /** Where [kind] is now. Throws [Off] if it has been switched off. */
    fun url(kind: Kind): String {
        refresh()
        return (changed[kind] ?: kind.address).ifEmpty { throw Off() }
    }

    private fun refresh(nowMs: Long = System.currentTimeMillis()) {
        val p = prefs ?: return
        if (nowMs - askedMs in 0 until DAY_MS) return
        askedMs = nowMs
        Http.io.execute {
            runCatching {
                val json = String(Http.get(LIST))
                changed = parse(json)
                p.edit { putString("list", json).putLong("asked", nowMs) }
            }
        }
    }

    /** What a list says about each service. Anything missing, or that isn't an https address, is left as built in. */
    internal fun parse(json: String?): Map<Kind, String> {
        val o = json?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return emptyMap()
        return Kind.entries.mapNotNull { k ->
            val v = (o.opt(k.key) as? String)?.trim()?.removeSuffix("/") ?: return@mapNotNull null
            if (v.isEmpty() || v.startsWith("https://")) k to v else null
        }.toMap()
    }

    /** Lets a test put a list in place. */
    internal fun setForTest(json: String?) {
        changed = parse(json)
    }
}
