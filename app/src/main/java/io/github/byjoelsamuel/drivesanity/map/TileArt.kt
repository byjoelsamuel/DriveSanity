package io.github.byjoelsamuel.drivesanity.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import io.github.byjoelsamuel.drivesanity.map.VectorTile.Feature
import io.github.byjoelsamuel.drivesanity.map.VectorTile.Shape
import kotlin.math.hypot
import kotlin.math.pow

/** A name on the map, at a point given as a share (0 to 1) of the whole world map. A lower [rank] matters more. */
class MapLabel(val text: String, val x: Double, val y: Double, val rank: Int, val road: Boolean, val fromZoom: Int) {
    /** How wide the text is at a size of 100, worked out the first time it's drawn. */
    var width100 = 0f
}

/** A map tile's shapes, ready to be drawn at any zoom, and the names in it. */
class TileShapes(val areas: List<Drawn>, val lines: List<Drawn>, val labels: List<MapLabel>) {
    class Drawn(val path: Path, val bounds: RectF, val look: TileArt.Look)
}

/**
 * The app's own dark map, drawn from OpenStreetMap data: the bigger the road, the lighter and wider its line, with
 * water, parks and buildings just visible behind. Names aren't part of the tiles; [TileLayer] writes them upright on top.
 */
object TileArt {
    val LAND = Color.rgb(21, 24, 27)

    // The same map by day. The tiles are the dark ones with [dayFilter] over them, so nothing is fetched or drawn twice.
    val DAY_LAND = Color.rgb(224, 228, 231)
    val DAY_ROAD_NAME = Color.rgb(74, 79, 86)
    val DAY_ROUTE = Color.rgb(52, 104, 138)

