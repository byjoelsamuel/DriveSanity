package io.github.byjoelsamuel.drivesanity

import android.graphics.Color
import io.github.byjoelsamuel.drivesanity.nav.WeatherGlyph

/**
 * The two colours the Clock screen's background is washed with, from the weather outside: one for how warm it is
 * (blue-grey when it's freezing, a muted green at about 15 °C, a dusty sand from 30 °C) and one for the sky (that
 * same warmth when it's clear, greyer as the cloud thickens, slate for rain, pale for snow, a dark violet-grey for
 * a storm). They're kept dull on purpose: the screen sits next to the road, and it should look like weather
 * through tinted glass, not a light show.
 */
object WeatherSky {
    private val COLD = Color.rgb(64, 86, 112)
    private val MILD = Color.rgb(70, 90, 78)
    private val HOT = Color.rgb(128, 96, 62)
    private val GREY = Color.rgb(76, 80, 86)
    private val RAIN = Color.rgb(52, 68, 86)
    private val SNOW = Color.rgb(108, 118, 130)
    private val STORM = Color.rgb(56, 50, 70)

    /** How warm it is as a colour; grey when the temperature isn't known. */
    fun warmth(tempC: Float?): Int = when {
        tempC == null -> GREY
        tempC <= 0f -> COLD
        tempC < 15f -> Colors.mix(COLD, MILD, tempC / 15f)
        tempC < 30f -> Colors.mix(MILD, HOT, (tempC - 15f) / 15f)
        else -> HOT
    }

    /** The sky for weather code [code] (Open-Meteo's), starting from [warmth]; just the warmth when it's unknown. */
    fun sky(code: Int?, warmth: Int): Int = when (code?.let(WeatherGlyph::kind)) {
        null, WeatherGlyph.Kind.CLEAR -> warmth
        WeatherGlyph.Kind.PARTLY -> Colors.mix(warmth, GREY, 0.35f)
        WeatherGlyph.Kind.CLOUD -> Colors.mix(warmth, GREY, 0.7f)
        WeatherGlyph.Kind.FOG -> GREY
        WeatherGlyph.Kind.DRIZZLE -> Colors.mix(RAIN, GREY, 0.4f)
        WeatherGlyph.Kind.RAIN -> RAIN
        WeatherGlyph.Kind.SNOW -> SNOW
        WeatherGlyph.Kind.STORM -> STORM
    }
}
