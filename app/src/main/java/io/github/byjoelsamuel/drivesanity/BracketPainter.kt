package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import io.github.byjoelsamuel.drivesanity.CarKit.Pane
import io.github.byjoelsamuel.drivesanity.map.MapPainter
import io.github.byjoelsamuel.drivesanity.media.NowPlaying
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The experimental cluster. The revs climb both sides of the speed at once and close over the top of it, so how near
 * they are to meeting says how near the redline is without reading a number: the red part is the middle of the top.
 *
 * It takes from the gauge screens that came before it: the columns of readings either side of a big middle (0.8), the
 * lights across the top that say when to shift (0.9), and the tick bars instead of round dials (0.27). New is a side panel
 * that shows whatever is going on (the next turn, then the song) and otherwise the last twenty seconds of driving,
 * the throttle as ticks with the speed as a line over them.
 */
class BracketPainter(context: Context) {
    private val kit = DashKit(context)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val trace = DriveTrace()

    /** Where the song was drawn, so a touch on it can open the Music screen. */
    var songAt: RectF? = null
        private set

    fun draw(c: Canvas, r: RectF, s: Snapshot, units: Units, song: NowPlaying? = null, clockMs: Long = SystemClock.uptimeMillis()) {
        kit.fill.color = Colors.BG
        c.drawRect(r, kit.fill)
        songAt = null
        trace.add(clockMs, s.throttlePct, s.speedMps)
        val g = CarKit.Grid(r)
        val b = g.inner
        val all = Readings.all(s, units)
        val apart = g.gap * 2.4f
        fun box(x0: Float, y0: Float, x1: Float, y1: Float) =
            RectF(b.left + b.width() * x0, b.top + b.height() * y0, b.left + b.width() * x1, b.top + b.height() * y1)
        when (g.pane) {
            Pane.WIDE -> {
                val side = b.width() * 0.265f
                kit.column(c, RectF(b.left, b.top, b.left + side, b.bottom), g, Readings.pick(all, 4))
                bracket(c, RectF(b.left + side + apart, b.top, b.right - side - apart, b.bottom), g, s, units)
                val right = RectF(b.right - side, b.top, b.right, b.bottom)
                val half = (right.height() - g.gap) / 2
                // With nothing going on there's room for the two readings the left column leaves out.
                val spare: (Canvas, RectF) -> Unit = { on, box -> kit.column(on, box, g, listOf(Readings.battery(s), Readings.economy(s, units))) }
                val show = (panels(units, song, g) + spare).take(2)
                show.forEachIndexed { i, panel -> panel(c, RectF(right.left, right.top + i * (half + g.gap), right.right, right.top + i * (half + g.gap) + half)) }
            }
            Pane.NORMAL -> {
                val right = box(0.62f, 0f, 1f, 1f)
                bracket(c, RectF(b.left, b.top, right.left - apart, b.bottom), g, s, units)
                val split = right.top + right.height() * 0.42f
                panels(units, song, g).first()(c, RectF(right.left, right.top, right.right, split))
                kit.column(c, RectF(right.left, split + g.gap, right.right, right.bottom), g, Readings.pick(all, 3))
            }
            // Beside Android Auto's own cards: the middle, and one line under it.
            Pane.SPLIT -> {
                bracket(c, box(0f, 0f, 1f, 0.75f), g, s, units)
                if (MapPainter.hasDirections) kit.turn(c, box(0f, 0.81f, 1f, 1f), units) else kit.row(c, box(0f, 0.8f, 1f, 1f), g, Readings.pick(all, 2))
            }
            Pane.TALL -> {
                bracket(c, box(0f, 0f, 1f, 0.4f), g, s, units)
                kit.column(c, box(0f, 0.43f, 1f, 0.77f), g, Readings.pick(all, 4))
                panels(units, song, g).first()(c, box(0f, 0.8f, 1f, 1f))
            }
        }
    }

    // ---- the middle --------------------------------------------------------------------------

