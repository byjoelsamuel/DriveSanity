package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import io.github.byjoelsamuel.drivesanity.map.MapPainter
import io.github.byjoelsamuel.drivesanity.media.NowPlaying
import io.github.byjoelsamuel.drivesanity.nav.SpeedLimit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The parts the gauge screens and the map are built from: the big speed, the gear, a reading with its bar, the song
 * that's playing and the next turn. Each takes the box it's given, so the same part works in a corner and across the
 * whole screen.
 */
class DashKit(context: Context) {
    private val numbers = Fonts.dashNumbers(context)
    private val labels = Fonts.dashLabels(context)
    val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val picture = Paint(Paint.FILTER_BITMAP_FLAG)
    private val clip = Path()
    private val roll = RollingNumber()
    private val turns = MapPainter(labels, numbers)

    fun label(size: Float, color: Int = Colors.DIM, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = labels; text.letterSpacing = 0.06f; text.textSize = size; text.color = color; text.textAlign = align
    }

    fun number(size: Float, color: Int = Colors.FG, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = numbers; text.letterSpacing = 0f; text.textSize = size; text.color = color; text.textAlign = align
    }

    /** The colour of tick [i] of a bar lit up to [pos]: the one the level is partway through fades in, so the bar fills smoothly. */
    fun lit(pos: Float, i: Int, on: Int, off: Int = Colors.GRID): Int {
        val part = (pos - i).coerceIn(0f, 1f)
        return if (part >= 0.98f) on else if (part > 0.02f) Colors.mix(off, on, part) else off
    }

    /** A flat bar of upright ticks. */
    fun ticks(c: Canvas, b: RectF, frac: Float?, n: Int, color: Int) {
        val pitch = b.width() / n
        val pos = (frac ?: 0f).coerceIn(0f, 1f) * n
        for (i in 0 until n) {
            fill.color = lit(pos, i, color)
            c.drawRect(b.left + i * pitch, b.top, b.left + (i + 0.62f) * pitch, b.bottom, fill)
        }
    }

    /** A reading on one line, its name on the left and its value on the right, over a thin bar. */
    fun reading(c: Canvas, b: RectF, g: CarKit.Grid, r: Reading) {
        // "WATER COLD" drops to "COLD" where there isn't room for both, and a long value is written smaller.
        val short = r.name.substringAfterLast(' ')
        label(g.minText)
        val left = b.width() - text.measureText(short) - g.minText * 0.6f
        var value = min(min(b.height() * 0.52f, b.width() * 0.27f), g.minText * 3.2f)
        number(value)
        value *= min(1f, left / text.measureText(r.value))
        val bar = max(b.height() * 0.09f, 3f)
        val space = value * 0.3f
        val top = b.centerY() - (value * 0.72f + space + bar) / 2
        val base = top + value * 0.72f
        number(value, r.ink, Paint.Align.RIGHT)
        c.drawText(r.value, b.right, base, text)
        val room = b.width() - text.measureText(r.value) - g.minText * 0.5f
        label(g.minText, if (r.level > Reading.Level.OK) r.light else Colors.DIM)
        val name = if (text.measureText(r.name) <= room) r.name else short
        c.drawText(name, b.left, base, text)
        ticks(c, RectF(b.left, base + space, b.right, base + space + bar), r.frac, (b.width() / (g.minText * 0.42f)).toInt().coerceIn(12, 40), r.light)
    }

    /** [rows] one under another in [b], a thin line between them. */
    fun column(c: Canvas, b: RectF, g: CarKit.Grid, rows: List<Reading>) {
        val h = b.height() / rows.size
        rows.forEachIndexed { i, r ->
            if (i > 0) rule(c, b.left, b.right, b.top + i * h)
            reading(c, RectF(b.left, b.top + i * h, b.right, b.top + (i + 1) * h), g, r)
        }
    }

    /** [cells] side by side in [b]. */
    fun row(c: Canvas, b: RectF, g: CarKit.Grid, cells: List<Reading>) {
        val gap = g.gap * 2
        val w = (b.width() - gap * (cells.size - 1)) / cells.size
        cells.forEachIndexed { i, r ->
            val x = b.left + i * (w + gap)
            if (i > 0) CarKit.divider(c, x - gap / 2, b.top, b.bottom, fill)
            reading(c, RectF(x, b.top, x + w, b.bottom), g, r)
        }
    }

    fun rule(c: Canvas, left: Float, right: Float, y: Float) {
        fill.color = Colors.GRID
        c.drawRect(left, y - 1f, right, y + 1f, fill)
    }

