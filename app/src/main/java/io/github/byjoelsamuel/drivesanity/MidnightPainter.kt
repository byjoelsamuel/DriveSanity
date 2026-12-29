package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * "Midnight": footage of a night drive from an open-source racing game ([NightFootage]) across the whole screen, with
 * the readings along the bottom the way a racing game shows them. The footage moves faster as the car does and stops
 * when the car stops.
 *
 *  - speed large at the bottom right, the gear beside it;
 *  - oil, water, intake and volts at the bottom left;
 *  - the revs as a thin row of ticks along the bottom edge, in the person's own light colour.
 */
class MidnightPainter(context: Context) {
    private val numbers = Fonts.dashNumbers(context)
    private val labels = Fonts.dashLabels(context)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val picture = Paint(Paint.FILTER_BITMAP_FLAG)
    private val shade = Paint()
    private val shadeFor = RectF()
    private val footage = NightFootage(context)
    private val from = Rect()
    private val speedRoll = RollingNumber()
    private var lastMs = 0L

    fun draw(c: Canvas, r: RectF, s: Snapshot, units: Units, full: RectF = r, clockMs: Long = SystemClock.uptimeMillis()) {
        val dt = if (lastMs == 0L) 0f else ((clockMs - lastMs) / 1000f).coerceIn(0f, 0.25f)
        lastMs = clockMs
        val step = NightFootage.rate(s.speedMps) * dt
        val g = CarKit.Grid(r, larger = false)
        val b = g.inner
        val h = b.height()
        val w = b.width()
        if (r.width() > r.height() * 1.2f) {
            backdrop(c, full, full, full.height() * 0.5f, step)
            val right = w * 0.5f
            revs(c, RectF(b.left, b.bottom - h * 0.05f, b.right, b.bottom), s, clockMs)
            val row = RectF(b.left, b.bottom - h * 0.36f, b.right, b.bottom - h * 0.085f)
            speedAndGear(c, RectF(row.right - right, row.top, row.right, row.bottom), s, units, g)
            readings(c, RectF(row.left, row.top, row.right - right, row.bottom), s, units, g, 4)
        } else {
            val split = full.top + full.height() * 0.56f
            backdrop(c, full, RectF(full.left, full.top, full.right, split), full.height() * 0.2f, step)
            speedAndGear(c, RectF(b.left, b.top + h * 0.53f, b.right, b.top + h * 0.7f), s, units, g)
            revs(c, RectF(b.left, b.top + h * 0.735f, b.right, b.top + h * 0.765f), s, clockMs)
            readings(c, RectF(b.left, b.top + h * 0.8f, b.right, b.bottom), s, units, g, 2)
        }
    }