    /** The revs up both sides and over the top of [b], with the speed, the gear and the revs as a number inside. */
    private fun bracket(c: Canvas, b: RectF, g: CarKit.Grid, s: Snapshot, units: Units) {
        val thick = g.minText * 1.1f
        val gap = g.minText * 0.4f
        val climb = b.height()
        val across = b.width() / 2 - thick - gap
        val pitch = g.minText * 0.42f
        val up = (climb / pitch).roundToInt()
        val over = (across / pitch).roundToInt()
        val n = up + over
        val rpm = s.rpm
        val pos = ((rpm ?: 0f) / Revs.MAX).coerceIn(0f, 1f) * n
        for (i in 0 until n) {
            val at = (i + 0.5f) / n * Revs.MAX
            kit.fill.color = kit.lit(pos, i, Colors.revLight(at), if (at >= Revs.REDLINE) Colors.RED_DIM else Colors.GRID)
            if (i < up) {
                val h = climb / up
                val y = b.bottom - i * h
                c.drawRect(b.left, y - h * 0.62f, b.left + thick, y, kit.fill)
                c.drawRect(b.right - thick, y - h * 0.62f, b.right, y, kit.fill)
            } else {
                val w = across / over
                val x = thick + gap + (i - up) * w
                c.drawRect(b.left + x, b.top, b.left + x + w * 0.62f, b.top + thick, kit.fill)
                c.drawRect(b.right - x - w * 0.62f, b.top, b.right - x, b.top + thick, kit.fill)
            }
        }
        scale(c, b, g, thick, up.toFloat() / n)

        val head = b.top + thick + g.minText * 1.9f
        inside(c, RectF(b.left + thick + g.minText * 1.5f, head, b.right - thick - g.minText * 1.5f, b.bottom), g, s, units)
        val words = kit.status(s)
        kit.label(g.minText, if (s.recording) Colors.REC else words?.second ?: Colors.DIM, Paint.Align.CENTER)
        val revs = rpm?.let { "%,d RPM".format((it / 50f).roundToInt() * 50) }
        c.drawText(if (s.recording) "● REC" else words?.first?.takeIf { revs == null || !s.demo } ?: revs ?: "–", b.centerX(), head, kit.text)
    }

    /** The thousands beside the ticks, up the sides only: over the top the colour says it. */
    private fun scale(c: Canvas, b: RectF, g: CarKit.Grid, thick: Float, sides: Float) {
        for (k in 1..(Revs.MAX / 1000f).toInt()) {
            val f = k * 1000f / Revs.MAX / sides
            if (f > 0.93f) break
            val y = b.bottom - f * b.height() + g.minText * 0.35f
            kit.label(g.minText * 0.9f)
            c.drawText(k.toString(), b.left + thick + g.minText * 0.4f, y, kit.text)
            kit.label(g.minText * 0.9f, Colors.DIM, Paint.Align.RIGHT)
            c.drawText(k.toString(), b.right - thick - g.minText * 0.4f, y, kit.text)
        }
    }

    /** The speed with the gear under it, or beside it where the middle is wider than it is tall. */
    private fun inside(c: Canvas, b: RectF, g: CarKit.Grid, s: Snapshot, units: Units) {
        if (b.width() > b.height() * 1.75f) {
            val gearW = b.width() * 0.17f
            val d = kit.speed(c, RectF(b.left, b.top, b.right - gearW - g.gap, b.bottom), g, s, units)
            kit.gear(c, b.right - gearW / 2, d.endInclusive, (d.endInclusive - d.start) * 0.68f, g, s)
            return
        }
        val foot = min(b.height() * 0.24f, b.width() * 0.3f)
        kit.speed(c, RectF(b.left, b.top + g.minText * 0.8f, b.right, b.bottom - foot - g.minText * 1.6f), g, s, units)
        kit.gear(c, b.centerX(), b.bottom - g.minText * 0.3f, foot * 0.8f, g, s)
    }

    // ---- the side panel ----------------------------------------------------------------------

