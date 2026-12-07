package io.github.byjoelsamuel.drivesanity.nav

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import io.github.byjoelsamuel.drivesanity.Colors

/**
 * A weather code as a small line drawing, in place of a word. The hourly row used to spell the
 * condition out, and at six columns those words ran into each other.
 *
 * Every glyph is one stroke weight in one colour, drawn inside a box [size] across, centred on
 * (cx, cy), so a row of them lines up like one typeface.
 *
 * One of these per painter, never shared: the phone and the car draw their screens on different
 * threads, and a [Path] is not safe for two threads at once.
 */
class WeatherGlyph {
    enum class Kind { CLEAR, PARTLY, CLOUD, FOG, DRIZZLE, RAIN, SNOW, STORM }

    private val path = Path()

    fun draw(c: Canvas, code: Int, cx: Float, cy: Float, size: Float, color: Int = Colors.FG, paint: Paint) {
        val k = kind(code)
        paint.color = color
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = size * 0.085f
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.isAntiAlias = true
        when (k) {
            Kind.CLEAR -> sun(c, cx, cy, size, paint)
            Kind.PARTLY -> {
                sun(c, cx + size * 0.16f, cy - size * 0.16f, size * 0.62f, paint)
                cloud(c, cx - size * 0.06f, cy + size * 0.1f, size * 0.86f, paint)
            }
            Kind.CLOUD -> cloud(c, cx, cy, size, paint)
            Kind.FOG -> {
                cloud(c, cx, cy - size * 0.1f, size * 0.9f, paint)
                for (i in 0..1) {
                    val y = cy + size * (0.28f + i * 0.16f)
                    c.drawLine(cx - size * 0.3f, y, cx + size * (if (i == 0) 0.32f else 0.2f), y, paint)
                }
            }
            Kind.DRIZZLE, Kind.RAIN -> {
                cloud(c, cx, cy - size * 0.12f, size * 0.9f, paint)
                val drops = if (k == Kind.RAIN) 3 else 2
                for (i in 0 until drops) {
                    val x = cx + size * (-0.22f + i * 0.22f)
                    val y = cy + size * 0.26f
                    c.drawLine(x, y, x - size * 0.07f, y + size * 0.18f, paint)
                }
            }
            Kind.SNOW -> {
                cloud(c, cx, cy - size * 0.12f, size * 0.9f, paint)
                for (i in 0..1) {
                    val x = cx + size * (-0.14f + i * 0.28f)
                    val y = cy + size * 0.34f
                    val a = size * 0.1f
                    c.drawLine(x - a, y, x + a, y, paint)
                    c.drawLine(x, y - a, x, y + a, paint)
                }
            }
            Kind.STORM -> {
                cloud(c, cx, cy - size * 0.14f, size * 0.9f, paint)
                path.reset()
                path.moveTo(cx + size * 0.08f, cy + size * 0.14f)
                path.lineTo(cx - size * 0.08f, cy + size * 0.3f)
                path.lineTo(cx + size * 0.04f, cy + size * 0.32f)
                path.lineTo(cx - size * 0.08f, cy + size * 0.46f)
                c.drawPath(path, paint)
            }
        }
    }

    private fun sun(c: Canvas, cx: Float, cy: Float, size: Float, paint: Paint) {
        val r = size * 0.22f
        c.drawCircle(cx, cy, r, paint)
        // Eight rays, every 45°.
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val sx = (cx + Math.cos(a) * r * 1.55f).toFloat()
            val sy = (cy + Math.sin(a) * r * 1.55f).toFloat()
            val ex = (cx + Math.cos(a) * r * 2.05f).toFloat()
            val ey = (cy + Math.sin(a) * r * 2.05f).toFloat()
            c.drawLine(sx, sy, ex, ey, paint)
        }
    }

    private fun cloud(c: Canvas, cx: Float, cy: Float, size: Float, paint: Paint) {
        val w = size * 0.5f
        val h = size * 0.2f
        path.reset()
        path.moveTo(cx - w, cy + h)
        path.cubicTo(cx - w * 1.5f, cy + h * 0.2f, cx - w * 0.9f, cy - h * 0.9f, cx - w * 0.3f, cy - h * 0.55f)
        path.cubicTo(cx - w * 0.1f, cy - h * 1.7f, cx + w * 0.8f, cy - h * 1.5f, cx + w * 0.62f, cy - h * 0.3f)
        path.cubicTo(cx + w * 1.35f, cy - h * 0.25f, cx + w * 1.25f, cy + h, cx + w * 0.72f, cy + h)
        path.close()
        c.drawPath(path, paint)
    }

    companion object {
        fun kind(code: Int): Kind = when (code) {
            0, 1 -> Kind.CLEAR
            2 -> Kind.PARTLY
            3 -> Kind.CLOUD
            45, 48 -> Kind.FOG
            51, 53, 55, 56, 57 -> Kind.DRIZZLE
            61, 63, 65, 66, 67, 80, 81, 82 -> Kind.RAIN
            71, 73, 75, 77, 85, 86 -> Kind.SNOW
            95, 96, 99 -> Kind.STORM
            else -> Kind.CLOUD
        }
    }
}
