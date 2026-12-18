package io.github.byjoelsamuel.drivesanity

/** Which startup animation plays when the app opens and when Android Auto connects. */
enum class StartupLook(val title: String, val duration: Float) {
    /** An old TV switching on: a bright line opens into the picture. */
    TV("TV", 2.6f),

    /**
     * A late-night elevated expressway, drawn small and blocky like an early 3D console game: orange street lamps
     * stream past, a car's tail lights glow ahead, the city glows on the horizon, and the name comes up over it.
     */
    EXPRESSWAY("Expressway", 3.4f),
}