    /** What could go in the panel now, the most useful first. The last twenty seconds are always there to fall back on. */
    private fun panels(units: Units, song: NowPlaying?, g: CarKit.Grid): List<(Canvas, RectF) -> Unit> = buildList {
        if (MapPainter.hasDirections) add { c, b -> kit.turn(c, b, units) }
        if (song != null) {
            add { c, b ->
                songAt = b
                kit.song(c, CarKit.platter(c, b, g, kit.fill), g, song)
            }
        }
        add { c, b -> history(c, CarKit.platter(c, b, g, kit.fill, padY = g.pad * 0.8f), g, units) }
    }

    /** The last twenty seconds: the throttle as ticks, the speed as a line, and the top of the line's scale. */
    private fun history(c: Canvas, b: RectF, g: CarKit.Grid, units: Units) {
        val base = b.top + g.minText * 0.8f
        kit.label(g.minText, Colors.LIGHT)
        c.drawText("THROTTLE", b.left, base, kit.text)
        kit.label(g.minText, Colors.FG, Paint.Align.RIGHT)
        c.drawText("SPEED", b.right, base, kit.text)
        val area = RectF(b.left, base + g.minText * 0.6f, b.right, b.bottom)
        val n = DriveTrace.COUNT
        val pitch = area.width() / n
        val most = max(trace.fastest() * 1.15f, if (units == Units.MPH) 26.8f else 27.8f) // at least 60 mph, or 100 km/h
        path.reset()
        var drawing = false
        for (i in 0 until n) {
            val x = area.left + i * pitch
            val pedal = trace.throttle(i)
            kit.fill.color = Colors.GRID
            c.drawRect(x, area.bottom - 2f, x + pitch * 0.62f, area.bottom, kit.fill)
            if (pedal != null) {
                kit.fill.color = Colors.LIGHT
                c.drawRect(x, area.bottom - max(2f, area.height() * pedal / 100f), x + pitch * 0.62f, area.bottom, kit.fill)
            }
            val v = trace.speed(i)
            if (v != null) {
                val y = area.bottom - area.height() * (v / most).coerceIn(0f, 1f)
                if (drawing) path.lineTo(x + pitch * 0.3f, y) else path.moveTo(x + pitch * 0.3f, y)
            }
            drawing = v != null
        }
        // Dark under white, so the line reads over lit ticks.
        line.color = CarKit.PLATTER
        line.strokeWidth = g.minText * 0.34f
        c.drawPath(path, line)
        line.color = Colors.FG
        line.strokeWidth = g.minText * 0.14f
        c.drawPath(path, line)
    }
}

/** The throttle and speed over the last twenty seconds, two readings a second. Pure, so it can be tested without a screen. */
class DriveTrace {
    private val pedal = FloatArray(COUNT) { Float.NaN }
    private val speed = FloatArray(COUNT) { Float.NaN }
    private var last = -1L

    fun add(clockMs: Long, throttlePct: Float?, mps: Float?) {
        val now = clockMs / STEP_MS
        // Away for longer than it holds, or never started: begin again.
        if (last < 0 || now - last >= COUNT || now < last) {
            pedal.fill(Float.NaN)
            speed.fill(Float.NaN)
            last = now - 1
        }
        // A pause in the drawing leaves a gap, not a made-up line.
        for (k in last + 1 until now) put(k, Float.NaN, Float.NaN)
        put(now, throttlePct ?: Float.NaN, mps ?: Float.NaN)
        last = now
    }

    private fun put(slot: Long, p: Float, v: Float) {
        pedal[(slot % COUNT).toInt()] = p
        speed[(slot % COUNT).toInt()] = v
    }

    /** The throttle [i] readings from the oldest, or null where there wasn't one. */
    fun throttle(i: Int): Float? = at(pedal, i)

    fun speed(i: Int): Float? = at(speed, i)

    fun fastest(): Float = (0 until COUNT).mapNotNull { speed(it) }.maxOrNull() ?: 0f

    private fun at(from: FloatArray, i: Int): Float? {
        if (last < 0) return null
        val slot = last - COUNT + 1 + i
        return if (slot < 0) null else from[(slot % COUNT).toInt()].takeIf { !it.isNaN() }
    }

    companion object {
        const val COUNT = 40
        const val STEP_MS = 500L
    }
}
