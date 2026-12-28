package io.github.byjoelsamuel.drivesanity.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.byjoelsamuel.drivesanity.DriveEngine
import io.github.byjoelsamuel.drivesanity.TripSummary
import io.github.byjoelsamuel.drivesanity.TripTotals
import io.github.byjoelsamuel.drivesanity.Units
import io.github.byjoelsamuel.drivesanity.hms
import io.github.byjoelsamuel.drivesanity.oneDecimal
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
@Suppress("UNUSED_PARAMETER") // tick: the trip numbers are live
fun TripsTab(units: Units, recordings: List<File>, tick: Long, actions: PhoneActions) {
    Live.beat() // redraw with the engine's live values
    var confirmReset by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<File?>(null) }
    var open by remember { mutableStateOf<File?>(null) }
    var shown by rememberSaveable { mutableIntStateOf(PAGE) }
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
        TotalsGroup(recordings, units) { sharingMonth = true }

        SectionTitle("Drives")
        if (recordings.isEmpty()) {
            InfoCard {
                Text(
                    "Nothing recorded yet. Drives are recorded on their own while the app is running (you can turn that off in Settings), or tap Start Recording on the Home tab.",
                    style = Type.subheadline,
                    color = Ui.secondaryLabel,
                )
            }
        }
        // Each card reads its recording, so a long history is shown a page at a time.
        Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
            for (f in recordings.take(shown)) key(f.name) { DriveCard(f, units, tag = "recording") { open = f } }
        }
        if (recordings.size > shown) TintButton("Show Older Drives", { shown += PAGE })

        ThisTrip(units) { confirmReset = true }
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

/** How many drives the list starts with, and adds each time. */
private const val PAGE = 15

/** The trip since the last reset. */
@Composable
private fun ThisTrip(units: Units, onReset: () -> Unit) {
    val st = DriveEngine.stats
    val petrol = DriveEngine.profile.petrol
    val avg = DriveEngine.economy.tripLitresPer100Km
    val litres = DriveEngine.economy.litres
    SettingsGroup("This trip", footer = "Counted while moving. \"Hard\" means over 0.4 g braking or turning, or 0.35 g speeding up. Fuel is an estimate, for petrol engines with the adapter connected.") {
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
            Spacer(Modifier.height(Space.l))
            StatGrid(
                listOf(
                    "Average" to "${units.speed(st.avgMovingSpeedMps).toInt()} ${units.label}",
                    "Top speed" to "${units.speed(st.topSpeedMps).toInt()} ${units.label}",
                    "Economy" to if (petrol) units.economyText(avg, null) else "–",
                    "Braking" to "%.2f g".format(st.peakBrakeG),
                    "Acceleration" to "%.2f g".format(st.peakAccelG),
                    "Cornering" to "%.2f g".format(st.peakTurnG),
                    "Hard brakes" to st.hardBrakes.count.toString(),
                    "Launches" to st.hardLaunches.count.toString(),
                    "Hard turns" to st.hardTurns.count.toString(),
                    "Fuel used" to when {
                        !petrol || avg == null -> "–"
                        units == Units.MPH -> "%.2f gal".format(litres / LITRES_PER_GALLON)
                        else -> "%.2f L".format(litres)
                    },
                ),
                columns = 3,
            )
        }
        RowDivider(indent = Space.l)
        ActionRow("Reset Trip", destructive = true, onClick = onReset)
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
    fun fuel(t: TripTotals) = t.fuelL?.let { if (units == Units.MPH) "%.1f gal".format(it / LITRES_PER_GALLON) else "%.1f L".format(it) } ?: "no fuel data"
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
        RowDivider(indent = Space.l)
        ActionRow("Share Your Month", onClick = onShareMonth)
    }
}
