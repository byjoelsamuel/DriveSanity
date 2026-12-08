package io.github.byjoelsamuel.drivesanity

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/**
 * A small ASCII cat that lives along the bottom of the Clock screen. It wanders from one end to the other
 * ([CatWalk] decides where and when), sits down to wash its tail and blink, smiles now and then, and
 * sometimes curls up for a nap.
 *
 * The motion comes from the clock, not from a frame counter, so the chosen rate only decides how
 * often it's sampled: 14 fps steps like an old terminal, 60 fps is smooth. Nothing here allocates
 * per frame apart from the finished lines, so it's cheap to draw at 60.
 */
object AsciiCat {
    /** Rows the cat is drawn from, left to right, top to bottom. The tail is added to the right. */
    private val BODY = listOf(
        " /\\_/\\ ",
        "(=%s=)",
        " > ^ < ",
        "(\")_(\")",
    )

    /** Tail shapes, in order of a full sweep. The sweep plays forwards then backwards. */
    private val TAIL = listOf(
        listOf("   ", "   ", "   ", " ~_"),
        listOf("   ", "   ", "  _", " / "),
        listOf("   ", "  _", " / ", "   "),
        listOf("   ", "   ", "  _", " \\ "),
    )

    private const val SWEEP_MS = 1_400.0
    private const val BREATH_MS = 2_600.0
    private const val BLINK_EVERY_MS = 4_000.0
    private const val BLINK_FOR_MS = 140.0
    private const val SMILE_EVERY_MS = 9_000.0
    private const val SMILE_FOR_MS = 1_400.0

    /** Walking, facing right: the same body over four leg positions. Every row is [WALK_W] wide. */
    private val WALK_TOP = listOf(
        "         /\\_/\\ ",
        " (\\_____( o.o )",
        "  \\_____  =v=  ",
    )
    private val LEGS = listOf("   /|  /|      ", "   ||  ||      ", "   |\\  |\\      ", "   ||  ||      ")

    /** Asleep, curled up, with a z that drifts. */
    private val SLEEP = listOf(
        listOf("      z  ", " /\\_/\\ Z ", "( -.- )  ", "(\")_(\")~"),
        listOf("      Z  ", " /\\_/\\ z ", "( -.- )  ", "(\")_(\")~"),
    )

    /** The widest pose, in characters: the walk. */
    const val WALK_W = 15

    /** The clock rounded to the chosen rate: the only place the rate is used. */
    private fun sampled(nowMs: Long, fps: Int): Double {
        val step = 1000.0 / fps.coerceIn(1, 120)
        return (nowMs / step).toLong() * step
    }

    /** How the cat looks at [nowMs], sampled at [fps]. */
    fun lines(nowMs: Long, fps: Int): List<String> {
        val t = sampled(nowMs, fps)
        // A sine makes the tail ease at the ends of its sweep instead of snapping back.
        val sweep = (sin(t / SWEEP_MS * 2 * Math.PI) + 1) / 2
        val tail = TAIL[(sweep * (TAIL.size - 1)).roundToInt().coerceIn(0, TAIL.size - 1)]
        val eyes = when {
            t % BLINK_EVERY_MS < BLINK_FOR_MS -> "-.-"
            t % SMILE_EVERY_MS < SMILE_FOR_MS -> "^.^"
            else -> "o.o"
        }
        return BODY.mapIndexed { i, row -> (if (i == 1) row.format(eyes) else row) + tail[i] }
    }

    /**
     * How far the cat is breathing up or down, -1 to 1. There are only four tail shapes, so without
     * this the rate would make no visible difference; this moves by pixels, so 60 fps really is
     * smoother than 14 and the setting is worth having.
     */
    fun breath(nowMs: Long, fps: Int): Float = sin(sampled(nowMs, fps) / BREATH_MS * 2 * Math.PI).toFloat()

    /**
     * Draws the cat with its bottom-right corner at (right, bottom). [paint] is used as given,
     * so the caller sets the typeface, size and colour. Returns the width it took.
     */
    fun draw(c: Canvas, right: Float, bottom: Float, paint: Paint, nowMs: Long, fps: Int): Float {
        val rows = lines(nowMs, fps)
        val lineH = paint.textSize * 1.02f
        val width = paint.measureText(rows.maxByOrNull { it.length } ?: "")
        var y = bottom - lineH * (rows.size - 1) + breath(nowMs, fps) * paint.textSize * 0.09f
        for (row in rows) {
            c.drawText(row, right - width, y, paint)
            y += lineH
        }
        return width
    }

    /** The box the cat would take, for leaving room for it. */
    fun bounds(right: Float, bottom: Float, paint: Paint): RectF {
        val lineH = paint.textSize * 1.02f
        val width = paint.measureText(BODY[3] + "  ")
        return RectF(right - width, bottom - lineH * BODY.size, right, bottom)
    }

