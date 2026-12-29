package io.github.byjoelsamuel.drivesanity.nav

import android.content.Context
import android.os.SystemClock
import io.github.byjoelsamuel.drivesanity.Units
import io.github.byjoelsamuel.drivesanity.map.Geo
import io.github.byjoelsamuel.drivesanity.map.LatLon
import java.io.File
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import org.json.JSONObject

/** A posted limit, in the units the sign uses. */
data class Limit(val value: Int, val mph: Boolean) {
    fun inMph() = if (mph) value else (value / 1.609344 / 5).roundToInt() * 5
    fun inKmh() = if (!mph) value else (value * 1.609344 / 5).roundToInt() * 5
}

/** A stretch of road with a mapped limit. */
data class Road(val limit: Limit, val points: List<LatLon>)

/**
 * The speed limit of the road you're on, from OpenStreetMap's maxspeed tags via the public Overpass server. That server
 * is shared by everyone, so roads are asked for one square of about 3 km at a time and kept on the phone for a month:
 * the usual drives need nothing from it. Many roads have no maxspeed in OpenStreetMap, so it's often blank.
 */
object SpeedLimit {
    /** The posted limit in [units], when it's known. */
    fun shown(units: Units): Int? = current?.let { if (units == Units.MPH) it.inMph() else it.inKmh() }

    /** More than 5 mph (8 km/h) over the posted limit, when one is known. */
    fun over(mps: Float?, units: Units): Boolean {
        val limit = shown(units) ?: return false
        return mps != null && units.speed(mps) > limit + if (units == Units.MPH) 5 else 8
    }

    private const val LAT_STEP = 0.03
    private const val LON_STEP = 0.04

    /** Roads just outside a square count too, so one along its edge is found from either side. */
    private const val EDGE = 0.0005
    private const val MONTH_MS = 30L * 24 * 3600 * 1000
    private const val HELD = 4

    /** One square of the map: how many steps north and east of 0°, 0° it is. */
    data class Square(val north: Int, val east: Int) {
        val file get() = "$north,$east.txt"

        /** South, west, north, east, as Overpass wants them. */
        val box get() = String.format(
            Locale.US, "%.4f,%.4f,%.4f,%.4f",
            north * LAT_STEP - EDGE, east * LON_STEP - EDGE, (north + 1) * LAT_STEP + EDGE, (east + 1) * LON_STEP + EDGE,
        )
    }

    /** The limit here, or null when it isn't known. */
    @Volatile var current: Limit? = null
        internal set

    private var dir: File? = null

    /** The squares in memory, newest last. Replaced whole, since the fetch runs on another thread. */
    @Volatile private var held: List<Pair<Square, List<Road>>> = emptyList()

    @Volatile private var busy = false

    @Volatile private var failures = 0

    @Volatile private var askedMs = 0L
    private var lastMatch: LatLon? = null

    fun init(ctx: Context) {
        if (dir == null) dir = File(ctx.cacheDir, "limits")
    }

    internal fun squareAt(p: LatLon) = Square(floor(p.lat / LAT_STEP).toInt(), floor(p.lon / LON_STEP).toInt())

    fun onLocation(p: LatLon, headingDeg: Float?) {
        val here = squareAt(p)
        val roads = held
        val due = failures == 0 || Nav.retryDue(failures, askedMs, SystemClock.elapsedRealtime())
        if (due && !busy && roads.none { it.first == here }) load(here)

        val hit = match(roads.flatMap { it.second }, p, headingDeg)
        if (hit != null) {
            current = hit
            lastMatch = p
        } else if (lastMatch?.let { Geo.distanceM(it, p) > 80.0 } != false) {
            // Off every mapped road for a while (or never on one): don't show a stale limit.
            current = null
        }
    }

    private fun load(square: Square) {
        busy = true
        askedMs = SystemClock.elapsedRealtime()
        Http.io.execute {
            try {
                val roads = saved(square) ?: fetch(square)
                held = (held.filter { it.first != square } + (square to roads)).takeLast(HELD)
                failures = 0
            } catch (_: Exception) {
                failures++ // keep what we had, and wait longer each time before asking again
            } finally {
                busy = false
            }
        }
    }

    private fun saved(square: Square): List<Road>? {
        val f = File(dir ?: return null, square.file)
        if (!f.exists() || System.currentTimeMillis() - f.lastModified() > MONTH_MS) return null
        return runCatching { decode(f.readText()) }.getOrNull()
    }

    private fun fetch(square: Square): List<Road> {
        val q = "[out:json][timeout:20];way[highway][maxspeed](${square.box});out tags geom;"
        val roads = parseRoads(String(Http.post(Services.url(Services.Kind.LIMITS), "data=" + URLEncoder.encode(q, "UTF-8"))))
        // A full disk only means asking again next time.
        runCatching {
            val d = dir ?: return@runCatching
            d.mkdirs()
            d.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > MONTH_MS }?.forEach { it.delete() }
            File(d, square.file).writeText(encode(roads))
        }
        return roads
    }

    /** Roads as text, one to a line: the limit, its unit, then the points. */
    internal fun encode(roads: List<Road>): String = roads.joinToString("\n") { r ->
        "${r.limit.value} ${if (r.limit.mph) "mph" else "kmh"} " + r.points.joinToString(" ") { "${it.lat},${it.lon}" }
    }

    internal fun decode(text: String): List<Road> = text.lineSequence().filter { it.isNotBlank() }.map { line ->
        val w = line.split(' ')
        Road(Limit(w[0].toInt(), w[1] == "mph"), w.drop(2).map { p -> p.split(',').let { LatLon(it[0].toDouble(), it[1].toDouble()) } })
    }.toList()

    fun parseRoads(json: String): List<Road> {
        val els = JSONObject(json).optJSONArray("elements") ?: return emptyList()
        return (0 until els.length()).mapNotNull { i ->
            val e = els.getJSONObject(i)
            val limit = e.optJSONObject("tags")?.optString("maxspeed")?.let(::parseMaxspeed) ?: return@mapNotNull null
            val geom = e.optJSONArray("geometry") ?: return@mapNotNull null
            val pts = (0 until geom.length()).map { geom.getJSONObject(it).let { g -> LatLon(g.getDouble("lat"), g.getDouble("lon")) } }
            if (pts.size < 2) null else Road(limit, pts)
        }
    }

    /**
     * The limit of the road the car is on: the nearest segment within 20 m, and, when the
     * heading is known, one running the same way (either direction, within 35°), so a side
     * street at a junction doesn't win.
     */
    fun match(roads: List<Road>, p: LatLon, headingDeg: Float?): Limit? {
        var best: Limit? = null
        var bestD = 20.0
        for (road in roads) {
            for (i in 0 until road.points.size - 1) {
                val a = road.points[i]
                val b = road.points[i + 1]
                val d = Geo.distanceToSegmentM(p, a, b)
                if (d >= bestD) continue
                if (headingDeg != null) {
                    val diff = abs(((Geo.bearingDeg(a, b) - headingDeg) % 180 + 180) % 180)
                    if (minOf(diff, 180 - diff) > 35) continue
                }
                best = road.limit
                bestD = d
            }
        }
        return best
    }

    /** "35 mph" → 35 mph, "50" → 50 km/h; "none", "signals", "RU:urban" → null. */
    fun parseMaxspeed(tag: String): Limit? {
        val m = Regex("""^\s*(\d{1,3})\s*(mph|km/h|kmh)?\s*$""", RegexOption.IGNORE_CASE).find(tag) ?: return null
        return Limit(m.groupValues[1].toInt(), m.groupValues[2].equals("mph", ignoreCase = true))
    }
}
