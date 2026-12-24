package io.github.byjoelsamuel.drivesanity.nav

import android.content.Context
import android.os.SystemClock
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.map.Geo
import io.github.byjoelsamuel.drivesanity.map.LatLon
import kotlin.math.abs

/**
 * Carries on with Google Maps' route when this app is opened. Android Auto runs one navigation app at a time, so opening
 * DriveSanity in the car ends Google's route; its last notification said where it was going, so the app looks that place
 * up and makes its own route there. Google's notification has the name of the place, not its position, so a result only
 * counts if it's about as far away as Google said was left to drive.
 */
object GoogleHandoff {
    /** How long after Google's route ends it's still taken as "the one I was just on". */
    private const val JUST_ENDED_MS = 90_000L

    /** Closer than this, the drive was over. */
    private const val ARRIVED_M = 300.0

    private var waiting: Wait? = null
    private var takenMs = 0L

    private class Wait(val ctx: Context, val info: GoogleNav.Info, val tell: (String) -> Unit)

    /** Called when the app comes up, on the phone or in the car. [tell] shows a short message there. */
    fun opened(context: Context, near: LatLon?, tell: (String) -> Unit) {
        val ctx = context.applicationContext
        GoogleNav.enabled = Prefs.googleRoute(ctx)
        val now = SystemClock.elapsedRealtime()
        val info = due(now) ?: return
        takenMs = GoogleNav.startedMs
        val name = info.destination
        if (name == null) {
            tell("Google Maps didn't say where it's going. Share the place to DriveSanity instead")
            return
        }
        // Home and Work are the person's own; Google only gives the word.
        val saved = Places.named(ctx, name)
        when {
            saved != null -> begin(ctx, saved, tell)
            Places.isOwnWord(name) -> tell("Save $name in DriveSanity's map to carry on there")
            near == null -> waiting = Wait(ctx, info, tell)
            else -> lookUp(ctx, info, near, tell)
        }
    }

    /** The first GPS fix, if a route is waiting for one. */
    fun onLocation(p: LatLon) {
        val w = waiting ?: return
        waiting = null
        if (SystemClock.elapsedRealtime() - GoogleNav.lastSeenMs > JUST_ENDED_MS || Nav.active) return
        lookUp(w.ctx, w.info, p, w.tell)
    }

    /** Google's route, if there's one to carry on with: still going or only just ended, not taken over already, and newer than any route here. */
    internal fun due(nowMs: Long): GoogleNav.Info? {
        val i = GoogleNav.last ?: return null
        val started = GoogleNav.startedMs
        return i.takeIf {
            GoogleNav.enabled && nowMs - GoogleNav.lastSeenMs <= JUST_ENDED_MS && started != takenMs &&
                !(Nav.active && Nav.startedMs >= started) && i.arrow != Arrow.ARRIVE && (i.metresLeft ?: Double.MAX_VALUE) > ARRIVED_M
        }
    }

    private fun lookUp(ctx: Context, info: GoogleNav.Info, near: LatLon, tell: (String) -> Unit) {
        val name = info.destination ?: return
        val asked = GoogleNav.startedMs
        Nav.search(name, near) { r ->
            if (GoogleNav.startedMs != asked || (Nav.active && Nav.startedMs >= asked)) return@search // moved on meanwhile
            val place = r.getOrNull()?.let { pick(it, near, info.metresLeft) }
            when {
                place != null -> begin(ctx, place.copy(name = name), tell)
                r.isFailure -> {
                    takenMs = 0L // no signal, most likely; opening the app again tries again
                    tell("Couldn't look up $name: no connection?")
                }
                else -> tell("Couldn't be sure where $name is. Share it to DriveSanity from Google Maps")
            }
        }
    }

    private fun begin(ctx: Context, place: Place, tell: (String) -> Unit) {
        Nav.go(ctx, place)
        tell("From Google Maps: ${place.name.substringBefore(',')}")
    }

    /**
     * The search result Google most likely meant. A road is never shorter than the straight line and rarely more than
     * two and a half times as long, so with [leftM] to drive, anything outside that is somewhere else with the same
     * name. Without a distance to check against, only a single result is trusted.
     */
    internal fun pick(places: List<Place>, from: LatLon, leftM: Double?): Place? {
        if (leftM == null) return places.singleOrNull()
        return places.filter { Geo.distanceM(from, it.at) in (leftM / 2.5 - SLACK_M)..(leftM * 1.05 + SLACK_M) }
            .minByOrNull { abs(Geo.distanceM(from, it.at) * USUAL_DETOUR - leftM) }
    }

    /** Forgets what was taken over (for tests). */
    internal fun reset() {
        waiting = null
        takenMs = 0L
    }

    private const val SLACK_M = 300.0
    private const val USUAL_DETOUR = 1.3
}
