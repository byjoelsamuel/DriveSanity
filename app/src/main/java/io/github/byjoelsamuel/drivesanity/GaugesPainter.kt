package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import io.github.byjoelsamuel.drivesanity.CarKit.Pane
import io.github.byjoelsamuel.drivesanity.map.MapPainter
import io.github.byjoelsamuel.drivesanity.media.NowPlaying
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The first car screen, "Gauges": plain and flat, with nothing on it that isn't a reading. The revs run across the
 * top as one bar of upright ticks. Under them are the speed and the gear, both standing on the same line, and the
 * readings in columns split by thin rules. A strip along the bottom holds the next turn or the song when there is one,
 * and the throttle and engine load when there isn't.
 *
 * How much it shows depends on the space ([Pane]): six readings on an ultra-wide display, three on an ordinary one,
 * two beside Android Auto's cards. A reading that's out of range always gets a place ([Readings.pick]).
 *
 * Everything on it comes from the car (OBD2) and the GPS speed, none of it from the phone's motion sensor.
 */
class GaugesPainter(context: Context) {
    private val kit = DashKit(context)
    private var peakRpm = 0f
    private var peakAtMs = 0L

    /** Where the song was drawn, so a touch on it can open the Music screen. */
    var songAt: RectF? = null
        private set

    fun draw(c: Canvas, r: RectF, s: Snapshot, units: Units, song: NowPlaying? = null, clockMs: Long = SystemClock.uptimeMillis()) {
        kit.fill.color = Colors.BG
        c.drawRect(r, kit.fill)
        songAt = null
        val g = CarKit.Grid(r)
        val b = g.inner
        val h = b.height()
        val all = Readings.all(s, units)
        fun band(from: Float, to: Float) = RectF(b.left, b.top + h * from, b.right, b.top + h * to)
        when (g.pane) {
            Pane.WIDE -> {
                revs(c, band(0f, 0.27f), g, s, clockMs)
                val mid = band(0.32f, 0.83f)
                val side = b.width() * 0.25f
                kit.column(c, RectF(mid.left, mid.top, mid.left + side, mid.bottom), g, all.take(2) + all[3])
                kit.column(c, RectF(mid.right - side, mid.top, mid.right, mid.bottom), g, listOf(all[2], all[4], Readings.economy(s, units)))
                speedAndGear(c, RectF(mid.left + side + g.gap * 2, mid.top, mid.right - side - g.gap * 2, mid.bottom), g, s, units)
                strip(c, band(0.87f, 1f), g, s, units, song, slots = 2)
            }
            Pane.NORMAL -> {
                revs(c, band(0f, 0.25f), g, s, clockMs)
                val mid = band(0.3f, 0.81f)
                val side = b.width() * 0.34f
                speedAndGear(c, RectF(mid.left, mid.top, mid.right - side - g.gap * 2, mid.bottom), g, s, units)
                kit.column(c, RectF(mid.right - side, mid.top, mid.right, mid.bottom), g, Readings.pick(all, 3))
                strip(c, band(0.86f, 1f), g, s, units, song, slots = 1)
            }
            // Android Auto shows its own card for the song beside this one, so it isn't repeated here.
            Pane.SPLIT -> {
                revs(c, band(0f, 0.26f), g, s, clockMs)
                speedAndGear(c, band(0.32f, 0.72f), g, s, units)
                if (MapPainter.hasDirections) kit.turn(c, band(0.8f, 1f), units) else kit.row(c, band(0.78f, 1f), g, Readings.pick(all, 2))
            }
            Pane.TALL -> {
                revs(c, band(0f, 0.13f), g, s, clockMs)
                speedAndGear(c, band(0.17f, 0.4f), g, s, units)
                kit.column(c, band(0.45f, 0.86f), g, all)
                strip(c, band(0.91f, 1f), g, s, units, song, slots = 1)
            }
        }
    }

    // ---- the rev bar -------------------------------------------------------------------------