    /** A walking frame: [step] picks the legs, and [right] says which way it faces. */
    fun walking(step: Int, right: Boolean): List<String> {
        val rows = WALK_TOP + LEGS[Math.floorMod(step, LEGS.size)]
        return if (right) rows else rows.map(::mirror)
    }

    /** Asleep, at [nowMs]. */
    fun sleeping(nowMs: Long): List<String> = SLEEP[((nowMs / 900) % SLEEP.size).toInt()]

    /** A row seen from the other side: reversed, with the characters that lean turned round. */
    fun mirror(row: String): String = row.reversed().map {
        when (it) {
            '/' -> '\\'
            '\\' -> '/'
            '(' -> ')'
            ')' -> '('
            '<' -> '>'
            '>' -> '<'
            else -> it
        }
    }.joinToString("")

    /**
     * Draws the cat walking along [floor] (it stands on the floor's bottom edge), moved on by [walk].
     * [paint] is used as given, so the caller sets the typeface, size and colour.
     */
    fun drawOnFloor(c: Canvas, floor: RectF, paint: Paint, nowMs: Long, fps: Int, walk: CatWalk) {
        val t = sampled(nowMs, fps).toLong()
        val charW = paint.measureText("M")
        val maxW = charW * WALK_W
        // About six characters a second: a stroll, so it crosses a wide screen in ten seconds or so.
        walk.step(t, floor.width() - maxW, charW * 6f)
        val rows = when (walk.mode) {
            CatWalk.Mode.WALK -> walking((walk.walkedPx / (charW * 1.4f)).toInt(), walk.facingRight)
            CatWalk.Mode.SIT -> lines(t, fps)
            CatWalk.Mode.SLEEP -> sleeping(t)
        }
        val w = charW * rows.maxOf { it.length }
        val left = floor.left + walk.x + maxW / 2 - w / 2
        val lineH = paint.textSize * 1.02f
        // Sitting, it breathes; walking, it bobs a little with each step.
        val bob = when (walk.mode) {
            CatWalk.Mode.WALK -> if ((walk.walkedPx / (charW * 1.4f)).toInt() % 2 == 0) 0f else -paint.textSize * 0.06f
            else -> breath(t, fps) * paint.textSize * 0.09f
        }
        var y = floor.bottom - lineH * (rows.size - 1) - paint.descent() + bob
        for (row in rows) {
            c.drawText(row, left, y, paint)
            y += lineH
        }
    }
}

/**
 * Where the cat is and what it's doing: it walks to a spot picked at random, sits there for a few seconds
 * (washing its tail, blinking), and now and then curls up and sleeps for longer, then sets off again. The
 * spot is always a fair way from where it is, so it really crosses the screen.
 */
class CatWalk(private val random: Random = Random.Default) {
    enum class Mode { SIT, WALK, SLEEP }

    var mode = Mode.SIT
        private set

    /** How far the cat's box is from the left of its room, in pixels. */
    var x = -1f
        private set

    var facingRight = true
        private set

    /** How far it has walked, in pixels: picks the legs, so they keep time with the ground. */
    var walkedPx = 0f
        private set

    private var target = 0f
    private var until = 0L
    private var lastMs = 0L

    /** Moves the cat on to [nowMs], in a room [room] pixels wide (its box's left edge can go from 0 to that), at [speed] pixels a second. */
    fun step(nowMs: Long, room: Float, speed: Float) {
        val range = room.coerceAtLeast(0f)
        if (x < 0f) {
            x = random.nextFloat() * range
            lastMs = nowMs
            rest(nowMs)
        }
        x = x.coerceIn(0f, range) // the screen can change size
        val dt = (nowMs - lastMs).coerceIn(0L, 250L) / 1000f
        lastMs = nowMs
        when (mode) {
            Mode.WALK -> {
                target = target.coerceIn(0f, range)
                val d = target - x
                val stride = speed * dt
                if (abs(d) <= stride) {
                    walkedPx += abs(d)
                    x = target
                    rest(nowMs)
                } else {
                    x += sign(d) * stride
                    walkedPx += stride
                }
            }
            Mode.SIT, Mode.SLEEP -> if (nowMs >= until) setOff(range)
        }
    }

    private fun setOff(range: Float) {
        // Somewhere at least a quarter of the way across from here, so it's a real walk.
        var t = random.nextFloat() * range
        repeat(6) { if (abs(t - x) < range * 0.25f) t = random.nextFloat() * range }
        target = t
        facingRight = target >= x
        mode = Mode.WALK
    }

    private fun rest(nowMs: Long) {
        if (random.nextInt(5) == 0) {
            mode = Mode.SLEEP
            until = nowMs + 8_000 + random.nextInt(7_000)
        } else {
            mode = Mode.SIT
            until = nowMs + 3_000 + random.nextInt(6_000)
        }
    }
}
