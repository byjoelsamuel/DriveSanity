package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import io.github.byjoelsamuel.drivesanity.map.MapCamera
import io.github.byjoelsamuel.drivesanity.map.MapPainter
import io.github.byjoelsamuel.drivesanity.nav.SpeedLimit
import io.github.byjoelsamuel.drivesanity.nav.Weather
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The two main car screens on a wide display.
 *
 * Gauges is a cluster in the style of a modern digital dash, with no round dials: stacks of
 * value-and-bar gauges on both sides and a huge gear number in the middle.
 * Map fills the screen with the map and puts the instruments in its corners, like a digital cockpit's map view.
 *
 * The speed counts up smoothly and rolls its digits, with a motion smear while it changes fast.
 */
class ClusterPainter(context: Context) {
    private val numbers = Fonts.dashNumbers(context)
    private val labels = Fonts.dashLabels(context)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = numbers }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val map = MapPainter(labels, numbers)
    private val launch = LaunchPainter(context)
    private val music = MusicPainter(context)
    private val speedRoll = RollingNumber()
    private val app = context.applicationContext
    private val shade = Paint()
    private val tickPath = android.graphics.Path()
    private var timeFormat: java.text.DateFormat = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
    private var timeFormatAt = 0L

    private fun label(size: Float, color: Int = Colors.DIM, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = labels
        text.letterSpacing = 0.06f
        text.textSize = size
        text.color = color
        text.textAlign = align
    }

    private fun number(size: Float, color: Int = Colors.FG, align: Paint.Align = Paint.Align.LEFT) {
        text.typeface = numbers
        text.letterSpacing = 0f
        text.textSize = size
        text.color = color
        text.textAlign = align
    }

    private fun background(c: Canvas, r: RectF) {
        fill.color = Colors.BG
        c.drawRect(r, fill)
    }

    // ---------------------------------------------------------------------------------------
    // Gauges
    // ---------------------------------------------------------------------------------------

    fun drawGauges(c: Canvas, r: RectF, s: Snapshot, units: Units) {
        background(c, r)
        val pad = r.height() * 0.035f
        val inner = RectF(r.left + pad, r.top + pad, r.right - pad, r.bottom - pad)
        val h = inner.height()
        status(c, RectF(inner.left, inner.top, inner.right, inner.top + h * 0.07f), s)
        val body = RectF(inner.left, inner.top + h * 0.09f, inner.right, inner.bottom)
        val gap = body.width() * 0.035f
        val sideW = body.width() * 0.285f
        val left = RectF(body.left, body.top, body.left + sideW, body.bottom)
        val right = RectF(body.right - sideW, body.top, body.right, body.bottom)
        val mid = RectF(left.right + gap, body.top, right.left - gap, body.bottom)
        leftStack(c, left, s, units)
        centre(c, mid, s, units)
        rightStack(c, right, s, units)
    }

    private fun leftStack(c: Canvas, b: RectF, s: Snapshot, units: Units) {
        val rowH = b.height() / 4f
        fun row(i: Int) = RectF(b.left, b.top + i * rowH, b.right, b.top + (i + 1) * rowH - rowH * 0.1f)
        val rpm = s.rpm
        barRow(c, row(0), "RPM", rpm?.let { "%,d".format((it / 50f).roundToInt() * 50) } ?: if (s.obdLive) "–" else "no OBD2", rpm?.div(Revs.MAX), 16, ::rpmColor)
        val thr = s.throttlePct
        barRow(c, row(1), "THROTTLE", thr?.let { "${it.roundToInt()}%" } ?: "–", thr?.div(100f), 14, ::rampColor)
        val cool = s.coolantC
        val coolColor = when {
            cool == null -> Colors.DIM
            cool > 105f -> Colors.RED
            cool < 60f -> Colors.ACCENT // still cold: go easy
            else -> Colors.LIGHT
        }
        barRow(c, row(2), "COOLANT", tempText(cool, units), cool?.let { (it - 40f) / 80f }, 14, { coolColor })
        val fuel = s.fuelPct
        val fuelColor = when {
            fuel == null -> Colors.DIM
            fuel < 12.5f -> Colors.RED
            fuel < 25f -> Colors.SAND
            else -> Colors.LIGHT
        }
        if (fuel != null) {
            barRow(c, row(3), "FUEL", "${fuel.roundToInt()}%", fuel / 100f, 14, { fuelColor })
        } else {
            economyRow(c, row(3), s, units) // no fuel level from the car: show how much it's using instead
        }
    }

    private fun rightStack(c: Canvas, b: RectF, s: Snapshot, units: Units) {
        val h = b.height()
        val scopeSize = min(b.width() * 0.5f, h * 0.36f)
        // The g-force readout beside a small scope.
        val g = s.g
        label(h * 0.055f)
        c.drawText("G-FORCE", b.left, b.top + h * 0.1f, text)
        number(h * 0.11f, if (g == null) Colors.DIM else Colors.FG)
        c.drawText(g?.let { "%.2f".format(it.total) } ?: "–", b.left, b.top + h * 0.24f, text)
        scope(c, RectF(b.right - scopeSize, b.top, b.right, b.top + scopeSize), s)

        val rowsTop = b.top + scopeSize + h * 0.03f
        val rowH = (b.bottom - rowsTop) / 3f
        fun row(i: Int) = RectF(b.left, rowsTop + i * rowH, b.right, rowsTop + (i + 1) * rowH - rowH * 0.1f)
        val v = s.volts
        val voltColor = when {
            v == null -> Colors.DIM
            v < 11.8f || v > 15.2f -> Colors.RED
            v < 12.2f -> Colors.SAND
            else -> Colors.LIGHT
        }
        barRow(c, row(0), "BATTERY", v?.let { "%.1f V".format(it) } ?: "–", v?.let { (it - 11f) / 4.5f }, 14, { voltColor })
        barRow(c, row(1), "INTAKE", tempText(s.intakeC, units), s.intakeC?.let { (it + 10f) / 70f }, 14, ::rampColor)
        tires(c, row(2), s, units)
    }

    private fun centre(c: Canvas, b: RectF, s: Snapshot, units: Units) {
        val h = b.height()
        val cx = b.centerX()
        // Gear: the biggest thing on the screen.
        number(
            h * (if (s.gear == null) 0.3f else 0.52f),
            if (s.gear == null) Colors.GRID else Colors.FG,
            Paint.Align.CENTER,
        )
        c.drawText(s.gearText, cx, b.top + h * 0.43f, text)
        label(h * 0.06f, Colors.DIM, Paint.Align.CENTER)
        c.drawText("GEAR", cx, b.top + h * 0.5f, text)
        fill.color = Colors.GRID
        val lineH = max(2f, h * 0.006f)
        c.drawRect(cx - b.width() * 0.3f, b.top + h * 0.53f, cx + b.width() * 0.3f, b.top + h * 0.53f + lineH, fill)

        speedGroup(c, b, s, units, size = h * 0.29f, baseline = b.top + h * 0.815f, centred = true)

        // Braking, a slim bar along the bottom.
        val brake = s.g?.brake ?: 0f
        val level = BrakeLevel.of(brake)
        val color = Colors.brake(level)
        val y = b.top + h * 0.915f
        val inset = b.width() * 0.04f
        label(h * 0.05f)
        c.drawText("BRAKE", b.left + inset, y, text)
        number(h * 0.055f, color, Paint.Align.RIGHT)
        c.drawText(
            when {
                s.g == null -> "–"
                level == BrakeLevel.NONE -> "NONE"
                else -> "${level.label}  %.2f g".format(brake)
            },
            b.right - inset, y, text,
        )
        segments(c, RectF(b.left + inset, y + h * 0.025f, b.right - inset, y + h * 0.025f + h * 0.045f), (brake / 0.8f).coerceIn(0f, 1f), 56, { color })
    }

    /** The estimated fuel use, as a bar (more bar = thirstier). */
    private fun economyRow(c: Canvas, b: RectF, s: Snapshot, units: Units) {
        val frac = s.fuelLper100?.div(20f) ?: s.fuelLph?.div(6f)
        barRow(c, b, "ECONOMY", units.economyText(s.fuelLper100, s.fuelLph), frac, 14, ::rampColor)
    }

    // The 0–60 and Music screens live in their own painters.
    fun drawLaunch(c: Canvas, r: RectF, s: Snapshot, units: Units) = launch.draw(c, r, s, units)

    fun drawMusic(c: Canvas, r: RectF, full: RectF = r) = music.draw(c, r, full)

    fun musicHit(x: Float, y: Float): MusicTouch? = music.hit(x, y)

    /** A caption and a big value on one line, and a row of bar segments under them. */
    private fun barRow(c: Canvas, b: RectF, name: String, value: String, frac: Float?, n: Int, colorOf: (Float) -> Int) {
        val h = b.height()
        label(h * 0.19f)
        c.drawText(name, b.left, b.top + h * 0.3f, text)
        number(h * 0.5f, if (frac == null) Colors.DIM else Colors.FG, Paint.Align.RIGHT)
        c.drawText(value, b.right, b.top + h * 0.56f, text)
        segments(c, RectF(b.left, b.top + h * 0.7f, b.right, b.top + h * 0.9f), frac, n * 2, colorOf)
    }

    private fun segments(c: Canvas, b: RectF, frac: Float?, n: Int, colorOf: (Float) -> Int) {
        val seg = b.width() / n
        // The segment the level is partway through fades in, so the bar fills smoothly.
        val pos = if (frac == null) 0f else frac.coerceIn(0f, 1f) * n
        for (i in 0 until n) {
            val part = (pos - i).coerceIn(0f, 1f)
            val on = colorOf((i + 0.5f) / n)
            fill.color = if (part >= 0.98f) on else if (part > 0.02f) Colors.mix(Colors.GRID, on, part) else Colors.GRID
            val x = b.left + i * seg
            // Thin, close-set ticks, like the bars on an old LED tachometer.
            c.drawRect(x + seg * 0.2f, b.top, x + seg * 0.8f, b.bottom, fill)
        }
    }

    /** Sage while it's easy, then sand, clay and red as it climbs. */
    private fun rampColor(f: Float) = when {
        f < 0.62f -> Colors.LIGHT
        f < 0.85f -> Colors.SAND
        f < 0.95f -> Colors.CLAY
        else -> Colors.RED
    }

    private fun rpmColor(f: Float): Int {
        // Sage up to about 70 % of the redline, then sand, clay and red.
        val rpm = f * Revs.MAX
        return when {
            rpm < Revs.REDLINE * 0.71f -> Colors.LIGHT
            rpm < Revs.REDLINE * 0.95f -> Colors.SAND
            rpm < Revs.REDLINE -> Colors.CLAY
            else -> Colors.RED
        }
    }

    /** The g-meter as a small scope with a short trail. */
    private fun scope(c: Canvas, b: RectF, s: Snapshot) {
        val rad = min(b.width(), b.height()) / 2f * 0.8f
        val cx = b.centerX()
        val cy = b.centerY()
        stroke.strokeWidth = max(1.5f, rad * 0.02f)
        stroke.color = Colors.GRID
        c.drawCircle(cx, cy, rad * 0.5f, stroke)
        c.drawLine(cx - rad, cy, cx + rad, cy, stroke)
        c.drawLine(cx, cy - rad, cx, cy + rad, stroke)
        stroke.color = Colors.DIM
        c.drawCircle(cx, cy, rad, stroke)
        label(rad * 0.17f, Colors.DIM, Paint.Align.CENTER)
        c.drawText("ACCEL", cx, cy - rad * 1.07f, text)
        c.drawText("BRAKE", cx, cy + rad * 1.24f, text)
        if (!s.gReady || s.calibrating) {
            label(rad * 0.2f, Colors.FG, Paint.Align.CENTER)
            c.drawText(if (s.calibrating) "HOLD STILL" else "WAITING", cx, cy + rad * 0.07f, text)
            return
        }
        fun px(g: CarG): Pair<Float, Float> {
            val k = 1.2f / maxOf(g.total, 1.2f)
            return (cx + g.lat * k * rad) to (cy - g.lon * k * rad)
        }
        fill.color = Colors.ACCENT
        s.trail.forEachIndexed { i, g ->
            fill.alpha = 30 + 150 * i / maxOf(1, s.trail.size)
            val (x, y) = px(g)
            c.drawCircle(x, y, rad * 0.035f, fill)
        }
        fill.alpha = 255
        val g = s.g ?: return
        val level = BrakeLevel.of(g.brake)
        fill.color = if (level == BrakeLevel.NONE) Colors.ACCENT else Colors.brake(level)
        val (x, y) = px(g)
        c.drawCircle(x, y, rad * 0.1f, fill)
    }

    /** The four tire pressures in a row, coloured when one is low. Empty until the car can tell us. */
    private fun tires(c: Canvas, b: RectF, s: Snapshot, units: Units) {
        val h = b.height()
        label(h * 0.19f)
        c.drawText("TIRES ${Tpms.unit(units)}", b.left, b.top + h * 0.3f, text)
        val cellW = b.width() / 4f
        for (i in 0 until 4) {
            val psi = s.tires.getOrNull(i)
            val color = when {
                psi == null -> Colors.DIM
                Tpms.level(psi) == 2 -> Colors.RED
                Tpms.level(psi) == 1 -> Colors.SAND
                else -> Colors.FG
            }
            val x = b.left + i * cellW + cellW / 2
            number(h * 0.42f, color, Paint.Align.CENTER)
            c.drawText(Tpms.text(psi, units), x, b.top + h * 0.72f, text)
            label(h * 0.16f, Colors.DIM, Paint.Align.CENTER)
            c.drawText(Tpms.NAMES[i], x, b.top + h * 0.95f, text)
        }
    }

    // ---------------------------------------------------------------------------------------
    // Map
    // ---------------------------------------------------------------------------------------

    /**
     * The map runs to the left, top and bottom edges of the whole surface ([full]) so the screen has no box
     * around it; the next-turn box and the player stay inside [r], the area Android Auto says is clear.
     */

    /**
     * Map, laid out like the map view of a digital cockpit: the map fills the screen with the car in the middle, the
     * revs and gear sit on a platter in the bottom-left corner and the speed in the bottom-right, the next turn is a
     * card on the right, and the time, the outside temperature and the fuel run along the bottom between them.
     * Thin tick bars instead of round dials.
     */
    fun drawMap(c: Canvas, r: RectF, s: Snapshot, units: Units, full: RectF = r) {
        val g = CarKit.Grid(r)
        val inner = g.inner
        val h = inner.height()
        val w = inner.width()
        // Where everything goes, worked out first so the map can keep its names out from under it.
        val cornerW = w * 0.26f
        val cornerH = h * 0.36f
        val bottom = inner.bottom - g.minText * 1.2f // room for the map's credit under the bottom row
        // The next turn, on the right, below where Android Auto shows its buttons.
        val banner = RectF(inner.right - w * 0.38f, inner.top + h * 0.15f, inner.right, inner.top + h * 0.53f).takeIf { MapPainter.hasDirections }
        val revs = RectF(inner.left, bottom - cornerH, inner.left + cornerW, bottom)
        val speed = RectF(inner.right - cornerW, bottom - cornerH, inner.right, bottom)
        val info = RectF(inner.left + cornerW + g.gap, bottom - h * 0.15f, inner.right - cornerW - g.gap, bottom)

        background(c, full)
        map.draw(
            c, full, s, units, fadeLeft = false, fadeTop = false, fadeRight = false, fadeBottom = false, limitSign = false, credit = false,
            carAt = 0.56f, camera = MapCamera.car, fit = mapFit(r), covered = listOfNotNull(banner, RectF(revs), RectF(speed), RectF(info)),
        )
        // A shade up from the bottom, so the instruments read over a busy map.
        shade.shader = LinearGradient(
            0f, full.bottom - full.height() * 0.45f, 0f, full.bottom,
            Colors.BG and 0x00FFFFFF, (Colors.BG and 0x00FFFFFF) or (0xD8 shl 24), Shader.TileMode.CLAMP,
        )
        c.drawRect(full.left, full.bottom - full.height() * 0.45f, full.right, full.bottom, shade)
        map.drawCredit(c, inner.centerX(), inner.bottom, full, Paint.Align.CENTER)

        if (banner != null) map.drawDirections(c, banner, units, 238)
        revsCorner(c, CarKit.platter(c, revs, g, fill), g, s)
        speedCorner(c, CarKit.platter(c, speed, g, fill), g, s, units)
        infoBar(c, info, g, s, units)
    }

    /** The part of the map screen with nothing drawn over it, where the whole route goes: left of the turn, above the instruments. */
    private fun mapFit(r: RectF): RectF {
        val b = CarKit.Grid(r).inner
        return RectF(b.left + b.width() * 0.04f, b.top + b.height() * 0.12f, b.right - b.width() * 0.42f, b.bottom - b.height() * 0.46f)
    }

    /** The revs as a number over a bar of leaning ticks, and the gear beside them. */
    private fun revsCorner(c: Canvas, b: RectF, g: CarKit.Grid, s: Snapshot) {
        val h = b.height()
        val gearW = b.width() * 0.3f
        label(g.minText)
        c.drawText("RPM", b.left, b.top + g.minText * 0.85f, text)
        label(g.minText, Colors.DIM, Paint.Align.RIGHT)
        c.drawText("GEAR", b.right, b.top + g.minText * 0.85f, text)
        val rpm = s.rpm
        number(h * 0.4f, if (rpm == null) Colors.DIM else if (rpm >= Revs.REDLINE) Colors.RED else Colors.FG)
        c.drawText(rpm?.let { "%,d".format((it / 50f).roundToInt() * 50) } ?: "–", b.left, b.top + h * 0.66f, text)
        number(h * 0.62f, if (s.gear == null) Colors.GRID else Colors.FG, Paint.Align.RIGHT)
        c.drawText(s.gearText, b.right, b.top + h * 0.72f, text)
        // Leaning ticks, lit in the lights' colour and red at the redline.
        val n = 24
        val barTop = b.bottom - h * 0.16f
        val barH = b.bottom - barTop
        val lean = barH * 0.32f
        val pitch = (b.width() - gearW * 0.2f - lean) / n
        val pos = if (rpm == null) 0f else (rpm / Revs.MAX).coerceIn(0f, 1f) * n
        for (i in 0 until n) {
            val at = (i + 0.5f) / n * Revs.MAX
            val on = Colors.revLight(at)
            val part = (pos - i).coerceIn(0f, 1f)
            fill.color = when {
                part >= 0.98f -> on
                part > 0.02f -> Colors.mix(Colors.GRID, on, part)
                at >= Revs.REDLINE -> Colors.RED_DIM
                else -> Colors.GRID
            }
            val x = b.left + i * pitch
            tickPath.reset()
            tickPath.moveTo(x, b.bottom)
            tickPath.lineTo(x + pitch * 0.62f, b.bottom)
            tickPath.lineTo(x + pitch * 0.62f + lean, barTop)
            tickPath.lineTo(x + lean, barTop)
            tickPath.close()
            c.drawPath(tickPath, fill)
        }
    }

    /** The speed in big rolling digits, and the posted limit under it when it's known. */
    private fun speedCorner(c: Canvas, b: RectF, g: CarKit.Grid, s: Snapshot, units: Units) {
        val h = b.height()
        label(g.minText)
        c.drawText("SPEED", b.left, b.top + g.minText * 0.85f, text)
        val size = min(h * 0.58f, b.width() * 0.36f)
        speedGroup(c, b, s, units, size, b.top + h * 0.74f, centred = false)
        SpeedLimit.current?.let { lim ->
            val value = if (units == Units.MPH) lim.inMph() else lim.inKmh()
            label(g.minText, if (overLimit(s, units)) Colors.CLAY else Colors.DIM, Paint.Align.RIGHT)
            c.drawText("LIMIT $value", b.right, b.top + g.minText * 0.85f, text)
        }
        // A thin bar of the speed against 160 km/h (100 mph).
        val f = ((s.speedMps ?: 0f) * 3.6f / 160f).coerceIn(0f, 1f)
        val n = 24
        val top = b.bottom - h * 0.1f
        val pitch = b.width() / n
        for (i in 0 until n) {
            val part = (f * n - i).coerceIn(0f, 1f)
            fill.color = if (part >= 0.98f) Colors.LIGHT else if (part > 0.02f) Colors.mix(Colors.GRID, Colors.LIGHT, part) else Colors.GRID
            c.drawRect(b.left + i * pitch + pitch * 0.15f, top, b.left + i * pitch + pitch * 0.85f, b.bottom, fill)
        }
    }

    /** Time, outside temperature and fuel, in a row of three on one platter. */
    private fun infoBar(c: Canvas, row: RectF, g: CarKit.Grid, s: Snapshot, units: Units) {
        if (row.width() < g.minText * 8) return
        val b = CarKit.platter(c, row, g, fill, padY = g.pad * 0.4f)
        val nowMs = System.currentTimeMillis()
        if (nowMs - timeFormatAt > 10_000) {
            timeFormat = android.text.format.DateFormat.getTimeFormat(app)
            timeFormatAt = nowMs
        }
        val outside = s.ambientC ?: Weather.current?.tempC
        val parts = listOf(
            "TIME" to timeFormat.format(java.util.Date(nowMs)),
            "OUTSIDE" to (outside?.let { if (units == Units.MPH) "${(it * 9 / 5 + 32).roundToInt()}°F" else "${it.roundToInt()}°C" } ?: "–"),
            "FUEL" to (s.fuelPct?.let { "${it.roundToInt()}%" } ?: "–"),
        )
        val cw = b.width() / parts.size
        parts.forEachIndexed { i, (name, value) ->
            val cx = b.left + cw * i + cw / 2
            if (i > 0) CarKit.divider(c, b.left + cw * i, b.top, b.bottom, fill)
            label(g.minText, Colors.DIM, Paint.Align.CENTER)
            c.drawText(name, cx, b.top + g.minText * 0.85f, text)
            number(min(b.height() * 0.5f, cw * 0.28f), if (value == "–") Colors.DIM else Colors.FG, Paint.Align.CENTER)
            c.drawText(value, cx, b.bottom - b.height() * 0.06f, text)
        }
    }

    /**
     * The speed as rolling digits with the units beside them: [centred] in [b], or from its left
     * edge. The digits sit in a fixed three-digit slot so the units don't wander as it changes.
     */
    private fun speedGroup(c: Canvas, b: RectF, s: Snapshot, units: Units, size: Float, baseline: Float, centred: Boolean) {
        // Rounded first, so the digits only roll when the number changes, not sit half-turned at 69.3.
        val shown = speedRoll.update(s.speedMps?.let { units.speed(it).roundToInt().toFloat() })
        number(size)
        val cell = text.measureText("0")
        val slot = cell * 3
        val unitSize = size * 0.24f
        label(unitSize)
        val unitW = max(text.measureText(units.label), text.measureText("999 ${units.other.label}"))
        val gap = size * 0.1f
        val left = if (centred) b.centerX() - (slot + gap + unitW) / 2 else b.left
        if (shown == null) {
            number(size * 0.5f, Colors.DIM, Paint.Align.RIGHT)
            c.drawText("–", left + slot - cell * 0.3f, baseline, text)
        } else {
            val color = if (overLimit(s, units)) Colors.CLAY else Colors.FG
            number(size)
            val w = speedRoll.width(text, shown)
            speedRoll.draw(c, text, shown, speedRoll.rate, left + slot - w / 2, baseline, size, color)
        }
        val ux = left + slot + gap
        label(unitSize)
        c.drawText(units.label, ux, baseline - unitSize * 1.5f, text)
        label(unitSize * 0.85f)
        val other = units.other
        c.drawText("${s.speedMps?.let { other.speed(it).roundToInt() } ?: "–"} ${other.label}", ux, baseline, text)
    }

    // ---------------------------------------------------------------------------------------

    private fun status(c: Canvas, b: RectF, s: Snapshot) {
        val size = b.height() * 0.78f
        label(size, if (s.accuracyM != null || s.demo) Colors.DIM else Colors.REC)
        val gps = when {
            s.demo -> "DEMO DRIVE" // the demo stands in for the GPS, so "no GPS" would be wrong
            !s.gpsOn -> "NO GPS ACCESS"
            s.accuracyM == null -> "WAITING FOR GPS"
            else -> "GPS ±${s.accuracyM.roundToInt()} m"
        }
        val base = b.bottom - b.height() * 0.15f
        c.drawText(gps, b.left, base, text)
        val x = b.left + text.measureText("$gps    ")
        text.color = if (s.obdLive) Colors.GOOD else Colors.DIM
        c.drawText(if (s.obdLive) "OBD2 ●" else "NO OBD2", x, base, text)
        if (s.recording) {
            text.textAlign = Paint.Align.RIGHT
            text.color = Colors.REC
            c.drawText("● REC", b.right, base, text)
        }
    }

    private fun tempText(cel: Float?, units: Units): String =
        cel?.let { if (units == Units.MPH) "${(it * 9 / 5 + 32).roundToInt()}°F" else "${it.roundToInt()}°C" } ?: "–"

    /** More than 5 mph (8 km/h) over the posted limit, when one is known. */
    private fun overLimit(s: Snapshot, units: Units): Boolean {
        val mps = s.speedMps ?: return false
        val l = SpeedLimit.current ?: return false
        return if (units == Units.MPH) units.speed(mps) > l.inMph() + 5 else units.speed(mps) > l.inKmh() + 8
    }
}
