package io.github.byjoelsamuel.drivesanity.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The shape of every card and group of rows. */
val CardShape = RoundedCornerShape(Radius.group)

/** A card in the grouped style: a slightly lighter panel on the background, no outline, with an optional small title. */
@Composable
fun InfoCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth().then(if (onClick != null) Modifier.clip(CardShape).clickable(onClick = onClick) else Modifier),
        shape = CardShape,
        color = Ui.groupedCell,
    ) {
        Column(Modifier.padding(Space.l)) {
            if (title != null) {
                Text(title, style = Type.footnote, color = Ui.secondaryLabel)
                Spacer(Modifier.height(Space.s))
            }
            content()
        }
    }
}

/**
 * The small header above a group, in the grouped-list style: capitals, footnote size, secondary colour, lined up
 * with the text inside the group.
 */
@Composable
fun SectionTitle(text: String) {
    Text(
        text.uppercase(),
        style = Type.footnote.copy(letterSpacing = 0.5.sp),
        color = Ui.secondaryLabel,
        modifier = Modifier.padding(top = Space.xl, bottom = 6.dp, start = Space.l),
    )
}

/** A big number with a small unit after it. */
@Composable
fun BigValue(value: String, unit: String, color: Color = Ui.fg, size: Int = 30) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(value, fontSize = size.sp, fontWeight = FontWeight.SemiBold, color = color, lineHeight = size.sp, style = TextStyle(fontFamily = Poppins, fontFeatureSettings = "tnum", letterSpacing = (-0.02 * size).sp))
        if (unit.isNotEmpty()) {
            Spacer(Modifier.width(4.dp))
            Text(unit, style = Type.subheadline, color = Ui.secondaryLabel, modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

/** A plain rounded bar, filled to [fraction]. */
@Composable
fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(Ui.line, cornerRadius = r)
        val f = fraction.coerceIn(0f, 1f)
        if (f > 0f) drawRoundRect(color, size = Size(size.width * f, size.height), cornerRadius = r)
    }
}

/** A small status pill: a coloured dot and a word or two. One you can press still has a 48dp touch area. */
@Composable
fun StatusPill(text: String, color: Color, onClick: (() -> Unit)? = null) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = if (onClick != null) Modifier.minimumInteractiveComponentSize().clip(CircleShape).clickable(role = Role.Button, onClick = onClick) else Modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(CircleShape)
                .background(color.copy(alpha = 0.14f))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(7.dp))
            Text(text, style = Type.footnote, color = Ui.label)
        }
    }
}

/**
 * A segmented control: a few options side by side, the chosen one on a lighter thumb. For switching between views
 * or picking one of two or three settings. A light tick is felt when it changes.
 */
@Composable
fun Segments(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.control)).background(Ui.fill).padding(2.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(Radius.control - 2.dp))
                    .background(if (on) Ui.fillSelected else Color.Transparent)
                    .selectable(selected = on, onClick = {
                        if (!on) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(i)
                    }, role = Role.RadioButton)
                    .heightIn(min = 36.dp)
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = if (on) Type.subheadline.copy(fontWeight = FontWeight.SemiBold) else Type.subheadline, color = Ui.label)
            }
        }
    }
}

/** The main action on a screen: a filled capsule in the tint colour. One per screen, at most. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = CircleShape,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Ui.tint, contentColor = Ui.bg, disabledContainerColor = Ui.fill, disabledContentColor = Ui.tertiaryLabel),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
    ) { Text(text, style = Type.headline) }
}

/** A secondary action: tint-coloured text on a grey capsule. */
@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, destructive: Boolean = false) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 44.dp),
        shape = CircleShape,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Ui.fill,
            contentColor = if (destructive) Ui.destructive else Ui.tint,
            disabledContainerColor = Ui.fill,
            disabledContentColor = Ui.tertiaryLabel,
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
    ) { Text(text, style = Type.callout.copy(fontWeight = FontWeight.SemiBold)) }
}

/** An action as plain tint-coloured text, for inside a card or after a list. */
@Composable
fun TintButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, destructive: Boolean = false) {
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = 44.dp)) {
        Text(text, style = Type.callout.copy(fontWeight = FontWeight.SemiBold), color = if (destructive) Ui.destructive else Ui.tint)
    }
}

enum class TabIcon { DRIVE, LAUNCH, TRIPS, SETUP }

/** Simple line icons for the bottom bar, drawn so there's no icon library to pull in. */
@Composable
fun TabGlyph(icon: TabIcon, color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
        when (icon) {
            TabIcon.DRIVE -> {
                drawArc(color, 150f, 240f, false, topLeft = Offset(w * 0.1f, w * 0.12f), size = Size(w * 0.8f, w * 0.8f), style = stroke)
                drawLine(color, Offset(w * 0.5f, w * 0.52f), Offset(w * 0.72f, w * 0.32f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
            }
            TabIcon.LAUNCH -> {
                // A chequered flag on a pole.
                drawLine(color, Offset(w * 0.2f, w * 0.12f), Offset(w * 0.2f, w * 0.9f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
                val cell = w * 0.18f
                for (r in 0..2) for (c in 0..3) {
                    if ((r + c) % 2 == 0) drawRect(color, Offset(w * 0.3f + c * cell, w * 0.16f + r * cell), Size(cell, cell))
                }
                drawRect(color, Offset(w * 0.3f, w * 0.16f), Size(cell * 4, cell * 3), style = Stroke(w * 0.05f))
            }
            TabIcon.TRIPS -> {
                for (k in 0..2) {
                    val y = w * (0.25f + k * 0.25f)
                    drawCircle(color, w * 0.06f, Offset(w * 0.15f, y))
                    drawLine(color, Offset(w * 0.32f, y), Offset(w * 0.88f, y), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
                }
            }
            TabIcon.SETUP -> {
                val knobs = listOf(0.65f, 0.3f, 0.55f)
                for (k in 0..2) {
                    val y = w * (0.25f + k * 0.25f)
                    drawLine(color, Offset(w * 0.1f, y), Offset(w * 0.9f, y), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
                    drawCircle(Ui.bg, w * 0.11f, Offset(w * knobs[k], y))
                    drawCircle(color, w * 0.11f, Offset(w * knobs[k], y), style = Stroke(w * 0.08f))
                }
            }
        }
    }
}
