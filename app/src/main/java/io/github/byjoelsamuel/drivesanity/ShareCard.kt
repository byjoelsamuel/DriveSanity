package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import io.github.byjoelsamuel.drivesanity.map.Geo
import io.github.byjoelsamuel.drivesanity.map.Tiles
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pictures of a drive, a 0–60 run or all your drives together, made to post: a tall one
 * for Stories and a 4:5 one for the feed. They're drawn here, with no server, in the same look as the
 * dashboards, with an optional photo behind them.
 *
 * The blocks on a picture are grouped by genre, each genre in one panel (see [Genre]), and the
 * panels are stacked top to bottom: if there's more than fits, the stack is shrunk to fit rather than
 * cut off.
 *
 * A picture of a path shows where you've been, and drives often start and end at home. So the first and
 * last 250 m of the path are left out unless the person chooses to show them. Under the path there can be
 * an OpenStreetMap map (the Map block), with the start and finish marked; no coordinates go on the card.
 */
object ShareCard {
    enum class Format(val w: Int, val h: Int, val label: String) {
        STORY(1080, 1920, "Story"),
        POST(1080, 1350, "Post"),
    }

    const val HIDE_ENDS_M = 250.0

    /** Where the map under a path comes from. Swapped in tests, so they don't go online. */
    internal var tiles: (z: Int, x: Int, y: Int) -> Bitmap? = { z, x, y -> Tiles.now(z, x, y) }

    private val PALE = android.graphics.Color.rgb(222, 228, 236)
    private const val MAX_ZOOM = 16
    private const val MIN_ZOOM = 3
    private const val M = 72f   // side margin
    private const val PAD = 44f // inside a panel
    private const val GAP = 26f // between panels
    private const val GENRE_H = 62f

    /** The panels, in the order they're stacked. */
    private val ORDER = listOf(Genre.TRIP, Genre.ROUTE, Genre.SPEED, Genre.PERFORMANCE, Genre.ENGINE, Genre.FUEL, Genre.STANDING)

    private class Pens(ctx: Context, val onPhoto: Boolean) {
        val numbers = Fonts.dashNumbers(ctx)
        val labels = Fonts.dashLabels(ctx)
        val text = Paint(Paint.ANTI_ALIAS_FLAG)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

        /** On a photo the text gets a soft shadow so it stays readable on bright parts. */
        private fun shadow() {
            if (onPhoto) text.setShadowLayer(10f, 0f, 2f, android.graphics.Color.argb(170, 0, 0, 0)) else text.clearShadowLayer()
        }

        fun label(size: Float, color: Int = if (onPhoto) android.graphics.Color.rgb(190, 195, 202) else Colors.DIM, align: Paint.Align = Paint.Align.LEFT) {
            text.typeface = labels; text.letterSpacing = 0.12f; text.textSize = size; text.color = color; text.textAlign = align; shadow()
        }

        fun number(size: Float, color: Int = PALE, align: Paint.Align = Paint.Align.LEFT) {
            text.typeface = numbers; text.letterSpacing = 0f; text.textSize = size; text.color = color; text.textAlign = align; shadow()
        }
    }

    private class Panel(val genre: Genre, val height: Float, val draw: (Canvas, Float, Float, Float) -> Unit)