    /** Turns light to dark and back, keeping each colour's hue: grey land goes pale, water a soft blue, roads grey. */
    fun dayFilter(): ColorMatrixColorFilter {
        val hue = 2f
        val (r, g, b) = Triple(0.3f, 0.59f, 0.11f)
        fun row(own: Int) = floatArrayOf(-r * (1 + hue) + if (own == 0) hue else 0f, -g * (1 + hue) + if (own == 1) hue else 0f, -b * (1 + hue) + if (own == 2) hue else 0f, 0f, 252f)
        return ColorMatrixColorFilter(ColorMatrix(row(0) + row(1) + row(2) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
    }
    private val EDGE = Color.rgb(15, 17, 19)

    /** What each kind of thing looks like. [width] is in map pixels at zoom 14; [from] is the furthest-out zoom it's drawn at. */
    enum class Look(val color: Int, val width: Float = 0f, val from: Int = 0, val edged: Boolean = false) {
        GREEN(Color.rgb(24, 31, 28)),
        WATER(Color.rgb(20, 31, 40)),
        BUILDING(Color.rgb(29, 33, 37), from = 15),
        STREAM(Color.rgb(20, 31, 40), 1.4f, 10),
        BORDER(Color.rgb(60, 62, 66), 1f),
        RUNWAY(Color.rgb(40, 44, 49), 7f, 11),
        RAIL(Color.rgb(45, 48, 53), 0.8f, 12),
        PATH(Color.rgb(38, 42, 47), 0.7f, 15),
        SERVICE(Color.rgb(41, 46, 51), 1.1f, 14),
        MINOR(Color.rgb(52, 58, 65), 2.0f, 12, true),
        TERTIARY(Color.rgb(64, 71, 79), 2.7f, 11, true),
        SECONDARY(Color.rgb(74, 81, 90), 3.1f, 9, true),
        PRIMARY(Color.rgb(88, 95, 104), 3.6f, 7, true),
        MOTORWAY(Color.rgb(122, 114, 96), 4.4f, 4, true),
    }

    private val LAYERS = setOf("landcover", "landuse", "park", "water", "waterway", "building", "aeroway", "boundary", "transportation", "transportation_name", "place")

    /** Reads tile [x], [y] at zoom [z] from [bytes]. */
    fun shapes(bytes: ByteArray, z: Int, x: Int, y: Int): TileShapes {
        val layers = VectorTile.read(bytes, LAYERS)
        val areas = ArrayList<TileShapes.Drawn>()
        val lines = ArrayList<TileShapes.Drawn>()
        val labels = ArrayList<MapLabel>()
        for ((layer, features) in layers) {
            for (f in features) {
                if (layer == "transportation_name" || layer == "place") {
                    label(f, layer == "place", z, x, y)?.let { labels += it }
                    continue
                }
                val look = look(layer, f) ?: continue
                val path = Path().apply { fillType = Path.FillType.EVEN_ODD }
                for (p in f.parts) {
                    if (p.size < 4) continue
                    path.moveTo(p[0], p[1])
                    for (i in 2 until p.size step 2) path.lineTo(p[i], p[i + 1])
                    if (f.shape == Shape.AREA) path.close()
                }
                val drawn = TileShapes.Drawn(path, RectF().also { path.computeBounds(it, true) }, look)
                if (f.shape == Shape.AREA) areas += drawn else lines += drawn
            }
        }
        areas.sortBy { it.look.ordinal }
        lines.sortBy { it.look.ordinal }
        return TileShapes(areas, lines, labels)
    }

    private fun look(layer: String, f: Feature): Look? {
        val kind = f.tags["class"]
        if (f.shape == Shape.AREA) {
            return when (layer) {
                "water" -> Look.WATER
                "building" -> Look.BUILDING
                "park" -> Look.GREEN
                "landcover" -> Look.GREEN.takeIf { kind == "wood" || kind == "grass" }
                "landuse" -> Look.GREEN.takeIf { kind == "cemetery" || kind == "pitch" }
                else -> null
            }
        }
        if (f.shape != Shape.LINE) return null
        return when (layer) {
            "waterway" -> Look.STREAM
            "aeroway" -> Look.RUNWAY.takeIf { kind == "runway" }
            "boundary" -> Look.BORDER.takeIf { f.tags["maritime"] != "1" && (f.tags["admin_level"]?.toIntOrNull() ?: 9) <= 4 }
            "transportation" -> road(kind)
            else -> null
        }
    }

    private fun road(kind: String?): Look? = when (kind) {
        "motorway" -> Look.MOTORWAY
        "trunk", "primary" -> Look.PRIMARY
        "secondary" -> Look.SECONDARY
        "tertiary" -> Look.TERTIARY
        "minor", "raceway" -> Look.MINOR
        "service", "track", "busway" -> Look.SERVICE
        "path" -> Look.PATH
        "rail", "transit" -> Look.RAIL
        else -> null
    }

    private fun label(f: Feature, place: Boolean, z: Int, x: Int, y: Int): MapLabel? {
        // Points among the road names are motorway exit numbers, which nobody can read at a glance.
        if (f.shape != (if (place) Shape.POINT else Shape.LINE)) return null
        val name = f.tags["name"] ?: f.tags["ref"] ?: return null
        if (name.isBlank()) return null
        val kind = f.tags["class"]
        val world = (1 shl z).toDouble()
        val at = (if (place) f.parts.firstOrNull() else f.parts.maxByOrNull { it.size }?.let(::middle))?.takeIf { it.size >= 2 } ?: return null
        if (at[0] !in 0f..1f || at[1] !in 0f..1f) return null // the next tile has it too
        val (from, rank) = (if (place) placeRank(kind) else roadRank(kind)) ?: return null
        return MapLabel(name, (x + at[0]) / world, (y + at[1]) / world, rank, road = !place, fromZoom = from)
    }

    /** How far in a place's name starts to show, and how much it matters (0 is most). Null if it's never shown. */
    private fun placeRank(kind: String?): Pair<Int, Int>? = when (kind) {
        "country" -> 3 to 0
        "state", "province" -> 5 to 1
        "city" -> 5 to 2
        "town" -> 9 to 3
        "village" -> 11 to 5
        "suburb" -> 12 to 6
        "neighbourhood", "quarter", "hamlet" -> 14 to 8
        else -> null
    }

    /** The same for a road's name. */
    private fun roadRank(kind: String?): Pair<Int, Int>? = when (kind) {
        "motorway" -> 10 to 4
        "trunk", "primary" -> 13 to 5
        "secondary" -> 14 to 7
        "tertiary" -> 15 to 9
        "minor" -> 16 to 10
        else -> null
    }

    /** The point half way along a line. */
    internal fun middle(p: FloatArray): FloatArray {
        var total = 0f
        for (i in 2 until p.size step 2) total += hypot(p[i] - p[i - 2], p[i + 1] - p[i - 1])
        var left = total / 2
        for (i in 2 until p.size step 2) {
            val d = hypot(p[i] - p[i - 2], p[i + 1] - p[i - 1])
            if (d >= left && d > 0f) {
                val t = left / d
                return floatArrayOf(p[i - 2] + (p[i] - p[i - 2]) * t, p[i - 1] + (p[i + 1] - p[i - 1]) * t)
            }
            left -= d
        }
        return p.copyOf(2)
    }

    /** How wide [look] is drawn at [zoom], in map pixels. */
    internal fun widthAt(look: Look, zoom: Int): Float {
        val d = zoom - 14
        return (look.width * if (d >= 0) 1.62.pow(d).toFloat() else 0.86.pow(-d).toFloat()).coerceAtLeast(0.6f)
    }

    /**
     * Tile [x], [y] at [zoom], [size] pixels square, from [s], which holds tile [sx], [sy] at [sz]: the same tile, or,
     * closer in than the data goes, the one it's a piece of.
     */
    fun draw(s: TileShapes, sz: Int, sx: Int, sy: Int, zoom: Int, x: Int, y: Int, size: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(LAND)
        val pieces = (1 shl (zoom - sz)).toFloat()
        val scale = size * pieces
        val left = (x - sx * pieces) / pieces
        val top = (y - sy * pieces) / pieces
        c.scale(scale, scale)
        c.translate(-left, -top)
        val px = size / Geo.TILE.toFloat() / scale // one map pixel, in the tile's own units
        val margin = 14f * px
        val seen = RectF(left - margin, top - margin, left + 1 / pieces + margin, top + 1 / pieces + margin)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (a in s.areas) {
            if (zoom < a.look.from || !RectF.intersects(a.bounds, seen)) continue
            paint.color = a.look.color
            c.drawPath(a.path, paint)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        // Bounds of a straight line are a flat box, which never counts as crossing anything, so compare the sides instead.
        val shown = s.lines.filter { it.look.from <= zoom && it.bounds.left <= seen.right && it.bounds.right >= seen.left && it.bounds.top <= seen.bottom && it.bounds.bottom >= seen.top }
        // Dark edges first, all of them, so roads join up instead of cutting across each other.
        if (zoom >= 13) {
            paint.color = EDGE
            for (l in shown) {
                if (!l.look.edged) continue
                paint.strokeWidth = (widthAt(l.look, zoom) + 1.6f) * px
                c.drawPath(l.path, paint)
            }
        }
        for (l in shown) {
            paint.color = l.look.color
            paint.strokeWidth = widthAt(l.look, zoom) * px
            c.drawPath(l.path, paint)
        }
        return out
    }
}
