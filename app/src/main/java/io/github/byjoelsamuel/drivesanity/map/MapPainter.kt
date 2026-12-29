package io.github.byjoelsamuel.drivesanity.map

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import io.github.byjoelsamuel.drivesanity.Colors
import io.github.byjoelsamuel.drivesanity.Snapshot
import io.github.byjoelsamuel.drivesanity.Units
import io.github.byjoelsamuel.drivesanity.nav.Arrow
import io.github.byjoelsamuel.drivesanity.nav.GoogleNav
import io.github.byjoelsamuel.drivesanity.nav.Nav
import io.github.byjoelsamuel.drivesanity.nav.Route
import io.github.byjoelsamuel.drivesanity.nav.SpeedLimit
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The map panel: OpenStreetMap tiles turned with the car (heading up), the route, the car
 * arrow, the next turn on top and the speed limit in the corner.
 */
class MapPainter(private val labels: Typeface, private val numbers: Typeface) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val layer = TileLayer(labels)
    private val glide = Glide()

    private var cachedRoute: Route? = null
    private var cachedZoom = -1
    private var routeWorld = DoubleArray(0)

    /** Light colours, for daylight. Android Auto tells its map apps when to change, and this follows it. */
    var day = false
        set(on) {
            field = on
            layer.day = on
        }

    /** What's under the map until its tiles arrive. */
    val ground get() = if (day) TileArt.DAY_LAND else Colors.BG

    private val fadePaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }

    /** The map, with its edges fading into whatever is behind it. The speed limit sign stays crisp on top. */
    fun draw(
        c: Canvas,
        r: RectF,
        s: Snapshot,
        units: Units,
        fadeLeft: Boolean = true,
        fadeTop: Boolean = true,
        fadeRight: Boolean = true,
        fadeBottom: Boolean = true,
        limitSign: Boolean = true,
        credit: Boolean = true,
        carAt: Float = 0.66f,
        camera: MapCamera = MapCamera.phone,
        /** What will be drawn over the map, so no name is left half hidden. */
        covered: List<RectF> = emptyList(),
        fit: RectF = RectF(r.left + r.width() * 0.1f, r.top + r.height() * 0.14f, r.right - r.width() * 0.1f, r.bottom - r.height() * 0.1f),
    ) {
        val saved = c.saveLayer(r, null)
        val pos = s.position
        if (pos == null) {
            label(min(r.height() * 0.07f, r.width() * 0.06f), if (day) TileArt.DAY_ROAD_NAME else Colors.DIM, Paint.Align.CENTER)
            c.drawText("Waiting for GPS…", r.centerX(), r.centerY(), text)
        } else {
            drawWorld(c, r, s, pos, carAt, camera, fit, covered)
        }
        fadeEdges(c, r, fadeLeft, fadeTop, fadeRight, fadeBottom)
        c.restoreToCount(saved)
        if (pos != null && limitSign) drawLimit(c, r, units)
        if (credit) {
            val inset = min(r.width(), r.height()) * 0.05f
            drawCredit(c, r.left + inset, r.bottom - inset * 0.6f, r, Paint.Align.LEFT)
        }
    }

    /** Whoever made the map is credited wherever it shows. */
    fun drawCredit(c: Canvas, x: Float, y: Float, r: RectF, align: Paint.Align) {
        label(min(r.height() * 0.035f, r.width() * 0.03f), if (day) TileArt.DAY_ROAD_NAME else Colors.DIM, align)
        c.drawText(Tiles.attribution, x, y, text)
    }

    /** [carAt]: how far down the car sits, as a share of the height; the road ahead fills the rest. */
    private fun drawWorld(c: Canvas, r: RectF, s: Snapshot, pos: LatLon, carAt: Float, camera: MapCamera, fit: RectF, covered: List<RectF>) {
        val (at, heading) = glide.next(pos, s.headingDeg ?: 0f, SystemClock.elapsedRealtime())
        val k = (min(r.width(), r.height()) / 320f).coerceIn(1.1f, 3f)
        val route = Nav.route
        if (camera.overview && route != null) {
            // North up, with the car and all of the route inside [fit].
            val v = overview(corners(route) + at, fit.width() / k, fit.height() / k)
            drawTiles(c, r, MapFrame(v.zoom, v.x, v.y, fit.centerX(), fit.centerY(), k, 0f), route, covered)
            val x = fit.centerX() + ((Geo.worldX(at.lon, v.zoom) - v.x) * k).toFloat()
            val y = fit.centerY() + ((Geo.worldY(at.lat, v.zoom) - v.y) * k).toFloat()
            c.save()
            c.rotate(heading, x, y)
            drawCar(c, x, y, 9f * k)
            c.restore()
            return
        }
        val zoom = camera.zoom((s.speedMps ?: 0f) * 3.6f)
        val carX = r.centerX()
        val carY = r.top + r.height() * carAt
        drawTiles(c, r, MapFrame(zoom, Geo.worldX(at.lon, zoom), Geo.worldY(at.lat, zoom), carX, carY, k, heading), route, covered)
        drawCar(c, carX, carY, 11f * k)
    }

    private var corners: Pair<Route, List<LatLon>>? = null

    /** Two opposite corners of the box round [route], worked out once. */
    private fun corners(route: Route): List<LatLon> {
        corners?.let { (r, c) -> if (r === route) return c }
        val lats = route.points.map { it.lat }
        val lons = route.points.map { it.lon }
        val c = if (route.points.isEmpty()) emptyList() else listOf(LatLon(lats.min(), lons.min()), LatLon(lats.max(), lons.max()))
        corners = route to c
        return c
    }

    /** The tiles, the route and the destination. */
    private fun drawTiles(c: Canvas, r: RectF, view: MapFrame, route: Route?, covered: List<RectF>) {
        layer.tiles(c, r, view)
        c.save()
        c.rotate(-view.heading, view.sx, view.sy)
        val reach = hypot(r.width(), r.height())
        route?.let { drawRoute(c, it, view.zoom, view.wx, view.wy, view.sx, view.sy, view.k, reach) }
        c.restore()
        val clear = 26f * view.k
        layer.names(c, r, view, min(r.width(), r.height()) * 0.036f, covered + RectF(view.sx - clear, view.sy - clear, view.sx + clear, view.sy + clear) + RectF(r.left, r.bottom - r.height() * 0.09f, r.right, r.bottom))
        // The pin stands upright however the map is turned.
        val end = Nav.destination?.at ?: return
        val dx = ((Geo.worldX(end.lon, view.zoom) - view.wx) * view.k).toFloat()
        val dy = ((Geo.worldY(end.lat, view.zoom) - view.wy) * view.k).toFloat()
        val a = Math.toRadians(-view.heading.toDouble())
        val px = view.sx + (dx * cos(a) - dy * sin(a)).toFloat()
        val py = view.sy + (dx * sin(a) + dy * cos(a)).toFloat()
        if (r.contains(px, py)) drawPin(c, px, py, 9f * view.k)
    }

    private fun drawPin(c: Canvas, x: Float, y: Float, size: Float) {
        path.reset()
        path.moveTo(x, y)
        path.quadTo(x - size, y - size * 1.1f, x - size * 0.8f, y - size * 1.7f)
        path.arcTo(RectF(x - size * 0.85f, y - size * 2.6f, x + size * 0.85f, y - size * 0.9f), 180f, 180f)
        path.quadTo(x + size, y - size * 1.1f, x, y)
        path.close()
        fill.color = Colors.SAND
        c.drawPath(path, fill)
        stroke.color = Colors.BG
        stroke.strokeWidth = size * 0.18f
        c.drawPath(path, stroke)
        fill.color = Colors.BG
        c.drawCircle(x, y - size * 1.75f, size * 0.3f, fill)
    }

    /** Rubs out the outer fifth of each edge, fading in, so the map has no border. */
    private fun fadeEdges(c: Canvas, r: RectF, left: Boolean = true, top: Boolean = true, right: Boolean = true, bottom: Boolean = true) {
        val f = min(r.width(), r.height()) * 0.2f
        fun edge(x0: Float, y0: Float, x1: Float, y1: Float, area: RectF) {
            fadePaint.shader = LinearGradient(x0, y0, x1, y1, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            c.drawRect(area, fadePaint)
        }
        // The rubbed-out strips reach 2 px past the edges, so no hairline of tile is left on them.
        if (left) edge(r.left, 0f, r.left + f, 0f, RectF(r.left - 2, r.top - 2, r.left + f, r.bottom + 2))
        if (right) edge(r.right, 0f, r.right - f, 0f, RectF(r.right - f, r.top - 2, r.right + 2, r.bottom + 2))
        if (top) edge(0f, r.top, 0f, r.top + f, RectF(r.left - 2, r.top - 2, r.right + 2, r.top + f))
        if (bottom) edge(0f, r.bottom, 0f, r.bottom - f, RectF(r.left - 2, r.bottom - f, r.right + 2, r.bottom + 2))
    }

    private fun drawRoute(c: Canvas, route: Route, zoom: Int, wx: Double, wy: Double, cx: Float, cy: Float, k: Float, reach: Float) {
        if (route !== cachedRoute || zoom != cachedZoom) {
            routeWorld = thinned(route.points, zoom)
            cachedRoute = route
            cachedZoom = zoom
        }
        // Only the stretches near the screen: a route across a country has tens of thousands of points.
        path.reset()
        var px = 0f
        var py = 0f
        var drawing = false
        for (i in 0 until routeWorld.size / 2) {
            val x = cx + ((routeWorld[i * 2] - wx) * k).toFloat()
            val y = cy + ((routeWorld[i * 2 + 1] - wy) * k).toFloat()
            if (i > 0) {
                val near = min(px, x) < cx + reach && max(px, x) > cx - reach && min(py, y) < cy + reach && max(py, y) > cy - reach
                if (near && !drawing) path.moveTo(px, py)
                if (near) path.lineTo(x, y)
                drawing = near
            }
            px = x
            py = y
        }
        stroke.color = if (day) Color.WHITE else Colors.BG
        stroke.strokeWidth = 9f * k
        c.drawPath(path, stroke)
        stroke.color = if (day) TileArt.DAY_ROUTE else Colors.ACCENT
        stroke.strokeWidth = 6f * k
        c.drawPath(path, stroke)
    }

    /** The route in map pixels at [zoom], x, y, x, y…, without points closer together than anyone could see. */
    internal fun thinned(points: List<LatLon>, zoom: Int): DoubleArray {
        val out = DoubleArray(points.size * 2)
        var n = 0
        points.forEachIndexed { i, p ->
            val x = Geo.worldX(p.lon, zoom)
            val y = Geo.worldY(p.lat, zoom)
            if (n == 0 || i == points.size - 1 || hypot(x - out[n - 2], y - out[n - 1]) >= 1.5) {
                out[n++] = x
                out[n++] = y
            }
        }
        return out.copyOf(n)
    }

    private fun drawCar(c: Canvas, x: Float, y: Float, size: Float) {
        path.reset()
        path.moveTo(x, y - size)
        path.lineTo(x + size * 0.75f, y + size * 0.8f)
        path.lineTo(x, y + size * 0.4f)
        path.lineTo(x - size * 0.75f, y + size * 0.8f)
        path.close()
        fill.color = if (day) Colors.BG else Colors.FG
        c.drawPath(path, fill)
        stroke.color = if (day) Color.WHITE else Colors.BG
        stroke.strokeWidth = size * 0.18f
        c.drawPath(path, stroke)
    }

    /**
     * The next turn in a box of its own: the arrow, the distance, the instruction with the street name, and what's left
     * of the trip; the turn after it too when they're close together. While Google Maps is navigating these are its
     * words, since it knows the traffic. Or a short message ("Finding a route…").
     */
    fun drawDirections(c: Canvas, b: RectF, units: Units, alpha: Int = 255) {
        val google = GoogleNav.current()
        val route = Nav.route?.takeIf { it.steps.isNotEmpty() }
        val msg = Nav.message
        if (google == null && route == null && msg == null) return
        val h = b.height()
        fill.color = (Colors.BOX and 0x00FFFFFF) or (alpha shl 24)
        c.drawRoundRect(b, h * 0.16f, h * 0.16f, fill)
        if (google != null) {
            turnBox(c, b, google.arrow, google.toTurn ?: "", google.instruction, google.trip.replace("ETA ", ""), null, "Google Maps")
            return
        }
        if (route == null) {
            value(h * 0.36f, Colors.FG, Paint.Align.LEFT)
            val line = TextUtils.ellipsize(msg ?: "", text, b.width() - h * 0.6f, TextUtils.TruncateAt.END)
            c.drawText(line, 0, line.length, b.left + h * 0.3f, b.centerY() + h * 0.12f, text)
            return
        }
        val step = route.steps[Nav.next]
        val trip = "${distance(Nav.remainingM, units)} · ${(Nav.remainingS / 60).roundToInt()} min · ${Nav.arrivalTime()}"
        turnBox(c, b, step.arrow, distance(Nav.toNextM, units), step.text, trip, Nav.then?.arrow, if (Nav.then == null) "" else "then")
    }

    /** The next turn on a single line, for a strip or a narrow pane: the arrow, the distance and as much of the instruction as fits. */
    fun drawTurnLine(c: Canvas, b: RectF, units: Units) {
        val google = GoogleNav.current()
        val step = Nav.route?.steps?.getOrNull(Nav.next)
        val (arrow, far, what) = when {
            google != null -> Triple(google.arrow, google.toTurn ?: "", google.instruction)
            step != null -> Triple(step.arrow, distance(Nav.toNextM, units), step.text)
            else -> Triple(null, "", Nav.message ?: return)
        }
        val h = b.height()
        fill.color = Colors.BOX
        c.drawRoundRect(b, h * 0.2f, h * 0.2f, fill)
        var x = b.left + h * 0.25f
        if (arrow != null) {
            drawArrow(c, arrow, x + h * 0.32f, b.centerY(), h * 0.64f)
            x += h * 0.85f
        }
        if (far.isNotEmpty()) {
            value(min(h * 0.46f, b.width() * 0.08f), Colors.FG, Paint.Align.LEFT)
            c.drawText(far, x, b.centerY() + text.textSize * 0.35f, text)
            x += text.measureText(far) + h * 0.28f
        }
        label(min(h * 0.34f, b.width() * 0.055f), if (arrow == null) Colors.FG else Colors.DIM, Paint.Align.LEFT)
        val fitted = TextUtils.ellipsize(what, text, b.right - h * 0.25f - x, TextUtils.TruncateAt.END)
        c.drawText(fitted, 0, fitted.length, x, b.centerY() + text.textSize * 0.35f, text)
    }

    /** The arrow and distance on top, then the whole instruction over two lines if it needs them, then what's left. [corner]: a few small words at the top right. */
    private fun turnBox(c: Canvas, b: RectF, arrow: Arrow, far: String, what: String, trip: String, then: Arrow?, corner: String) {
        val u = min(b.height(), b.width() * 0.5f)
        val pad = u * 0.08f
        val left = b.left + pad * 1.2f
        val right = b.right - pad * 1.2f
        val icon = u * 0.32f
        drawArrow(c, arrow, left + icon / 2, b.top + pad + icon / 2, icon)
        val row = b.top + pad + icon * 0.82f
        value(u * 0.28f, Colors.FG, Paint.Align.LEFT)
        c.drawText(far, left + icon + pad, row, text)
        val farEnd = left + icon + pad * 2 + text.measureText(far)

        label(u * 0.11f, Colors.DIM, Paint.Align.RIGHT)
        val small = if (then == null) 0f else u * 0.26f
        // "Google Maps", or "Google" where that's all there's room for.
        listOf(corner, corner.substringBefore(' ')).firstOrNull { farEnd + small + text.measureText(it) < right }?.let {
            c.drawText(it, right - small, row, text)
            if (then != null) drawArrow(c, then, right - u * 0.1f, row - u * 0.07f, u * 0.22f)
        }

        label(u * 0.15f, Colors.FG, Paint.Align.LEFT)
        val lines = StaticLayout.Builder.obtain(what, 0, what.length, text, (right - left).toInt()).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build()
        c.save()
        c.translate(left, b.top + pad + icon + u * 0.02f)
        lines.draw(c)
        c.restore()
        label(u * 0.115f, Colors.DIM, Paint.Align.LEFT)
        val fitted = TextUtils.ellipsize(trip, text, right - left, TextUtils.TruncateAt.END)
        c.drawText(fitted, 0, fitted.length, left, b.bottom - pad * 0.9f, text)
    }

    private fun drawArrow(c: Canvas, a: Arrow, cx: Float, cy: Float, size: Float) {
        val s = size * 0.4f
        stroke.color = Colors.FG
        stroke.strokeWidth = size * 0.12f
        path.reset()
        when (a) {
            Arrow.ARRIVE -> {
                fill.color = Colors.FG
                c.drawCircle(cx, cy - s * 0.2f, s * 0.5f, fill)
                c.drawLine(cx, cy + s * 0.3f, cx, cy + s, stroke)
                return
            }
            Arrow.STRAIGHT -> {
                path.moveTo(cx, cy + s); path.lineTo(cx, cy - s)
                head(cx, cy - s, 0f, -1f, s)
            }
            Arrow.LEFT, Arrow.RIGHT -> {
                val d = if (a == Arrow.LEFT) -1f else 1f
                path.moveTo(cx - d * s * 0.4f, cy + s); path.lineTo(cx - d * s * 0.4f, cy - s * 0.2f); path.lineTo(cx + d * s, cy - s * 0.2f)
                head(cx + d * s, cy - s * 0.2f, d, 0f, s)
            }
            Arrow.SLIGHT_LEFT, Arrow.SLIGHT_RIGHT -> {
                val d = if (a == Arrow.SLIGHT_LEFT) -1f else 1f
                path.moveTo(cx - d * s * 0.3f, cy + s); path.lineTo(cx - d * s * 0.3f, cy); path.lineTo(cx + d * s * 0.6f, cy - s * 0.9f)
                head(cx + d * s * 0.6f, cy - s * 0.9f, d * 0.7f, -0.7f, s)
            }
            Arrow.UTURN -> {
                path.moveTo(cx + s * 0.5f, cy + s); path.lineTo(cx + s * 0.5f, cy - s * 0.3f)
                path.quadTo(cx + s * 0.5f, cy - s, cx, cy - s); path.quadTo(cx - s * 0.5f, cy - s, cx - s * 0.5f, cy - s * 0.3f)
                path.lineTo(cx - s * 0.5f, cy + s * 0.4f)
                head(cx - s * 0.5f, cy + s * 0.4f, 0f, 1f, s)
            }
        }
        c.drawPath(path, stroke)
    }

    /** Adds an arrowhead at (x, y) pointing along (dx, dy) to [path]. */
    private fun head(x: Float, y: Float, dx: Float, dy: Float, s: Float) {
        val l = s * 0.5f
        // Two strokes at ±45° back from the tip.
        val bx = -dx; val by = -dy
        path.moveTo(x + (bx - by) * l * 0.7f, y + (by + bx) * l * 0.7f)
        path.lineTo(x, y)
        path.lineTo(x + (bx + by) * l * 0.7f, y + (by - bx) * l * 0.7f)
    }

    /** A US-style rectangle with MPH, a round European-style sign with km/h. */
    private fun drawLimit(c: Canvas, r: RectF, units: Units) {
        val limit = SpeedLimit.current ?: return
        val size = r.height() * 0.2f
        val m = r.width() * 0.04f
        val b = RectF(r.right - m - size * 0.8f, r.bottom - m - size, r.right - m, r.bottom - m)
        if (units == Units.MPH) {
            fill.color = Color.WHITE
            c.drawRoundRect(b, size * 0.1f, size * 0.1f, fill)
            stroke.color = Color.BLACK
            stroke.strokeWidth = size * 0.04f
            val inset = size * 0.06f
            c.drawRoundRect(RectF(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset), size * 0.07f, size * 0.07f, stroke)
            label(size * 0.14f, Color.BLACK, Paint.Align.CENTER)
            text.letterSpacing = 0f
            c.drawText("SPEED", b.centerX(), b.top + size * 0.3f, text)
            c.drawText("LIMIT", b.centerX(), b.top + size * 0.45f, text)
            value(size * 0.42f, Color.BLACK, Paint.Align.CENTER)
            c.drawText(limit.inMph().toString(), b.centerX(), b.bottom - size * 0.12f, text)
        } else {
            val cx = b.centerX()
            val cy = b.centerY()
            val rad = min(b.width(), b.height()) / 2f
            fill.color = Color.WHITE
            c.drawCircle(cx, cy, rad, fill)
            stroke.color = Colors.RED
            stroke.strokeWidth = rad * 0.22f
            c.drawCircle(cx, cy, rad * 0.86f, stroke)
            value(rad * 0.8f, Color.BLACK, Paint.Align.CENTER)
            c.drawText(limit.inKmh().toString(), cx, cy + rad * 0.29f, text)
        }
    }

    private fun label(size: Float, color: Int, align: Paint.Align) {
        text.typeface = labels
        text.letterSpacing = 0.04f
        text.textSize = size
        text.color = color
        text.textAlign = align
    }

    private fun value(size: Float, color: Int, align: Paint.Align) {
        text.typeface = numbers
        text.letterSpacing = 0f
        text.textSize = size
        text.color = color
        text.textAlign = align
    }

    /** Where to stand to see everything: the closest whole zoom level that fits, and the middle of it in world pixels. */
    internal data class Overview(val zoom: Int, val x: Double, val y: Double)

    companion object {
        /** Whether there's anything for [drawDirections] to show. */
        val hasDirections get() = Nav.route != null || Nav.message != null || GoogleNav.current() != null

        internal fun overview(points: List<LatLon>, w: Float, h: Float): Overview {
            for (zoom in MapCamera.CLOSEST downTo 3) {
                val xs = points.map { Geo.worldX(it.lon, zoom) }
                val ys = points.map { Geo.worldY(it.lat, zoom) }
                if (zoom == 3 || (xs.max() - xs.min() <= w && ys.max() - ys.min() <= h)) return Overview(zoom, (xs.max() + xs.min()) / 2, (ys.max() + ys.min()) / 2)
            }
            error("unreachable")
        }

        fun distance(m: Double, units: Units): String = if (units == Units.MPH) {
            val ft = m * 3.28084
            if (ft < 1000) "${(ft / 50).roundToInt() * 50} ft" else "%.1f mi".format(m / 1609.344)
        } else {
            if (m < 1000) "${(m / 10).roundToInt() * 10} m" else "%.1f km".format(m / 1000)
        }
    }
}
