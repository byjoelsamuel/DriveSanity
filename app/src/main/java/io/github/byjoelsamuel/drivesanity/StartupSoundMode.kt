package io.github.byjoelsamuel.drivesanity

/** What plays when the app starts. */
enum class StartupSoundMode(val title: String) {
    OFF("Off"),
    READER("Reader"),
    CHIME("Chime"),
    SPARKLE("Sparkle"),
    VOICE("Voice"),
    CUSTOM("My file"),
}
