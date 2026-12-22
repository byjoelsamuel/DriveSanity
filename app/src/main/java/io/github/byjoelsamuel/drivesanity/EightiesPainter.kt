package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * "80s Digital": an electronic dash of the kind 1980s cars showed off, in the glowing blue-green, amber and red of a
 * vacuum fluorescent display. An original layout, not any one car's:
 *
 *  - the revs as a hill of bars shaped like an engine's power curve, blue-green, then amber, then red;
 *  - the speed in large seven-segment digits with the unlit segments showing;
 *  - fuel, water, oil and volts as wedges of blocks that widen as they climb;
 *  - a trip computer line along the bottom.
 *
 * The colours are part of the look, so it keeps them whatever light colour is chosen.
 */
class EightiesPainter(context: Context) {
    private val digits = SevenSegment()
    private val lit = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ghost = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GHOST }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.semibold(context); letterSpacing = 0.12f }
    private val path = Path()
    private var blinkOn = true
    private var minText = 11f

    fun draw(c: Canvas, r: RectF, s: Snapshot, units: Units, full: RectF = r, clockMs: Long = SystemClock.uptimeMillis()) {
        fill.color = BG
        c.drawRect(full, fill)
        blinkOn = clockMs / 250 % 2 == 0L
        val g = CarKit.Grid(r)
        minText = g.minText
        val b = g.inner
        val w = b.width()
        val h = b.height()
        fun box(x0: Float, y0: Float, x1: Float, y1: Float) = RectF(b.left + w * x0, b.top + h * y0, b.left + w * x1, b.top + h * y1)
        if (r.width() > r.height() * 1.2f) {
            stripes(c, box(0f, 0f, 0.13f, 0.035f))
            hill(c, box(0.15f, 0f, 0.85f, 0.36f), s)
            wedge(c, box(0f, 0.12f, 0.115f, 0.82f), fuel(s), mirrored = false)
            wedge(c, box(0.135f, 0.42f, 0.25f, 0.82f), water(s, units), mirrored = false)
            wedge(c, box(0.75f, 0.42f, 0.865f, 0.82f), oil(s, units), mirrored = true)
            wedge(c, box(0.885f, 0.2f, 1f, 0.82f), volts(s), mirrored = true)
            speed(c, box(0.27f, 0.42f, 0.73f, 0.82f), s, units)
            computer(c, box(0f, 0.88f, 1f, 1f), s, units, 4)
        } else {
            stripes(c, box(0f, 0f, 0.3f, 0.012f))
            hill(c, box(0f, 0.03f, 1f, 0.25f), s)
            speed(c, box(0f, 0.29f, 1f, 0.5f), s, units)
            wedge(c, box(0f, 0.55f, 0.22f, 0.86f), fuel(s), mirrored = false)
            wedge(c, box(0.26f, 0.55f, 0.48f, 0.86f), water(s, units), mirrored = false)
            wedge(c, box(0.52f, 0.55f, 0.74f, 0.86f), oil(s, units), mirrored = true)
            wedge(c, box(0.78f, 0.55f, 1f, 0.86f), volts(s), mirrored = true)
            computer(c, box(0f, 0.9f, 1f, 1f), s, units, 2)
        }
    }

    /** Three short stripes: the trim of the period. */
    private fun stripes(c: Canvas, b: RectF) {
        val each = b.height() / 3
        for ((i, color) in listOf(RED, AMBER, TEAL).withIndex()) {
            fill.color = color
            c.drawRect(b.left, b.top + i * each, b.right - i * each * 3, b.top + (i + 0.62f) * each, fill)
        }
    }

    /** The revs: one column per 125 rpm, the columns' heights drawing a power curve that peaks just before the redline. */
    private fun hill(c: Canvas, b: RectF, s: Snapshot) {
        val rpm = s.rpm
        val over = rpm != null && rpm >= Revs.REDLINE
        val n = (Revs.MAX / 125f).toInt()
        val scale = minText
        val bottom = b.bottom - scale * 1.3f
        val tall = bottom - b.top
        val step = b.width() / n
        for (i in 0 until n) {
            val from = i * 125f
            val x = b.left + i * step
            val top = bottom - tall * power(from / Revs.REDLINE)
            val zone = when { from >= Revs.REDLINE -> RED; from >= Revs.REDLINE * 0.8f -> AMBER; else -> TEAL }
            val on = rpm != null && rpm > from && (!over || blinkOn)
            fill.color = if (on) zone else Colors.mix(BG, zone, 0.16f)
            c.drawRect(x, top, x + step * 0.7f, bottom, fill)
        }
        // Dark lines across the columns, so each is a stack of blocks.
        fill.color = BG
        val line = tall / 16
        for (k in 1 until 16) c.drawRect(b.left, bottom - k * line, b.right, bottom - k * line + max(1f, line * 0.16f), fill)
        for (k in 0..(Revs.MAX / 1000f).toInt()) {
            label(scale, if (k * 1000f >= Revs.REDLINE) RED else TEAL_DIM, Paint.Align.CENTER)
            c.drawText(k.toString(), (b.left + k * 1000f / Revs.MAX * b.width()).coerceIn(b.left + scale * 0.4f, b.right - scale * 0.4f), b.bottom, text)
        }
        // The number in the empty corner above the low revs.
        val size = tall * 0.3f
        digits.draw(c, rpm?.let { ((it / 50f).roundToInt() * 50).toString() } ?: "", b.left, b.top + tall * 0.02f, size, 4, light(if (over) RED else TEAL), ghost)
        label(scale, TEAL_DIM)
        c.drawText("RPM", b.left + SevenSegment.width(4, size) + size * 0.4f, b.top + tall * 0.02f + size, text)
    }

    /** A made-up but believable power curve, 0 to 1, over revs as a share of the redline. */
    private fun power(f: Float): Float =
        if (f <= 0.92f) 0.14f + 0.86f * sin(f / 0.92f * Math.PI.toFloat() / 2).pow(2.1f) else 1f - (f - 0.92f) * 1.1f

    private fun speed(c: Canvas, b: RectF, s: Snapshot, units: Units) {
        val size = min(b.height() * 0.98f, b.width() / 3.1f)
        val gearSize = size * 0.42f
        val wide = SevenSegment.width(3, size)
        val left = b.centerX() - (wide + size * 0.42f + SevenSegment.width(1, gearSize)) / 2
        val top = b.centerY() - size / 2
        digits.draw(c, s.speedMps?.let { units.speed(it).roundToInt().toString() } ?: "", left, top, size, 3, light(TEAL), ghost)
        val x = left + wide + size * 0.36f
        label(max(size * 0.13f, minText), AMBER)
        c.drawText(units.label.uppercase(), x, top + max(size * 0.13f, minText), text)
        digits.draw(c, s.gear?.toString() ?: "", x, top + size - gearSize, gearSize, 1, light(AMBER), ghost)
        label(minText, TEAL_DIM)
        c.drawText("GEAR", x, top + size - gearSize - minText * 0.5f, text)
    }

    /** A gauge as a wedge of blocks. [zone] colours a block by how high up it is, 0 to 1. */
    private class Wedge(val name: String, val value: String?, val frac: Float?, val warn: Boolean, val zone: (Float) -> Int)

    private fun fuel(s: Snapshot) =
        Wedge("FUEL", s.fuelPct?.roundToInt()?.toString(), s.fuelPct?.div(100f), (s.fuelPct ?: 100f) < 12.5f) { if (it < 0.13f) RED else if (it < 0.26f) AMBER else TEAL }

    private fun water(s: Snapshot, units: Units) =
        Wedge("WATER", temp(s.coolantC, units), s.coolantC?.let { (it - 40f) / 80f }, (s.coolantC ?: 0f) > 105f) { if (it > 0.81f) RED else if (it < 0.37f) AMBER else TEAL }

    private fun oil(s: Snapshot, units: Units) =
        Wedge("OIL", temp(s.oilC, units), s.oilC?.let { (it - 40f) / 110f }, (s.oilC ?: 0f) > 130f) { if (it > 0.81f) RED else if (it < 0.18f) AMBER else TEAL }

    private fun volts(s: Snapshot) =
        Wedge("VOLTS", s.volts?.let { "%.1f".format(it) }, s.volts?.let { (it - 10f) / 6f }, s.volts != null && (s.volts < 11.8f || s.volts > 15.2f)) {
            if (it < 0.3f || it > 0.86f) RED else TEAL
        }

    private fun wedge(c: Canvas, b: RectF, w: Wedge, mirrored: Boolean) {
        val size = min(b.width() * 0.34f, b.height() * 0.17f)
        val show = !w.warn || blinkOn
        val x = if (mirrored) b.right - SevenSegment.width(3, size) - size * 0.1f else b.left
        digits.draw(c, if (show) w.value ?: "" else "", x, b.top, size, 3, light(if (w.warn) RED else TEAL), ghost)
        val top = b.top + size * 1.45f
        val bottom = b.bottom - minText * 1.5f
        val n = 12
        val step = (bottom - top) / n
        val pos = w.frac?.let { (it.coerceIn(0f, 1f) * n).roundToInt() } ?: 0
        for (i in 0 until n) {
            val f = (i + 0.5f) / n
            val zone = w.zone(f)
            fill.color = if (i < pos && show) zone else Colors.mix(BG, zone, 0.16f)
            val wide0 = b.width() * (0.34f + 0.66f * i / n)
            val wide1 = b.width() * (0.34f + 0.66f * (i + 0.76f) / n)
            val y0 = bottom - i * step
            val y1 = y0 - step * 0.76f
            path.reset()
            if (mirrored) {
                path.moveTo(b.right, y0); path.lineTo(b.right - wide0, y0); path.lineTo(b.right - wide1, y1); path.lineTo(b.right, y1)
            } else {
                path.moveTo(b.left, y0); path.lineTo(b.left + wide0, y0); path.lineTo(b.left + wide1, y1); path.lineTo(b.left, y1)
            }
            path.close()
            c.drawPath(path, fill)
        }
        label(minText, if (w.warn) RED else TEAL_DIM, if (mirrored) Paint.Align.RIGHT else Paint.Align.LEFT)
        c.drawText(w.name, if (mirrored) b.right else b.left, b.bottom, text)
    }

    /** The trip computer: a framed line of readings, amber on black. */
    private fun computer(c: Canvas, b: RectF, s: Snapshot, units: Units, columns: Int) {
        val cells = listOf(
            "TRIP" to "${oneDecimal(units.distance(s.tripM))} ${units.distanceLabel.uppercase()}",
            "AVG" to units.economyText(s.tripLper100, null).uppercase(),
            "OUTSIDE" to (temp(s.ambientC, units)?.let { "$it°" } ?: "–"),
            "THROTTLE" to (s.throttlePct?.let { "${it.roundToInt()}%" } ?: "–"),
        )
        val rows = cells.size / columns
        val gap = b.width() * 0.012f
        val cw = (b.width() - gap * (columns - 1)) / columns
        val ch = b.height() / rows
        cells.forEachIndexed { i, (name, value) ->
            val x = b.left + i % columns * (cw + gap)
            val y = b.top + i / columns * ch
            fill.color = PANEL
            c.drawRect(x, y, x + cw, y + ch * 0.9f, fill)
            val size = min(ch * 0.46f, cw * 0.11f).coerceAtLeast(minText)
            val base = y + ch * 0.45f + size * 0.36f
            label(min(size, max(minText, size * 0.8f)), TEAL_DIM)
            c.drawText(name, x + cw * 0.05f, base, text)
            label(size, AMBER, Paint.Align.RIGHT)
            c.drawText(value, x + cw * 0.95f, base, text)
        }
    }

    private fun temp(cel: Float?, units: Units) = cel?.let { if (units == Units.MPH) (it * 9 / 5 + 32).roundToInt() else it.roundToInt() }?.toString()

    /** The paint for lit segments, in [color] with a soft bloom round it. */
    private fun light(color: Int) = lit.apply {
        this.color = color
        setShadowLayer(minText * 0.35f, 0f, 0f, (color and 0x00FFFFFF) or (120 shl 24))
    }

    private fun label(size: Float, color: Int, align: Paint.Align = Paint.Align.LEFT) {
        text.textSize = size; text.color = color; text.textAlign = align
    }

    companion object {
        val BG = Color.rgb(3, 5, 9)
        private val TEAL = Color.rgb(86, 240, 214)
        private val TEAL_DIM = Color.rgb(74, 158, 146)
        private val AMBER = Color.rgb(255, 176, 58)
        private val RED = Color.rgb(255, 74, 58)
        private val GHOST = Color.rgb(13, 27, 30)
        private val PANEL = Color.rgb(11, 17, 24)
    }
}
