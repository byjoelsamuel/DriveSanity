package io.github.byjoelsamuel.drivesanity

/** Which startup animation plays when the app opens and when Android Auto connects. */
enum class StartupLook(val title: String, val duration: Float) {
    /** An old TV switching on: a bright line opens into the picture. */
    TV("TV", 2.6f),

    /** A late-90s computer starting: blue sky, drifting clouds, a row of blocks sliding along a bar. */
    DESKTOP("Desktop", 3.2f),

    /** A star streaks across the screen trailing a rainbow, and the name sparkles in where it lands. */
    STAR("Star", 3.2f),
}