    /** Draws the picture. It may fetch map tiles, so call it off the main thread. */
    fun render(ctx: Context, data: CardData, config: ShareConfig, format: Format, background: Bitmap?): Bitmap {
        Tiles.init(ctx)
        val p = Pens(ctx, onPhoto = background != null)
        val bmp = Bitmap.createBitmap(format.w, format.h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val w = format.w.toFloat()
        val h = format.h.toFloat()
        val story = format == Format.STORY
        backdrop(c, p, background, config.dim, w, h)

        // The top: the app's name, the date, then the title and car.
        p.label(32f)
        c.drawText("DRIVESANITY", M, 120f, p.text)
        if (Block.DATE in config.blocks) {
            p.label(32f, align = Paint.Align.RIGHT)
            c.drawText(data.whenText, w - M, 120f, p.text)
        }
        var top = 150f
        if (Block.TITLE in config.blocks) {
            p.number(if (story) 92f else 80f)
            c.drawText(data.title.take(22), M, top + 90f, p.text)
            top += 118f
        }
        if (Block.CAR in config.blocks) {
            p.label(34f)
            c.drawText(data.car, M, top + 30f, p.text)
            top += 60f
        }
        top += 26f

        val panels = ORDER.mapNotNull { panel(p, data, config, it, format) }
        val avail = (h - 130f) - top
        val total = panels.sumOf { it.height.toDouble() }.toFloat() + GAP * max(0, panels.size - 1)
        val k = if (total > avail && total > 0f) avail / total else 1f
        val used = total * k
        var y = top + when (config.place) {
            Place.TOP -> 0f
            Place.MIDDLE -> (avail - used) / 2
            Place.BOTTOM -> avail - used
        }
        c.save()
        c.translate(M, y)
        c.scale(k, k)
        var yy = 0f
        for (panel in panels) {
            backing(c, p, config.panel, background != null, RectF(0f, yy, (w - 2 * M) / k, yy + panel.height))
            panel.draw(c, 0f, yy, (w - 2 * M) / k)
            yy += panel.height + GAP
        }
        c.restore()

        p.label(30f, align = Paint.Align.CENTER)
        c.drawText("MADE WITH DRIVESANITY", w / 2f, h - 70f, p.text)
        return bmp
    }

    // ---------------------------------------------------------------------------------------
    // Background and panels
    // ---------------------------------------------------------------------------------------

    /** The photo (cropped to fill) and a dark layer over it, or the plain dark gradient. */
    private fun backdrop(c: Canvas, p: Pens, photo: Bitmap?, dim: Float, w: Float, h: Float) {
        if (photo == null) {
            p.fill.shader = LinearGradient(0f, 0f, 0f, h, Colors.BG, android.graphics.Color.rgb(10, 11, 13), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p.fill)
            p.fill.shader = null
            return
        }
        val scale = max(w / photo.width, h / photo.height)
        val dw = photo.width * scale
        val dh = photo.height * scale
        c.drawBitmap(photo, null, RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        p.fill.color = android.graphics.Color.argb((dim * 255).roundToInt().coerceIn(0, 255), 0, 0, 0)
        c.drawRect(0f, 0f, w, h, p.fill)
    }

    private fun backing(c: Canvas, p: Pens, style: PanelStyle, onPhoto: Boolean, r: RectF) {
        when (style) {
            PanelStyle.NONE -> return
            PanelStyle.SOLID -> p.fill.color = Colors.BOX
            PanelStyle.GLASS -> p.fill.color = if (onPhoto) android.graphics.Color.argb(150, 8, 9, 11) else Colors.BOX
        }
        c.drawRoundRect(r, 40f, 40f, p.fill)
    }

    // ---------------------------------------------------------------------------------------
    // One panel per genre
    // ---------------------------------------------------------------------------------------

    private fun panel(p: Pens, d: CardData, cfg: ShareConfig, genre: Genre, f: Format): Panel? {
        val blocks = Block.of(genre).filter { it in cfg.blocks && d.has(it) }
        if (blocks.isEmpty()) return null
        val story = f == Format.STORY
        // A month or the profile adds up several drives, so its first panel isn't one trip.
        val title = if (genre == Genre.TRIP && d.drives != null) "DRIVING" else genre.label.uppercase()
        fun frame(contentH: Float, draw: (Canvas, Float, Float, Float) -> Unit) = Panel(genre, PAD * 2 + GENRE_H + contentH) { c, x, y, w ->
            p.label(30f)
            c.drawText(title, x + PAD, y + PAD + 26f, p.text)
            draw(c, x + PAD, y + PAD + GENRE_H, w - 2 * PAD)
        }
        return when (genre) {
            Genre.TRIP -> trip(p, d, blocks, story, ::frame)
            Genre.ROUTE -> {
                val mapH = if (story) 700f else 420f
                val withMap = Block.MAP in blocks
                val pathOn = Block.PATH in blocks
                frame(mapH) { c, x, y, w -> path(c, p, RectF(x, y, x + w, y + mapH), d.path, d.topKmh ?: 1f, d.pathHidden, withMap, pathOn) }
            }
            Genre.SPEED -> {
                val items = blocks.map {
                    if (it == Block.TOP_SPEED) "TOP SPEED" to "${d.units.speed(d.topKmh!! / 3.6f).roundToInt()} ${d.units.label}"
                    else "AVERAGE" to "${d.units.speed(d.avgKmh!! / 3.6f).roundToInt()} ${d.units.label}"
                }
                frame(72f + 56f) { c, x, y, w -> stats(c, p, x, y, w, items, 72f) }
            }
            Genre.PERFORMANCE -> {
                val items = blocks.map {
                    when (it) {
                        Block.BRAKING -> "BRAKING" to "%.2f g".format(d.brakeG!!)
                        Block.ACCEL -> "ACCELERATION" to "%.2f g".format(d.accelG!!)
                        else -> "CORNERING" to "%.2f g".format(d.latG!!)
                    }
                }
                frame(60f + 56f) { c, x, y, w -> stats(c, p, x, y, w, items, 60f) }
            }
            Genre.FUEL -> frame(64f + 56f) { c, x, y, w -> stats(c, p, x, y, w, fuelItems(d, blocks), 64f) }
            Genre.ENGINE -> frame(72f + 56f) { c, x, y, w -> stats(c, p, x, y, w, listOf("HIGHEST REVS" to "%,d".format(d.maxRpm!!.roundToInt())), 72f) }
            Genre.STANDING -> {
                val rows = blocks.map {
                    if (it == Block.ZERO_60) "0–60 MPH" to sec(d.to60Ms) else "0–100 KM/H" to sec(d.to100Ms)
                }
                val rowH = 176f
                frame(rows.size * rowH) { c, x, y, w ->
                    for ((i, row) in rows.withIndex()) {
                        val ry = y + i * rowH
                        p.label(30f)
                        c.drawText(row.first, x, ry + 30f, p.text)
                        p.number(100f)
                        c.drawText(row.second, x, ry + 136f, p.text)
                    }
                }
            }
            else -> null
        }
    }

    /** Distance, time and drives on one row; when it started and finished on a second. */
    private fun trip(p: Pens, d: CardData, blocks: List<Block>, story: Boolean, frame: (Float, (Canvas, Float, Float, Float) -> Unit) -> Panel): Panel {
        val clock = setOf(Block.START_TIME, Block.END_TIME)
        val main = blocks.filter { it !in clock }.map {
            when (it) {
                Block.DISTANCE -> "DISTANCE" to "${oneDecimal(d.units.distance(d.distanceM!!))} ${d.units.distanceLabel}"
                Block.TIME -> "TIME" to hms(d.durationS!!)
                else -> "DRIVES" to d.drives.toString()
            }
        }
        val times = blocks.filter { it in clock }.map { if (it == Block.START_TIME) "STARTED" to d.startText!! else "FINISHED" to d.endText!! }
        val size = if (main.size >= 3) 66f else if (story) 100f else 88f
        val timeSize = if (story) 66f else 58f
        val h1 = if (main.isEmpty()) 0f else size + 56f
        val h2 = if (times.isEmpty()) 0f else timeSize + 56f
        val gap = if (h1 > 0f && h2 > 0f) 30f else 0f
        return frame(h1 + gap + h2) { c, x, y, w ->
            if (main.isNotEmpty()) stats(c, p, x, y, w, main, size)
            if (times.isNotEmpty()) stats(c, p, x, y + h1 + gap, w, times, timeSize)
        }
    }

    /** Fuel used, what it cost and the economy, as label and value. */
    private fun fuelItems(d: CardData, blocks: List<Block>) = blocks.map {
        when (it) {
            Block.FUEL_USED -> "FUEL" to if (d.units == Units.MPH) "%.1f gal".format(d.fuelL!! / 3.78541) else "%.1f L".format(d.fuelL!!)
            Block.FUEL_COST -> "COST" to TripSummary.money(d.cost!!)
            else -> "ECONOMY" to d.units.economyText(d.litresPer100!!.toFloat(), null)
        }
    }

    private fun sec(ms: Long?) = if (ms == null) "–" else "%.2f s".format(java.util.Locale.US, ms / 1000.0)

    /** A row of labelled values, evenly spaced; each shrinks a little if it won't fit its column. */
    private fun stats(c: Canvas, p: Pens, x: Float, y: Float, w: Float, items: List<Pair<String, String>>, size: Float) {
        val col = w / items.size
        for ((i, item) in items.withIndex()) {
            val cx = x + i * col
            p.label(27f)
            c.drawText(item.first, cx, y + 24f, p.text)
            p.number(size)
            while (p.text.measureText(item.second) > col - 22f && p.text.textSize > 28f) p.text.textSize -= 3f
            c.drawText(item.second, cx, y + 24f + 20f + size * 0.82f, p.text)
        }
    }

    /**
     * The path, fitted into [box] and coloured by speed, with a soft glow under it, the start and finish marked,
     * and an OpenStreetMap map under it when [map] is on. With [line] off only the map and the two ends show.
     */
    private fun path(c: Canvas, p: Pens, box: RectF, pts: List<SessionPoint>, topKmh: Float, hidden: Boolean, map: Boolean, line: Boolean) {
        if (pts.size < 2) {
            p.label(30f, align = Paint.Align.CENTER)
            c.drawText(if (hidden) "PATH HIDDEN FOR PRIVACY" else "NO PATH RECORDED", box.centerX(), box.centerY(), p.text)
            return
        }
        val area = RectF(box.left, box.top, box.right, box.bottom - 40f)
        val pad = 64f
        // Web Mercator, as map tiles are laid out, at the closest zoom the whole path fits.
        var z = MAX_ZOOM
        lateinit var xs: List<Double>
        lateinit var ys: List<Double>
        while (true) {
            xs = pts.map { Geo.worldX(it.lon!!, z) }
            ys = pts.map { Geo.worldY(it.lat!!, z) }
            val fits = xs.max() - xs.min() <= area.width() - 2 * pad && ys.max() - ys.min() <= area.height() - 2 * pad
            if (fits || z <= MIN_ZOOM) break
            z--
        }
        val cx = (xs.min() + xs.max()) / 2
        val cy = (ys.min() + ys.max()) / 2
        val spanX = max(xs.max() - xs.min(), 1.0)
        val spanY = max(ys.max() - ys.min(), 1.0)
        val scale = min((area.width() - 2 * pad) / spanX, (area.height() - 2 * pad) / spanY).toFloat().coerceIn(0.25f, 2f)
        fun px(i: Int) = area.centerX() + ((xs[i] - cx) * scale).toFloat()
        fun py(i: Int) = area.centerY() + ((ys[i] - cy) * scale).toFloat()
        val drewMap = map && mapUnder(c, p, area, z, cx, cy, scale)
        if (line) {
            val top = max(1f, topKmh)
            for (pass in 0..1) {
                p.line.strokeWidth = if (pass == 0) 26f else 9f
                for (i in 1 until pts.size) {
                    if (pts[i].t - pts[i - 1].t > 30.0) continue
                    val col = speedColor((pts[i].kmh ?: 0f) / top)
                    p.line.color = if (pass == 0) (col and 0x00FFFFFF) or (0x33 shl 24) else col
                    c.drawLine(px(i - 1), py(i - 1), px(i), py(i), p.line)
                }
            }
        }
        // Start above its dot and finish below, so a drive that ends where it began still shows both.
        end(c, p, px(0), py(0), "START", Colors.GOOD, area, above = true)
        end(c, p, px(pts.size - 1), py(pts.size - 1), "FINISH", Colors.RED, area, above = false)
        p.label(24f)
        c.drawText(if (hidden) "THE FIRST AND LAST 250 M ARE LEFT OUT" else if (line) "SLOW  →  FAST" else "", box.left + 4f, box.bottom - 2f, p.text)
        if (drewMap) {
            // OpenStreetMap asks for its credit wherever its map is shown.
            p.label(20f, align = Paint.Align.RIGHT)
            p.text.letterSpacing = 0.04f
            c.drawText("OPENFREEMAP © OPENMAPTILES © OPENSTREETMAP", box.right - 4f, box.bottom - 2f, p.text)
        }
    }

    /** The map tiles under [area], centred on world point [cx], [cy] at zoom [z], dimmed so the path stands out. */
    private fun mapUnder(c: Canvas, p: Pens, area: RectF, z: Int, cx: Double, cy: Double, scale: Float): Boolean {
        val t = Geo.TILE.toDouble()
        val left = cx - area.width() / 2 / scale
        val right = cx + area.width() / 2 / scale
        val top = cy - area.height() / 2 / scale
        val bottom = cy + area.height() / 2 / scale
        val clip = android.graphics.Path().apply { addRoundRect(area, 28f, 28f, android.graphics.Path.Direction.CW) }
        c.save()
        c.clipPath(clip)
        val tilePaint = Paint(Paint.FILTER_BITMAP_FLAG)
        var any = false
        for (ty in floor(top / t).toInt()..floor(bottom / t).toInt()) {
            for (tx in floor(left / t).toInt()..floor(right / t).toInt()) {
                val tile = tiles(z, tx, ty) ?: continue
                val x0 = area.centerX() + ((tx * t - cx) * scale).toFloat()
                val y0 = area.centerY() + ((ty * t - cy) * scale).toFloat()
                c.drawBitmap(tile, null, RectF(x0, y0, x0 + (t * scale).toFloat(), y0 + (t * scale).toFloat()), tilePaint)
                any = true
            }
        }
        if (any) {
            p.fill.color = android.graphics.Color.argb(70, 0, 0, 0)
            c.drawRect(area, p.fill)
        }
        c.restore()
        return any
    }

    /** A start or finish: a dot ringed in white, and its word in a small dark tag beside it. */
    private fun end(c: Canvas, p: Pens, x: Float, y: Float, word: String, color: Int, area: RectF, above: Boolean) {
        p.fill.color = android.graphics.Color.WHITE
        c.drawCircle(x, y, 20f, p.fill)
        p.fill.color = color
        c.drawCircle(x, y, 14f, p.fill)
        p.label(24f, color = PALE, align = Paint.Align.CENTER)
        val tw = p.text.measureText(word) + 30f
        val th = 42f
        val tx = (x - tw / 2).coerceIn(area.left + 6f, area.right - tw - 6f)
        val ty = (if (above) y - 34f - th else y + 34f).coerceIn(area.top + 6f, area.bottom - th - 6f)
        p.fill.color = android.graphics.Color.argb(215, 10, 11, 13)
        c.drawRoundRect(tx, ty, tx + tw, ty + th, 12f, 12f, p.fill)
        p.fill.color = color
        c.drawRect(tx, ty + 8f, tx + 5f, ty + th - 8f, p.fill)
        c.drawText(word, tx + tw / 2 + 2f, ty + th / 2 + 8f, p.text)
    }

    private fun speedColor(f: Float): Int = when {
        f < 0.35f -> Colors.GOOD
        f < 0.65f -> Colors.SAND
        f < 0.85f -> Colors.CLAY
        else -> Colors.RED
    }
}
