package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.format.DateFormat
import io.github.byjoelsamuel.drivesanity.nav.Weather
import io.github.byjoelsamuel.drivesanity.nav.WeatherGlyph
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The "Clock" car screen: the oil, intake and outside temperatures in a slim strip across the top; under it the
 * time and date, and the weather where the car is on a flip board that turns between now, the hours ahead and
 * today. The cards are tinted glass over a soft wash of colour taken from the weather outside. On a tall screen the
 * clock and the weather stack.
 */
class ClockPainter(context: Context) {
    private val app = context.applicationContext
    private val numbers = Fonts.dashNumbers(context)
    private val labels = Fonts.dashLabels(context)
    private val thin = Fonts.light(context)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG)

    // Ours alone: the car and the phone draw their screens on different threads.
    private val glyph = WeatherGlyph()
    private val board = FlipBoard()
    private val artFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private var is24 = true
    private var checked24At = 0L

    fun draw(c: Canvas, r: RectF, s: Snapshot, units: Units, full: RectF = r, nowMs: Long = System.currentTimeMillis()) {
        Weather.want(s.position, nowMs)
        sky(c, full, s, nowMs)
        if (nowMs - checked24At > 10_000) {
            is24 = DateFormat.is24HourFormat(app)
            checked24At = nowMs
        }
        val g = CarKit.Grid(r)
        val inner = g.inner
        val wide = g.pane != CarKit.Pane.TALL
        // The engine's temperatures in a slim strip across the top, then the clock and the weather side by side
        // (stacked on a tall screen).
        val stripH = inner.height() * if (wide) 0.2f else 0.1f
        temps(c, glass(c, RectF(inner.left, inner.top, inner.right, inner.top + stripH), g, padY = g.pad * 0.5f), s, units)
        val rest = RectF(inner.left, inner.top + stripH + g.gap, inner.right, inner.bottom)
        if (wide) {
            val clockW = (rest.width() - g.gap) * if (g.pane == CarKit.Pane.SPLIT) 0.52f else 0.4f
            clock(c, glass(c, RectF(rest.left, rest.top, rest.left + clockW, rest.bottom), g), nowMs)
            weather(c, RectF(rest.left + clockW + g.gap, rest.top, rest.right, rest.bottom), g, units, nowMs)
        } else {
            val clockH = rest.height() * 0.36f
            clock(c, glass(c, RectF(rest.left, rest.top, rest.right, rest.top + clockH), g), nowMs)
            weather(c, RectF(rest.left, rest.top + clockH + g.gap, rest.right, rest.bottom), g, units, nowMs)
        }
    }

    // ---- background and glass --------------------------------------------------------------------------

    /**
     * The background: the screen's dark grey washed with two soft, out-of-focus pools of colour from the weather
     * outside ([WeatherSky]), one for the sky and one for how warm it is. Without a forecast the car's own outside
     * temperature sets the warmth. The pools drift a few percent over a couple of minutes, too slowly to catch the eye.
     */
    private fun sky(c: Canvas, full: RectF, s: Snapshot, nowMs: Long) {
        fill.shader = null
        fill.color = Colors.BG
        c.drawRect(full, fill)
        val f = Weather.current
        val warmth = WeatherSky.warmth(f?.tempC ?: s.ambientC)
        val sky = WeatherSky.sky(f?.code, warmth)
        val big = maxOf(full.width(), full.height())
        val drift = sin(nowMs / DRIFT_MS * 2 * PI).toFloat() * full.width() * 0.04f
        pool(c, full, full.left + full.width() * 0.22f + drift, full.top + full.height() * 0.05f, big * 0.7f, sky, 0.62f)
        pool(c, full, full.right - full.width() * 0.18f - drift, full.bottom, big * 0.62f, warmth, 0.5f)
        fill.shader = null
    }

    private fun pool(c: Canvas, full: RectF, x: Float, y: Float, radius: Float, color: Int, strength: Float) {
        val inner = Color.argb((strength * 255).toInt(), Color.red(color), Color.green(color), Color.blue(color))
        fill.shader = RadialGradient(x, y, radius, inner, Color.argb(0, Color.red(color), Color.green(color), Color.blue(color)), Shader.TileMode.CLAMP)
        c.drawRect(full, fill)
    }

    /**
     * A card of tinted glass over [b]: the platter colour, part see-through so the weather's colour shows through,
     * a faint sheen across the top half and a hairline edge catching the light. Returns the space inside it.
     */
    private fun glass(c: Canvas, b: RectF, g: CarKit.Grid, padY: Float = g.pad): RectF {
        fill.shader = null
        fill.color = Color.argb(GLASS_ALPHA, Color.red(CarKit.PLATTER), Color.green(CarKit.PLATTER), Color.blue(CarKit.PLATTER))
        c.drawRoundRect(b, g.radius, g.radius, fill)
        fill.shader = LinearGradient(0f, b.top, 0f, b.top + b.height() * 0.5f, Color.argb(20, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawRoundRect(b, g.radius, g.radius, fill)
        fill.shader = null
        val edge = maxOf(1f, g.radius * 0.05f)
        stroke.style = Paint.Style.STROKE
        stroke.strokeWidth = edge
        stroke.color = Color.argb(36, 255, 255, 255)
        c.drawRoundRect(b.left + edge / 2, b.top + edge / 2, b.right - edge / 2, b.bottom - edge / 2, g.radius, g.radius, stroke)
        return RectF(b.left + g.pad, b.top + padY, b.right - g.pad, b.bottom - padY)
    }

    // ---- time ----------------------------------------------------------------------------------------

    /**
     * The clock: the date in small capitals, then the time large in the thin weight of the app's typeface (a 24-hour
     * clock shows 08:05, a 12-hour one 8:05 with AM or PM beside it, as the phone is set), its colon in the lights'
     * colour. Under it a row of twelve ticks fills through the minute, one every five seconds.
     */
    private fun clock(c: Canvas, b: RectF, nowMs: Long) {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val h = b.height()
        label(h * 0.1f)
        text.letterSpacing = 0.14f
        val date = SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date(nowMs)).uppercase(Locale.getDefault())
        fit(date, b.width())
        c.drawText(date, b.left, b.top + h * 0.1f, text)

        val hh = if (is24) "%02d".format(hour) else ((hour % 12).takeIf { it != 0 } ?: 12).toString()
        val mm = "%02d".format(cal.get(Calendar.MINUTE))
        val ampm = if (hour < 12) "AM" else "PM"
        var size = h * 0.6f
        fun width(): Float {
            face(size)
            val digits = text.measureText("$hh:$mm")
            return if (is24) digits else digits + size * 0.06f + size * 0.22f * 1.6f
        }
        while (width() > b.width() && size > 10f) size *= 0.95f
        face(size)
        val baseline = b.top + h * 0.74f
        var x = b.left
        c.drawText(hh, x, baseline, text)
        x += text.measureText(hh)
        text.color = Colors.LIGHT
        c.drawText(":", x, baseline, text)
        x += text.measureText(":")
        text.color = Colors.FG
        c.drawText(mm, x, baseline, text)
        x += text.measureText(mm)
        if (!is24) {
            label(size * 0.22f, Colors.DIM)
            c.drawText(ampm, x + size * 0.06f, baseline, text)
        }

        // The seconds, as a thin bar of ticks under the time.
        val n = 12
        val lit = cal.get(Calendar.SECOND) / 5 + 1
        val top = b.bottom - h * 0.05f
        val pitch = b.width() / n
        for (k in 0 until n) {
            fill.color = if (k < lit) Colors.LIGHT else Colors.GRID
            c.drawRect(b.left + k * pitch + pitch * 0.12f, top, b.left + k * pitch + pitch * 0.88f, b.bottom, fill)
        }
    }

    // ---- weather ---------------------------------------------------------------------------------------

    /**
     * The weather card, over [outer]. Until there's a forecast it's a plain platter saying so. After that it's a
     * flip board ([FlipBoard]) that turns between three pictures: the weather now, the hours ahead, and today.
     * Each has a dithered picture behind crisp text, like a printed poster on a roadside sign.
     */
    private fun weather(c: Canvas, outer: RectF, g: CarKit.Grid, units: Units, nowMs: Long) {
        val f = Weather.current
        if (f == null) {
            val b = glass(c, outer, g)
            val h = b.height()
            label(h * 0.09f)
            c.drawText("WEATHER", b.left, b.top + h * 0.09f, text)
            label(h * 0.11f, Colors.FG)
            text.letterSpacing = 0f
            CarKit.wrapped(c, if (Weather.failed) "Needs an internet connection" else "Loading…", b.left, b.top + h * 0.3f, b.width(), text, maxLines = 3)
            return
        }
        glass(c, outer, g)
        val key = "${f.fetchedMs}|$units|$is24|${Colors.LIGHT}"
        board.draw(c, outer, g.radius, key, nowMs) { fc, i ->
            // The face's canvas starts at the card's corner, so the padding is the only offset.
            val b = RectF(g.pad, g.pad, outer.width() - g.pad, outer.height() - g.pad)
            val cell = maxOf(2f, outer.height() / 70f)
            val ink = Colors.mix(Colors.LIGHT, CarKit.PLATTER, 0.55f)
            when (i) {
                0 -> faceNow(fc, b, f, units, cell, ink)
                1 -> faceHours(fc, b, f, units, cell, ink)
                else -> faceToday(fc, b, f, units, cell, ink)
            }
        }
    }

    /** The weather now: the temperature large, the sky as a big picture beside it, and the high and low. */
    private fun faceNow(c: Canvas, b: RectF, f: Weather.Forecast, units: Units, cell: Float, ink: Int) {
        val h = b.height()
        // A dithered horizon along the bottom, densest at the edge.
        FlipBoard.dither(c, b, cell, ink, fill) { art ->
            art.drawRect(b.left, b.top + h * 0.7f, b.right, b.bottom, artPaint(b.top + h * 0.7f, b.bottom, 0f, 0.6f))
        }
        label(h * 0.09f)
        c.drawText("WEATHER NOW", b.left, b.top + h * 0.09f, text)
        val icon = minOf(h * 0.46f, b.width() * 0.36f)
        glyph.draw(c, f.code, b.right - icon / 2, b.top + h * 0.36f, icon, Colors.LIGHT, fill)
        number(h * 0.34f)
        val t = temp(f.tempC, units)
        fit(t, b.width() - icon - h * 0.04f)
        c.drawText(t, b.left, b.top + h * 0.42f, text)
        label(h * 0.1f, Colors.FG)
        val sky = Weather.words(f.code)
        fit(sky, b.width())
        c.drawText(sky, b.left, b.top + h * 0.56f, text)
        if (f.highC != null && f.lowC != null) {
            label(h * 0.082f)
            val range = "HIGH ${temp(f.highC, units)}   LOW ${temp(f.lowC, units)}"
            fit(range, b.width())
            c.drawText(range, b.left, b.top + h * 0.66f, text)
        }
    }

    /** The hours ahead: their temperatures as a dithered hill, and under it a column per hour. */
    private fun faceHours(c: Canvas, b: RectF, f: Weather.Forecast, units: Units, cell: Float, ink: Int) {
        val h = b.height()
        label(h * 0.09f)
        c.drawText("NEXT HOURS", b.left, b.top + h * 0.09f, text)
        val cols = RectF(b.left, b.top + h * 0.56f, b.right, b.bottom)
        val shown = f.hours.take(hourCount(cols))
        if (shown.isEmpty()) return
        val cw = b.width() / shown.size
        val lo = shown.minOf { it.tempC }
        val hi = maxOf(shown.maxOf { it.tempC }, lo + 4f)
        val chartTop = b.top + h * 0.17f
        val chartBottom = b.top + h * 0.5f
        fun y(t: Float) = chartBottom - (t - lo) / (hi - lo) * (chartBottom - chartTop) * 0.85f
        FlipBoard.dither(c, RectF(b.left, chartTop, b.right, chartBottom), cell, ink, fill) { art ->
            val hill = Path()
            hill.moveTo(b.left, chartBottom)
            hill.lineTo(b.left, y(shown.first().tempC))
            shown.forEachIndexed { i, hr -> hill.lineTo(b.left + cw * i + cw / 2, y(hr.tempC)) }
            hill.lineTo(b.right, y(shown.last().tempC))
            hill.lineTo(b.right, chartBottom)
            hill.close()
            art.drawPath(hill, artPaint(chartTop, chartBottom, 0.75f, 0.2f))
        }
        nextHours(c, cols, shown, units)
    }

    /** Today, poster-sized: the sky large on the left over a dithered glow, and the words and the day's range. */
    private fun faceToday(c: Canvas, b: RectF, f: Weather.Forecast, units: Units, cell: Float, ink: Int) {
        val h = b.height()
        val icon = minOf(h * 0.7f, b.width() * 0.42f)
        val cx = b.left + icon / 2
        val cy = b.centerY() + h * 0.04f
        val glow = icon * 0.62f
        FlipBoard.dither(c, RectF(cx - glow, cy - glow, cx + glow, cy + glow), cell, ink, fill) { art ->
            artFill.shader = RadialGradient(cx, cy, glow, Color.argb(150, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            art.drawCircle(cx, cy, glow, artFill)
        }
        glyph.draw(c, f.code, cx, cy, icon, Colors.LIGHT, fill)
        val x = b.left + icon + h * 0.08f
        val w = b.right - x
        label(h * 0.09f)
        c.drawText("TODAY", x, b.top + h * 0.09f, text)
        label(h * 0.12f, Colors.FG)
        text.letterSpacing = 0f
        val words = Weather.words(f.code)
        fit(words, w)
        c.drawText(words, x, b.top + h * 0.32f, text)
        if (f.highC != null && f.lowC != null) {
            label(h * 0.08f)
            c.drawText("HIGH", x, b.top + h * 0.62f, text)
            c.drawText("LOW", x, b.top + h * 0.88f, text)
            val room = w - text.measureText("HIGH") - h * 0.06f
            val high = temp(f.highC, units)
            val low = temp(f.lowC, units)
            number(h * 0.2f, Colors.FG, Paint.Align.RIGHT)
            fit(if (high.length >= low.length) high else low, room)
            val size = text.textSize
            c.drawText(high, b.right, b.top + h * 0.66f, text)
            number(size, Colors.DIM, Paint.Align.RIGHT)
            c.drawText(low, b.right, b.top + h * 0.92f, text)
        }
    }

    /** White fading from [from] (0 to 1 opaque) at [top] to [to] at [bottom]: art for [FlipBoard.dither]. */
    private fun artPaint(top: Float, bottom: Float, from: Float, to: Float): Paint {
        artFill.shader = LinearGradient(
            0f, top, 0f, bottom,
            Color.argb((from * 255).toInt(), 255, 255, 255),
            Color.argb((to * 255).toInt(), 255, 255, 255),
            Shader.TileMode.CLAMP,
        )
        return artFill
    }

    /** How many hours fit across [b]: a temperature and a picture need about this much room each. */
    private fun hourCount(b: RectF): Int = maxOf(1, (b.width() / (b.height() * 0.52f)).toInt())

    /** The hours ahead, each its own column: the hour, the sky as a picture, the temperature. */
    private fun nextHours(c: Canvas, b: RectF, hours: List<Weather.Hour>, units: Units) {
        val h = b.height()
        val cw = b.width() / hours.size
        hours.forEachIndexed { i, hr ->
            val cx = b.left + cw * i + cw / 2
            label(h * 0.2f, Colors.DIM, Paint.Align.CENTER)
            val hourText = if (is24) "%02d".format(hr.hour) else "${(hr.hour % 12).let { if (it == 0) 12 else it }}${if (hr.hour < 12) "a" else "p"}"
            c.drawText(hourText, cx, b.top + h * 0.2f, text)
            glyph.draw(c, hr.code, cx, b.top + h * 0.52f, minOf(h * 0.34f, cw * 0.5f), Colors.DIM, fill)
            number(h * 0.28f, Colors.FG, Paint.Align.CENTER)
            c.drawText(temp(hr.tempC, units), cx, b.bottom, text)
        }
    }

    // ---- temperatures ----------------------------------------------------------------------------------

    /** Oil, intake and outside temperature side by side across the top strip, each a name, a number and a bar. */
    private fun temps(c: Canvas, b: RectF, s: Snapshot, units: Units) {
        val cells = listOf(
            Triple("OIL", s.oilC, Range(40f, 140f, hot = 130f)),
            Triple("INTAKE", s.intakeC, Range(-10f, 60f, hot = 55f)),
            Triple("OUTSIDE", s.ambientC, Range(-20f, 45f, hot = null)),
        )
        val gap = b.height() * 0.5f
        val cw = (b.width() - gap * (cells.size - 1)) / cells.size
        val h = b.height()
        cells.forEachIndexed { i, (name, cel, range) ->
            val left = b.left + i * (cw + gap)
            val right = left + cw
            val hot = cel != null && range.hot != null && cel >= range.hot
            number(h * 0.62f, if (cel == null) Colors.DIM else if (hot) Colors.RED else Colors.FG, Paint.Align.RIGHT)
            val value = temp(cel, units)
            fit(value, cw * 0.6f)
            val valueW = text.measureText(value)
            c.drawText(value, right, b.top + h * 0.56f, text)
            // The name takes what's left beside the number, smaller on a narrow screen.
            label(h * 0.34f)
            fit(name, cw - valueW - h * 0.3f)
            c.drawText(name, left, b.top + h * 0.5f, text)
            // A bar of upright ticks, lit in the lights' colour; red when it's too hot.
            val n = 16
            val top = b.top + h * 0.78f
            val pitch = cw / n
            val frac = cel?.let { ((it - range.min) / (range.max - range.min)).coerceIn(0f, 1f) } ?: 0f
            val lit = (frac * n).roundToInt()
            for (k in 0 until n) {
                fill.color = when {
                    k >= lit -> Colors.GRID
                    hot -> Colors.RED
                    else -> Colors.LIGHT
                }
                c.drawRect(left + k * pitch + pitch * 0.15f, top, left + k * pitch + pitch * 0.85f, b.bottom, fill)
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

    private fun face(size: Float) {
        text.typeface = thin; text.letterSpacing = 0f; text.textSize = size; text.color = Colors.FG; text.textAlign = Paint.Align.LEFT
    }

    private fun number(size: Float, color: Int = Colors.FG, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = numbers; text.letterSpacing = 0f; text.textSize = size; text.color = color; text.textAlign = align
    }

    private companion object {
        /** How opaque the glass cards are, out of 255: enough to read on, thin enough to see the weather through. */
        const val GLASS_ALPHA = 178

        /** How long the background's colour takes to drift there and back. */
        const val DRIFT_MS = 120_000.0
    }
}
