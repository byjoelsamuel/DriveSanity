package io.github.byjoelsamuel.drivesanity

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

/** Seven-segment digits with the unlit segments faintly showing, for the screens that look like old displays. */
class SevenSegment {
    private val seg = Path()

    /**
     * Draws [value] right-aligned in [cells] cells starting at ([x], [y]), [h] tall: the unlit segments in [ghost],
     * the lit ones in [lit]. Digits, '-' and a decimal point only; a decimal comma counts as a point, because that's
     * how phones set to many languages write 13,8.
     */
    fun draw(c: Canvas, value: String, x: Float, y: Float, h: Float, cells: Int, lit: Paint, ghost: Paint) {
        val chars = split(value)
        val n = maxOf(cells, chars.size)
        val first = n - chars.size // right-aligned
        for (i in 0 until n) {
            val cx = x + i * (cellW(h) + cellGap(h))
            cell(c, '8', cx, y, h, ghost, dot = false)
            chars.getOrNull(i - first)?.let { (ch, dot) -> cell(c, ch, cx, y, h, lit, dot) }
        }
    }

    private fun cell(c: Canvas, ch: Char, x: Float, y: Float, h: Float, p: Paint, dot: Boolean) {
        val on = SEGMENTS[ch] ?: return
        val w = cellW(h)
        val t = h * 0.13f
        val g = h * 0.025f
        val slant = 0.1f // a slight italic lean, like old LCDs
        fun sx(px: Float, py: Float) = px + (y + h - py) * slant
        fun hor(yy: Float) {
            val x1 = x + t / 2 + g
            val x2 = x + w - t / 2 - g
            seg.reset()
            seg.moveTo(sx(x1, yy), yy)
            seg.lineTo(sx(x1 + t / 2, yy - t / 2), yy - t / 2)
            seg.lineTo(sx(x2 - t / 2, yy - t / 2), yy - t / 2)
            seg.lineTo(sx(x2, yy), yy)
            seg.lineTo(sx(x2 - t / 2, yy + t / 2), yy + t / 2)
            seg.lineTo(sx(x1 + t / 2, yy + t / 2), yy + t / 2)
            seg.close()
            c.drawPath(seg, p)
        }
        fun ver(xx: Float, y1: Float, y2: Float) {
            seg.reset()
            seg.moveTo(sx(xx, y1), y1)
            seg.lineTo(sx(xx + t / 2, y1 + t / 2), y1 + t / 2)
            seg.lineTo(sx(xx + t / 2, y2 - t / 2), y2 - t / 2)
            seg.lineTo(sx(xx, y2), y2)
            seg.lineTo(sx(xx - t / 2, y2 - t / 2), y2 - t / 2)
            seg.lineTo(sx(xx - t / 2, y1 + t / 2), y1 + t / 2)
            seg.close()
            c.drawPath(seg, p)
        }
        val mid = y + h / 2
        if ('a' in on) hor(y + t / 2)
        if ('g' in on) hor(mid)
        if ('d' in on) hor(y + h - t / 2)
        if ('f' in on) ver(x + t / 2, y + t / 2 + g, mid - g)
        if ('b' in on) ver(x + w - t / 2, y + t / 2 + g, mid - g)
        if ('e' in on) ver(x + t / 2, mid + g, y + h - t / 2 - g)
        if ('c' in on) ver(x + w - t / 2, mid + g, y + h - t / 2 - g)
        if (dot) c.drawCircle(sx(x + w + cellGap(h) * 0.5f, y + h - t / 2), y + h - t / 2, t * 0.55f, p)
    }

    companion object {
        private fun cellW(h: Float) = h * 0.56f
        private fun cellGap(h: Float) = h * 0.2f

        /** How wide [n] cells are at [h] tall. */
        fun width(n: Int, h: Float) = n * cellW(h) + (n - 1) * cellGap(h)

        /** One entry per cell: the character, and whether a point follows it. */
        internal fun split(value: String): List<Pair<Char, Boolean>> {
            val chars = ArrayList<Pair<Char, Boolean>>()
            for (ch in value) {
                if (ch != '.' && ch != ',') chars += ch to false
                else if (chars.isNotEmpty()) chars[chars.size - 1] = chars.last().first to true
            }
            return chars
        }

        private val SEGMENTS = mapOf(
            '0' to "abcdef", '1' to "bc", '2' to "abged", '3' to "abgcd", '4' to "fgbc",
            '5' to "afgcd", '6' to "afgedc", '7' to "abc", '8' to "abcdefg", '9' to "abcdfg", '-' to "g",
        )
    }
}
