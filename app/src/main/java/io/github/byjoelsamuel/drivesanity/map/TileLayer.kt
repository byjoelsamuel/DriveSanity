package io.github.byjoelsamuel.drivesanity.map

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import io.github.byjoelsamuel.drivesanity.Colors
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/** Map pixel ([wx], [wy]) at ([sx], [sy]) on screen, [k] screen pixels to a map one, turned so [heading] is up. */
data class MapFrame(val zoom: Int, val wx: Double, val wy: Double, val sx: Float, val sy: Float, val k: Float, val heading: Float) {
    private val turn = Math.toRadians(-heading.toDouble())

    /** Where a map pixel is on screen. */
    fun toScreen(x: Double, y: Double, out: FloatArray) {
        val dx = (x - wx) * k
        val dy = (y - wy) * k
        out[0] = sx + (dx * cos(turn) - dy * sin(turn)).toFloat()
        out[1] = sy + (dx * sin(turn) + dy * cos(turn)).toFloat()
    }
}

/** The map itself: the tiles, and the names of roads and places written upright on top however the map is turned. */
class TileLayer(face: Typeface) {
    private val tilePaint = Paint(Paint.FILTER_BITMAP_FLAG)

    /** The light colours, for daylight. */
    var day = false
        set(on) {
            if (on != field) tilePaint.colorFilter = if (on) TileArt.dayFilter() else null
            field = on
        }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face
        textAlign = Paint.Align.CENTER
        strokeJoin = Paint.Join.ROUND
    }
    private val dst = RectF()
    private val turned = RectF()
    private val turn = Matrix()
    private val at = FloatArray(2)
    private val taken = ArrayList<RectF>()
    private val said = HashSet<String>()

    /** Draws the tiles that touch [r]. Returns how many weren't ready yet. */
    fun tiles(c: Canvas, r: RectF, f: MapFrame): Int {
        var missing = 0
        val reach = hypot(r.width(), r.height()) / f.k
        val t = Geo.TILE
        turn.setRotate(-f.heading, f.sx, f.sy)
        c.save()
        c.rotate(-f.heading, f.sx, f.sy)
        for (tx in floor((f.wx - reach) / t).toInt()..floor((f.wx + reach) / t).toInt()) {
            for (ty in floor((f.wy - reach) / t).toInt()..floor((f.wy + reach) / t).toInt()) {
                val left = f.sx + ((tx * t - f.wx) * f.k).toFloat()
                val top = f.sy + ((ty * t - f.wy) * f.k).toFloat()
                dst.set(left, top, left + t * f.k, top + t * f.k)
                turn.mapRect(turned, dst)
                if (!RectF.intersects(turned, r)) continue // off the screen, so don't fetch it either
                val bmp = Tiles.get(f.zoom, tx, ty)
                if (bmp == null) {
                    missing++
                    continue
                }
                dst.inset(-0.5f, -0.5f) // a hair of overlap, so no seams show when the map is turned
                c.drawBitmap(bmp, null, dst, tilePaint)
            }
        }
        c.restore()
        return missing
    }

    /** Writes the names inside [r] at [size], the ones that matter most first, none over another or over [keepClear]. */
    fun names(c: Canvas, r: RectF, f: MapFrame, size: Float, keepClear: List<RectF> = emptyList(), most: Int = 14) {
        taken.clear()
        said.clear()
        taken += keepClear
        val world = Geo.TILE.toDouble() * (1 shl f.zoom)
        val reach = hypot(r.width(), r.height()) / f.k
        var written = 0
        for (l in Tiles.labels(f.zoom, f.wx - reach, f.wy - reach, f.wx + reach, f.wy + reach)) {
            if (written >= most) break
            if (l.text in said) continue
            f.toScreen(l.x * world, l.y * world, at)
            if (l.width100 == 0f) {
                text.textSize = 100f
                l.width100 = text.measureText(l.text)
            }
            val s = if (l.rank <= 3) size * 1.2f else size
            val half = l.width100 * s / 200f
            val box = RectF(at[0] - half - s * 0.5f, at[1] - s, at[0] + half + s * 0.5f, at[1] + s * 0.7f)
            if (!r.contains(box) || taken.any { RectF.intersects(it, box) }) continue
            text.textSize = s
            text.style = Paint.Style.STROKE
            text.strokeWidth = s * 0.22f
            text.color = if (day) TileArt.DAY_LAND else TileArt.LAND
            c.drawText(l.text, at[0], at[1] + s * 0.35f, text)
            text.style = Paint.Style.FILL
            text.color = when {
                day -> if (l.road) TileArt.DAY_ROAD_NAME else Colors.BG
                l.road -> Colors.DIM
                else -> Colors.FG
            }
            c.drawText(l.text, at[0], at[1] + s * 0.35f, text)
            taken += box
            said += l.text
            written++
        }
    }
}
