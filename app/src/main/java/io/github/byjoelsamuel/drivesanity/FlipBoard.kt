package io.github.byjoelsamuel.drivesanity

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * A card that works like a roadside flip billboard: a row of upright slats that turn together, one a moment after
 * the next, to swap one picture for another. It holds each of its [FACES] pictures for [HOLD_MS], then flips to the
 * next, and so round.
 *
 * The pictures are drawn once into bitmaps and kept until [draw] is given a different key (new forecast, other
 * units), so a frame is only a few bitmap copies, even mid-flip.
 *
 * One per painter: it keeps bitmaps, and the car and the phone draw on different threads.
 */
class FlipBoard {
    private val faces = arrayOfNulls<Bitmap>(FACES)
    private var key: String? = null
    private val blit = Paint(Paint.FILTER_BITMAP_FLAG)
    private val fill = Paint()
    private val clip = Path()
    private val src = Rect()
    private val dst = RectF()

    /**
     * Draws the board over [b], with corners of [radius], as it stands at [nowMs]. [key] names what the pictures
     * show; when it changes they are drawn again with [face], which gets a canvas whose (0, 0) is [b]'s top-left
     * corner and the number of the picture to draw, 0 to [FACES] - 1.
     */
    fun draw(c: Canvas, b: RectF, radius: Float, key: String, nowMs: Long, face: (Canvas, Int) -> Unit) {
        val w = b.width().toInt()
        val h = b.height().toInt()
        if (w <= 0 || h <= 0) return
        val fullKey = "$key|$w|$h"
        if (fullKey != this.key || faces.any { it == null }) {
            for (i in 0 until FACES) {
                faces[i]?.recycle()
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                // Left clear, so whatever card the board is drawn on shows through.
                face(Canvas(bmp), i)
                faces[i] = bmp
            }
            this.key = fullKey
        }

        c.save()
        clip.reset()
        clip.addRoundRect(b, radius, radius, Path.Direction.CW)
        c.clipPath(clip)
        val n = slats(b.width(), b.height())
        val at = phase(nowMs, n)
        val sw = b.width() / n
        if (at.flipMs < 0) {
            c.drawBitmap(faces[at.from]!!, b.left, b.top, blit)
        } else {
            // Behind the slats: the dark inside of the sign, seen as they turn.
            fill.color = Color.argb(150, Color.red(Colors.BG), Color.green(Colors.BG), Color.blue(Colors.BG))
            c.drawRect(b, fill)
            for (i in 0 until n) {
                val p = slatTurn(at.flipMs, i)
                val bmp = faces[if (p < 0.5f) at.from else at.to]!!
                // Seen edge-on halfway through the turn, so its width goes as the cosine of the angle.
                val squeeze = abs(cos(p * PI)).toFloat()
                val x0 = (i * sw).toInt()
                val x1 = if (i == n - 1) w else ((i + 1) * sw).toInt()
                src.set(x0, 0, x1, h)
                val cx = b.left + (x0 + x1) / 2f
                val half = (x1 - x0) / 2f * squeeze
                dst.set(cx - half, b.top, cx + half, b.bottom)
                c.drawBitmap(bmp, src, dst, blit)
                // A slat turned away from the light is darker.
                fill.color = Color.argb((sin(p * PI) * SHADE).toInt(), 0, 0, 0)
                c.drawRect(dst, fill)
            }
        }
        // The seams between slats, always faintly there, as on the real thing.
        fill.color = Color.argb(SEAM_ALPHA, Color.red(Colors.BG), Color.green(Colors.BG), Color.blue(Colors.BG))
        val seam = maxOf(1f, b.width() / 420f)
        for (i in 1 until n) {
            val x = b.left + i * sw
            c.drawRect(x - seam / 2, b.top, x + seam / 2, b.bottom, fill)
        }
        c.restore()
    }

    /** Which picture shows at a moment, and, while the slats are turning, how far into the turn it is. */
    data class Phase(val from: Int, val to: Int, val flipMs: Long)

    companion object {
        const val FACES = 3
        const val HOLD_MS = 12_000L
        const val FLIP_MS = 650L
        const val STAGGER_MS = 40L
        private const val SHADE = 150.0
        private const val SEAM_ALPHA = 110

        /** How many slats a board [w] by [h] has: each about a tenth as wide as the board is tall. */
        fun slats(w: Float, h: Float): Int = (w / (h * 0.1f)).toInt().coerceIn(8, 28)

        /** The whole flip, first slat to last, for a board of [n] slats. */
        fun flipTotal(n: Int): Long = FLIP_MS + STAGGER_MS * (n - 1)

        fun phase(nowMs: Long, n: Int): Phase {
            val period = HOLD_MS + flipTotal(n)
            val cycle = Math.floorDiv(nowMs, period)
            val into = Math.floorMod(nowMs, period)
            val from = Math.floorMod(cycle, FACES.toLong()).toInt()
            val to = (from + 1) % FACES
            return Phase(from, to, if (into < HOLD_MS) -1L else into - HOLD_MS)
        }

        /** How far slat [i] has turned, 0 to 1, [flipMs] into the flip: eased, so it starts and stops gently. */
        fun slatTurn(flipMs: Long, i: Int): Float {
            val p = ((flipMs - i * STAGGER_MS).toFloat() / FLIP_MS).coerceIn(0f, 1f)
            return p * p * (3 - 2 * p)
        }

        private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

        /**
         * Draws whatever [art] paints over [b] as a pattern of square dots of [ink], each [cell] pixels, the way an
         * old printer or a dot-matrix sign shades: the brighter and more opaque the art is at a spot, the more dots
         * are lit there. [art] draws in the same coordinates as [c].
         */
        fun dither(c: Canvas, b: RectF, cell: Float, ink: Int, paint: Paint, art: (Canvas) -> Unit) {
            val cols = ceil(b.width() / cell).toInt()
            val rows = ceil(b.height() / cell).toInt()
            if (cols <= 0 || rows <= 0) return
            val small = Bitmap.createBitmap(cols, rows, Bitmap.Config.ARGB_8888)
            val sc = Canvas(small)
            sc.scale(1f / cell, 1f / cell)
            sc.translate(-b.left, -b.top)
            art(sc)
            val px = IntArray(cols * rows)
            small.getPixels(px, 0, cols, 0, 0, cols, rows)
            small.recycle()
            paint.color = ink
            paint.style = Paint.Style.FILL
            val dot = if (cell >= 4f) cell - 1f else cell
            for (y in 0 until rows) {
                for (x in 0 until cols) {
                    val v = px[y * cols + x]
                    val lum = (Color.red(v) * 0.3f + Color.green(v) * 0.59f + Color.blue(v) * 0.11f) / 255f
                    val amount = Color.alpha(v) / 255f * lum
                    val threshold = (BAYER[(y % 4) * 4 + x % 4] + 0.5f) / 16f
                    if (amount > threshold) {
                        val l = b.left + x * cell
                        val t = b.top + y * cell
                        c.drawRect(l, t, l + dot, t + dot, paint)
                    }
                }
            }
        }
    }
}
