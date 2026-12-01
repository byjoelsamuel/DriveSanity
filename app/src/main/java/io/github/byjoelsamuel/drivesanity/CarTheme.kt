package io.github.byjoelsamuel.drivesanity

import android.graphics.Color

/**
 * The colour of the "lights" on the car screens: the lit rev ticks, the gauge bars, the peak marker and the
 * highlights. Warnings keep their own amber and red in every preset, so a hot engine looks the same whichever is
 * chosen. Six presets; Classic green is the colour the app always had.
 */
enum class CarTheme(val title: String, val light: Int) {
    CLASSIC("Classic green", Color.rgb(143, 174, 139)),
    GR86("GR86 orange", Color.rgb(255, 112, 32)),
    ICE("Ice blue", Color.rgb(110, 196, 255)),
    TRACK("Track red", Color.rgb(232, 64, 58)),
    WHITE("White", Color.rgb(236, 236, 232)),
    VIOLET("Violet", Color.rgb(168, 132, 255)),
    ;

    companion object {
        /** The preset the painters use right now; [DashPainter] keeps it in step with the setting. */
        @Volatile var current: CarTheme = CLASSIC
    }
}
