package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.format.DateFormat
import io.github.byjoelsamuel.drivesanity.nav.Weather
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The "Clock" car screen: the time and date on the left, the weather where the car is in the middle with the next
 * six hours under it, and the engine's temperatures on the right (oil, coolant, intake and outside, each with a bar).
 * Large type throughout, since it's read at a glance. On a tall screen the three parts stack.
 */
class ClockPainter(context: Context) {
    private val app = context.applicationContext
    private val numbers = Fonts.dashNumbers(context)
    private val labels = Fonts.dashLabels(context)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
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
        val pad = r.height() * 0.06f
        val inner = RectF(r.left + pad, r.top + pad, r.right - pad, r.bottom - pad)
        if (inner.width() > inner.height() * 1.2f) {
            val w = inner.width()
            val gap = w * 0.04f
            val timeW = w * 0.36f
            val tempsW = w * 0.28f
            val time = RectF(inner.left, inner.top, inner.left + timeW, inner.top + inner.height() * 0.6f)
            val weather = RectF(time.right + gap, inner.top, inner.right - tempsW - gap, inner.top + inner.height() * 0.6f)
            val hours = RectF(inner.left, inner.top + inner.height() * 0.68f, inner.right - tempsW - gap, inner.bottom)
            val temps = RectF(inner.right - tempsW, inner.top, inner.right, inner.bottom)
            clock(c, time, nowMs)
            now(c, weather, units)
            nextHours(c, hours, units)
            divider(c, temps.left - gap / 2, inner.top, inner.bottom)
            temps(c, temps, s, units)
        } else {
            val h = inner.height()
            clock(c, RectF(inner.left, inner.top, inner.right, inner.top + h * 0.24f), nowMs)
            now(c, RectF(inner.left, inner.top + h * 0.28f, inner.right, inner.top + h * 0.42f), units)
            nextHours(c, RectF(inner.left, inner.top + h * 0.45f, inner.right, inner.top + h * 0.58f), units)
            temps(c, RectF(inner.left, inner.top + h * 0.62f, inner.right, inner.bottom), s, units)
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
        c.drawText(SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date(nowMs)), b.left, b.bottom - h * 0.02f, text)
    }

    // ---- weather ---------------------------------------------------------------------------------------

    private fun now(c: Canvas, b: RectF, units: Units) {
        val h = b.height()
        val f = Weather.current
        label(h * 0.13f)
        c.drawText("WEATHER", b.left, b.top + h * 0.13f, text)
        if (f == null) {
            label(h * 0.13f, Colors.FG)
            val msg = if (Weather.failed) "Needs an internet connection" else "Loading…"
            c.drawText(msg, b.left, b.top + h * 0.45f, text)
            return
        }
        number(h * 0.42f)
        val t = temp(f.tempC, units)
        c.drawText(t, b.left, b.top + h * 0.6f, text)
        label(h * 0.15f, Colors.FG)
        c.drawText(Weather.words(f.code), b.left, b.top + h * 0.8f, text)
        if (f.highC != null && f.lowC != null) {
            label(h * 0.12f)
            c.drawText("HIGH ${temp(f.highC, units)}   LOW ${temp(f.lowC, units)}", b.left, b.bottom - h * 0.02f, text)
        }
    }

    private fun nextHours(c: Canvas, b: RectF, units: Units) {
        val hours = Weather.current?.hours.orEmpty()
        if (hours.isEmpty()) return
        val n = hours.size
        val cw = b.width() / n
        val h = b.height()
        hours.forEachIndexed { i, hr ->
            val x = b.left + i * cw
            label(h * 0.2f)
            val hourText = if (is24) "%02d".format(hr.hour) else "${(hr.hour % 12).let { if (it == 0) 12 else it }}${if (hr.hour < 12) "a" else "p"}"
            c.drawText(hourText, x, b.top + h * 0.24f, text)
            number(h * 0.32f)
            c.drawText(temp(hr.tempC, units), x, b.top + h * 0.62f, text)
            label(h * 0.17f)
            c.drawText(short(Weather.words(hr.code)), x, b.top + h * 0.92f, text)
        }
    }

    private fun short(words: String) = when (words) {
        "Mostly clear" -> "Clear"
        "Partly cloudy" -> "Cloudy"
        "Snow showers" -> "Snow"
        "Thunderstorm" -> "Storm"
        else -> words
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

    private fun divider(c: Canvas, x: Float, top: Float, bottom: Float) {
        fill.color = Colors.GRID
        c.drawRect(x - 1f, top, x + 1f, bottom, fill)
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
