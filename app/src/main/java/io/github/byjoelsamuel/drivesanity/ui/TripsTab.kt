package io.github.byjoelsamuel.drivesanity.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.byjoelsamuel.drivesanity.DriveEngine
import io.github.byjoelsamuel.drivesanity.Session
import io.github.byjoelsamuel.drivesanity.TripSummary
import io.github.byjoelsamuel.drivesanity.TripTotals
import io.github.byjoelsamuel.drivesanity.Units
import io.github.byjoelsamuel.drivesanity.hms
import io.github.byjoelsamuel.drivesanity.oneDecimal
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
@Suppress("UNUSED_PARAMETER") // tick: the trip numbers are live
fun TripsTab(units: Units, recordings: List<File>, tick: Long, actions: PhoneActions) {
    Live.beat() // redraw with the engine's live values
    val st = DriveEngine.stats
    var confirmReset by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<File?>(null) }
    var open by remember { mutableStateOf<File?>(null) }
    var sharingMonth by remember { mutableStateOf(false) }

    // The month as a picture to post.
    if (sharingMonth) {
        androidx.activity.compose.BackHandler { sharingMonth = false }
        NavPage("Share Your Month", backLabel = "Trips", onBack = { sharingMonth = false }) {
            MonthShare(recordings, units)
        }
        return
    }

    // A recording opened up: its path, graphs and laps.
    open?.takeIf { it.exists() }?.let { f ->
        SessionScreen(f, units, onBack = { open = null }, onShare = { actions.share(f) }, onDelete = { deleting = f })
    }
    val showing = open?.takeIf { it.exists() }

    if (showing == null) TabScreen("Trips") {
        val rows = buildList {
            add("Average speed" to "${units.speed(st.avgMovingSpeedMps).toInt()} ${units.label}")
            add("Top speed" to "${units.speed(st.topSpeedMps).toInt()} ${units.label}")
            add("Hardest braking" to "%.2f g".format(st.peakBrakeG))
            add("Hardest acceleration" to "%.2f g".format(st.peakAccelG))
            add("Hardest turn" to "%.2f g".format(st.peakTurnG))
            if (DriveEngine.profile.petrol) {
                val avg = DriveEngine.economy.tripLitresPer100Km
                add("Fuel economy (estimate)" to units.economyText(avg, null))
                add(
                    "Fuel used (estimate)" to if (avg == null) "–" else if (units == Units.MPH) "%.2f gal".format(DriveEngine.economy.litres / 3.78541) else "%.2f L".format(DriveEngine.economy.litres),
                )
            } else {
                add("Fuel economy" to "Petrol engines only")
            }
            add("Hard brakes" to st.hardBrakes.count.toString())
            add("Hard launches" to st.hardLaunches.count.toString())
            add("Hard turns" to st.hardTurns.count.toString())
        }
        SettingsGroup("This trip", footer = "Counted while moving. \"Hard\" means over 0.4 g braking or turning, or 0.35 g speeding up.") {
            GroupBody {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
                    Column {
                        Text("Distance", style = Type.footnote, color = Ui.secondaryLabel)
                        BigValue(oneDecimal(units.distance(st.distanceM)), units.distanceLabel)
                    }
                    Column {
                        Text("Driving time", style = Type.footnote, color = Ui.secondaryLabel)
                        BigValue(hms(st.movingSec), "")
                    }
                }
            }
            for ((label, value) in rows) {
                RowDivider(indent = Space.l)
                ValueRow(label, value)
            }
            RowDivider(indent = Space.l)
            ActionRow("Reset Trip", destructive = true) { confirmReset = true }
        }

        TotalsGroup(recordings, units) { sharingMonth = true }

        SettingsGroup("Recordings", footer = if (recordings.isEmpty()) null else "Open a drive to see its path and graphs, share it as a spreadsheet, or delete it.") {
            if (recordings.isEmpty()) {
                GroupBody {
                    Text(
                        "Nothing recorded yet. Drives are recorded on their own while the app is running (you can turn that off in Settings), or tap Start Recording on the Home tab.",
                        style = Type.subheadline,
                        color = Ui.secondaryLabel,
                    )
                }
            }
            recordings.forEachIndexed { i, f ->
                if (i > 0) RowDivider(indent = Space.l)
                RecordingRow(f, units) { open = f }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset this trip?") },
            text = { Text("Distance, times, peaks and counts go back to zero. Recordings are kept.") },
            confirmButton = { TextButton(onClick = { DriveEngine.resetTrip(); confirmReset = false }) { Text("Reset") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
            containerColor = Ui.raised,
        )
    }
    deleting?.let { f ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this recording?") },
            text = { Text(prettyName(f)) },
            confirmButton = { TextButton(onClick = { actions.delete(f); deleting = null }) { Text("Delete", color = Ui.clay) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
            containerColor = Ui.raised,
        )
    }
}

/** One recording in the list: when, how far and how fast, and a chevron; tap it to open it. */
@Composable
private fun RecordingRow(f: File, units: Units, onOpen: () -> Unit) {
    val session by produceState<Session?>(null, f) { value = withContext(Dispatchers.IO) { Session.read(f) } }
    val summary by produceState<TripSummary?>(null, f) { value = withContext(Dispatchers.IO) { TripSummary.load(f) } }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("recording").clickable(onClick = onOpen).padding(horizontal = Space.l, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(prettyName(f), style = Type.body, color = Ui.label)
            val s = session
            Text(
                if (s == null || s.points.isEmpty()) {
                    "%.1f KB".format(f.length() / 1000.0)
                } else {
                    "${oneDecimal(units.distance(s.distanceM))} ${units.distanceLabel} · ${hms(s.durationS)} · top ${units.speed(s.topKmh / 3.6f).roundToInt()} ${units.label}" +
                        (summary?.cost?.let { " · " + TripSummary.money(it) } ?: "")
                },
                style = Type.footnote,
                color = Ui.secondaryLabel,
            )
        }
        Spacer(Modifier.width(Space.s))
        Chevron(Ui.tertiaryLabel, left = false)
    }
}

/** "drive-20261111-193600.csv" → "Wed 11 Nov, 7:36 PM". */
fun prettyName(f: File): String {
    val stamp = f.name.removePrefix("drive-").removeSuffix(".csv")
    return runCatching {
        val d = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).parse(stamp)!!
        SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault()).format(d)
    }.getOrDefault(f.name)
}

