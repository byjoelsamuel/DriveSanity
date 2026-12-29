package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * "80s Digital": a cluster of round dials lit magenta from behind, with red needles.
 *
 *  - revs and speed on two large dials; the low revs are squeezed together, so the range you drive in gets the room;
 *  - the gear and an LCD trip counter in the speed dial, an LCD speed in the rev dial;
 *  - water, oil and intake temperature on three small dials with white needles;
 *  - fuel and battery volts on two wedge-shaped gauges with green marks.
 *
 * Everything that never moves is painted once into [face] and copied each frame; only needles and numbers are drawn
 * live. The colours are part of the look, so it keeps them whatever light colour is chosen.
 */
class EightiesPainter(context: Context) {
    private val numerals = Fonts.dashNumbers(context)
    private val digits = SevenSegment()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = numerals; textSkewX = -0.12f }
    private val smooth = Smoother()
    private val path = Path()
    private val arc = RectF()

    private var face: Bitmap? = null
    private var faceFor = ""
    private var places = Places(RectF(0f, 0f, 1f, 1f))
    private var minText = 11f

    fun draw(c: Canvas, r: RectF, s: Snapshot, units: Units, full: RectF = r, clockMs: Long = SystemClock.uptimeMillis()) {
        smooth.frame()
        val g = CarKit.Grid(r, larger = false)
        minText = g.minText
        val scales = Scales(units)
        val key = "$r $full $units ${Revs.REDLINE} ${Revs.MAX}"
        if (key != faceFor) {
            places = Places(g.inner)
            face = paintFace(full, scales, units)
            faceFor = key
        }
        face?.let { c.drawBitmap(it, full.left, full.top, null) }

        val blink = clockMs / 250 % 2 == 0L
        tach(c, places.tach, s, scales, units, clockMs)
        speedo(c, places.speedo, s, scales, units)
        small(c, places.water, scales.water, scales.temp(s.coolantC), (s.coolantC ?: 0f) > 105f, blink)
        small(c, places.oil, scales.oil, scales.temp(s.oilC), (s.oilC ?: 0f) > 130f, blink)
        small(c, places.intake, scales.intake, scales.temp(s.intakeC), (s.intakeC ?: 0f) >= 70f, blink)
        wedge(c, places.fuel, s.fuelPct?.div(100f), s.fuelPct?.let { "${it.roundToInt()}%" }, (s.fuelPct ?: 100f) < 12.5f, blink)
        wedge(c, places.volts, s.volts?.let { (it - 10f) / 6f }, s.volts?.let { "%.1fV".format(it) }, s.volts != null && (s.volts < 11.8f || s.volts > 15.2f), blink)
    }

    // ---- where everything goes ----------------------------------------------------------------

    private class Dial(val x: Float, val y: Float, val r: Float)

    /** A wedge gauge's box; [mirrored] puts its needle's pin on the right. */
    private class Wedge(val box: RectF, val mirrored: Boolean)

    /** The dials' places in the clear area [b]: a cluster on ordinary screens, a row on very wide ones, a stack on tall ones. */
    private class Places(b: RectF) {
        val tach: Dial
        val speedo: Dial
        val water: Dial
        val oil: Dial
        val intake: Dial
        val fuel: Wedge
        val volts: Wedge

        init {
            val w = b.width()
            val h = b.height()
            val cx = b.centerX()
            if (w > h * 2.15f) {
                // Small dials, speed, revs, then the wedges under the third small dial.
                val s = h * 0.235f
                val d = min(h, (w - s * 4.2f) / 2.02f)
                val gap = d * 0.02f
                val left = cx - (d * 2 + gap * 3 + s * 4) / 2
                speedo = Dial(left + s * 2 + gap + d / 2, b.bottom - d / 2, d / 2)
                tach = Dial(speedo.x + d + gap, b.bottom - d / 2, d / 2)
                water = Dial(left + s, b.top + s, s)
                oil = Dial(left + s, b.bottom - s, s)
                val rx = tach.x + d / 2 + gap + s
                intake = Dial(rx, b.top + s, s)
                val wh = (h - s * 2) * 0.47f
                fuel = Wedge(RectF(rx - s * 0.9f, b.bottom - wh * 2.06f, rx + s * 0.9f, b.bottom - wh * 1.06f), false)
                volts = Wedge(RectF(rx - s * 0.9f, b.bottom - wh, rx + s * 0.9f, b.bottom), true)
            } else if (w > h * 1.15f) {
                // Speed low on the left, revs high on the right, the small dials round the speed, the wedges under the revs.
                val d = min(h * 0.68f, w / 2.5f)
                val drop = min(h - d, d * 0.52f)
                val top = b.centerY() - (d + drop) / 2
                val sr = d * 0.235f
                val out = d / 2 + sr + d * 0.015f
                val left = cx - (out + sr + d * 1.47f) / 2
                speedo = Dial(left + out + sr, top + drop + d / 2, d / 2)
                tach = Dial(speedo.x + d * 0.97f, top + d / 2, d / 2)
                fun round(deg: Float) = polar(speedo.x, speedo.y, out, deg).let { (x, y) -> Dial(x, max(y, b.top + sr), sr) }
                water = round(268f)
                oil = round(222f)
                intake = round(176f)
                val floor = speedo.y + d / 2
                val wh = min(d * 0.42f, floor - (tach.y + d * 0.46f))
                fuel = Wedge(RectF(speedo.x + d * 0.53f, floor - wh, speedo.x + d * 0.97f, floor), false)
                volts = Wedge(RectF(speedo.x + d * 1.02f, floor - wh, speedo.x + d * 1.46f, floor), true)
            } else {
                val d = min(w * 0.78f, h * 0.36f)
                tach = Dial(b.right - d / 2, b.top + d / 2, d / 2)
                speedo = Dial(b.left + d / 2, tach.y + d * 0.93f, d / 2)
                val top = speedo.y + d / 2
                val sr = min(w / 6.3f, (b.bottom - top) * 0.27f)
                val y = top + sr * 1.12f
                water = Dial(b.left + sr, y, sr)
                oil = Dial(cx, y, sr)
                intake = Dial(b.right - sr, y, sr)
                val wTop = y + sr * 1.12f
                val ww = min(w * 0.46f, (b.bottom - wTop) * 1.25f)
                fuel = Wedge(RectF(cx - ww * 1.04f, b.bottom - ww * 0.8f, cx - ww * 0.04f, b.bottom), false)
                volts = Wedge(RectF(cx + ww * 0.04f, b.bottom - ww * 0.8f, cx + ww * 1.04f, b.bottom), true)
            }
        }
    }

    // ---- scales -------------------------------------------------------------------------------

    /** A dial's scale: angles in degrees, clockwise from three o'clock, straight between the [stops]. */
    private class Scale(val name: String, val marks: List<Float>, val minor: Float, vararg val stops: Pair<Float, Float>) {
        val from = stops.first().first
        val to = stops.last().first

        fun angle(v: Float): Float {
            val x = v.coerceIn(from, to)
            val i = stops.indexOfLast { it.first <= x }.coerceIn(0, stops.size - 2)
            val (v0, a0) = stops[i]
            val (v1, a1) = stops[i + 1]
            return a0 + (a1 - a0) * (x - v0) / (v1 - v0)
        }
    }

    /** Every scale, in the driver's units. */
    private class Scales(private val units: Units) {
        private val us = units == Units.MPH
        private val low = (Revs.MAX / 4000f).roundToInt() * 1000f
        val revs = Scale("RPM", List((Revs.MAX / 1000).toInt() + 1) { it * 1000f }, 200f, 0f to 92f, low to 138f, Revs.MAX to 358f)
        val speed = if (us) {
            Scale("MPH", List(9) { it * 20f }, 5f, 0f to 128f, 160f to 360f)
        } else {
            Scale("KM/H", List(7) { it * 40f }, 10f, 0f to 128f, 240f to 360f)
        }
        val water = if (us) temps("WATER", 100f, 180f, 260f) else temps("WATER", 40f, 80f, 120f)
        val oil = if (us) temps("OIL", 100f, 210f, 320f) else temps("OIL", 40f, 100f, 160f)
        val intake = if (us) temps("INTAKE", 0f, 90f, 180f) else temps("INTAKE", 0f, 40f, 80f)

        private fun temps(name: String, a: Float, b: Float, c: Float) = Scale(name, listOf(a, b, c), 10f, a to 90f, c to 360f)

        fun temp(cel: Float?) = cel?.let { if (us) it * 9 / 5 + 32 else it }
    }

    // ---- what never moves ---------------------------------------------------------------------

    private fun paintFace(full: RectF, scales: Scales, units: Units): Bitmap {
        val bmp = Bitmap.createBitmap(max(1, full.width().roundToInt()), max(1, full.height().roundToInt()), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.translate(-full.left, -full.top)
        c.drawColor(BG)
        val p = places
        plate(c, p.tach, RED)
        ticks(c, p.tach, scales.revs)
        for (v in scales.revs.marks) numeral(c, p.tach, scales.revs, v, (v / 1000).roundToInt().toString(), p.tach.r * 0.17f, 0.67f, v >= Revs.REDLINE)
        glowText(c, "×1000 RPM", p.tach.x, p.tach.y - p.tach.r * 0.3f, max(p.tach.r * 0.085f, minText * 0.8f))
        plate(c, p.speedo, RED)
        ticks(c, p.speedo, scales.speed)
        for (v in scales.speed.marks) numeral(c, p.speedo, scales.speed, v, v.roundToInt().toString(), p.speedo.r * 0.145f, 0.63f, false)
        glowText(c, units.label, p.speedo.x, p.speedo.y - p.speedo.r * 0.3f, max(p.speedo.r * 0.1f, minText * 0.8f))
        for ((d, scale) in listOf(p.water to scales.water, p.oil to scales.oil, p.intake to scales.intake)) {
            plate(c, d, VIOLET)
            ticks(c, d, scale)
            // Not the lowest number: that corner is for the reading.
            for (v in scale.marks.drop(1)) numeral(c, d, scale, v, v.roundToInt().toString(), max(d.r * 0.2f, minText * 0.7f), 0.57f, false)
            glowText(c, scale.name, d.x + d.r * 0.38f, d.y + d.r * 0.4f, min(d.r * 0.2f, minText))
        }
        lcd(c, tripBox(p.speedo))
        lcd(c, speedBox(p.tach))
        wedgeFace(c, p.fuel, "E", "F")
        wedgeFace(c, p.volts, "10", "16")
        return bmp
    }

    /** A black face in a dark ring, a little light caught at the top, and the glow round the needle's hub. */
    private fun plate(c: Canvas, d: Dial, hub: Int) {
        fill.shader = RadialGradient(d.x, d.y - d.r * 0.15f, d.r * 1.1f, intArrayOf(RIM_LIT, RIM, BLACK), floatArrayOf(0f, 0.8f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(d.x, d.y, d.r, fill)
        fill.shader = RadialGradient(d.x, d.y - d.r * 0.55f, d.r * 1.2f, intArrayOf(SHEEN, FACE, FACE), floatArrayOf(0f, 0.75f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(d.x, d.y, d.r * 0.93f, fill)
        fill.shader = RadialGradient(d.x, d.y, d.r * 0.42f, intArrayOf(alpha(hub, 190), alpha(hub, 90), alpha(hub, 0)), floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(d.x, d.y, d.r * 0.42f, fill)
        fill.shader = null
        fill.color = Colors.mix(BLACK, hub, 0.3f)
        c.drawCircle(d.x, d.y, d.r * 0.13f, fill)
    }

    private fun ticks(c: Canvas, d: Dial, scale: Scale) {
        val n = ((scale.to - scale.from) / scale.minor).roundToInt()
        for (i in 0..n) {
            val v = scale.from + i * scale.minor
            val major = scale.marks.any { abs(it - v) < scale.minor * 0.1f }
            val hot = scale.name == "RPM" && v >= Revs.REDLINE
            line.strokeWidth = d.r * (if (major) 0.026f else 0.013f)
            line.color = if (hot) RED_LIT else PINK
            glowRay(c, d, scale.angle(v), if (major) 0.79f else 0.83f, 0.885f, if (hot) RED else MAGENTA)
        }
        if (scale.name != "RPM") return
        arc.set(d.x - d.r * 0.885f, d.y - d.r * 0.885f, d.x + d.r * 0.885f, d.y + d.r * 0.885f)
        line.color = RED
        line.strokeWidth = d.r * 0.022f
        val a = scale.angle(Revs.REDLINE)
        c.drawArc(arc, a, scale.angle(scale.to) - a, false, line)
    }

    private fun numeral(c: Canvas, d: Dial, scale: Scale, v: Float, label: String, size: Float, at: Float, hot: Boolean) {
        val (x, y) = polar(d.x, d.y, d.r * at, scale.angle(v))
        glowText(c, label, x, y + size * 0.36f, size, if (hot) RED else MAGENTA, if (hot) RED_LIT else PINK)
    }

    private fun glowText(c: Canvas, s: String, x: Float, y: Float, size: Float, glow: Int = MAGENTA, color: Int = PINK, align: Paint.Align = Paint.Align.CENTER) {
        text.textSize = size
        text.textAlign = align
        text.color = color
        text.setShadowLayer(size * 0.45f, 0f, 0f, glow)
        c.drawText(s, x, y, text)
        c.drawText(s, x, y, text)
        text.clearShadowLayer()
    }

    private fun lcd(c: Canvas, b: RectF) {
        fill.color = LCD
        c.drawRoundRect(b, b.height() * 0.12f, b.height() * 0.12f, fill)
    }

    /** A rounded triangle with green marks round the needle's pin. */
    private fun wedgeFace(c: Canvas, w: Wedge, low: String, high: String) {
        val b = w.box
        path.reset()
        val k = b.width() * 0.1f
        path.moveTo(b.left + k, b.bottom)
        path.quadTo(b.left, b.bottom, b.left + k * 0.25f, b.bottom - k * 1.3f)
        path.quadTo(b.left + b.width() * 0.16f, b.top + b.height() * 0.3f, b.centerX() - k, b.top + k * 0.2f)
        path.quadTo(b.centerX(), b.top - k * 0.3f, b.centerX() + k, b.top + k * 0.2f)
        path.quadTo(b.right - b.width() * 0.16f, b.top + b.height() * 0.3f, b.right - k * 0.25f, b.bottom - k * 1.3f)
        path.quadTo(b.right, b.bottom, b.right - k, b.bottom)
        path.close()
        fill.shader = RadialGradient(b.centerX(), b.top + b.height() * 0.25f, b.width() * 0.8f, intArrayOf(GREEN_SHEEN, FACE), null, Shader.TileMode.CLAMP)
        c.drawPath(path, fill)
        fill.shader = null
        line.color = RIM_LIT
        line.strokeWidth = max(1f, b.width() * 0.012f)
        c.drawPath(path, line)
        val pin = pin(w)
        for (i in 0..4) {
            line.strokeWidth = pin.r * (if (i % 2 == 0) 0.05f else 0.03f)
            line.color = GREEN_LIT
            glowRay(c, pin, wedgeAngle(w, i / 4f), 0.86f, 1f, GREEN)
        }
        val size = max(minText * 0.72f, pin.r * 0.16f)
        for ((f, s) in listOf(0f to low, 1f to high)) {
            val (x, y) = polar(pin.x, pin.y, pin.r * 0.7f, wedgeAngle(w, f))
            glowText(c, s, x, y + size * 0.36f, size, GREEN, GREEN_LIT)
        }
        line.color = alpha(RED, 110)
        line.strokeWidth = max(1f, pin.r * 0.02f)
        c.drawCircle(pin.x, pin.y, pin.r * 0.14f, line)
    }

    // ---- what moves ---------------------------------------------------------------------------

    private fun tach(c: Canvas, d: Dial, s: Snapshot, scales: Scales, units: Units, clockMs: Long) {
        if ((s.rpm ?: 0f) >= Revs.REDLINE && clockMs / 90 % 2 == 0L) {
            // The whole rim flashes: time to change up.
            line.color = RED
            line.strokeWidth = d.r * 0.05f
            c.drawCircle(d.x, d.y, d.r * 0.96f, line)
        }
        val b = speedBox(d)
        val size = b.height() * 0.72f
        val speed = s.speedMps?.let { units.speed(it).roundToInt().toString() } ?: ""
        lcdDigits(c, speed, b, size, 3)
        needle(c, d, scales.revs.angle(s.rpm ?: 0f), s.rpm != null, RED, HOT)
    }

    private fun speedo(c: Canvas, d: Dial, s: Snapshot, scales: Scales, units: Units) {
        glowText(c, s.gearText, d.x + d.r * 0.5f, d.y + d.r * 0.48f, d.r * 0.36f)
        val b = tripBox(d)
        val trip = (units.distance(s.tripM) * 10).toInt().coerceIn(0, 99_999)
        lcdDigits(c, "${trip / 10}.${trip % 10}", b, b.height() * 0.72f, 5)
        val v = smooth.ease("speed", s.speedMps, 0.18f)
        needle(c, d, scales.speed.angle(v?.let { units.speed(it).toFloat() } ?: 0f), v != null, RED, HOT)
    }

    private fun small(c: Canvas, d: Dial, scale: Scale, v: Float?, hot: Boolean, blink: Boolean) {
        val size = min(d.r * 0.3f, max(minText, d.r * 0.26f))
        val shown = if (hot && !blink) "" else v?.let { "${it.roundToInt()}°" } ?: "–"
        glowText(c, shown, d.x + d.r * 0.36f, d.y + d.r * 0.4f + size * 1.02f, size, if (hot) RED else VIOLET, if (hot) RED_LIT else Color.WHITE)
        if (hot) {
            line.color = RED
            line.strokeWidth = d.r * 0.05f
            c.drawCircle(d.x, d.y, d.r * 0.96f, line)
        }
        needle(c, d, scale.angle(v ?: scale.from), v != null, if (hot) RED else MAGENTA, if (hot) HOT else Color.WHITE)
    }

    private fun wedge(c: Canvas, w: Wedge, frac: Float?, value: String?, warn: Boolean, blink: Boolean) {
        val pin = pin(w)
        val size = max(minText * 0.9f, pin.r * 0.17f)
        // The value sits in the corner the needle never reaches.
        val x = if (w.mirrored) w.box.left + w.box.width() * 0.13f else w.box.right - w.box.width() * 0.13f
        val shown = if (warn && !blink) "" else value ?: "–"
        glowText(c, shown, x, w.box.bottom - size * 0.35f, size, if (warn) RED else GREEN, if (warn) RED_LIT else GREEN_LIT, if (w.mirrored) Paint.Align.LEFT else Paint.Align.RIGHT)
        needle(c, Dial(pin.x, pin.y, pin.r * 0.92f), wedgeAngle(w, frac?.coerceIn(0f, 1f) ?: 0f), frac != null, RED, HOT, tail = 0f, reach = 0.92f)
    }

    /** A lit needle: the same line a few times, wide and faint to thin and bright. Without a reading it's dark, at rest. */
    private fun needle(c: Canvas, d: Dial, deg: Float, on: Boolean, glow: Int, core: Int, tail: Float = 0.2f, reach: Float = 0.74f) {
        if (!on) {
            line.color = NEEDLE_OFF
            line.strokeWidth = d.r * 0.03f
            ray(c, d, deg, -tail, reach)
            return
        }
        for ((i, a) in GLOW.withIndex()) {
            line.color = alpha(glow, a)
            line.strokeWidth = d.r * (0.17f - i * 0.026f)
            ray(c, d, deg, -tail, reach)
        }
        line.color = core
        line.strokeWidth = d.r * 0.022f
        ray(c, d, deg, -tail, reach)
    }

    // ---- geometry and small helpers -----------------------------------------------------------

    private fun tripBox(d: Dial) = RectF(d.x - d.r * 0.3f, d.y + d.r * 0.62f, d.x + d.r * 0.3f, d.y + d.r * 0.79f)

    private fun speedBox(d: Dial) = RectF(d.x + d.r * 0.2f, d.y + d.r * 0.24f, d.x + d.r * 0.76f, d.y + d.r * 0.54f)

    private fun lcdDigits(c: Canvas, value: String, b: RectF, size: Float, cells: Int) {
        fill.color = LCD_ON
        val ghost = LCD_GHOST
        digits.draw(c, value, b.centerX() - SevenSegment.width(cells, size) / 2, b.centerY() - size / 2, size, cells, fill, ghost)
    }

    private fun pin(w: Wedge): Dial {
        val b = w.box
        val x = if (w.mirrored) b.right - b.width() * 0.27f else b.left + b.width() * 0.27f
        return Dial(x, b.bottom - b.height() * 0.25f, min(b.width() * 0.56f, b.height() * 0.68f))
    }

    /** From low (nearly level) to high (nearly upright), mirrored for the gauge with its pin on the right. */
    private fun wedgeAngle(w: Wedge, f: Float) = if (w.mirrored) 188f + f * 64f else 352f - f * 64f

    /** A lit mark: the glow is a blur, which is only affordable because the face is painted once. */
    private fun glowRay(c: Canvas, d: Dial, deg: Float, from: Float, to: Float, glow: Int) {
        line.setShadowLayer(d.r * 0.07f, 0f, 0f, glow)
        repeat(2) { ray(c, d, deg, from, to) }
        line.clearShadowLayer()
    }

    private fun ray(c: Canvas, d: Dial, deg: Float, from: Float, to: Float) {
        val a = Math.toRadians(deg.toDouble())
        val x = cos(a).toFloat() * d.r
        val y = sin(a).toFloat() * d.r
        c.drawLine(d.x + x * from, d.y + y * from, d.x + x * to, d.y + y * to, line)
    }

    companion object {
        val BG = Color.rgb(8, 7, 11)
        private val BLACK = Color.rgb(2, 2, 3)
        private val FACE = Color.rgb(7, 6, 9)
        private val SHEEN = Color.rgb(40, 34, 46)
        private val GREEN_SHEEN = Color.rgb(12, 38, 26)
        private val RIM = Color.rgb(20, 19, 23)
        private val RIM_LIT = Color.rgb(46, 44, 52)
        private val MAGENTA = Color.rgb(214, 48, 232)
        private val PINK = Color.rgb(255, 180, 255)
        private val VIOLET = Color.rgb(132, 60, 255)
        private val RED = Color.rgb(255, 34, 44)
        private val RED_LIT = Color.rgb(255, 128, 98)
        private val HOT = Color.rgb(255, 226, 168)
        private val GREEN = Color.rgb(40, 214, 120)
        private val GREEN_LIT = Color.rgb(190, 255, 214)
        private val NEEDLE_OFF = Color.rgb(74, 58, 72)
        private val LCD = Color.rgb(164, 168, 158)
        private val LCD_ON = Color.rgb(24, 24, 28)
        private val LCD_GHOST = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(153, 157, 148) }
        private val GLOW = intArrayOf(20, 26, 36, 60, 140)

        private fun alpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a shl 24)

        private fun polar(x: Float, y: Float, r: Float, deg: Float): Pair<Float, Float> {
            val a = Math.toRadians(deg.toDouble())
            return x + cos(a).toFloat() * r to y + sin(a).toFloat() * r
        }
    }
}
