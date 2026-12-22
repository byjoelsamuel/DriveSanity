package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * "Midnight": a late-night drive in a car with too many add-on gauges. An original design, not taken from any game or
 * car. In the person's own light colour:
 *
 *  - the revs as one long sweep of LED segments that climbs across the screen and thickens towards the redline;
 *  - a row of shift lamps that fills from both ends to the middle;
 *  - a very large glowing speed under the sweep, and the gear beside it;
 *  - a row of add-on gauge boxes (oil, water, intake, volts), each with a bar and a small marker that remembers the
 *    highest reading of the drive.
 *
 * Behind it a dark street with lamps going by at the car's own speed. They stand still when the car does.
 */
class MidnightPainter(context: Context) {
    private val numbers = Fonts.dashNumbers(context)
    private val labels = Fonts.dashLabels(context)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val sky = Paint()
    private val glow = Paint()
    private val skyFor = RectF()
    private var glowColor = 0
    private val path = Path()
    private val measure = PathMeasure()
    private val at = FloatArray(2)
    private val along = FloatArray(2)
    private val speedRoll = RollingNumber()
    private var travelled = 0f
    private var lastMs = 0L
    private val peaks = HashMap<String, Float>()

    fun draw(c: Canvas, r: RectF, s: Snapshot, units: Units, full: RectF = r, clockMs: Long = SystemClock.uptimeMillis()) {
        val dt = if (lastMs == 0L) 0f else ((clockMs - lastMs) / 1000f).coerceIn(0f, 0.25f)
        lastMs = clockMs
        travelled = (travelled + (s.speedMps ?: 0f) * dt) % LAMP_GAP
        street(c, full)
        if (r.width() > r.height() * 1.2f) wide(c, r, s, units, clockMs) else tall(c, r, s, units, clockMs)
    }

    private fun wide(c: Canvas, r: RectF, s: Snapshot, units: Units, clockMs: Long) {
        val g = CarKit.Grid(r)
        val b = g.inner
        val h = b.height()
        val w = b.width()
        shiftLamps(c, RectF(b.left, b.top, b.left + w * 0.42f, b.top + h * 0.06f), s, clockMs)
        // The sweep leaves the top right corner's lower half clear, where Android Auto puts its buttons.
        sweep(c, RectF(b.left, b.top + h * 0.05f, b.right, b.top + h * 0.7f), s, g)
        speed(c, RectF(b.left + w * 0.24f, b.top + h * 0.39f, b.left + w * 0.8f, b.top + h * 0.74f), s, units, g)
        gear(c, RectF(b.right - w * 0.15f, b.top + h * 0.4f, b.right, b.top + h * 0.75f), s, g)
        pods(c, RectF(b.left, b.bottom - h * 0.21f, b.right, b.bottom), s, units, g, 4)
    }

    private fun tall(c: Canvas, r: RectF, s: Snapshot, units: Units, clockMs: Long) {
        val g = CarKit.Grid(r)
        val b = g.inner
        val h = b.height()
        val w = b.width()
        shiftLamps(c, RectF(b.left, b.top, b.right, b.top + h * 0.025f), s, clockMs)
        sweep(c, RectF(b.left, b.top + h * 0.06f, b.right, b.top + h * 0.34f), s, g)
        speed(c, RectF(b.left, b.top + h * 0.36f, b.right - w * 0.28f, b.top + h * 0.56f), s, units, g)
        gear(c, RectF(b.right - w * 0.26f, b.top + h * 0.38f, b.right, b.top + h * 0.56f), s, g)
        pods(c, RectF(b.left, b.top + h * 0.62f, b.right, b.bottom), s, units, g, 2)
    }

    // ---- the street ---------------------------------------------------------------------------