/** This week's and this month's drives, added up, from each recording's summary. */
@Composable
private fun TotalsGroup(recordings: List<File>, units: Units, onShareMonth: () -> Unit) {
    val totals by produceState<Pair<TripTotals, TripTotals>?>(null, recordings) {
        value = withContext(Dispatchers.IO) {
            TripTotals.weekAndMonth(recordings.filter { it != DriveEngine.recordingFile }.mapNotNull { TripSummary.load(it) }, System.currentTimeMillis())
        }
    }
    // Shown at its full size straight away (dashes until the numbers are in), so the list below doesn't jump while
    // someone is reaching for a drive.
    if (recordings.isEmpty()) return
    val loaded = totals
    val (week, month) = loaded ?: (TripTotals.of(emptyList()) to TripTotals.of(emptyList()))
    fun fuel(t: TripTotals) = t.fuelL?.let { if (units == Units.MPH) "%.1f gal".format(it / LITRES_PER_GALLON) else "%.1f L".format(it) } ?: "–"
    SettingsGroup("Totals", footer = "Fuel and cost are estimates, and only count drives recorded with the adapter connected.") {
        GroupBody {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
                for ((name, t) in listOf("This week" to week, "This month" to month)) {
                    Column(Modifier.weight(1f)) {
                        Text(name, style = Type.footnote, color = Ui.secondaryLabel)
                        BigValue(if (loaded == null) "–" else oneDecimal(units.distance(t.distanceM)), units.distanceLabel)
                        Text(
                            if (loaded == null) {
                                "Adding up…\n "
                            } else {
                                "${t.trips} ${if (t.trips == 1) "drive" else "drives"} · ${hms(t.movingSec)}\n${fuel(t)}" + (t.cost?.let { " · " + TripSummary.money(it) } ?: "")
                            },
                            style = Type.footnote,
                            color = Ui.secondaryLabel,
                        )
                    }
                }
            }
        }
        if (loaded != null) {
            RowDivider(indent = Space.l)
            ActionRow("Share Your Month", onClick = onShareMonth)
        }
    }
}
