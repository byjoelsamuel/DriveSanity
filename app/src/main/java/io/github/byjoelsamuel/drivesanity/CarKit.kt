package io.github.byjoelsamuel.drivesanity

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.max
import kotlin.math.min

/**
 * The layout rules the car screens share, after Apple's guidelines for in-car screens (followed, not copied: no
 * Apple files or fonts are used):
 *
 *   - one margin and one gap everywhere, taken from the screen's short side, so every screen lines up the same way
 *     on any shape of screen;
 *   - readings that belong together sit on a platter, a rounded card one step lighter than the background, instead
 *     of floating loose or being split by rules;
 *   - nothing smaller than [Grid.minText], so a label can be read at arm's length;
 *   - colour only for state (the lights, warnings), never for decoration.
 */
object CarKit {
    /** A platter: one step lighter than [Colors.BG]. */
    val PLATTER = Color.rgb(27, 30, 34)

    /**
     * The shape of the space a screen has. Android Auto and CarPlay lay a screen out by this rather than by its size in
     * pixels, and so does every screen here.
     */
    enum class Pane {
        /** An ultra-wide display (21:9 and wider): three columns. */
        WIDE,

        /** The usual 5:3 to 16:9 display: two columns. */
        NORMAL,

        /** Nearly square: this app beside Android Auto's own cards. Only what matters most, in larger type. */
        SPLIT,

        /** Upright: one column. */
        TALL;

        companion object {
            fun of(r: RectF): Pane {
                val shape = if (r.height() <= 0f) 1f else r.width() / r.height()
                return when {
                    shape >= 2.05f -> WIDE
                    shape >= 1.2f -> NORMAL
                    shape >= 0.8f -> SPLIT
                    else -> TALL
                }
            }
        }
    }

    /** Spacing for a screen whose safe area is [r]. [larger] is for screens that show less, in bigger type, in a split screen. */
    class Grid(r: RectF, larger: Boolean = true) {
        private val unit = min(r.width(), r.height())
        val pane = Pane.of(r)

        /** Between the screen's edge and everything on it. */
        val margin = unit * 0.05f

        /** Between two platters. */
        val gap = unit * 0.03f

        /** A platter's corners. */
        val radius = unit * 0.045f

        /** Inside a platter, between its edge and what's on it. */
        val pad = unit * 0.045f

        /** The smallest text on a car screen: captions and units are this size, never smaller. */
        val minText = max(unit * if (larger && pane == Pane.SPLIT) 0.05f else 0.042f, 11f)

        /** [r] less the margin. */
        val inner = RectF(r.left + margin, r.top + margin, r.right - margin, r.bottom - margin)
    }

    /** Draws a platter over [b] and returns the space inside it. */
    fun platter(c: Canvas, b: RectF, g: Grid, paint: Paint, padX: Float = g.pad, padY: Float = g.pad): RectF {
        paint.color = PLATTER
        c.drawRoundRect(b, g.radius, g.radius, paint)
        return RectF(b.left + padX, b.top + padY, b.right - padX, b.bottom - padY)
    }

    /** A thin upright line between two parts of one platter. */
    fun divider(c: Canvas, x: Float, top: Float, bottom: Float, paint: Paint) {
        paint.color = Colors.GRID
        c.drawRect(x - 1f, top, x + 1f, bottom, paint)
    }

    /** [msg] wrapped to [width] at the top-left [x], [y], in [paint]'s size and colour; returns its height. */
    fun wrapped(c: Canvas, msg: String, x: Float, y: Float, width: Float, paint: TextPaint, maxLines: Int = 4): Float {
        if (width <= 0f) return 0f
        val layout = StaticLayout.Builder.obtain(msg, 0, msg.length, paint, width.toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(maxLines)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
        val align = paint.textAlign
        paint.textAlign = Paint.Align.LEFT
        c.save()
        c.translate(x, y)
        layout.draw(c)
        c.restore()
        paint.textAlign = align
        return layout.height.toFloat()
    }
}
