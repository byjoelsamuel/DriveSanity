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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One recording opened up: the path on the map coloured by speed, the numbers, speed and RPM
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

        Spacer(Modifier.height(Space.m))
        if (s.path.size > 1) {
            DriveMap(s.path, s.topKmh, pointAt(s, at), Modifier.fillMaxWidth().height(340.dp).clip(CardShape))
            Spacer(Modifier.height(Space.m))
        }
        InfoCard {
            BigValue(oneDecimal(units.distance(s.distanceM)), units.distanceLabel, size = 46)
            Spacer(Modifier.height(Space.m))
            StatGrid(
                listOf(
                    "Time" to hms(s.durationS),
                    "Top speed" to "${units.speed(s.topKmh / 3.6f).roundToInt()} ${units.label}",
                    "Average moving" to "${units.speed(s.avgMovingKmh / 3.6f).roundToInt()} ${units.label}",
                    "Highest revs" to if (s.maxRpm > 0) "%,d".format(s.maxRpm.roundToInt()) else "–",
                    "Hardest braking" to "%.2f g".format(s.peakBrakeG),
                    "Hardest corner" to "%.2f g".format(s.peakLatG),
                ),
                columns = 2,
            )
            if (s.path.size > 1) {
                Text("The line on the map is green where you were slow and red where you were fast.", style = Type.footnote, color = Ui.secondaryLabel, modifier = Modifier.padding(top = Space.m))
            }
        }

        loaded?.second?.let { sum -> SummaryGroup(sum, units) }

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
