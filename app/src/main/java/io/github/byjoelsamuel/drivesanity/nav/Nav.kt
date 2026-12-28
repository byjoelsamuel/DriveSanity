package io.github.byjoelsamuel.drivesanity.nav

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.byjoelsamuel.drivesanity.map.Geo
import io.github.byjoelsamuel.drivesanity.map.LatLon
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Turn-by-turn, kept simple: search an address with Nominatim, get a driving route from the
 * FOSSGIS OSRM server (both free, OpenStreetMap-based), then follow along with GPS: which
 * manoeuvre is next, how far to it by road, what's left. Goes off the route by more than 60 m and it
 * asks for a new one. Everything here runs on the main thread except the network calls.
 */
object Nav {
    /** Further from the line than this is off the route. */
    const val OFF_ROUTE_M = 60.0

    /** This close to a turn it's being made, so the next one is shown. */
    private const val AT_TURN_M = 15.0
    private const val ARRIVED_M = 30.0
    private const val RETRY_MS = 30_000L
    private const val THEN_M = 300.0

    private val main = Handler(Looper.getMainLooper())

    var destination: Place? = null
        private set
    var route: Route? = null
        private set

    /** Index of the next manoeuvre in the route's steps. */
    var next = 0
        private set
    var toNextM = 0.0
        private set
    var remainingM = 0.0
        private set
    var remainingS = 0.0
        private set

    /** A short message instead of directions: "Finding a route…", "Arrived", an error. */
    var message: String? = null
        private set

    private var track: RouteTrack? = null
    private var alongM: Double? = null

    /** The last few searches, so asking for the same place again doesn't go back to the server. */
    private val searched = object : LinkedHashMap<String, List<Place>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Place>>?) = size > 30
    }

    private var offRoute = 0
    private var failures = 0
    private var lastRouteAt = 0L
    private var lastPos: LatLon? = null

    val active get() = destination != null

    /** When the current route was asked for, on the phone's own clock. */
    var startedMs = 0L
        private set

    /** The turn after the next one, when it follows so soon that it helps to know now. */
    val then: Step?
        get() {
            val steps = route?.steps ?: return null
            return steps.getOrNull(next + 1)?.takeIf { steps[next].distanceM < THEN_M }
        }

    /** Clock time you'll get there, e.g. "8:52 PM", from the time left on the route. */
    fun arrivalTime(): String = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
        .format(java.util.Date(System.currentTimeMillis() + (remainingS * 1000).toLong()))

    fun search(query: String, near: LatLon?, done: (Result<List<Place>>) -> Unit) {
        var ask = "?format=jsonv2&limit=6&q=" + URLEncoder.encode(query.trim(), "UTF-8")
        // Prefer results near the car, without excluding the rest.
        if (near != null) ask += "&viewbox=" + box(near)
        searched[ask]?.let { return done(Result.success(it)) }
        Http.io.execute {
            val r = runCatching { Osrm.parsePlaces(String(Http.get(Services.url(Services.Kind.SEARCH) + ask))) }
            main.post {
                r.onSuccess { if (it.isNotEmpty()) searched[ask] = it }
                done(r)
            }
        }
    }

    /** About 100 km around [near], from a position rounded to a tenth of a degree, which is all the search needs to know. */
    internal fun box(near: LatLon): String {
        val lat = (near.lat * 10).roundToInt() / 10.0
        val lon = (near.lon * 10).roundToInt() / 10.0
        return String.format(Locale.US, "%.1f,%.1f,%.1f,%.1f", lon - 0.5, lat + 0.5, lon + 0.5, lat - 0.5)
    }

    /** Starts a route and remembers the place, so it can be picked again. */
    fun go(ctx: Context, place: Place) {
        Places.used(ctx, place)
        start(place)
    }

    fun start(place: Place) {
        startedMs = SystemClock.elapsedRealtime()
        destination = place
        route = null
        failures = 0
        message = "Finding a route…"
        lastPos?.let { requestRoute(it) }
    }

    fun stop() {
        destination = null
        route = null
        message = null
    }

    private fun requestRoute(from: LatLon) {
        val dest = destination ?: return
        lastRouteAt = SystemClock.elapsedRealtime()
        offRoute = 0
        val ask = "/${from.lon},${from.lat};${dest.at.lon},${dest.at.lat}?overview=full&geometries=geojson&steps=true"
        Http.io.execute {
            val r = runCatching { Osrm.parseRoute(String(Http.get(Services.url(Services.Kind.ROUTE) + ask))) }
            main.post {
                if (destination !== dest) return@post // cancelled or changed meanwhile
                r.onSuccess(::take).onFailure {
                    failures++
                    message = noRoute(it)
                }
            }
        }
    }

    /** Why there's no route, for the screen. The server answers 400 when no road joins the two places. */
    internal fun noRoute(e: Throwable): String =
        if (e.message == "HTTP 400" || e is Osrm.NoRoute) "No road route to there" else "No route yet: ${Http.words(e)}"

    /** Follows [r] from here on. */
    internal fun take(r: Route) {
        route = r
        track = RouteTrack(r)
        alongM = null
        offRoute = 0
        failures = 0
        next = minOf(1, r.steps.size - 1) // step 0 is "head off" from where we are
        message = null
        lastPos?.let { follow(it) }
    }

    /** Called with every GPS fix. */
    fun onLocation(p: LatLon) {
        val first = lastPos == null
        lastPos = p
        // The first fix, or another go after a failure (no signal in a garage, say).
        val again = first || retryDue(failures, lastRouteAt, SystemClock.elapsedRealtime())
        if (destination != null && route == null && again) requestRoute(p)
        follow(p)
    }

    /** Whether to ask again after [failures] in a row: after 30 s, then twice as long each time, up to about 8 minutes. */
    internal fun retryDue(failures: Int, askedAtMs: Long, nowMs: Long) =
        failures > 0 && nowMs - askedAtMs > (RETRY_MS shl (failures - 1).coerceAtMost(4))

    private fun follow(p: LatLon) {
        val r = route ?: return
        val t = track ?: return
        if (r.steps.isEmpty()) return
        val spot = t.locate(p, alongM)
        val onRoute = spot.offM <= OFF_ROUTE_M
        if (onRoute) {
            alongM = spot.alongM
            while (next < r.steps.size - 1 && t.stepAt[next] - spot.alongM < AT_TURN_M) next++
            toNextM = (t.stepAt[next] - spot.alongM).coerceAtLeast(0.0)
            remainingM = (t.lengthM - spot.alongM).coerceAtLeast(0.0)
            // The rest of this stretch at the speed the route expects of it, then every stretch after it.
            val now = r.steps[maxOf(0, next - 1)]
            val rest = if (now.durationS > 0) toNextM / (now.distanceM / now.durationS).coerceAtLeast(3.0) else 0.0
            remainingS = rest + (next until r.steps.size).sumOf { r.steps[it].durationS }
        }
        val last = r.steps.size - 1
        if (next == last && Geo.distanceM(p, r.steps[last].at) < ARRIVED_M) {
            route = null
            destination = null
            message = "Arrived"
            main.postDelayed({ if (destination == null) message = null }, 10_000)
            return
        }

        offRoute = if (onRoute) 0 else offRoute + 1
        if (offRoute >= 3 && SystemClock.elapsedRealtime() - lastRouteAt > (RETRY_MS shl failures.coerceAtMost(4))) {
            message = "Rerouting…"
            requestRoute(p)
        }
    }
}
