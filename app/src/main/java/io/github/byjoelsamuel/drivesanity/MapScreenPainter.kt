package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import io.github.byjoelsamuel.drivesanity.CarKit.Pane
import io.github.byjoelsamuel.drivesanity.map.MapCamera
import io.github.byjoelsamuel.drivesanity.map.MapPainter
import io.github.byjoelsamuel.drivesanity.media.NowPlaying
import io.github.byjoelsamuel.drivesanity.nav.Weather
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The Map screen, laid out like the map view of a digital cockpit: the map runs to the edges of the whole surface with
 * the car in the middle, and the instruments sit on platters in its corners. Thin tick bars instead of round dials.
 *
 * On a wide screen the revs and gear are in the bottom-left corner, the speed in the bottom-right, the next turn on the
 * right, and the time, outside temperature and fuel along the bottom between them; while a song is playing it takes
 * the outside temperature's place, and the fuel's too on an ordinary display unless the fuel is low. Beside Android
 * Auto's cards only the next turn, the speed and one reading are left. On a tall screen everything stacks up from the
 * bottom.
 */
class MapScreenPainter(context: Context) {
    private val kit = DashKit(context)
    private val map = MapPainter(Fonts.dashLabels(context), Fonts.dashNumbers(context))
    private val app = context.applicationContext
    private val shade = Paint()
    private val tickPath = Path()
    private var timeFormat: java.text.DateFormat = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
    private var timeFormatAt = 0L

    /** Where the song was drawn, so a touch on it can open the Music screen. */
    var songAt: RectF? = null
        private set

    /** Where everything goes, worked out first so the map can keep its names out from under it. */
    private class Places(val turn: RectF, val speed: RectF, val revs: RectF?, val info: RectF, val route: RectF)

    private fun places(g: CarKit.Grid): Places {
        val b = g.inner
        val w = b.width()
        val h = b.height()
        val bottom = b.bottom - g.minText * 1.2f // room for the map's credit under the bottom row
        val top = b.top + h * 0.15f // Android Auto shows its buttons above this
        return when (g.pane) {
            Pane.WIDE, Pane.NORMAL -> {
                val cornerW = w * 0.26f
                val cornerH = h * 0.36f
                Places(
                    turn = RectF(b.right - w * 0.38f, top, b.right, b.top + h * 0.53f),
                    speed = RectF(b.right - cornerW, bottom - cornerH, b.right, bottom),
                    revs = RectF(b.left, bottom - cornerH, b.left + cornerW, bottom),
                    info = RectF(b.left + cornerW + g.gap, bottom - h * 0.17f, b.right - cornerW - g.gap, bottom),
                    route = RectF(b.left + w * 0.04f, b.top + h * 0.12f, b.right - w * 0.42f, b.bottom - h * 0.46f),
                )
            }
            Pane.SPLIT -> {
                val low = bottom - h * 0.33f
                val half = (w - g.gap) / 2
                Places(
                    turn = RectF(b.left, top, b.right, top + h * 0.17f),
                    speed = RectF(b.left, low, b.left + half, bottom),
                    revs = null,
                    info = RectF(b.right - half, low, b.right, bottom),
                    route = RectF(b.left + w * 0.06f, top + h * 0.2f, b.right - w * 0.06f, low - g.gap),
                )
            }
            Pane.TALL -> {
                val infoTop = bottom - h * 0.07f
                val low = infoTop - g.gap
                val half = (w - g.gap) / 2
                Places(
                    turn = RectF(b.left, b.top + h * 0.08f, b.right, b.top + h * 0.25f),
                    speed = RectF(b.right - half, low - h * 0.14f, b.right, low),
                    revs = RectF(b.left, low - h * 0.14f, b.left + half, low),
                    info = RectF(b.left, infoTop, b.right, bottom),
                    route = RectF(b.left + w * 0.06f, b.top + h * 0.28f, b.right - w * 0.06f, low - h * 0.18f),
                )
            }
        }
    }

    /**
     * [r] is the area Android Auto says is clear and [full] the whole surface, which the map fills. [day] draws the map
     * light, for daylight; the platters over it stay dark so the figures read the same day and night.
     */
    fun draw(c: Canvas, r: RectF, s: Snapshot, units: Units, full: RectF = r, song: NowPlaying? = null, day: Boolean = false) {
        songAt = null
        val g = CarKit.Grid(r)
        val at = places(g)
        val turn = at.turn.takeIf { MapPainter.hasDirections }
        map.day = day
        kit.fill.color = map.ground
        c.drawRect(full, kit.fill)
        map.draw(
            c, full, s, units, fadeLeft = false, fadeTop = false, fadeRight = false, fadeBottom = false, limitSign = false, credit = false,
            carAt = if (g.pane == Pane.TALL) 0.5f else 0.56f, camera = MapCamera.car, fit = at.route,
            covered = listOfNotNull(turn, at.revs, at.speed, at.info).map { RectF(it) },
        )
        if (!day) shade(c, full)
        map.drawCredit(c, g.inner.centerX(), g.inner.bottom, full, Paint.Align.CENTER)

        turn?.let { kit.turn(c, it, units) }
        at.revs?.let { revs(c, CarKit.platter(c, it, g, kit.fill), g, s) }
        kit.speed(c, CarKit.platter(c, at.speed, g, kit.fill), g, s, units)
        if (g.pane == Pane.SPLIT) {
            kit.reading(c, CarKit.platter(c, at.info, g, kit.fill), g, Readings.pick(listOf(Readings.fuel(s)) + Readings.all(s, units), 1).first())
        } else {
            info(c, at.info, g, s, units, song)
        }
    }