    /**
     * The speed in rolling digits as large as [b] allows. The unit, the speed in the other unit and the posted limit go
     * under the digits or beside them, whichever leaves the digits larger. They sit in a fixed three-digit slot so
     * nothing wanders as the number changes. Returns the top and bottom of the digits.
     */
    fun speed(c: Canvas, b: RectF, g: CarKit.Grid, s: Snapshot, units: Units): ClosedFloatingPointRange<Float> {
        number(100f)
        val cell = text.measureText("0") / 100f
        val small = g.minText
        label(small)
        val words = text.measureText("999 ${units.other.label}")
        val beside = min(b.height() / CAP, (b.width() - words - small * 0.6f) / (cell * 3))
        val over = min((b.height() - small * 1.05f) / (CAP + ROLL), b.width() / (cell * 3))
        val under = over > beside
        val size = max(over, beside)
        val line = size * ROLL + small * 1.05f // clear of the digits as they roll
        val slot = size * cell * 3
        val left = b.centerX() - (slot + if (under) 0f else small * 0.6f + words) / 2
        val base = b.centerY() + (size * CAP - if (under) line else 0f) / 2
        digits(c, left + slot / 2, base, size, s, units)
        val fast = SpeedLimit.over(s.speedMps, units)
        val other = "${s.speedMps?.let { units.other.speed(it).roundToInt() } ?: "–"} ${units.other.label}"
        val limit = SpeedLimit.shown(units)?.let { "LIMIT $it" }
        val limitColor = if (fast) Colors.CLAY else Colors.DIM
        if (under) {
            beneath(c, b, base + line - small * 0.1f, small, listOfNotNull(units.label to Colors.FG, limit?.let { it to limitColor }, other to Colors.DIM))
        } else {
            val x = left + slot + small * 0.6f
            listOfNotNull(other to Colors.DIM, units.label to Colors.FG, limit?.let { it to limitColor }).forEachIndexed { i, (word, color) ->
                label(small, color)
                c.drawText(word, x, base - small * 1.3f * i, text)
            }
        }
        return base - size * CAP..base
    }

    private fun digits(c: Canvas, x: Float, base: Float, size: Float, s: Snapshot, units: Units) {
        val shown = roll.update(s.speedMps?.let { units.speed(it).roundToInt().toFloat() })
        if (shown == null) {
            number(size * 0.5f, Colors.DIM, Paint.Align.CENTER)
            c.drawText("–", x, base, text)
        } else {
            number(size)
            roll.draw(c, text, shown, roll.rate, x, base, size, if (SpeedLimit.over(s.speedMps, units)) Colors.CLAY else Colors.FG)
        }
    }

    /** [words] on one centred line, the last ones left out if they don't all fit. */
    private fun beneath(c: Canvas, b: RectF, base: Float, size: Float, words: List<Pair<String, Int>>) {
        label(size)
        val apart = text.textSize * 0.9f
        var show = words
        fun width() = show.sumOf { text.measureText(it.first).toDouble() }.toFloat() + apart * (show.size - 1)
        while (show.size > 1 && width() > b.width()) show = show.dropLast(1)
        var x = b.centerX() - width() / 2
        for ((word, color) in show) {
            text.color = color
            c.drawText(word, x, base, text)
            x += text.measureText(word) + apart
        }
    }

    /** The gear standing on [base], [size] high and centred on [x], with its name over it. */
    fun gear(c: Canvas, x: Float, base: Float, size: Float, g: CarKit.Grid, s: Snapshot) {
        number(size / CAP * if (s.gear == null) 0.5f else 1f, if (s.gear == null) Colors.GRID else Colors.FG, Paint.Align.CENTER)
        c.drawText(s.gearText, x, base, text)
        label(g.minText, Colors.DIM, Paint.Align.CENTER)
        c.drawText("GEAR", x, base - size - g.minText * 0.6f, text)
    }

    /** What the driver should know about the app itself, or null when all is well: no line means it's all working. */
    fun status(s: Snapshot): Pair<String, Int>? = when {
        s.demo -> "DEMO DRIVE" to Colors.DIM
        !s.gpsOn -> "NO GPS ACCESS" to Colors.REC
        s.accuracyM == null -> "WAITING FOR GPS" to Colors.SAND
        !s.obdLive -> "NO OBD2" to Colors.DIM
        else -> null
    }

