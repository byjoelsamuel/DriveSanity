package io.github.byjoelsamuel.drivesanity.nav

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import io.github.byjoelsamuel.drivesanity.Colors
import io.github.byjoelsamuel.drivesanity.Fonts
import io.github.byjoelsamuel.drivesanity.media.MediaWatcher
import kotlin.math.min

/**
 * What to say when there's no turn to show: a headline and a line of help under it. [enabled] is the
 * "Google Maps directions" switch, [hasAccess] is Android's notification access.
 */
internal fun emptyTurnText(enabled: Boolean, hasAccess: Boolean): Pair<String, String> = when {
    // Switched off wins: it was a choice, so don't nag about access too.
    !enabled -> "Directions off" to "Turn them on in Settings on your phone"
    !hasAccess -> "No access" to "Allow notification access on your phone"
    else -> "No route" to "Start one in Google Maps"
}

/** Google Maps' next turn: the arrow, the distance, the street, and what's left of the trip. */
class TurnPainter(context: Context) {
    private val app = context.applicationContext
    private val labels = Fonts.dashLabels(context)
    private val numbers = Fonts.dashNumbers(context)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private var access = false
    private var accessAt = 0L

    fun draw(c: Canvas, b: RectF) {
        // Sized by the height, but capped so a narrow box still has room for the words.
        val u = min(b.height(), b.width() * 0.3f)
        val g = GoogleNav.current() ?: return drawEmpty(c, b, u)
        val top = b.centerY() - u / 2
        val icon = u * 0.72f
        drawArrow(c, g.arrow, b.left + icon / 2, b.centerY(), icon)
        val x = b.left + icon + u * 0.14f
        value(u * 0.43f, Colors.FG)
        line(c, g.toTurn ?: "", x, top + u * 0.43f, b.right)
        label(u * 0.22f, Colors.FG)
        line(c, g.instruction, x, top + u * 0.72f, b.right)
        label(u * 0.14f, Colors.DIM)
        if (g.trip.isNotEmpty()) line(c, g.trip + "  ·  Google Maps", x, top + u * 0.95f, b.right)
    }

    private fun drawEmpty(c: Canvas, b: RectF, u: Float) {
        val now = SystemClock.elapsedRealtime()
        if (accessAt == 0L || now - accessAt > 2_000) {
            access = MediaWatcher.hasAccess(app)
            accessAt = now
        }
        val (headline, hint) = emptyTurnText(GoogleNav.enabled, access)
        value(u * 0.22f, Colors.FG)
        line(c, headline, b.left, b.centerY(), b.right)
        label(u * 0.14f, Colors.DIM)
        line(c, hint, b.left, b.centerY() + u * 0.24f, b.right)
    }

    private fun line(c: Canvas, words: String, x: Float, baseline: Float, right: Float) {
        val fitted = TextUtils.ellipsize(words, text, right - x, TextUtils.TruncateAt.END)
        c.drawText(fitted, 0, fitted.length, x, baseline, text)
    }

    private fun drawArrow(c: Canvas, a: Arrow, cx: Float, cy: Float, size: Float) {
        val s = size * 0.4f
        stroke.color = Colors.FG
        stroke.strokeWidth = size * 0.12f
        path.reset()
        when (a) {
            Arrow.ARRIVE -> {
                fill.color = Colors.FG
                c.drawCircle(cx, cy - s * 0.2f, s * 0.5f, fill)
                c.drawLine(cx, cy + s * 0.3f, cx, cy + s, stroke)
                return
            }
            Arrow.STRAIGHT -> {
                path.moveTo(cx, cy + s); path.lineTo(cx, cy - s)
                head(cx, cy - s, 0f, -1f, s)
            }
            Arrow.LEFT, Arrow.RIGHT -> {
                val d = if (a == Arrow.LEFT) -1f else 1f
                path.moveTo(cx - d * s * 0.4f, cy + s); path.lineTo(cx - d * s * 0.4f, cy - s * 0.2f); path.lineTo(cx + d * s, cy - s * 0.2f)
                head(cx + d * s, cy - s * 0.2f, d, 0f, s)
            }
            Arrow.SLIGHT_LEFT, Arrow.SLIGHT_RIGHT -> {
                val d = if (a == Arrow.SLIGHT_LEFT) -1f else 1f
                path.moveTo(cx - d * s * 0.3f, cy + s); path.lineTo(cx - d * s * 0.3f, cy); path.lineTo(cx + d * s * 0.6f, cy - s * 0.9f)
                head(cx + d * s * 0.6f, cy - s * 0.9f, d * 0.7f, -0.7f, s)
            }
            Arrow.UTURN -> {
                path.moveTo(cx + s * 0.5f, cy + s); path.lineTo(cx + s * 0.5f, cy - s * 0.3f)
                path.quadTo(cx + s * 0.5f, cy - s, cx, cy - s); path.quadTo(cx - s * 0.5f, cy - s, cx - s * 0.5f, cy - s * 0.3f)
                path.lineTo(cx - s * 0.5f, cy + s * 0.4f)
                head(cx - s * 0.5f, cy + s * 0.4f, 0f, 1f, s)
            }
        }
        c.drawPath(path, stroke)
    }

    /** Adds an arrowhead at (x, y) pointing along (dx, dy) to [path]. */
    private fun head(x: Float, y: Float, dx: Float, dy: Float, s: Float) {
        val l = s * 0.5f
        // Two strokes at ±45° back from the tip.
        val bx = -dx; val by = -dy
        path.moveTo(x + (bx - by) * l * 0.7f, y + (by + bx) * l * 0.7f)
        path.lineTo(x, y)
        path.lineTo(x + (bx + by) * l * 0.7f, y + (by - bx) * l * 0.7f)
    }

    private fun label(size: Float, color: Int) = style(labels, 0.04f, size, color)

    private fun value(size: Float, color: Int) = style(numbers, 0f, size, color)

    private fun style(face: android.graphics.Typeface, spacing: Float, size: Float, color: Int) {
        text.typeface = face
        text.letterSpacing = spacing
        text.textSize = size
        text.color = color
        text.textAlign = Paint.Align.LEFT
    }
}