    /** The footage filling [area], cropped to its shape, fading to near black over the last [fade] so the readings stand out. */
    private fun backdrop(c: Canvas, full: RectF, area: RectF, fade: Float, step: Float) {
        c.drawColor(DARK)
        val frame = footage.next(step)
        if (frame != null) {
            val scale = max(area.width() / frame.width, area.height() / frame.height)
            val cw = area.width() / scale
            val ch = area.height() / scale
            val x = (frame.width - cw) / 2
            val y = (frame.height - ch) / 2
            from.set(x.roundToInt(), y.roundToInt(), (x + cw).roundToInt(), (y + ch).roundToInt())
            c.drawBitmap(frame, from, area, picture)
        }
        if (shadeFor != area) {
            shadeFor.set(area)
            shade.shader = LinearGradient(
                0f, area.bottom - fade, 0f, area.bottom,
                intArrayOf(withAlpha(DARK, 0), withAlpha(DARK, if (area == full) 190 else 200), withAlpha(DARK, if (area == full) 235 else 255)),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(area.left, area.bottom - fade, area.right, area.bottom, shade)
    }

    /** One tick per 125 rpm. All of them flash red at the redline. */
    private fun revs(c: Canvas, b: RectF, s: Snapshot, clockMs: Long) {
        val rpm = s.rpm ?: 0f
        val n = (Revs.MAX / 125f).roundToInt()
        val pitch = b.width() / n
        val over = rpm >= Revs.REDLINE
        val dark = over && clockMs / 90 % 2 != 0L
        val pos = rpm / 125f
        for (i in 0 until n) {
            val at = (i + 0.5f) * 125f
            val off = if (at >= Revs.REDLINE) Colors.RED_DIM else OFF
            val part = if (dark) 0f else (pos - i).coerceIn(0f, 1f)
            fill.color = if (part <= 0.02f) off else Colors.mix(off, if (over) Colors.RED else Colors.revLight(at), part)
            // Every thousand stands a little taller.
            val top = if (i % 8 == 0) b.top - b.height() * 0.35f else b.top
            c.drawRect(b.left + i * pitch, top, b.left + (i + 0.5f) * pitch, b.bottom, fill)
        }
    }

    /** From the right: the unit with the other unit under it, the speed, then the gear. */
    private fun speedAndGear(c: Canvas, b: RectF, s: Snapshot, units: Units, g: CarKit.Grid) {
        val small = max(b.height() * 0.17f, g.minText)
        val other = "${s.speedMps?.let { units.other.speed(it).roundToInt() } ?: "–"} ${units.other.label}"
        label(small)
        val unitW = max(text.measureText("199 km/h"), text.measureText(units.label))
        val size = min(b.height() * 1.28f, (b.width() - unitW) / 2.9f)
        val base = b.bottom - b.height() * 0.02f
        val x = b.right - unitW
        label(small, Colors.FG)
        c.drawText(units.label, x, base - small * 1.35f, text)
        label(small)
        c.drawText(other, x, base, text)

        val shown = speedRoll.update(s.speedMps?.let { units.speed(it).roundToInt().toFloat() })
        number(size)
        val slot = text.measureText("0") * 3
        val end = x - size * 0.12f
        if (shown == null) {
            number(size * 0.6f, Colors.DIM, Paint.Align.RIGHT)
            c.drawText("–", end, base, text)
        } else {
            speedRoll.draw(c, text, shown, speedRoll.rate, end - speedRoll.width(text, shown) / 2, base, size, Colors.FG)
        }
        val gearSize = size * 0.6f
        val gx = end - slot - size * 0.3f
        number(gearSize, if (s.gear == null) Colors.DIM else Colors.LIGHT, Paint.Align.CENTER)
        c.drawText(s.gearText, gx, base, text)
        label(g.minText, Colors.DIM, Paint.Align.CENTER)
        c.drawText("GEAR", gx, base - gearSize * 0.82f, text)
    }

    /** [color] is null while the reading is normal. */
    private class Reading(val name: String, val shown: String, val color: Int?)

    private fun readings(c: Canvas, b: RectF, s: Snapshot, units: Units, g: CarKit.Grid, columns: Int) {
        val list = listOf(
            Reading("OIL", temp(s.oilC, units), tempColor(s.oilC, WarmUp.OIL_WARM_C, 130f)),
            Reading("WATER", temp(s.coolantC, units), tempColor(s.coolantC, WarmUp.COOLANT_WARM_C, 105f)),
            Reading("INTAKE", temp(s.intakeC, units), tempColor(s.intakeC, null, 70f)),
            Reading("VOLTS", s.volts?.let { "%.1f".format(it) } ?: "–", s.volts?.let { if (it < 11.8f || it > 15.2f) Colors.RED else null }),
        )
        val rows = list.size / columns
        val cw = b.width() / columns
        val ch = b.height() / rows
        val size = min(ch * 0.5f, cw * 0.36f)
        list.forEachIndexed { i, one ->
            val x = b.left + i % columns * cw
            val base = b.top + (i / columns + 1) * ch - ch * 0.02f
            number(size, one.color ?: if (one.shown == "–") Colors.DIM else Colors.FG)
            c.drawText(one.shown, x, base, text)
            label(g.minText, one.color ?: Colors.DIM)
            c.drawText(one.name, x, base - size * 0.92f, text)
        }
    }

    private fun tempColor(v: Float?, warm: Float?, hot: Float): Int? = when {
        v == null -> null
        v >= hot -> Colors.RED
        warm != null && v < warm -> Colors.SAND
        else -> null
    }

    private fun temp(cel: Float?, units: Units) = cel?.let { if (units == Units.MPH) "${(it * 9 / 5 + 32).roundToInt()}°" else "${it.roundToInt()}°" } ?: "–"

    private fun label(size: Float, color: Int = Colors.DIM, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = labels; text.letterSpacing = 0.04f; text.textSize = size; text.color = color; text.textAlign = align
    }

    private fun number(size: Float, color: Int = Colors.FG, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = numbers; text.letterSpacing = 0f; text.textSize = size; text.color = color; text.textAlign = align
    }

    private fun withAlpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a shl 24)

    private companion object {
        val DARK = Color.rgb(5, 7, 8)
        val OFF = Color.rgb(52, 57, 60)
    }
}