    /** A shade up from the bottom, so the instruments sit on a calm part of a busy map. */
    private fun shade(c: Canvas, full: RectF) {
        val top = full.bottom - full.height() * 0.45f
        shade.shader = LinearGradient(0f, top, 0f, full.bottom, Colors.BG and 0x00FFFFFF, (Colors.BG and 0x00FFFFFF) or (0xD8 shl 24), Shader.TileMode.CLAMP)
        c.drawRect(full.left, top, full.right, full.bottom, shade)
    }

    /** The revs as a number over a bar of leaning ticks, and the gear beside them. */
    private fun revs(c: Canvas, b: RectF, g: CarKit.Grid, s: Snapshot) {
        val h = b.height()
        val gearW = b.width() * 0.26f
        kit.label(g.minText)
        c.drawText("RPM", b.left, b.top + g.minText * 0.85f, kit.text)
        kit.label(g.minText, Colors.DIM, Paint.Align.RIGHT)
        c.drawText("GEAR", b.right, b.top + g.minText * 0.85f, kit.text)
        val rpm = s.rpm
        kit.number(min(h * 0.4f, (b.width() - gearW) / 3f), if (rpm == null) Colors.DIM else if (rpm >= Revs.REDLINE) Colors.RED else Colors.FG)
        c.drawText(rpm?.let { "%,d".format((it / 50f).roundToInt() * 50) } ?: "–", b.left, b.top + h * 0.66f, kit.text)
        kit.number(min(h * 0.62f, gearW * 1.3f), if (s.gear == null) Colors.GRID else Colors.FG, Paint.Align.RIGHT)
        c.drawText(s.gearText, b.right, b.top + h * 0.72f, kit.text)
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
            kit.fill.color = when {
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
            c.drawPath(tickPath, kit.fill)
        }
    }

    /** The time, the outside temperature and the fuel, or the time and the song while one is playing, on one platter. */
    private fun info(c: Canvas, row: RectF, g: CarKit.Grid, s: Snapshot, units: Units, song: NowPlaying?) {
        if (row.width() < g.minText * 8) return
        val b = CarKit.platter(c, row, g, kit.fill, padY = g.pad * 0.4f)
        val nowMs = System.currentTimeMillis()
        if (nowMs - timeFormatAt > 10_000) {
            timeFormat = android.text.format.DateFormat.getTimeFormat(app)
            timeFormatAt = nowMs
        }
        val fuel = Readings.fuel(s)
        val time = Triple("TIME", timeFormat.format(java.util.Date(nowMs)), Colors.FG)
        val outside = Triple("OUTSIDE", Readings.temp(s.ambientC ?: Weather.current?.tempC, units), Colors.FG)
        val left = Triple("FUEL", fuel.value, fuel.ink)
        val cells = when {
            song == null -> listOf(time, outside, left)
            // A warning keeps its place; the time is the one that can go.
            g.pane == Pane.WIDE -> listOf(time, left)
            fuel.level > Reading.Level.OK -> listOf(left)
            else -> listOf(time)
        }
        val room = if (song == null) b.width() else b.width() * if (cells.size == 2) 0.46f else 0.3f
        cells(c, RectF(b.left, b.top, b.left + room, b.bottom), g, cells)
        if (song != null) {
            CarKit.divider(c, b.left + room, b.top, b.bottom, kit.fill)
            val place = RectF(b.left + room + g.gap, b.top, b.right, b.bottom)
            songAt = place
            kit.song(c, place, g, song)
        }
    }

    private fun cells(c: Canvas, b: RectF, g: CarKit.Grid, cells: List<Triple<String, String, Int>>) {
        val w = b.width() / cells.size
        cells.forEachIndexed { i, (name, value, color) ->
            val x = b.left + w * i + w / 2
            if (i > 0) CarKit.divider(c, b.left + w * i, b.top, b.bottom, kit.fill)
            kit.label(g.minText, Colors.DIM, Paint.Align.CENTER)
            c.drawText(name, x, b.top + g.minText * 0.85f, kit.text)
            kit.number(min(b.height() * 0.5f, w * 0.24f), if (value == "–") Colors.DIM else color, Paint.Align.CENTER)
            c.drawText(value, x, b.bottom - b.height() * 0.06f, kit.text)
        }
    }
}
