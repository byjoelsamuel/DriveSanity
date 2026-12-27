package io.github.byjoelsamuel.drivesanity.map

/**
 * How close the map is. It follows the car and picks its own zoom from the speed; the buttons move that in or out by a
 * step, or show the whole route at once with north up. The car's screen and the phone each have their own.
 */
class MapCamera {
    /** Steps closer (+) or further (−) than the map's own choice. */
    var step = 0
        private set

    /** The whole route in view, instead of following the car. */
    var overview = false
        private set

    val following get() = step == 0 && !overview

    fun closer() = move(1)

    fun further() = move(-1)

    private fun move(by: Int) {
        overview = false
        step = (step + by).coerceIn(-MOST, MOST)
    }

    /** The whole route, or back to following the car. */
    fun toggleOverview() {
        overview = !overview
        step = 0
    }

    fun follow() {
        overview = false
        step = 0
    }

    /** Closer in when slow, further out on the highway, then whatever the buttons say. */
    fun zoom(kmh: Float): Int {
        val own = when {
            kmh < 35f -> 17
            kmh < 80f -> 16
            else -> 15
        }
        return (own + step).coerceIn(NEAREST_OUT, CLOSEST)
    }

    companion object {
        private const val MOST = 4
        private const val NEAREST_OUT = 11
        const val CLOSEST = 18

        val car = MapCamera()
        val phone = MapCamera()
    }
}