    /** Night sky, the glow of the town in the lights' colour, a dark road, and lamps passing on both sides. */
    private fun street(c: Canvas, r: RectF) {
        val horizon = r.top + r.height() * 0.6f
        val light = Colors.LIGHT
        if (skyFor != r || glowColor != light) {
            skyFor.set(r)
            glowColor = light
            sky.shader = LinearGradient(
                0f, r.top, 0f, r.bottom, intArrayOf(SKY_TOP, SKY_LOW, ROAD_FAR, ROAD_NEAR), floatArrayOf(0f, 0.6f, 0.601f, 1f), Shader.TileMode.CLAMP,
            )
            glow.shader = RadialGradient(
                r.centerX(), horizon, r.width() * 0.5f, withAlpha(light, 46), withAlpha(light, 0), Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(r, sky)
        c.drawRect(r, glow)
        // The edges of the road, running to a point.
        stroke.strokeWidth = max(1f, r.height() * 0.004f)
        stroke.color = withAlpha(LAMP, 34)
        for (side in SIDES) c.drawLine(r.centerX() + side * r.width() * 0.01f, horizon, r.centerX() + side * r.width() * 0.62f, r.bottom, stroke)
        // Lamps, by distance: further ones are smaller and nearer the middle, and each leaves a smear on the wet road.
        val reach = r.width() * 0.5f
        var z = LAMP_GAP - travelled
        while (z < FAR) {
            val k = NEAR / z
            val a = ((1f - z / FAR) * 150).roundToInt()
            val size = max(1f, r.height() * 0.02f * k)
            for (side in SIDES) {
                val x = r.centerX() + side * reach * k
                if (x < r.left - size || x > r.right + size) continue
                val y = horizon - r.height() * 0.5f * k
                // A soft halo, then the lamp.
                fill.color = withAlpha(LAMP, a / 8)
                c.drawCircle(x, y, size * 3.4f, fill)
                c.drawCircle(x, y, size * 2f, fill)
                fill.color = withAlpha(LAMP, a)
                c.drawCircle(x, y, size * 0.7f, fill)
                fill.color = withAlpha(LAMP, a / 7)
                c.drawRect(x - size * 0.8f, horizon + r.height() * 0.06f * k, x + size * 0.8f, horizon + r.height() * 0.4f * k, fill)
            }
            z += LAMP_GAP
        }
    }

    // ---- the revs -----------------------------------------------------------------------------

    /** Ten leaning lamps that light from both ends to the middle over the last stretch before the redline. */
    private fun shiftLamps(c: Canvas, b: RectF, s: Snapshot, clockMs: Long) {
        val f = (s.rpm ?: 0f) / Revs.REDLINE
        val pairs = LAMPS / 2
        val on = ((f - 0.7f) / 0.3f * pairs).coerceIn(0f, pairs.toFloat())
        val flash = f >= 1f && clockMs / 90 % 2 == 0L
        val pitch = b.width() / LAMPS
        val lean = b.height() * 0.45f
        for (i in 0 until LAMPS) {
            val fromEdge = min(i, LAMPS - 1 - i)
            val lit = on > fromEdge && !flash
            fill.color = when {
                !lit -> OFF
                fromEdge == pairs - 1 -> Colors.RED
                fromEdge >= pairs - 3 -> Colors.SAND
                else -> Colors.LIGHT
            }
            val x = b.left + i * pitch
            path.reset()
            path.moveTo(x, b.bottom)
            path.lineTo(x + pitch * 0.72f, b.bottom)
            path.lineTo(x + pitch * 0.72f + lean, b.top)
            path.lineTo(x + lean, b.top)
            path.close()
            c.drawPath(path, fill)
        }
    }

    /** The rev sweep: segments standing across a rising curve, thicker towards the redline, with the thousands under it. */
    private fun sweep(c: Canvas, b: RectF, s: Snapshot, g: CarKit.Grid) {
        val h = b.height()
        val thick = h * 0.27f
        path.reset()
        path.moveTo(b.left + thick * 0.3f, b.bottom - h * 0.05f)
        path.cubicTo(b.left + b.width() * 0.06f, b.top + h * 0.5f, b.left + b.width() * 0.2f, b.top + h * 0.34f, b.right, b.top + thick * 0.55f)
        measure.setPath(path, false)
        val len = measure.length
        val n = SEGMENTS
        val pos = ((s.rpm ?: 0f) / Revs.MAX).coerceIn(0f, 1f) * n
        stroke.strokeWidth = len / n * 0.62f
        for (i in 0 until n) {
            val f = (i + 0.5f) / n
            measure.getPosTan(len * f, at, along)
            val half = thick * (0.3f + 0.7f * f.pow(1.3f)) / 2
            val part = (pos - i).coerceIn(0f, 1f)
            val rpm = f * Revs.MAX
            val off = if (rpm >= Revs.REDLINE) Colors.RED_DIM else OFF
            stroke.color = if (part <= 0.02f) off else Colors.mix(off, Colors.revLight(rpm), part)
            // Across the curve, leaning a little forward.
            val nx = -along[1] * -1 + along[0] * 0.25f
            val ny = along[0] * -1 + along[1] * 0.25f
            val k = half / hypot(nx, ny)
            c.drawLine(at[0] - nx * k, at[1] - ny * k, at[0] + nx * k, at[1] + ny * k, stroke)
        }
        for (k in 0..(Revs.MAX / 1000f).toInt()) {
            val f = (k * 1000f / Revs.MAX).coerceIn(0.015f, 0.985f)
            measure.getPosTan(len * f, at, along)
            val off = thick * (0.3f + 0.7f * f.pow(1.3f)) / 2 + g.minText * 0.85f
            label(g.minText, if (k * 1000f >= Revs.REDLINE) Colors.RED else Colors.DIM, Paint.Align.CENTER)
            c.drawText(k.toString(), at[0] - along[1] * off, at[1] + along[0] * off + g.minText * 0.35f, text)
        }
    }

    // ---- speed and gear -----------------------------------------------------------------------

    private fun speed(c: Canvas, b: RectF, s: Snapshot, units: Units, g: CarKit.Grid) {
        // Three digits, a gap, and room for "999 km/h" beside them.
        val size = min(b.height() * 1.12f, b.width() / 3f)
        val shown = speedRoll.update(s.speedMps?.let { units.speed(it).roundToInt().toFloat() })
        number(size)
        val slot = text.measureText("0") * 3
        val base = b.bottom - b.height() * 0.06f
        val left = b.left + (b.width() - slot - size * 1.1f) / 2
        if (shown == null) {
            number(size * 0.5f, Colors.DIM, Paint.Align.CENTER)
            c.drawText("–", left + slot / 2, base, text)
        } else {
            // The glow of a lit number on dark glass.
            text.setShadowLayer(size * 0.16f, 0f, 0f, withAlpha(Colors.LIGHT, 170))
            val w = speedRoll.width(text, shown)
            c.save()
            c.translate(left + slot - w / 2, base)
            c.skew(-SLANT, 0f)
            speedRoll.draw(c, text, shown, speedRoll.rate, 0f, 0f, size, Colors.FG)
            c.restore()
            text.clearShadowLayer()
        }
        val x = left + slot + size * 0.12f
        label(max(size * 0.17f, g.minText), Colors.LIGHT)
        c.drawText(units.label, x, base - size * 0.26f, text)
        label(max(size * 0.13f, g.minText))
        c.drawText("${s.speedMps?.let { units.other.speed(it).roundToInt() } ?: "–"} ${units.other.label}", x, base, text)
    }

    private fun gear(c: Canvas, b: RectF, s: Snapshot, g: CarKit.Grid) {
        box(c, b)
        label(g.minText, Colors.DIM)
        c.drawText("GEAR", b.left + g.pad * 0.7f, b.top + g.minText * 1.35f, text)
        number(min(b.height() * 0.72f, b.width() * 0.8f), if (s.gear == null) Colors.GRID else Colors.FG, Paint.Align.CENTER)
        c.drawText(s.gearText, b.centerX(), b.bottom - b.height() * 0.13f, text)
    }

    // ---- the add-on gauges --------------------------------------------------------------------

    /** [color] is null while the reading is normal, which means the lights' own colour. */
    private class Pod(val name: String, val value: Float?, val shown: String, val from: Float, val to: Float, val color: Int? = null)

    private fun pods(c: Canvas, b: RectF, s: Snapshot, units: Units, g: CarKit.Grid, columns: Int) {
        val list = listOf(
            Pod("OIL", s.oilC, temp(s.oilC, units), 40f, 140f, tempColor(s.oilC, WarmUp.OIL_WARM_C, 130f)),
            Pod("WATER", s.coolantC, temp(s.coolantC, units), 40f, 120f, tempColor(s.coolantC, WarmUp.COOLANT_WARM_C, 105f)),
            Pod("INTAKE", s.intakeC, temp(s.intakeC, units), 0f, 80f, tempColor(s.intakeC, null, 70f)),
            Pod("VOLTS", s.volts, s.volts?.let { "%.1f".format(it) } ?: "–", 10f, 16f, s.volts?.let { if (it < 11.8f || it > 15.2f) Colors.RED else null }),
        )
        val rows = (list.size + columns - 1) / columns
        val pw = (b.width() - g.gap * (columns - 1)) / columns
        val ph = (b.height() - g.gap * (rows - 1)) / rows
        list.forEachIndexed { i, p ->
            val x = b.left + i % columns * (pw + g.gap)
            val y = b.top + i / columns * (ph + g.gap)
            pod(c, RectF(x, y, x + pw, y + ph), p, g)
        }
    }

    private fun pod(c: Canvas, b: RectF, p: Pod, g: CarKit.Grid) {
        box(c, b)
        val pad = min(g.pad, b.height() * 0.16f)
        val on = p.color ?: Colors.LIGHT
        label(g.minText, if (p.color != null) p.color else Colors.DIM)
        c.drawText(p.name, b.left + pad, b.top + pad + g.minText * 0.8f, text)
        val room = b.width() - pad * 2.6f - text.measureText(p.name)
        number(min(b.height() * 0.4f, b.width() * 0.24f), if (p.value == null) Colors.DIM else Colors.FG, Paint.Align.RIGHT)
        val wide = text.measureText(p.shown)
        if (wide > room) text.textSize *= room / wide
        c.drawText(p.shown, b.right - pad, b.top + pad + text.textSize * 0.75f, text)
        val n = 22
        val barH = b.height() * 0.2f
        val pitch = (b.width() - pad * 2) / n
        fun frac(v: Float) = ((v - p.from) / (p.to - p.from)).coerceIn(0f, 1f)
        val pos = p.value?.let { frac(it) * n } ?: 0f
        for (i in 0 until n) {
            val part = (pos - i).coerceIn(0f, 1f)
            fill.color = if (part <= 0.02f) OFF else Colors.mix(OFF, on, part)
            c.drawRect(b.left + pad + i * pitch, b.bottom - pad - barH, b.left + pad + (i + 0.62f) * pitch, b.bottom - pad, fill)
        }
        // The highest it has been on this drive.
        val v = p.value ?: return
        val peak = max(peaks[p.name] ?: v, v)
        peaks[p.name] = peak
        val x = b.left + pad + frac(peak) * (n - 0.38f) * pitch
        fill.color = Colors.FG
        c.drawRect(x - max(1f, pitch * 0.12f), b.bottom - pad - barH * 1.3f, x + max(1f, pitch * 0.12f), b.bottom - pad, fill)
    }

    /** A dark glass box with two corners cut off and a thin edge in the lights' colour. */
    private fun box(c: Canvas, b: RectF) {
        val cut = min(b.width(), b.height()) * 0.16f
        path.reset()
        path.moveTo(b.left + cut, b.top)
        path.lineTo(b.right, b.top)
        path.lineTo(b.right, b.bottom - cut)
        path.lineTo(b.right - cut, b.bottom)
        path.lineTo(b.left, b.bottom)
        path.lineTo(b.left, b.top + cut)
        path.close()
        fill.color = GLASS
        c.drawPath(path, fill)
        stroke.strokeWidth = max(1.5f, b.height() * 0.012f)
        stroke.color = withAlpha(Colors.LIGHT, 120)
        c.drawPath(path, stroke)
    }

    private fun tempColor(v: Float?, warm: Float?, hot: Float): Int? = when {
        v == null -> null
        v >= hot -> Colors.RED
        warm != null && v < warm -> Colors.SAND
        else -> null
    }

    private fun temp(cel: Float?, units: Units) = cel?.let { if (units == Units.MPH) "${(it * 9 / 5 + 32).roundToInt()}°" else "${it.roundToInt()}°" } ?: "–"

    private fun label(size: Float, color: Int = Colors.DIM, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = labels; text.letterSpacing = 0.06f; text.textSize = size; text.color = color; text.textAlign = align
    }

    private fun number(size: Float, color: Int = Colors.FG, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = numbers; text.letterSpacing = 0f; text.textSize = size; text.color = color; text.textAlign = align
    }

    private fun withAlpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

    private companion object {
        const val LAMPS = 10
        const val SEGMENTS = 72
        const val SLANT = 0.18f

        /** Metres between street lamps, how far off the last one is, and where one reaches the edge of the screen. */
        const val LAMP_GAP = 22f
        const val FAR = 210f
        const val NEAR = 9f
        val SIDES = intArrayOf(-1, 1)

        val SKY_TOP = Color.rgb(7, 8, 16)
        val SKY_LOW = Color.rgb(20, 18, 32)
        val ROAD_FAR = Color.rgb(12, 12, 20)
        val ROAD_NEAR = Color.rgb(6, 6, 10)
        val LAMP = Color.rgb(255, 178, 96)
        val OFF = Color.rgb(36, 38, 50)
        val GLASS = Color.argb(190, 10, 11, 18)
    }
}
