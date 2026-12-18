package io.github.byjoelsamuel.drivesanity

import io.github.byjoelsamuel.drivesanity.map.LatLon
import io.github.byjoelsamuel.drivesanity.nav.Arrow
import io.github.byjoelsamuel.drivesanity.nav.Route
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The Retro screen's road panel: a little monochrome LCD, [COLS] by [ROWS] dots, with your car as an arrow at the
 * bottom and the road running up from it. What the road is depends on what the app knows:
 *
 * - this app's own route, drawn to scale from where you are, the way you're facing;
 * - Google Maps' next turn, as a plain picture of that turn (Google doesn't share the road's shape);
 * - nothing, so just the road straight ahead with its centre marks sliding past as you move.
 */
object RetroRoad {
    const val COLS = 27
    const val ROWS = 24

    /** How far ahead the top of the panel reaches when following a route, in metres. */
    const val RANGE_M = 450f

    /** Metres per dot for the straight road, so the centre marks move at about your speed. */
    private const val AHEAD_M_PER_DOT = 4f

    /** The car arrow's tip. */
    const val CAR_X = COLS / 2
    const val CAR_Y = ROWS - 5

    sealed interface View {
        /** This app's route, as points in metres from the car: x to the right, y straight ahead. */
        data class Path(val points: List<Pair<Float, Float>>) : View

        /** A plain picture of the next turn, for directions that come with no map. */
        data class Turn(val arrow: Arrow) : View

        /** No directions. [travelledM] slides the centre marks. */
        data class Ahead(val travelledM: Double) : View
    }

    /** Picks what to show: Google's turn if it's navigating, else this app's route if there's one and a fix, else the road. */
    fun viewFor(s: Snapshot, route: Route?, googleArrow: Arrow?): View {
        if (googleArrow != null) return View.Turn(googleArrow)
        val at = s.position
        val heading = s.headingDeg
        val points = route?.points?.takeIf { it.size >= 2 }
        if (points != null && at != null && heading != null) return View.Path(points.map { local(at, heading, it) })
        return View.Ahead(s.tripM)
    }

    /** [p] in metres from [from], turned so [headingDeg] points straight up: x to the right, y ahead. */
    fun local(from: LatLon, headingDeg: Float, p: LatLon): Pair<Float, Float> {
        val east = ((p.lon - from.lon) * M_PER_DEG * cos(Math.toRadians(from.lat))).toFloat()
        val north = ((p.lat - from.lat) * M_PER_DEG).toFloat()
        val a = Math.toRadians(headingDeg.toDouble())
        val x = east * cos(a) - north * sin(a)
        val y = east * sin(a) + north * cos(a)
        return x.toFloat() to y.toFloat()
    }

    /** Which dots are lit, row by row. The car arrow is included. */
    fun dots(view: View): BooleanArray {
        val g = BooleanArray(COLS * ROWS)
        when (view) {
            is View.Path -> path(g, view.points)
            is View.Turn -> turn(g, view.arrow)
            is View.Ahead -> ahead(g, view.travelledM)
        }
        car(g)
        return g
    }

    private fun path(g: BooleanArray, pts: List<Pair<Float, Float>>) {
        val k = CAR_Y / RANGE_M
        fun px(p: Pair<Float, Float>) = CAR_X + p.first * k
        fun py(p: Pair<Float, Float>) = CAR_Y - p.second * k
        val reach = RANGE_M * 2

        /** Both ends well off the same side of the panel. */
        fun beyond(u: Float, v: Float) = (u > reach && v > reach) || (u < -reach && v < -reach)
        for (i in 0 until pts.size - 1) {
            val a = pts[i]
            val b = pts[i + 1]
            // Only bits of the route near enough to show; a long route has thousands of points.
            if (beyond(a.first, b.first) || beyond(a.second, b.second)) continue
            line(g, px(a), py(a), px(b), py(b), 2)
        }
    }

    private fun turn(g: BooleanArray, arrow: Arrow) {
        val x = CAR_X.toFloat()
        val bend = ROWS * 0.36f
        line(g, x, CAR_Y.toFloat(), x, bend, 2)
        when (arrow) {
            Arrow.STRAIGHT -> line(g, x, bend, x, 0f, 2)
            Arrow.LEFT -> line(g, x, bend, 0f, bend, 2)
            Arrow.RIGHT -> line(g, x, bend, COLS - 1f, bend, 2)
            Arrow.SLIGHT_LEFT -> line(g, x, bend, x - bend * 0.8f, 0f, 2)
            Arrow.SLIGHT_RIGHT -> line(g, x, bend, x + bend * 0.8f, 0f, 2)
            Arrow.UTURN -> {
                line(g, x, bend, x - 6, bend, 2)
                line(g, x - 6, bend, x - 6, CAR_Y.toFloat(), 2)
            }
            Arrow.ARRIVE -> { // a hollow box where you're going
                val top = (bend - 5).roundToInt()
                for (i in -3..3) {
                    set(g, CAR_X + i, top)
                    set(g, CAR_X + i, top + 6)
                }
                for (j in top..top + 6) {
                    set(g, CAR_X - 3, j)
                    set(g, CAR_X + 3, j)
                }
            }
        }
    }

    /** Two road edges running up, and centre marks that slide down as you drive. */
    private fun ahead(g: BooleanArray, travelledM: Double) {
        for (side in intArrayOf(-1, 1)) line(g, CAR_X + side * 5f, ROWS - 1f, CAR_X + side * 5f, 0f, 1)
        val pitch = 6
        val shift = ((travelledM / AHEAD_M_PER_DOT) % pitch).toInt()
        for (y in 0 until CAR_Y - 1) if ((y - shift + pitch * 100) % pitch < 3) set(g, CAR_X, y)
    }

    /** A chunky arrow pointing up, its tip at [CAR_X], [CAR_Y]. */
    private fun car(g: BooleanArray) {
        for ((dy, row) in CAR.withIndex()) {
            for ((dx, ch) in row.withIndex()) if (ch == '#') set(g, CAR_X - 3 + dx, CAR_Y + dy)
        }
    }

    /** A line [thick] dots wide from one point to the other; bits off the panel are dropped. */
    private fun line(g: BooleanArray, x0: Float, y0: Float, x1: Float, y1: Float, thick: Int) {
        val steps = max(1, max(abs(x1 - x0), abs(y1 - y0)).roundToInt())
        val lo = -(thick - 1) / 2
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val x = (x0 + (x1 - x0) * t).roundToInt()
            val y = (y0 + (y1 - y0) * t).roundToInt()
            for (a in lo until lo + thick) for (b in lo until lo + thick) set(g, x + a, y + b)
        }
    }

    private fun set(g: BooleanArray, x: Int, y: Int) {
        if (x in 0 until COLS && y in 0 until ROWS) g[y * COLS + x] = true
    }

    private const val M_PER_DEG = 111_320.0

    private val CAR = listOf(
        "...#...",
        "..###..",
        ".#####.",
        "#######",
        "..###..",
    )
}