    private fun revs(c: Canvas, b: RectF, g: CarKit.Grid, s: Snapshot, clockMs: Long) {
        val rpm = s.rpm
        val numeral = max(g.minText, b.height() * 0.14f)
        // The line over the bar: the revs as a number, and on the right only what needs saying.
        val size = min(max(b.height() * 0.3f, g.minText * 1.3f), g.minText * 2.4f)
        val base = b.top + size * DashKit.CAP
        kit.number(size, if (rpm == null) Colors.DIM else if (rpm >= Revs.REDLINE) Colors.RED else Colors.FG)
        val value = rpm?.let { "%,d".format((it / 50f).roundToInt() * 50) } ?: "–"
        c.drawText(value, b.left, base, kit.text)
        val after = b.left + kit.text.measureText(value) + g.minText * 0.4f
        kit.label(g.minText)
        c.drawText("RPM", after, base, kit.text)
        status(c, b.right, base, g, s)

        val bar = RectF(b.left, base + size * 0.35f, b.right, b.bottom - numeral * 1.25f)
        val n = 64
        val pitch = bar.width() / n
        val pos = ((rpm ?: 0f) / Revs.MAX).coerceIn(0f, 1f) * n
        val peak = peak(rpm, clockMs) / Revs.MAX * n
        for (i in 0 until n) {
            val at = (i + 0.5f) / n * Revs.MAX
            val held = rpm != null && i == peak.toInt().coerceAtMost(n - 1)
            val off = if (at >= Revs.REDLINE) Colors.RED_DIM else Colors.GRID
            kit.fill.color = if (held) Colors.revLight(at) else kit.lit(pos, i, Colors.revLight(at), off)
            c.drawRect(bar.left + i * pitch, bar.top, bar.left + (i + 0.62f) * pitch, bar.bottom, kit.fill)
        }
        for (k in 0..(Revs.MAX / 1000f).toInt()) {
            val x = bar.left + k * 1000f / Revs.MAX * bar.width()
            val align = if (k == 0) Paint.Align.LEFT else if (x >= bar.right - 1f) Paint.Align.RIGHT else Paint.Align.CENTER
            kit.label(numeral, if (k * 1000f >= Revs.REDLINE) Colors.RED else Colors.DIM, align)
            c.drawText(k.toString(), x, b.bottom, kit.text)
        }
    }

    /** The highest recent revs, held for a moment. */
    private fun peak(rpm: Float?, clockMs: Long): Float {
        if (rpm == null) peakRpm = 0f
        else if (rpm >= peakRpm || clockMs - peakAtMs > PEAK_HOLD_MS) {
            peakRpm = rpm
            peakAtMs = clockMs
        }
        return peakRpm
    }

    private fun status(c: Canvas, right: Float, base: Float, g: CarKit.Grid, s: Snapshot) {
        var x = right
        if (s.recording) {
            kit.label(g.minText, Colors.REC, Paint.Align.RIGHT)
            c.drawText("● REC", x, base, kit.text)
            x -= kit.text.measureText("● REC  ")
        }
        kit.status(s)?.let { (words, color) ->
            kit.label(g.minText, color, Paint.Align.RIGHT)
            c.drawText(words, x, base, kit.text)
        }
    }

    // ---- the middle --------------------------------------------------------------------------

    private fun speedAndGear(c: Canvas, b: RectF, g: CarKit.Grid, s: Snapshot, units: Units) {
        val gearW = min(b.width() * 0.2f, b.height() * 0.55f)
        val digits = kit.speed(c, RectF(b.left, b.top, b.right - gearW - g.gap * 1.6f, b.bottom), g, s, units)
        kit.gear(c, b.right - gearW / 2, digits.endInclusive, (digits.endInclusive - digits.start) * 0.68f, g, s)
    }

    // ---- the strip along the bottom ----------------------------------------------------------

    /** The next turn, the song, the throttle and the load, in that order, as many as there are [slots] for. */
    private fun strip(c: Canvas, b: RectF, g: CarKit.Grid, s: Snapshot, units: Units, song: NowPlaying?, slots: Int) {
        kit.rule(c, b.left, b.right, b.top - b.height() * 0.17f)
        val parts = buildList<(RectF) -> Unit> {
            if (MapPainter.hasDirections) add { kit.turn(c, it, units) }
            if (song != null) add { songAt = it; kit.song(c, it, g, song) }
            add { line(c, it, g, "THROTTLE", s.throttlePct) }
            add { line(c, it, g, "LOAD", s.loadPct) }
        }.take(slots)
        val gap = g.gap * 2
        val w = (b.width() - gap * (parts.size - 1)) / parts.size
        parts.forEachIndexed { i, part -> part(RectF(b.left + i * (w + gap), b.top, b.left + i * (w + gap) + w, b.bottom)) }
    }

    /** A name, a bar and a percentage on one line. */
    private fun line(c: Canvas, b: RectF, g: CarKit.Grid, name: String, pct: Float?) {
        val base = b.centerY() + g.minText * 0.5f
        kit.label(g.minText)
        c.drawText(name, b.left, base, kit.text)
        kit.number(g.minText * 1.4f, if (pct == null) Colors.DIM else Colors.FG, Paint.Align.RIGHT)
        c.drawText(pct?.let { "${it.roundToInt()}%" } ?: "–", b.right, base, kit.text)
        val half = b.height() * 0.2f
        kit.ticks(c, RectF(b.left + g.minText * 6.2f, b.centerY() - half, b.right - g.minText * 4.2f, b.centerY() + half), pct?.div(100f), 40, Colors.LIGHT)
    }

    private companion object {
        /** How long the peak-revs marker holds before it falls, in milliseconds. */
        const val PEAK_HOLD_MS = 2500L
    }
}
