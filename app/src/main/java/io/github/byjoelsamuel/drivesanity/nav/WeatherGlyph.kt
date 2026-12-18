package io.github.byjoelsamuel.drivesanity.nav

import android.graphics.Canvas
import android.graphics.Paint
import io.github.byjoelsamuel.drivesanity.Colors

/**
 * A weather code as a small pixel picture, 16 by 16, in place of a word. The hourly row used to spell the condition
 * out, and at six columns those words ran into each other.
 *
 * '#' is a lit pixel and '+' is a half-lit one, drawn as a checkerboard (every other pixel), which is how the
 * flip-board weather shades too. Every picture is one colour, inside a box [size] across centred on (cx, cy), so a
 * row of them lines up like one typeface.
 *
 * Nothing in here is kept between calls, so one painter's copy can't trip over another's on a different thread.
 */
class WeatherGlyph {
    enum class Kind { CLEAR, PARTLY, CLOUD, FOG, DRIZZLE, RAIN, SNOW, STORM }

    fun draw(c: Canvas, code: Int, cx: Float, cy: Float, size: Float, color: Int = Colors.FG, paint: Paint) {
        val rows = ART.getValue(kind(code))
        val cell = size / GRID
        // A sliver between pixels once they're big enough to see it: it reads as a dot-matrix sign, not a smudge.
        val gap = if (cell >= 4f) cell * 0.14f else 0f
        val left = cx - size / 2
        val top = cy - size / 2
        paint.color = color
        paint.style = Paint.Style.FILL
        paint.isAntiAlias = false
        for (y in 0 until GRID) {
            val row = rows[y]
            for (x in 0 until GRID) {
                val lit = when (row[x]) {
                    '#' -> true
                    '+' -> (x + y) % 2 == 0
                    else -> false
                }
                if (lit) c.drawRect(left + x * cell, top + y * cell, left + (x + 1) * cell - gap, top + (y + 1) * cell - gap, paint)
            }
        }
        paint.isAntiAlias = true
    }

    companion object {
        const val GRID = 16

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

        /** The pictures, a row of text per pixel row. */
        internal val ART: Map<Kind, List<String>> = mapOf(
            Kind.CLEAR to listOf(
                "................",
                ".......#........",
                "...#...#...#....",
                "....#.....#.....",
                "......+##.......",
                ".....+####......",
                ".##.+######.##..",
                ".....+####......",
                "......+##.......",
                "....#.....#.....",
                "...#...#...#....",
                ".......#........",
                "................",
                "................",
                "................",
                "................",
            ),
            Kind.PARTLY to listOf(
                "...........#....",
                "........#.....#.",
                "..........###...",
                ".........#####..",
                "......##.#####.#",
                ".....####..###..",
                "...########.....",
                "..##########....",
                ".############...",
                ".############...",
                "..++++++++++....",
                "................",
                "................",
                "................",
                "................",
                "................",
            ),
            Kind.CLOUD to listOf(
                "................",
                "................",
                "................",
                "................",
                "......####......",
                "....########....",
                "...##########...",
                "..############..",
                ".##############.",
                ".##############.",
                ".##############.",
                "..++++++++++++..",
                "................",
                "................",
                "................",
                "................",
            ),
            Kind.FOG to listOf(
                "................",
                "................",
                "......####......",
                "....########....",
                "...##########...",
                "..############..",
                ".##############.",
                "..++++++++++++..",
                "................",
                "..++++++++++++..",
                "................",
                "...++++++++++...",
                "................",
                "....++++++++....",
                "................",
                "................",
            ),
            Kind.DRIZZLE to listOf(
                "................",
                "......####......",
                "....########....",
                "...##########...",
                "..############..",
                ".##############.",
                ".##############.",
                "..++++++++++++..",
                "................",
                "....#.....#.....",
                "................",
                ".......#.....#..",
                "................",
                "....#.....#.....",
                "................",
                "................",
            ),
            Kind.RAIN to listOf(
                "................",
                "......####......",
                "....########....",
                "...##########...",
                "..############..",
                ".##############.",
                ".##############.",
                "..++++++++++++..",
                "................",
                "...#...#...#....",
                "..#...#...#.....",
                "................",
                "....#...#...#...",
                "...#...#...#....",
                "................",
                "................",
            ),
            Kind.SNOW to listOf(
                "................",
                "......####......",
                "....########....",
                "...##########...",
                "..############..",
                ".##############.",
                ".##############.",
                "..++++++++++++..",
                "................",
                "...#.....#......",
                "..###...###.....",
                "...#.....#..#...",
                "...........###..",
                "......#.....#...",
                ".....###........",
                "......#.........",
            ),
            Kind.STORM to listOf(
                "................",
                "......####......",
                "....########....",
                "...##########...",
                "..############..",
                ".##############.",
                ".##############.",
                "..++++++++++++..",
                "........##......",
                ".......##.......",
                "......#####.....",
                "........##......",
                ".......##.......",
                "......#.........",
                "................",
                "................",
            ),
        )
    }
}
