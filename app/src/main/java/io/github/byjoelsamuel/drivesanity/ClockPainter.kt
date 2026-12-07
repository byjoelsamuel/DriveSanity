package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.format.DateFormat
import io.github.byjoelsamuel.drivesanity.nav.Weather
import io.github.byjoelsamuel.drivesanity.nav.WeatherGlyph
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The "Clock" car screen: the time and date on the left, the weather where the car is in the middle with the next
 * six hours under it, and the engine's temperatures on the right (oil, coolant, intake and outside, each with a bar).
 * Each part sits on its own platter ([CarKit]). Large type throughout, since it's read at a glance. On a tall screen
 * the three parts stack.
 */
class ClockPainter(context: Context) {
    private val app = context.applicationContext
    private val numbers = Fonts.dashNumbers(context)
    private val labels = Fonts.dashLabels(context)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mono = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE }

    // Ours alone: the car and the phone draw their screens on different threads.
    private val glyph = WeatherGlyph()
    private var is24 = true
    private var checked24At = 0L

    fun draw(c: Canvas, r: RectF, s: Snapshot, units: Units, full: RectF = r, nowMs: Long = System.currentTimeMillis()) {
        fill.color = Colors.BG
        c.drawRect(full, fill)
        Weather.want(s.position, nowMs)
        if (nowMs - checked24At > 10_000) {
            is24 = DateFormat.is24HourFormat(app)
            checked24At = nowMs
        }
        // Three platters: the time, the weather, the engine's temperatures.
        val g = CarKit.Grid(r)
        val inner = g.inner
        if (inner.width() > inner.height() * 1.2f) {
            val w = inner.width() - 2 * g.gap
            val timeW = w * 0.34f
            val tempsW = w * 0.28f
            val x2 = inner.left + timeW + g.gap
            val x3 = inner.right - tempsW
            val time = CarKit.platter(c, RectF(inner.left, inner.top, inner.left + timeW, inner.bottom), g, fill)
            val clockH = time.height() * 0.62f
            clock(c, RectF(time.left, time.centerY() - clockH / 2, time.right, time.centerY() + clockH / 2), nowMs)
            weather(c, CarKit.platter(c, RectF(x2, inner.top, x3 - g.gap, inner.bottom), g, fill), units, nowMs)
            temps(c, CarKit.platter(c, RectF(x3, inner.top, inner.right, inner.bottom), g, fill), s, units)
        } else {
            val h = inner.height() - 2 * g.gap
            val y1 = inner.top + h * 0.24f
            val y2 = y1 + g.gap + h * 0.36f
            clock(c, CarKit.platter(c, RectF(inner.left, inner.top, inner.right, y1), g, fill), nowMs)
            weather(c, CarKit.platter(c, RectF(inner.left, y1 + g.gap, inner.right, y2), g, fill), units, nowMs)
            temps(c, CarKit.platter(c, RectF(inner.left, y2 + g.gap, inner.right, inner.bottom), g, fill), s, units)
        }
    }

    // ---- time ----------------------------------------------------------------------------------------

    private fun clock(c: Canvas, b: RectF, nowMs: Long) {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val shownHour = if (is24) hour else (hour % 12).let { if (it == 0) 12 else it }
        val time = if (is24) "%02d:%02d".format(shownHour, cal.get(Calendar.MINUTE)) else "%d:%02d".format(shownHour, cal.get(Calendar.MINUTE))
        val h = b.height()
        var size = h * 0.62f
        number(size)
        while (text.measureText(time) > b.width() * 0.84f && size > 10f) {
            size *= 0.94f
            number(size)
        }
        val baseline = b.top + h * 0.62f
        c.drawText(time, b.left, baseline, text)
        if (!is24) {
            val w = text.measureText(time)
            label(size * 0.24f, Colors.DIM)
            c.drawText(if (hour < 12) "AM" else "PM", b.left + w + size * 0.08f, baseline, text)
        }
        // A short bar in the lights' colour under the time.
        fill.color = Colors.LIGHT
        c.drawRect(b.left, baseline + h * 0.08f, b.left + b.width() * 0.18f, baseline + h * 0.08f + h * 0.025f, fill)
        label(h * 0.13f, Colors.FG)
        val date = SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date(nowMs))
        fit(date, b.width())
        c.drawText(date, b.left, b.bottom - h * 0.02f, text)
    }

    // ---- weather ---------------------------------------------------------------------------------------

    /**
     * The weather panel: the temperature now, large, with the sky beside it as a drawn glyph and the
     * high and low under it, then a hairline and the next hours as a row of columns. The hours used to
     * spell their condition out, which ran one word into the next, so each column now carries a glyph.
     * The cat, when it's on, sits in the bottom-right corner and the hours stop short of it.
     */
    private fun weather(c: Canvas, b: RectF, units: Units, nowMs: Long) {
        val h = b.height()
        label(h * 0.09f)
        c.drawText("WEATHER", b.left, b.top + h * 0.09f, text)

        val f = Weather.current
        if (f == null) {
            label(h * 0.11f, Colors.FG)
            text.letterSpacing = 0f
            CarKit.wrapped(c, if (Weather.failed) "Needs an internet connection" else "Loading…", b.left, b.top + h * 0.3f, b.width(), text, maxLines = 3)
            // The cat needs no forecast, and this is the emptiest the panel ever looks.
            cat(c, b, b.bottom - h * 0.26f, nowMs)
            return
        }

        // The temperature now, with the sky beside it. The glyph is as tall as the digits.
        val big = h * 0.34f
        number(big)
        val t = temp(f.tempC, units)
        val tw = text.measureText(t)
        val heroBase = b.top + h * 0.40f
        c.drawText(t, b.left, heroBase, text)
        glyph.draw(c, f.code, b.left + tw + big * 0.46f, heroBase - big * 0.3f, big * 0.62f, Colors.LIGHT, stroke)

        label(h * 0.1f, Colors.FG)
        val sky = Weather.words(f.code)
        fit(sky, b.width() * 0.6f)
        c.drawText(sky, b.left, b.top + h * 0.53f, text)
        if (f.highC != null && f.lowC != null) {
            label(h * 0.082f)
            val range = "HIGH ${temp(f.highC, units)}   LOW ${temp(f.lowC, units)}"
            fit(range, b.width() * 0.6f)
            c.drawText(range, b.left, b.top + h * 0.63f, text)
        }

        // The cat first, so the hours know how much room is left beside it.
        val hours = b.bottom - h * 0.26f
        val catLeft = cat(c, b, hours, nowMs)
        fill.color = Colors.GRID
        c.drawRect(b.left, hours - h * 0.04f, catLeft, hours - h * 0.04f + maxOf(1f, h * 0.008f), fill)
        nextHours(c, RectF(b.left, hours, catLeft, b.bottom), units)
    }

    /** The hours ahead, each its own column: the hour, the sky as a glyph, the temperature. */
    private fun nextHours(c: Canvas, b: RectF, units: Units) {
        val all = Weather.current?.hours.orEmpty()
        if (all.isEmpty() || b.width() <= 0f) return
        val h = b.height()
        // Only as many columns as stay readable: a temperature and a glyph need about this much.
        val minCol = h * 0.52f
        val n = all.size.coerceAtMost(maxOf(1, (b.width() / minCol).toInt()))
        val hours = all.take(n)
        val cw = b.width() / n
        hours.forEachIndexed { i, hr ->
            val cx = b.left + cw * i + cw / 2
            label(h * 0.2f, Colors.DIM, Paint.Align.CENTER)
            val hourText = if (is24) "%02d".format(hr.hour) else "${(hr.hour % 12).let { if (it == 0) 12 else it }}${if (hr.hour < 12) "a" else "p"}"
            c.drawText(hourText, cx, b.top + h * 0.2f, text)
            glyph.draw(c, hr.code, cx, b.top + h * 0.52f, minOf(h * 0.34f, cw * 0.5f), Colors.DIM, stroke)
            number(h * 0.28f, Colors.FG, Paint.Align.CENTER)
            c.drawText(temp(hr.tempC, units), cx, b.bottom, text)
        }
    }

    /**
     * The cat in the bottom-right corner, as tall as the row of hours beside it. Returns where the
     * hours must stop, which is the panel's right edge when the cat is off.
     */
    private fun cat(c: Canvas, b: RectF, hoursTop: Float, nowMs: Long): Float {
        val fps = Prefs.catFps(app).fps
        if (fps <= 0) return b.right
        // Four lines, sized to fill the hours row and no more.
        mono.textSize = (b.bottom - hoursTop) / 4f / 1.02f
        mono.color = Colors.DIM
        val width = AsciiCat.draw(c, b.right, b.bottom, mono, nowMs, fps)
        return b.right - width - b.height() * 0.04f
    }
    // ---- temperatures ----------------------------------------------------------------------------------

    private fun temps(c: Canvas, b: RectF, s: Snapshot, units: Units) {
        val rows = listOf(
            Triple("OIL", s.oilC, Range(40f, 140f, hot = 130f)),
            Triple("COOLANT", s.coolantC, Range(40f, 120f, hot = 105f)),
            Triple("INTAKE", s.intakeC, Range(-10f, 60f, hot = 55f)),
            Triple("OUTSIDE", s.ambientC, Range(-20f, 45f, hot = null)),
        )
        val rowH = b.height() / rows.size
        rows.forEachIndexed { i, (name, cel, range) ->
            val row = RectF(b.left, b.top + i * rowH, b.right, b.top + (i + 1) * rowH)
            val h = row.height()
            label(h * 0.2f)
            c.drawText(name, row.left, row.top + h * 0.24f, text)
            val hot = cel != null && range.hot != null && cel >= range.hot
            number(h * 0.38f, if (cel == null) Colors.DIM else if (hot) Colors.RED else Colors.FG, Paint.Align.RIGHT)
            c.drawText(temp(cel, units), row.right, row.top + h * 0.42f, text)
            // A bar of upright ticks, lit in the lights' colour; red when it's too hot.
            val n = 20
            val top = row.top + h * 0.56f
            val bottom = row.top + h * 0.78f
            val pitch = row.width() / n
            val frac = cel?.let { ((it - range.min) / (range.max - range.min)).coerceIn(0f, 1f) } ?: 0f
            val lit = (frac * n).roundToInt()
            for (k in 0 until n) {
                fill.color = when {
                    k >= lit -> Colors.GRID
                    hot -> Colors.RED
                    else -> Colors.LIGHT
                }
                c.drawRect(row.left + k * pitch + pitch * 0.15f, top, row.left + k * pitch + pitch * 0.85f, bottom, fill)
            }
        }
    }

    private data class Range(val min: Float, val max: Float, val hot: Float?)

    // ---- shared ----------------------------------------------------------------------------------------

    /** Shrinks the current text size until [s] fits in [width]. */
    private fun fit(s: String, width: Float) {
        while (text.measureText(s) > width && text.textSize > 8f) text.textSize *= 0.94f
    }

    private fun temp(cel: Float?, units: Units): String =
        cel?.let { if (units == Units.MPH) "${(it * 9 / 5 + 32).roundToInt()}°" else "${it.roundToInt()}°" } ?: "–"

    private fun label(size: Float, color: Int = Colors.DIM, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = labels; text.letterSpacing = 0.06f; text.textSize = size; text.color = color; text.textAlign = align
    }

    private fun number(size: Float, color: Int = Colors.FG, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = numbers; text.letterSpacing = 0f; text.textSize = size; text.color = color; text.textAlign = align
    }
}
