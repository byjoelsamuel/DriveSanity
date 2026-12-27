package io.github.byjoelsamuel.drivesanity.nav

import android.content.Context
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.map.LatLon
import org.json.JSONArray
import org.json.JSONObject

/** Home, Work and the last few destinations, kept on the phone so the car can start a route without any typing. */
object Places {
    const val HOME = "Home"
    const val WORK = "Work"
    private const val KEEP = 8

    data class Saved(val home: Place? = null, val work: Place? = null, val recent: List<Place> = emptyList())

    fun all(ctx: Context): Saved = decode(Prefs.places(ctx))

    fun setHome(ctx: Context, p: Place?) = save(ctx, all(ctx).copy(home = p?.copy(name = HOME)))

    fun setWork(ctx: Context, p: Place?) = save(ctx, all(ctx).copy(work = p?.copy(name = WORK)))

    /** Puts [p] at the top of the recent ones. Home and Work have their own buttons, so they aren't listed twice. */
    fun used(ctx: Context, p: Place) {
        val s = all(ctx)
        if (p == s.home || p == s.work) return
        save(ctx, s.copy(recent = (listOf(p) + s.recent.filter { it.at != p.at && it.name != p.name }).take(KEEP)))
    }

    fun clearRecent(ctx: Context) = save(ctx, all(ctx).copy(recent = emptyList()))

    fun isOwnWord(name: String) = name.equals(HOME, ignoreCase = true) || name.equals(WORK, ignoreCase = true)

    /** The saved place called [name], if there is one. */
    fun named(ctx: Context, name: String): Place? {
        val s = all(ctx)
        return when {
            name.equals(HOME, ignoreCase = true) -> s.home
            name.equals(WORK, ignoreCase = true) -> s.work
            else -> s.recent.firstOrNull { it.name.equals(name, ignoreCase = true) }
        }
    }

    private fun save(ctx: Context, s: Saved) = Prefs.setPlaces(ctx, encode(s))

    internal fun encode(s: Saved): String = JSONObject().apply {
        fun one(p: Place) = JSONObject().put("name", p.name).put("lat", p.at.lat).put("lon", p.at.lon)
        s.home?.let { put("home", one(it)) }
        s.work?.let { put("work", one(it)) }
        put("recent", JSONArray().apply { s.recent.forEach { put(one(it)) } })
    }.toString()

    internal fun decode(json: String?): Saved = runCatching {
        fun one(o: JSONObject) = Place(o.getString("name"), LatLon(o.getDouble("lat"), o.getDouble("lon")))
        val o = JSONObject(json!!)
        val recent = o.optJSONArray("recent") ?: JSONArray()
        Saved(o.optJSONObject("home")?.let(::one), o.optJSONObject("work")?.let(::one), (0 until recent.length()).map { one(recent.getJSONObject(it)) })
    }.getOrDefault(Saved())
}
