package io.github.byjoelsamuel.drivesanity.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.byjoelsamuel.drivesanity.Readable

/** One round colour to tap. [mixed] marks the one that opens the sliders. */
class Swatch(val name: String, val color: Int, val mixed: Boolean = false)

/** A row (or more) of round colours; the picked one has a ring round it, and its name is written above. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Swatches(options: List<Swatch>, picked: Int, onPick: (Int) -> Unit) {
    Column {
        Text(options[picked].name, style = Type.body, color = Ui.label)
        Spacer(Modifier.height(Space.m))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            options.forEachIndexed { i, o ->
                val on = i == picked
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .selectable(selected = on, role = Role.RadioButton) { onPick(i) }
                        .semantics { contentDescription = o.name }
                        .border(2.dp, if (on) Ui.label else Color.Transparent, CircleShape)
                        .padding(6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // The one you mix yourself has a rainbow rim round its colour.
                    if (o.mixed) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(Brush.sweepGradient(RAINBOW)))
                        Box(Modifier.size(24.dp).clip(CircleShape).background(Color(o.color)))
                    } else {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(Color(o.color)))
                    }
                }
            }
        }
    }
}

/**
 * Three sliders to mix a colour: which one, how strong, how bright. [onChange] gets every step, already lightened if
 * it was too dark to read on the app's near-black background.
 */
@Composable
fun ColourSliders(color: Int, onChange: (Int) -> Unit) {
    // Kept here as well as in the colour: a grey has no hue, so reading it back would lose where the first slider was.
    var hsv by remember { mutableStateOf(hsvOf(color)) }
    var sent by remember { mutableStateOf(color) }
    if (color != sent) { // changed from outside, by Discard or a reset
        hsv = hsvOf(color)
        sent = color
    }
    fun move(h: Float = hsv[0], s: Float = hsv[1], v: Float = hsv[2]) {
        hsv = floatArrayOf(h, s, v)
        sent = Readable.on(AndroidColor.HSVToColor(hsv))
        onChange(sent)
    }
    fun at(h: Float = hsv[0], s: Float = hsv[1], v: Float = hsv[2]) = Color(AndroidColor.HSVToColor(floatArrayOf(h, s, v)))
    Column {
        GradientSlider("Colour", hsv[0] / 360f, RAINBOW) { move(h = it * 359.9f) }
        GradientSlider("Strength", hsv[1], listOf(at(s = 0f), at(s = 1f))) { move(s = it) }
        GradientSlider("Brightness", (hsv[2] - DARKEST) / (1f - DARKEST), listOf(at(v = DARKEST), at(v = 1f))) { move(v = DARKEST + it * (1f - DARKEST)) }
    }
}

private fun hsvOf(color: Int) = FloatArray(3).also { AndroidColor.colorToHSV(color, it) }

@Composable
private fun GradientSlider(name: String, value: Float, colors: List<Color>, onChange: (Float) -> Unit) {
    Column(Modifier.padding(top = Space.m)) {
        Text(name, style = Type.footnote, color = Ui.secondaryLabel)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(12.dp)) {
                drawRoundRect(Brush.horizontalGradient(colors), cornerRadius = CornerRadius(size.height / 2))
            }
            Slider(
                value = value.coerceIn(0f, 1f),
                onValueChange = onChange,
                colors = SliderDefaults.colors(
                    thumbColor = Ui.label,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                ),
                modifier = Modifier.semantics { contentDescription = name },
            )
        }
    }
}

private const val DARKEST = 0.35f
private val RAINBOW = (0..6).map { Color(AndroidColor.HSVToColor(floatArrayOf(it * 60f % 360f, 0.85f, 1f))) }
