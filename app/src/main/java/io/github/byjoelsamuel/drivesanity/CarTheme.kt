package io.github.byjoelsamuel.drivesanity

import android.graphics.Color
import androidx.core.graphics.ColorUtils

/**
 * The colour of the "lights" on the car screens: the lit rev ticks, the gauge bars, the peak marker and the
 * highlights. Warnings keep their own amber and red whatever is chosen, so a hot engine always looks the same.
 * Seven presets, and [OWN], which is any colour the person picks. Classic green is the colour the app always had.
 */
enum class CarTheme(val title: String, private val preset: Int?) {
    CLASSIC("Classic green", Color.rgb(143, 174, 139)),
    GR86("GR86 orange", Color.rgb(255, 112, 32)),
    ICE("Ice blue", Color.rgb(110, 196, 255)),
    TRACK("Track red", Color.rgb(232, 64, 58)),
    WHITE("White", Color.rgb(236, 236, 232)),
    VIOLET("Violet", Color.rgb(168, 132, 255)),
    NEON("Neon pink", Color.rgb(255, 84, 176)),
    OWN("Your own colour", null),
    ;

    /** The colour of the lights with this chosen. */
    val light: Int get() = preset ?: own

    /** The same, with [ownLight] standing in for the person's own colour (for previews). */
    fun lightWith(ownLight: Int): Int = preset ?: ownLight

    companion object {
        /** What the painters use right now; [DashPainter] keeps both in step with the settings. */
        @Volatile var current: CarTheme = CLASSIC

        /** The colour [OWN] stands for, until the person picks one: a warm yellow. */
        val DEFAULT_OWN = Color.rgb(255, 214, 64)

        @Volatile var own: Int = DEFAULT_OWN
    }
}

/** What the phone app's buttons, switches and highlights are coloured with. */
enum class AppColour(val title: String) {
    BLUE("Quiet blue"),
    MATCH("Same as the car screens"),
    OWN("Your own colour"),
    ;

    /** The colour itself, given the car lights and the person's own app colour. */
    fun resolve(light: Int, own: Int): Int = when (this) {
        BLUE -> QUIET_BLUE
        MATCH -> light
        OWN -> own
    }

    companion object {
        val QUIET_BLUE = Color.rgb(143, 179, 194)
    }
}

/** Keeps a colour someone picked readable: everything here is drawn on near-black. */
object Readable {
    private const val CONTRAST = 4.5

    /** [color], lightened just enough to stand out from the background when it's too dark. */
    fun on(color: Int, background: Int = Colors.BG): Int {
        var c = ColorUtils.setAlphaComponent(color, 255)
        repeat(40) {
            if (ColorUtils.calculateContrast(c, background) >= CONTRAST) return c
            c = ColorUtils.blendARGB(c, Color.WHITE, 0.05f)
        }
        return c
    }
}
