package io.github.byjoelsamuel.drivesanity.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import io.github.byjoelsamuel.drivesanity.Session
import io.github.byjoelsamuel.drivesanity.SessionPoint
import io.github.byjoelsamuel.drivesanity.TripSummary
import io.github.byjoelsamuel.drivesanity.Units
import io.github.byjoelsamuel.drivesanity.hms
import io.github.byjoelsamuel.drivesanity.oneDecimal
import java.io.File
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One recording opened up: the numbers, the path on a plain map coloured by speed, speed and RPM
 * against time with a scrubber (drag to move along the drive, and the dot on the path moves with
 * it).
 */
@Composable
fun SessionScreen(file: File, units: Units, onBack: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    BackHandler(onBack = onBack)
    // Both at once: a summary that came in later would push the buttons down as someone reaches for them.
    val loaded by produceState<Pair<Session, TripSummary?>?>(null, file) {
        value = withContext(Dispatchers.IO) { Session.read(file) to TripSummary.load(file) }
    }
    var at by remember { mutableFloatStateOf(0f) } // 0..1 along the drive

    NavPage(prettyName(file), backLabel = "Trips", onBack = onBack) {
        val s = loaded?.first
        if (s == null) {
            Text("Reading…", style = MaterialTheme.typography.bodyMedium, color = Ui.dim, modifier = Modifier.padding(top = 12.dp))
            return@NavPage
        }
        if (s.points.isEmpty()) {
            Text("There's nothing in this recording.", style = MaterialTheme.typography.bodyMedium, color = Ui.dim, modifier = Modifier.padding(top = 12.dp))
            SettingsGroup { ActionRow("Delete Recording", destructive = true, onClick = onDelete) }
            return@NavPage
        }

        SettingsGroup("The drive") {
            GroupBody {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
                    Column {
                        Text("Distance", style = Type.footnote, color = Ui.secondaryLabel)
                        BigValue(oneDecimal(units.distance(s.distanceM)), units.distanceLabel)
                    }
                    Column {
                        Text("Time", style = Type.footnote, color = Ui.secondaryLabel)
                        BigValue(hms(s.durationS), "")
                    }
                }
            }
            for (
            (label, value) in listOf(
                "Top speed" to "${units.speed(s.topKmh / 3.6f).roundToInt()} ${units.label}",
                "Average while moving" to "${units.speed(s.avgMovingKmh / 3.6f).roundToInt()} ${units.label}",
                "Highest revs" to if (s.maxRpm > 0) "%,d".format(s.maxRpm.roundToInt()) else "–",
                "Hardest braking" to "%.2f g".format(s.peakBrakeG),
                "Hardest acceleration" to "%.2f g".format(s.peakAccelG),
                "Hardest corner" to "%.2f g".format(s.peakLatG),
            )
            ) {
                RowDivider(indent = Space.l)
                ValueRow(label, value)
            }
        }

        loaded?.second?.let { sum -> SummaryGroup(sum, units) }

        if (s.path.size > 1) {
            SectionTitle("Path")
            InfoCard {
                PathMap(s, at)
                Text("Coloured by speed: slow is green, fast is red.", style = MaterialTheme.typography.bodySmall, color = Ui.dim, modifier = Modifier.padding(top = 6.dp))
            }
        }

        SectionTitle("Speed and revs")
        InfoCard {
            Chart(s, at) { at = it }
            Spacer(Modifier.height(8.dp))
            val p = pointAt(s, at)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Readout("Time", hms(p.t))
                Readout("Speed", p.kmh?.let { "${units.speed(it / 3.6f).roundToInt()} ${units.label}" } ?: "–")
                Readout("RPM", p.rpm?.let { "%,d".format(it.roundToInt()) } ?: "–")
                Readout("Throttle", p.throttle?.let { "${it.roundToInt()}%" } ?: "–")
            }
            Text("Drag along the graph to move through the drive.", style = MaterialTheme.typography.bodySmall, color = Ui.dim, modifier = Modifier.padding(top = 6.dp))
        }

        SectionTitle("Share")
        SessionShare(file, s, units)

        SettingsGroup(footer = "The spreadsheet is the whole recording as a CSV file.") {
            ActionRow("Share Spreadsheet", onClick = onShare)
            RowDivider(indent = Space.l)
            ActionRow("Delete Recording", destructive = true, onClick = onDelete)
        }
    }
}

private fun pointAt(s: Session, at: Float): SessionPoint {
    val i = (at * (s.points.size - 1)).roundToInt().coerceIn(0, s.points.size - 1)
    return s.points[i]
}

@Composable
private fun Readout(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Ui.dim)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Ui.fg)
    }
}

private fun speedColor(f: Float): Color = when {
    f < 0.35f -> Ui.good
    f < 0.65f -> Ui.sand
    f < 0.85f -> Ui.clay
    else -> Ui.red
}

