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
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The Map screen, laid out like the map view of a digital cockpit: the map runs to the edges of the whole surface with
 * the car in the middle, and the instruments sit on platters in its corners. Thin tick bars instead of round dials.
 *
 * On a wide screen the revs and gear are in the bottom-left corner, the speed in the bottom-right, the next turn on the
 * right, and what's playing along the bottom between them. Beside Android Auto's own cards, one of which is the music,
 * only the next turn and the speed are left. On a tall screen everything stacks up from the bottom.
 */
class MapScreenPainter(context: Context) {
    private val kit = DashKit(context)
    private val map = MapPainter(Fonts.dashLabels(context), Fonts.dashNumbers(context))
    private val shade = Paint()
    private val tickPath = Path()

    /** Where the song was drawn, so a touch on it can open the Music screen. */
    var songAt: RectF? = null
        private set

    /** Where everything goes, worked out first so the map can keep its names out from under it. */
    private class Places(val turn: RectF, val speed: RectF, val revs: RectF?, val playing: RectF?, val route: RectF)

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
                    playing = RectF(b.left + cornerW + g.gap, bottom - h * 0.17f, b.right - cornerW - g.gap, bottom),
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
                    playing = null,
                    route = RectF(b.left + w * 0.06f, top + h * 0.2f, b.right - w * 0.06f, low - g.gap),
                )
            }
            Pane.TALL -> {
                val barTop = bottom - h * 0.07f
                val low = barTop - g.gap
                val half = (w - g.gap) / 2
                Places(
                    turn = RectF(b.left, b.top + h * 0.08f, b.right, b.top + h * 0.25f),
                    speed = RectF(b.right - half, low - h * 0.14f, b.right, low),
                    revs = RectF(b.left, low - h * 0.14f, b.left + half, low),
                    playing = RectF(b.left, barTop, b.right, bottom),
                    route = RectF(b.left + w * 0.06f, b.top + h * 0.28f, b.right - w * 0.06f, low - h * 0.18f),
                )
            }
        }
    }

    /**
     * [r] is the area Android Auto says is clear and [full] the whole surface, which the map fills. [day] draws the map
     * light, for daylight; the platters over it stay dark so the figures read the same day and night. [noAccess] is when Android hasn't been told this app may see what's playing.
     */
    fun draw(c: Canvas, r: RectF, s: Snapshot, units: Units, full: RectF = r, song: NowPlaying? = null, day: Boolean = false, noAccess: Boolean = false) {
        songAt = null
        val g = CarKit.Grid(r)
        val at = places(g)
        val turn = at.turn.takeIf { MapPainter.hasDirections }
        val playing = at.playing?.takeIf { song != null || noAccess }
        map.day = day
        kit.fill.color = map.ground
        c.drawRect(full, kit.fill)
        map.draw(
            c, full, s, units, fadeLeft = false, fadeTop = false, fadeRight = false, fadeBottom = false, limitSign = false, credit = false,
            carAt = if (g.pane == Pane.TALL) 0.5f else 0.56f, camera = MapCamera.car, fit = at.route,
            covered = listOfNotNull(turn, at.revs, at.speed, playing).map { RectF(it) },
        )
        if (!day) shade(c, full)
        map.drawCredit(c, g.inner.centerX(), g.inner.bottom, full, Paint.Align.CENTER)

        turn?.let { kit.turn(c, it, units) }
        at.revs?.let { revs(c, CarKit.platter(c, it, g, kit.fill), g, s) }
        kit.speed(c, CarKit.platter(c, at.speed, g, kit.fill), g, s, units)
        playing?.let { nowPlaying(c, it, g, song) }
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

    /** What's playing. With nothing loaded there's no bar, only map. */
    private fun nowPlaying(c: Canvas, row: RectF, g: CarKit.Grid, song: NowPlaying?) {
        val b = CarKit.platter(c, row, g, kit.fill, padY = g.pad * 0.5f)
        if (song != null) {
            songAt = RectF(row)
            kit.song(c, b, g, song)
            return
        }
        kit.note(c, b, g, "Allow notification access")
    }
}