    /**
     * The song that's playing: its cover, title and artist, and how far through it is. In a wide box the words sit
     * beside the cover; in a squarer one the title goes under it, where it has the whole width and two lines.
     */
    fun song(c: Canvas, b: RectF, g: CarKit.Grid, np: NowPlaying) {
        val artist = np.artist.ifEmpty { np.appName }
        if (b.width() < b.height() * 2.6f && b.height() > g.minText * 5) {
            val side = min(b.height() * 0.42f, b.width() * 0.4f)
            cover(c, RectF(b.left, b.top, b.left + side, b.top + side), np)
            label(g.minText)
            val x = b.left + side + g.minText * 0.7f
            fitted(c, artist, x, b.top + side / 2 + g.minText * 0.35f, b.right - x)
            val bar = max(b.height() * 0.03f, 3f)
            number(min(g.minText * 1.3f, b.height() * 0.17f))
            val lines = ((b.height() - side - bar * 3) / (text.textSize * 1.25f)).toInt().coerceIn(1, 2)
            CarKit.wrapped(c, np.title, b.left, b.top + side + bar, b.width(), text, lines)
            progress(c, RectF(b.left, b.bottom - bar, b.right, b.bottom), np)
            return
        }
        val side = min(b.height(), b.width() * 0.4f)
        val art = RectF(b.left, b.centerY() - side / 2, b.left + side, b.centerY() + side / 2)
        cover(c, art, np)
        val x = art.right + side * 0.24f
        val room = b.right - x
        val title = min(max(side * 0.34f, g.minText * 1.1f), g.minText * 1.7f)
        val name = max(title * 0.76f, g.minText * 0.95f)
        val bar = max(side * 0.05f, 3f)
        val top = b.centerY() - (title * 0.8f + name * 1.45f + bar * 2.5f) / 2
        number(title)
        fitted(c, np.title, x, top + title * 0.8f, room)
        label(name)
        fitted(c, artist, x, top + title * 0.8f + name * 1.3f, room)
        val y = top + title * 0.8f + name * 1.45f + bar * 1.5f
        progress(c, RectF(x, y, b.right, y + bar), np)
    }

    /** A few words in the middle of [b]. */
    fun note(c: Canvas, b: RectF, g: CarKit.Grid, words: String) {
        label(g.minText, Colors.DIM, Paint.Align.CENTER)
        fitted(c, words, b.centerX(), b.centerY() + g.minText * 0.35f, b.width())
    }

    private fun cover(c: Canvas, b: RectF, np: NowPlaying) {
        val round = b.width() * 0.1f
        fill.color = Colors.BOX
        c.drawRoundRect(b, round, round, fill)
        val art = np.art
        if (art != null) picture(c, b, art, round)
        if (!np.playing) paused(c, b)
    }

    private fun picture(c: Canvas, b: RectF, art: android.graphics.Bitmap, round: Float) {
        c.save()
        clip.reset()
        clip.addRoundRect(b, round, round, Path.Direction.CW)
        c.clipPath(clip)
        c.drawBitmap(art, null, b, picture)
        c.restore()
    }

    /** Two bars over a dimmed cover while the song is paused. */
    private fun paused(c: Canvas, b: RectF) {
        val round = b.width() * 0.1f
        fill.color = (0xA0 shl 24) or (Colors.BG and 0x00FFFFFF)
        c.drawRoundRect(b, round, round, fill)
        fill.color = Colors.FG
        val w = b.width() * 0.11f
        val h = b.height() * 0.2f
        for (x in listOf(b.centerX() - w * 1.6f, b.centerX() + w * 0.6f)) c.drawRect(x, b.centerY() - h, x + w, b.centerY() + h, fill)
    }

    /** Left out for radio, which has no length. */
    private fun progress(c: Canvas, b: RectF, np: NowPlaying) {
        if (np.durationMs <= 0) return
        fill.color = Colors.GRID
        c.drawRect(b, fill)
        fill.color = Colors.LIGHT
        c.drawRect(b.left, b.top, b.left + b.width() * (np.positionNow().toFloat() / np.durationMs).coerceIn(0f, 1f), b.bottom, fill)
    }

    private fun fitted(c: Canvas, s: String, x: Float, y: Float, room: Float) {
        val t = TextUtils.ellipsize(s, text, room, TextUtils.TruncateAt.END)
        c.drawText(t, 0, t.length, x, y, text)
    }

    /** The next turn on one line, or as a card where there's room for one. */
    fun turn(c: Canvas, b: RectF, units: Units) {
        if (b.width() > b.height() * 3.6f) turns.drawTurnLine(c, b, units) else turns.drawDirections(c, b, units)
    }

    companion object {
        /** How tall Chakra Petch's digits are, as a share of the text size. */
        const val CAP = 0.7f

        /** How far a rolling digit can reach below the line, the same way. */
        private const val ROLL = 0.14f
    }
}
