package io.github.byjoelsamuel.drivesanity

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A small ASCII cat that sits in the corner of the Clock screen, washing its tail and blinking.
 *
 * The motion comes from the clock, not from a frame counter, so the chosen rate only decides how
 * often it's sampled: 14 fps steps like an old terminal, 60 fps is smooth. Nothing here allocates
 * per frame apart from the finished lines, so it's cheap to draw at 60.
 */
object AsciiCat {
    /** Rows the cat is drawn from, left to right, top to bottom. The tail is added to the right. */
    private val BODY = listOf(
        " /\\_/\\ ",
        "( %s )",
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
        val eyes = if (t % BLINK_EVERY_MS < BLINK_FOR_MS) "-.-" else "o.o"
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
}