/** The recorded path, fitted into the box with the right proportions, coloured by speed; the dot is where the scrubber is. */
@Composable
private fun PathMap(s: Session, at: Float) {
    val path = s.path
    val top = max(1f, s.topKmh)
    Canvas(Modifier.fillMaxWidth().height(220.dp)) {
        val lat0 = path.map { it.lat!! }.average()
        val mLon = cos(Math.toRadians(lat0))
        val xs = path.map { it.lon!! * mLon }
        val ys = path.map { it.lat!! }
        val minX = xs.min(); val maxX = xs.max(); val minY = ys.min(); val maxY = ys.max()
        val spanX = max(maxX - minX, 1e-6)
        val spanY = max(maxY - minY, 1e-6)
        val pad = 14.dp.toPx()
        val k = min((size.width - 2 * pad) / spanX, (size.height - 2 * pad) / spanY).toFloat()
        val offX = (size.width - (spanX * k).toFloat()) / 2
        val offY = (size.height - (spanY * k).toFloat()) / 2
        fun pt(i: Int) = Offset(offX + ((xs[i] - minX) * k).toFloat(), size.height - offY - ((ys[i] - minY) * k).toFloat())
        for (i in 1 until path.size) {
            if (path[i].t - path[i - 1].t > 30.0) continue
            drawLine(speedColor(((path[i].kmh ?: 0f) / top)), pt(i - 1), pt(i), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        }
        drawCircle(Ui.good, 5.dp.toPx(), pt(0))
        drawCircle(Ui.red, 5.dp.toPx(), pt(path.size - 1))
        val here = pointAt(s, at)
        val idx = path.indexOfFirst { it.t >= here.t }.takeIf { it >= 0 } ?: (path.size - 1)
        drawCircle(Ui.fg, 6.dp.toPx(), pt(idx))
    }
}

/** Speed (bright) and revs (faint) against time. Drag or tap to move the scrubber. */
@Composable
private fun Chart(s: Session, at: Float, onAt: (Float) -> Unit) {
    val topKmh = max(1f, s.topKmh)
    val topRpm = max(1f, s.maxRpm)
    Canvas(
        Modifier.fillMaxWidth().height(150.dp)
            .pointerInput(s) { detectTapGestures { onAt((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(s) { detectDragGestures { change, _ -> onAt((change.position.x / size.width).coerceIn(0f, 1f)) } },
    ) {
        val n = s.points.size
        if (n < 2) return@Canvas
        fun x(i: Int) = size.width * i / (n - 1)
        for (q in 1..3) drawLine(Ui.line, Offset(0f, size.height * q / 4f), Offset(size.width, size.height * q / 4f), strokeWidth = 1.dp.toPx())
        for (i in 1 until n) {
            s.points[i].rpm?.let { r ->
                val p = s.points[i - 1].rpm ?: r
                drawLine(Ui.clay.copy(alpha = 0.45f), Offset(x(i - 1), size.height * (1 - p / topRpm)), Offset(x(i), size.height * (1 - r / topRpm)), strokeWidth = 2.dp.toPx())
            }
        }
        for (i in 1 until n) {
            s.points[i].kmh?.let { v ->
                val p = s.points[i - 1].kmh ?: v
                drawLine(Ui.accent, Offset(x(i - 1), size.height * (1 - p / topKmh)), Offset(x(i), size.height * (1 - v / topKmh)), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        val sx = size.width * at
        drawLine(Ui.fg, Offset(sx, 0f), Offset(sx, size.height), strokeWidth = 1.5.dp.toPx())
    }
}

/** When the drive was, the fuel it used and what that cost, and how many hard moments it had. */
@Composable
private fun SummaryGroup(sum: TripSummary, units: Units) {
    val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
    val rows = buildList {
        add("Started and ended" to "${time.format(java.util.Date(sum.startMs))} – ${time.format(java.util.Date(sum.endMs))}")
        add("Driving time" to hms(sum.movingSec))
        add("Fuel used (estimate)" to (sum.fuelL?.let { if (units == Units.MPH) "%.2f gal".format(it / LITRES_PER_GALLON) else "%.2f L".format(it) } ?: "Needs the adapter"))
        add("Average economy (estimate)" to (sum.litresPer100?.let { units.economyText(it.toFloat(), null) } ?: "–"))
        add("Cost (estimate)" to (sum.cost?.let { TripSummary.money(it) } ?: if (sum.fuelL != null) "Add a fuel price in Settings" else "–"))
        add("Hard brakes, launches, turns" to "${sum.hardBrakes} · ${sum.hardLaunches} · ${sum.hardTurns}")
        if (sum.auto) add("Recorded" to "On its own")
    }
    SettingsGroup("Fuel and driving") {
        rows.forEachIndexed { i, (label, value) ->
            if (i > 0) RowDivider(indent = Space.l)
            ValueRow(label, value)
        }
    }
}
