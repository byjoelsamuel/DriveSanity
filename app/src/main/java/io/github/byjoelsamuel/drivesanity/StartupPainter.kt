package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The startup animation, in the style the owner picked ([StartupLook]):
 *
 *   - TV: a short CRT power-on. A bright line stretches across a black screen, opens up into a glowing
 *     picture, the name flickers in, and the whole thing, under scanlines and darkened corners, fades away.
 *   - Expressway: a late-night elevated highway in the blocky, dithered look of an early 3D game, with
 *     orange lamps rushing past, tail lights ahead and the city on the horizon; the name comes up over it.
 *
 * [t] is seconds since the start; it ends at [duration].
 */
class StartupPainter(context: Context) {
    private val app = context.applicationContext

    /** The style that plays: read when the animation starts, so a change takes effect next time. */
    var look: StartupLook = Prefs.startupLook(app)
        private set

    /** How long the current style runs, in seconds. */
    val duration get() = look.duration

    /** Picks up the chosen style; call when the animation is about to play. */
    fun begin() {
        look = Prefs.startupLook(app)
    }

    private val word = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.semibold(context) }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.medium(context) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scan = Paint().apply { color = Color.argb(70, 0, 0, 0) }
    private val vig = Paint()
    private var linesFor = RectF()
    private var lines = FloatArray(0)
    private var vigFor = RectF()
    private val path = Path()

    // The expressway's small picture, kept between frames.
    private var low: Bitmap? = null
    private var lowCanvas: Canvas? = null
    private var px: IntArray? = null
    private val lowFill = Paint() // no smoothing: hard pixel edges are the look
    private val blit = Paint() // and none when it's blown up either

    fun draw(c: Canvas, r: RectF, t: Float) {
        when (look) {
            StartupLook.TV -> tv(c, r, t)
            StartupLook.EXPRESSWAY -> expressway(c, r, t)
        }
    }

    private fun tv(c: Canvas, r: RectF, t: Float) {
        val fade = 1f - smooth(t, 2.15f, 2.6f)
        if (fade <= 0f) return
        val layer = c.saveLayerAlpha(r, (fade * 255).roundToInt())
        val w = r.width()
        val h = r.height()
        val cx = r.centerX()
        val cy = r.centerY()
        fill.color = BLACK
        c.drawRect(r, fill)

        // The line stretches out from the middle, then opens up into the picture.
        val grow = smooth(t, 0.12f, 0.45f)
        val open = smooth(t, 0.45f, 0.95f)
        val thin = max(2f, h * 0.008f)
        val halfH = thin / 2 + (h / 2 - thin / 2) * open * open
        val halfW = w / 2 * grow
        val bloomH = halfH + thin * 3 * (1f - open)
        fill.color = Color.argb((90 * (1f - open)).roundToInt(), 190, 215, 235)
        c.drawRect(cx - halfW, cy - bloomH, cx + halfW, cy + bloomH, fill)
        fill.color = mix(HOT, PHOSPHOR, open)
        c.drawRect(cx - halfW, cy - halfH, cx + halfW, cy + halfH, fill)

        // The name flickers in.
        val logo = smooth(t, 1.0f, 1.55f)
        if (logo > 0f) {
            val flicker = if (t < 1.5f) 0.85f + 0.15f * sin(t * 90f) else 1f
            val jitter = if (t < 1.35f) ((t * 997f) % 1f - 0.5f) * w * 0.004f else 0f
            word.textSize = min(w * 0.11f, h * 0.2f)
            word.textAlign = Paint.Align.CENTER
            word.letterSpacing = 0.04f
            word.color = Color.argb((logo * flicker * 255).roundToInt().coerceIn(0, 255), 232, 230, 225)
            word.setShadowLayer(word.textSize * 0.25f, 0f, 0f, Color.argb((170 * logo).roundToInt(), 143, 179, 194))
            val y = cy + word.textSize * 0.1f
            c.drawText("DriveSanity", cx + jitter, y, word)

            val sweep = smooth(t, 1.3f, 1.8f)
            val half = word.measureText("DriveSanity") / 2 * sweep
            fill.color = Color.argb((200 * logo).roundToInt(), 143, 179, 194)
            c.drawRect(cx - half, y + word.textSize * 0.18f, cx + half, y + word.textSize * 0.18f + thin, fill)

            val tag = smooth(t, 1.6f, 1.95f)
            small.textSize = word.textSize * 0.2f
            small.textAlign = Paint.Align.CENTER
            small.letterSpacing = 0.3f
            small.color = Color.argb((tag * 255).roundToInt(), 128, 132, 138)
            c.drawText("DRIVE SYSTEM ONLINE", cx, y + word.textSize * 0.62f, small)
        }

        // A faint refresh band rolling down the screen.
        if (open > 0.9f) {
            fill.color = Color.argb(14, 255, 255, 255)
            val top = r.top + ((t * 0.7f) % 1f) * h
            c.drawRect(r.left, top, r.right, min(r.bottom, top + h * 0.12f), fill)
        }
        scanlines(c, r)
        vignette(c, r)
        c.restoreToCount(layer)
    }

    // ---- Expressway ------------------------------------------------------------------------------

    /**
     * The expressway at night. The road is drawn into a small picture ([LOW_W] pixels across) with no smoothing,
     * then every pixel is pushed to a few levels per colour through a 4 × 4 dither, and the picture is blown up
     * without filtering: chunky, banded, and grainy, like the first 3D games. The name is drawn on top at full
     * resolution so it stays sharp.
     *
     * The road is a one-point perspective: a thing at distance z, x across and y up shows at
     * (vanishing point + x · f / z, horizon + (eye height - y) · f / z).
     */
    private fun expressway(c: Canvas, r: RectF, t: Float) {
        val end = StartupLook.EXPRESSWAY.duration
        val fade = smooth(t, 0f, 0.5f) * (1f - smooth(t, end - 0.45f, end))
        if (fade <= 0f) return
        val lh = (LOW_W * r.height() / r.width()).roundToInt().coerceIn(48, 240)
        if (low?.width != LOW_W || low?.height != lh) {
            low?.recycle()
            low = Bitmap.createBitmap(LOW_W, lh, Bitmap.Config.ARGB_8888)
            lowCanvas = Canvas(low!!)
            px = IntArray(LOW_W * lh)
        }
        road(lowCanvas!!, LOW_W.toFloat(), lh.toFloat(), t)
        posterize(low!!, px!!)
        val layer = c.saveLayerAlpha(r, (fade * 255).roundToInt())
        c.drawBitmap(low!!, null, r, blit)
        roadTitle(c, r, t)
        scanlines(c, r)
        vignette(c, r)
        c.restoreToCount(layer)
    }

    /** The night scene, into the small picture [lc], [w] by [h] pixels, [t] seconds in. */
    private fun road(lc: Canvas, w: Float, h: Float, t: Float) {
        val horizon = h * 0.47f
        val vx = w * 0.5f + sin(t * 0.9f) * w * 0.015f // a gentle drift, as if the road curves
        val f = h * 0.9f
        fun sx(x: Float, z: Float) = vx + x * f / z
        fun sy(y: Float, z: Float) = horizon + (EYE - y) * f / z
        val travelled = t * SPEED
        val near = 1.2f

        // Sky: deep blue overhead down to a warm city haze at the horizon; below it, the dark drop off the overpass.
        lowFill.shader = LinearGradient(0f, 0f, 0f, horizon, NIGHT_TOP, HAZE, Shader.TileMode.CLAMP)
        lc.drawRect(0f, 0f, w, horizon + 1, lowFill)
        lowFill.shader = LinearGradient(0f, horizon, 0f, h, HAZE_LOW, NIGHT_TOP, Shader.TileMode.CLAMP)
        lc.drawRect(0f, horizon, w, h, lowFill)
        lowFill.shader = null
        skyline(lc, w, h, horizon, t)

        // The road, darker far away, and the low concrete walls along both edges.
        lowFill.shader = LinearGradient(0f, horizon, 0f, h, ROAD_FAR, ROAD_NEAR, Shader.TileMode.CLAMP)
        quad(lc, sx(-ROAD, FAR), sy(0f, FAR), sx(-ROAD, near), sy(0f, near), sx(ROAD, near), sy(0f, near), sx(ROAD, FAR), sy(0f, FAR))
        lowFill.shader = null
        lowFill.color = WALL
        for (side in intArrayOf(-1, 1)) {
            val x = side * ROAD
            quad(lc, sx(x, FAR), sy(0f, FAR), sx(x, near), sy(0f, near), sx(x, near), sy(WALL_H, near), sx(x, FAR), sy(WALL_H, FAR))
        }

        // Dashed lane lines coming at you.
        lowFill.color = LINE
        var d = DASH_GAP - travelled % DASH_GAP
        while (d < FAR) {
            if (d > near) {
                val d2 = d + DASH_LEN
                for (lane in floatArrayOf(-LANE / 2, LANE / 2)) {
                    quad(lc, sx(lane - 0.08f, d2), sy(0f, d2), sx(lane - 0.08f, d), sy(0f, d), sx(lane + 0.08f, d), sy(0f, d), sx(lane + 0.08f, d2), sy(0f, d2))
                }
            }
            d += DASH_GAP
        }

        // The lamps, far ones first so the near ones draw over them: a pool of light on the road, the post, its
        // arm over the road, and the lamp.
        val zs = generateSequence(LAMP_GAP - travelled % LAMP_GAP) { it + LAMP_GAP }.takeWhile { it < FAR }.filter { it > near * 2 }.toList()
        for (z in zs.reversed()) {
            val near01 = (1f - z / FAR).coerceIn(0f, 1f)
            for (side in intArrayOf(-1, 1)) {
                val lampX = sx(side * (ROAD - 1.6f), z)
                val postX = sx(side * ROAD, z)
                val top = sy(LAMP_H, z)
                lowFill.color = Color.argb((55 * near01).roundToInt(), 255, 150, 60)
                val rad = 1.4f * f / z
                lc.drawOval(lampX - rad, sy(0f, z) - rad * 0.22f, lampX + rad, sy(0f, z) + rad * 0.22f, lowFill)
                lowFill.color = mix(NIGHT_TOP, POST, near01)
                val thick = max(1f, 0.12f * f / z)
                lc.drawRect(postX - thick / 2, top, postX + thick / 2, sy(WALL_H, z), lowFill)
                lc.drawRect(min(postX, lampX), top, max(postX, lampX), top + thick, lowFill)
                val lamp = max(1f, 0.32f * f / z)
                if (z < FAR * 0.55f) { // far off, the glows would only pile up into a blot at the vanishing point
                    lowFill.color = Color.argb((90 * near01).roundToInt(), 255, 170, 80)
                    lc.drawCircle(lampX, top + lamp * 0.25f, lamp * 2.5f, lowFill)
                }
                lowFill.color = LAMP
                lc.drawRect(lampX - lamp, top, lampX + lamp, top + max(1f, lamp * 0.5f), lowFill)
            }
        }
        car(lc, t, ::sx, ::sy)
    }

    /** The city on the horizon: blocks of towers, a few windows lit, sliding slowly by. */
    private fun skyline(lc: Canvas, w: Float, h: Float, horizon: Float, t: Float) {
        for (b in TOWERS) {
            val x = ((b[0] * w - t * 2.2f) % w + w) % w
            val top = horizon - b[1] * h * 0.2f
            lowFill.color = TOWER
            lc.drawRect(x, top, x + b[2] * w * 0.09f, horizon + 1, lowFill)
            lowFill.color = WINDOW
            var wy = top + 2
            var k = 0
            while (wy < horizon - 1) {
                if ((k * 7 + (b[0] * 100).toInt()) % 5 == 0) lc.drawRect(x + 1, wy, x + 2, wy + 1, lowFill)
                wy += 3
                k++
            }
        }
    }

    /** A car up ahead in the next lane: a dark shape with two tail lights and a red glow on the road under it. */
    private fun car(lc: Canvas, t: Float, sx: (Float, Float) -> Float, sy: (Float, Float) -> Float) {
        val z = 15f - sin(t * 0.7f) * 2f
        val x = LANE + sin(t * 1.3f) * 0.15f
        val half = 0.9f
        lowFill.color = Color.argb(70, 220, 40, 40)
        lc.drawOval(sx(x - half * 1.6f, z), sy(0f, z) - 1, sx(x + half * 1.6f, z), sy(0f, z) + 2, lowFill)
        lowFill.color = CAR
        lc.drawRect(sx(x - half, z), sy(1.3f, z), sx(x + half, z), sy(0.15f, z), lowFill)
        lowFill.color = TAIL
        for (s in intArrayOf(-1, 1)) {
            val tx = sx(x + s * (half - 0.2f), z)
            lc.drawRect(tx - 1, sy(0.75f, z), tx + 1, sy(0.6f, z) + 1, lowFill)
        }
    }

    /** The name, sharp, over the sky, with a thin sodium-orange rule and a blinking line under it. */
    private fun roadTitle(c: Canvas, r: RectF, t: Float) {
        val title = smooth(t, 1.0f, 1.5f)
        if (title <= 0f) return
        val cx = r.centerX()
        word.textSize = min(r.width() * 0.085f, r.height() * 0.15f)
        word.textAlign = Paint.Align.CENTER
        word.letterSpacing = 0.22f
        word.clearShadowLayer()
        word.color = Color.argb((title * 255).roundToInt(), 240, 236, 228)
        val y = r.top + r.height() * 0.3f
        c.drawText("DRIVESANITY", cx, y, word)
        val bar = word.measureText("DRIVESANITY") / 2 * smooth(t, 1.3f, 1.8f)
        fill.color = Color.argb((title * 230).roundToInt(), 235, 150, 70)
        c.drawRect(cx - bar, y + word.textSize * 0.22f, cx + bar, y + word.textSize * 0.22f + max(2f, r.height() * 0.006f), fill)
        if (t > 1.8f && (t * 1.6f) % 1f < 0.68f) {
            small.textSize = word.textSize * 0.24f
            small.textAlign = Paint.Align.CENTER
            small.letterSpacing = 0.35f
            small.color = Color.argb(220, 210, 204, 196)
            c.drawText("STARTING UP", cx, y + word.textSize * 0.72f, small)
        }
    }

    /** Fills the four-cornered shape (x0, y0) → (x1, y1) → (x2, y2) → (x3, y3). */
    private fun quad(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
        path.reset()
        path.moveTo(x0, y0)
        path.lineTo(x1, y1)
        path.lineTo(x2, y2)
        path.lineTo(x3, y3)
        path.close()
        c.drawPath(path, lowFill)
    }

    /** Pushes every pixel of [b] to [LEVELS] levels per colour through a 4 × 4 ordered dither. */
    private fun posterize(b: Bitmap, px: IntArray) {
        val w = b.width
        val hh = b.height
        b.getPixels(px, 0, w, 0, 0, w, hh)
        val step = 255f / (LEVELS - 1)
        for (y in 0 until hh) {
            for (x in 0 until w) {
                val i = y * w + x
                val v = px[i]
                val th = (BAYER[(y and 3) * 4 + (x and 3)] + 0.5f) / 16f - 0.5f
                fun q(ch: Int) = (((ch / step) + th).roundToInt().coerceIn(0, LEVELS - 1) * step).roundToInt()
                px[i] = Color.rgb(q(Color.red(v)), q(Color.green(v)), q(Color.blue(v)))
            }
        }
        b.setPixels(px, 0, w, 0, 0, w, hh)
    }

    private fun scanlines(c: Canvas, r: RectF) {
        val step = max(3f, r.height() / 200f)
        if (linesFor != r) {
            linesFor.set(r)
            val n = (r.height() / step).toInt()
            lines = FloatArray(n * 4)
            for (i in 0 until n) {
                val y = r.top + i * step + step * 0.5f
                lines[i * 4] = r.left
                lines[i * 4 + 1] = y
                lines[i * 4 + 2] = r.right
                lines[i * 4 + 3] = y
            }
            scan.strokeWidth = step * 0.45f
        }
        c.drawLines(lines, scan)
    }

    private fun vignette(c: Canvas, r: RectF) {
        if (vigFor != r) {
            vigFor.set(r)
            vig.shader = RadialGradient(
                r.centerX(), r.centerY(), hypot(r.width(), r.height()) / 2f,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(170, 0, 0, 0)),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(r, vig)
    }

    companion object {
        private val BLACK = Color.rgb(4, 5, 6)
        private val HOT = Color.rgb(245, 250, 255)
        private val PHOSPHOR = Color.rgb(20, 26, 32)

        // The expressway's colours: night sky, city haze, asphalt, concrete, sodium lamps.
        private val NIGHT_TOP = Color.rgb(8, 10, 26)
        private val HAZE = Color.rgb(78, 48, 44)
        private val HAZE_LOW = Color.rgb(34, 22, 26)
        private val TOWER = Color.rgb(18, 18, 30)
        private val WINDOW = Color.rgb(190, 140, 80)
        private val ROAD_FAR = Color.rgb(20, 20, 26)
        private val ROAD_NEAR = Color.rgb(44, 40, 42)
        private val WALL = Color.rgb(74, 66, 60)
        private val POST = Color.rgb(96, 92, 90)
        private val LAMP = Color.rgb(255, 196, 110)
        private val LINE = Color.rgb(196, 190, 176)
        private val CAR = Color.rgb(12, 12, 16)
        private val TAIL = Color.rgb(235, 50, 44)

        /** How many pixels across the expressway is drawn at before it's blown up. */
        private const val LOW_W = 200

        /** Levels per colour channel after the dither. */
        private const val LEVELS = 6

        private const val SPEED = 34f
        private const val EYE = 1.3f
        private const val WALL_H = 0.9f
        private const val FAR = 90f
        private const val ROAD = 5.6f
        private const val LANE = 3.6f
        private const val LAMP_GAP = 16f
        private const val LAMP_H = 5.5f
        private const val DASH_GAP = 9f
        private const val DASH_LEN = 3.2f

        private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

        /** Towers on the horizon: across (0 to 1), height (0 to 1), width (0 to 1). */
        private val TOWERS = listOf(
            floatArrayOf(0.02f, 0.35f, 0.6f), floatArrayOf(0.09f, 0.7f, 0.4f), floatArrayOf(0.14f, 0.45f, 0.8f),
            floatArrayOf(0.23f, 0.9f, 0.35f), floatArrayOf(0.29f, 0.5f, 0.7f), floatArrayOf(0.38f, 0.3f, 0.9f),
            floatArrayOf(0.47f, 0.62f, 0.45f), floatArrayOf(0.55f, 1f, 0.3f), floatArrayOf(0.6f, 0.4f, 0.8f),
            floatArrayOf(0.69f, 0.75f, 0.5f), floatArrayOf(0.77f, 0.38f, 0.7f), floatArrayOf(0.84f, 0.85f, 0.4f),
            floatArrayOf(0.9f, 0.5f, 0.6f), floatArrayOf(0.96f, 0.3f, 0.5f),
        )

        private fun smooth(t: Float, a: Float, b: Float): Float {
            val x = ((t - a) / (b - a)).coerceIn(0f, 1f)
            return x * x * (3 - 2 * x)
        }

        private fun mix(a: Int, b: Int, k: Float): Int {
            fun ch(x: Int, y: Int) = (x + (y - x) * k).roundToInt()
            return Color.rgb(ch(Color.red(a), Color.red(b)), ch(Color.green(a), Color.green(b)), ch(Color.blue(a), Color.blue(b)))
        }
    }
}
