package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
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
 *   - Desktop: a late-90s computer starting. A blue sky with clouds drifting across, the name in the
 *     middle, and three blocks sliding along a bar under it, as an old progress bar did.
 *   - Star: a star streaks across a night sky trailing a rainbow, bursts where it lands, and the name
 *     sparkles in under it.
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
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sky = Paint()
    private var skyFor = RectF()
    private val blocks = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val p0 = PointF()
    private val p1 = PointF()

    fun draw(c: Canvas, r: RectF, t: Float) {
        when (look) {
            StartupLook.TV -> tv(c, r, t)
            StartupLook.DESKTOP -> desktop(c, r, t)
            StartupLook.STAR -> star(c, r, t)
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

    // ---- Desktop ---------------------------------------------------------------------------------

    private fun desktop(c: Canvas, r: RectF, t: Float) {
        val end = StartupLook.DESKTOP.duration
        val fade = smooth(t, 0f, 0.35f) * (1f - smooth(t, end - 0.45f, end))
        fill.color = BLACK
        c.drawRect(r, fill)
        if (fade <= 0f) return
        val layer = c.saveLayerAlpha(r, (fade * 255).roundToInt())
        val w = r.width()
        val h = r.height()
        // The sky: deep blue at the top to pale at the horizon.
        if (skyFor != r) {
            skyFor.set(r)
            sky.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(SKY_TOP, SKY_MID, SKY_LOW), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(r, sky)
        // Clouds drifting right, each a cluster of soft round puffs, the far ones smaller and slower.
        for ((i, cl) in CLOUDS.withIndex()) {
            val speed = 0.03f + 0.025f * cl[2]
            val x = r.left + (((cl[0] + t * speed) % 1.3f) - 0.15f) * w
            val y = r.top + cl[1] * h
            val size = h * (0.06f + 0.07f * cl[2])
            cloud(c, x, y, size, 150 + i * 12)
        }
        // The name, white with a soft shadow, settling in.
        val name = smooth(t, 0.35f, 0.9f)
        val cx = r.centerX()
        word.textSize = min(w * 0.1f, h * 0.18f)
        word.textAlign = Paint.Align.CENTER
        word.letterSpacing = 0.02f
        word.color = Color.argb((name * 255).roundToInt(), 255, 255, 255)
        word.setShadowLayer(word.textSize * 0.08f, word.textSize * 0.04f, word.textSize * 0.06f, Color.argb((120 * name).roundToInt(), 0, 20, 60))
        val y = r.top + h * 0.47f + (1f - name) * h * 0.03f
        c.drawText("DriveSanity", cx, y, word)
        word.clearShadowLayer()
        small.textSize = word.textSize * 0.2f
        small.textAlign = Paint.Align.CENTER
        small.letterSpacing = 0.15f
        small.color = Color.argb((smooth(t, 0.7f, 1.1f) * 230).roundToInt(), 235, 244, 255)
        c.drawText("STARTING UP", cx, y + word.textSize * 0.55f, small)

        // The bar: a dark rounded track with three blocks sliding along it, round and round.
        val barW = min(w * 0.3f, h * 0.9f)
        val barH = max(8f, h * 0.035f)
        val track = RectF(cx - barW / 2, r.top + h * 0.72f, cx + barW / 2, r.top + h * 0.72f + barH)
        val shown = smooth(t, 0.6f, 0.9f)
        fill.color = Color.argb((shown * 200).roundToInt(), 10, 24, 60)
        c.drawRoundRect(track, barH * 0.3f, barH * 0.3f, fill)
        stroke.style = Paint.Style.STROKE
        stroke.strokeWidth = max(1f, barH * 0.08f)
        stroke.color = Color.argb((shown * 200).roundToInt(), 230, 240, 255)
        c.drawRoundRect(track, barH * 0.3f, barH * 0.3f, stroke)
        val block = barH * 0.8f
        val gap = block * 0.28f
        val inset = barH * 0.1f
        val run = barW + 3 * (block + gap)
        val head = track.left - 3 * (block + gap) + ((t * 0.55f) % 1f) * run
        c.save()
        c.clipRect(track.left + inset, track.top, track.right - inset, track.bottom)
        for (k in 0 until 3) {
            val x = head + k * (block + gap)
            blocks.shader = LinearGradient(0f, track.top, 0f, track.bottom, intArrayOf(BLOCK_HI, BLOCK, BLOCK_LO), null, Shader.TileMode.CLAMP)
            blocks.alpha = (shown * 255).roundToInt()
            c.drawRect(x, track.top + inset, x + block, track.bottom - inset, blocks)
        }
        c.restore()
        c.restoreToCount(layer)
    }

    private fun cloud(c: Canvas, x: Float, y: Float, size: Float, alpha: Int) {
        fill.color = Color.argb(alpha, 255, 255, 255)
        c.drawOval(x - size * 1.6f, y - size * 0.35f, x + size * 1.6f, y + size * 0.45f, fill)
        c.drawCircle(x - size * 0.7f, y - size * 0.1f, size * 0.55f, fill)
        c.drawCircle(x + size * 0.1f, y - size * 0.35f, size * 0.75f, fill)
        c.drawCircle(x + size * 0.9f, y - size * 0.05f, size * 0.5f, fill)
    }

    // ---- Star ------------------------------------------------------------------------------------

    private fun star(c: Canvas, r: RectF, t: Float) {
        val end = StartupLook.STAR.duration
        val fade = 1f - smooth(t, end - 0.45f, end)
        fill.color = NIGHT
        c.drawRect(r, fill)
        if (fade <= 0f) return
        val layer = c.saveLayerAlpha(r, (fade * 255).roundToInt())
        val w = r.width()
        val h = r.height()
        // A few small stars twinkling in the background.
        for ((i, p) in SPECKS.withIndex()) {
            val tw = 0.55f + 0.45f * sin(t * (2.2f + i % 3) + i)
            fill.color = Color.argb((tw * 170 * smooth(t, 0f, 0.4f)).roundToInt(), 220, 230, 255)
            c.drawCircle(r.left + p[0] * w, r.top + p[1] * h, max(1.2f, h * 0.0035f), fill)
        }
        // The star flies along a curve from off the left edge to just above the middle, easing in to land.
        val fly = smooth(t, 0.15f, 1.55f)
        val land = PointF()
        at(r, 1f, land)
        val band = max(3f, h * 0.012f)
        if (fly > 0f) {
            // The rainbow: six bands following the star, fading out towards the tail.
            val tail = 0.45f
            val from = (fly - tail).coerceAtLeast(0f)
            val steps = 40
            val after = 1f - smooth(t, 1.9f, 2.6f) // the trail fades once the star has landed
            for (b in RAINBOW.indices) {
                val off = (b - (RAINBOW.size - 1) / 2f) * band
                stroke.style = Paint.Style.STROKE
                stroke.strokeCap = Paint.Cap.ROUND
                stroke.strokeWidth = band * 1.05f
                for (k in 0 until steps) {
                    val s0 = from + (fly - from) * k / steps
                    val s1 = from + (fly - from) * (k + 1) / steps
                    at(r, s0, p0)
                    at(r, s1, p1)
                    val nx = -(p1.y - p0.y)
                    val ny = p1.x - p0.x
                    val len = max(0.001f, hypot(nx, ny))
                    val ox = nx / len * off
                    val oy = ny / len * off
                    val along = (k + 1f) / steps
                    stroke.color = RAINBOW[b]
                    stroke.alpha = (along * along * 235 * after).roundToInt()
                    c.drawLine(p0.x + ox, p0.y + oy, p1.x + ox, p1.y + oy, stroke)
                }
            }
            // The star itself: a white four-pointed glint with a soft glow.
            val head = PointF()
            at(r, fly, head)
            val size = h * (0.045f + 0.035f * smooth(t, 1.4f, 1.7f) * (1f - smooth(t, 1.7f, 2.4f)))
            glint(c, head.x, head.y, size, 255)
        }
        // A burst where it lands: thin rays that grow and fade.
        val burst = smooth(t, 1.5f, 1.75f) * (1f - smooth(t, 1.75f, 2.3f))
        if (burst > 0f) {
            stroke.style = Paint.Style.STROKE
            stroke.strokeWidth = max(1.5f, h * 0.005f)
            stroke.color = Color.argb((burst * 220).roundToInt(), 255, 250, 230)
            val reach = h * 0.16f * smooth(t, 1.5f, 2.1f)
            for (k in 0 until 8) {
                val a = Math.PI * 2 * k / 8 + 0.2
                val inner = reach * 0.45f
                c.drawLine(
                    land.x + (cos(a) * inner).toFloat(), land.y + (sin(a) * inner).toFloat(),
                    land.x + (cos(a) * reach).toFloat(), land.y + (sin(a) * reach).toFloat(), stroke,
                )
            }
        }
        // The name sparkles in under where the star landed.
        val name = smooth(t, 1.65f, 2.2f)
        if (name > 0f) {
            word.textSize = min(w * 0.1f, h * 0.17f)
            word.textAlign = Paint.Align.CENTER
            word.letterSpacing = 0.03f
            word.color = Color.argb((name * 255).roundToInt(), 255, 255, 255)
            word.setShadowLayer(word.textSize * 0.3f, 0f, 0f, Color.argb((name * 150).roundToInt(), 170, 150, 255))
            val y = land.y + h * 0.2f
            c.drawText("DriveSanity", r.centerX(), y, word)
            word.clearShadowLayer()
            // A few glints along the name as it appears.
            val half = word.measureText("DriveSanity") / 2
            for (k in 0 until 3) {
                val g = smooth(t, 1.8f + k * 0.12f, 1.95f + k * 0.12f) * (1f - smooth(t, 2.1f + k * 0.12f, 2.4f + k * 0.12f))
                if (g > 0f) glint(c, r.centerX() - half + half * (0.3f + 0.7f * k), y - word.textSize * (0.75f - 0.2f * k), h * 0.025f, (g * 255).roundToInt())
            }
        }
        c.restoreToCount(layer)
    }

    /** Where the star is at [s] (0 to 1) along its curve: a quadratic swoop from bottom-left to above the middle. */
    private fun at(r: RectF, s: Float, out: PointF) {
        val x0 = r.left - r.width() * 0.05f
        val y0 = r.top + r.height() * 0.8f
        val xc = r.left + r.width() * 0.25f
        val yc = r.top + r.height() * 0.02f
        val x1 = r.centerX()
        val y1 = r.top + r.height() * 0.38f
        val u = 1f - s
        out.set(u * u * x0 + 2 * u * s * xc + s * s * x1, u * u * y0 + 2 * u * s * yc + s * s * y1)
    }

    /** A four-pointed glint with a soft round glow. */
    private fun glint(c: Canvas, x: Float, y: Float, size: Float, alpha: Int) {
        fill.color = Color.argb(alpha * 70 / 255, 255, 245, 220)
        c.drawCircle(x, y, size * 0.9f, fill)
        fill.color = Color.argb(alpha, 255, 255, 255)
        path.reset()
        path.moveTo(x, y - size)
        path.quadTo(x, y, x + size * 0.55f, y)
        path.quadTo(x, y, x, y + size)
        path.quadTo(x, y, x - size * 0.55f, y)
        path.quadTo(x, y, x, y - size)
        path.close()
        c.drawPath(path, fill)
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
        private val SKY_TOP = Color.rgb(28, 78, 168)
        private val SKY_MID = Color.rgb(84, 146, 222)
        private val SKY_LOW = Color.rgb(168, 206, 240)
        private val BLOCK_HI = Color.rgb(150, 230, 140)
        private val BLOCK = Color.rgb(60, 170, 70)
        private val BLOCK_LO = Color.rgb(30, 120, 45)
        private val NIGHT = Color.rgb(8, 10, 28)

        /** Red to violet, softened a little so it isn't harsh on a dark car screen. */
        private val RAINBOW = intArrayOf(
            Color.rgb(240, 84, 84), Color.rgb(246, 150, 70), Color.rgb(246, 214, 92),
            Color.rgb(110, 200, 120), Color.rgb(90, 150, 240), Color.rgb(160, 110, 230),
        )

        /** Clouds: where each starts across (0 to 1), how high (0 to 1), and how near (0 far to 1 near). */
        private val CLOUDS = listOf(
            floatArrayOf(0.05f, 0.18f, 0.2f), floatArrayOf(0.55f, 0.12f, 0.1f), floatArrayOf(0.3f, 0.82f, 0.9f),
            floatArrayOf(0.85f, 0.3f, 0.5f), floatArrayOf(0.7f, 0.88f, 0.7f), floatArrayOf(0.15f, 0.62f, 0.4f),
        )

        /** Background stars, across and down (0 to 1). */
        private val SPECKS = listOf(
            floatArrayOf(0.08f, 0.15f), floatArrayOf(0.22f, 0.4f), floatArrayOf(0.35f, 0.1f), floatArrayOf(0.48f, 0.7f),
            floatArrayOf(0.62f, 0.2f), floatArrayOf(0.72f, 0.55f), floatArrayOf(0.85f, 0.12f), floatArrayOf(0.93f, 0.42f),
            floatArrayOf(0.15f, 0.85f), floatArrayOf(0.4f, 0.88f), floatArrayOf(0.66f, 0.86f), floatArrayOf(0.9f, 0.78f),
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
