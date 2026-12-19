package io.github.byjoelsamuel.drivesanity.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.byjoelsamuel.drivesanity.CarHistory
import io.github.byjoelsamuel.drivesanity.Health
import io.github.byjoelsamuel.drivesanity.HealthRules
import io.github.byjoelsamuel.drivesanity.Maintenance
import io.github.byjoelsamuel.drivesanity.Units
import io.github.byjoelsamuel.drivesanity.Verdict
import io.github.byjoelsamuel.drivesanity.obd.Dtc
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

private fun colorOf(h: Health): Color = when (h) {
    Health.GOOD -> Ui.good
    Health.WATCH -> Ui.sand
    Health.BAD -> Ui.red
}

private fun day(ms: Long) = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ms))

/** One reading with its verdict: a name, the number in the verdict's colour, and the plain-words meaning under it. */
@Composable
private fun VerdictRow(name: String, value: String, v: Verdict) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, style = MaterialTheme.typography.bodyLarge, color = Ui.fg, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.titleSmall, color = colorOf(v.health))
        }
        Text(v.text, style = MaterialTheme.typography.bodySmall, color = Ui.dim)
    }
}

/** Every fault code the app has seen, newest first, with when it was first and last seen. */
@Composable
fun CodeHistoryGroup(tick: Long) {
    val ctx = LocalContext.current
    val codes = remember(tick / 10) { CarHistory.codes(ctx) }
    SettingsGroup("Seen before", footer = "Codes the app has read on any drive, kept on this phone. A code that's gone from the car stays here, so you can tell the garage when it first showed up.") {
        GroupBody {
            if (codes.isEmpty()) {
                Text("No fault codes seen yet.", style = MaterialTheme.typography.bodyMedium, color = Ui.dim)
            }
            codes.forEachIndexed { i, c ->
                if (i > 0) Spacer(Modifier.height(10.dp))
                Row {
                    Text(c.code, style = MaterialTheme.typography.titleSmall, color = Ui.sand, modifier = Modifier.width(72.dp))
                    Column {
                        Text(Dtc.describe(c.code), style = MaterialTheme.typography.bodyMedium, color = Ui.fg)
                        Text(
                            "First seen ${day(c.firstMs)}, last seen ${day(c.lastMs)} · ${c.times} ${if (c.times == 1) "time" else "times"} · ${c.kinds.sorted().joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Ui.dim,
                        )
                    }
                }
            }
        }
    }
}

/** The fuel trim on recent drives, in plain words, and whether it's moving. */
@Composable
fun TrimGroup(tick: Long) {
    val ctx = LocalContext.current
    val drives = remember(tick / 10) { CarHistory.drives(ctx) }
    val latest = drives.lastOrNull { it.trimPct != null }
    SettingsGroup(
        "Fuel trim",
        footer = "How much the engine computer corrects the fuel to keep the mixture right, from the standard short- and long-term trim readings with the engine warm. A few percent either way is normal. The explanations are general, not Mazda-specific.",
    ) {
        GroupBody {
            if (latest == null) {
                Text("Nothing yet. It's measured on drives with the adapter connected, once the engine is warm.", style = MaterialTheme.typography.bodyMedium, color = Ui.dim)
            } else {
                val t = latest.trimPct!!
                VerdictRow("Last drive (${day(latest.atMs)})", "%+.0f%%".format(t), HealthRules.trim(t))
                HealthRules.trimDrift(drives)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Ui.fg, modifier = Modifier.padding(top = 6.dp)) }
            }
        }
    }
}

/** The battery on recent drives: parked, starting and driving voltages, with what they mean. */
@Composable
fun BatteryHistoryGroup(tick: Long) {
    val ctx = LocalContext.current
    val drives = remember(tick / 10) { CarHistory.drives(ctx).filter { it.restingV != null || it.crankV != null || it.chargingV != null } }
    SettingsGroup(
        "Battery history",
        footer = "From the adapter's own voltage reading, which is usually a little under the battery's. Parked is taken before starting, only once the engine has been off a while. Starting is the lowest seen while the engine turned over; it's read about once a second, so a very short dip can be missed. The limits are general rules of thumb for a 12-volt battery, not Mazda's own figures.",
    ) {
        GroupBody {
            val last = drives.lastOrNull()
            if (last == null) {
                Text("Nothing yet. It's measured on each drive with the adapter connected.", style = MaterialTheme.typography.bodyMedium, color = Ui.dim)
            } else {
                Text("Last drive, ${day(last.atMs)}", style = MaterialTheme.typography.labelLarge, color = Ui.dim)
                last.restingV?.let { VerdictRow("Parked", "%.1f V".format(it), HealthRules.resting(it)) }
                last.crankV?.let { VerdictRow("Starting", "%.1f V".format(it), HealthRules.crank(it)) }
                last.chargingV?.let { VerdictRow("Driving", "%.1f V".format(it), HealthRules.charging(it)) }
                if (drives.size > 1) {
                    Spacer(Modifier.height(10.dp))
                    Text("Earlier drives: parked · starting · driving", style = MaterialTheme.typography.labelLarge, color = Ui.dim)
                    for (d in drives.dropLast(1).takeLast(8).reversed()) {
                        fun v(x: Float?) = x?.let { "%.1f".format(it) } ?: "–"
                        Text("${day(d.atMs)}   ${v(d.restingV)} · ${v(d.crankV)} · ${v(d.chargingV)} V", style = MaterialTheme.typography.bodySmall, color = Ui.fg)
                    }
                }
            }
        }
    }
}

/** The soonest service, for the row on the Settings list. */
fun maintenanceSummary(ctx: android.content.Context, units: Units): Pair<String, Health?> {
    val due = Maintenance.Item.entries.mapNotNull { item -> Maintenance.status(ctx, item)?.let { item to it } }
    val worst = due.maxByOrNull { it.second.health.ordinal } ?: return (if (Maintenance.odometerKm(ctx) == null) "Set the odometer" else "Mark a service done to start counting") to null
    return "${worst.first.title}: ${Maintenance.describe(worst.second, units).replaceFirstChar { it.lowercase() }}" to worst.second.health
}

/** The odometer, and each service with how long until it's due. Changes here are saved straight away. */
@Composable
fun MaintenancePage(units: Units) {
    val ctx = LocalContext.current
    var rev by remember { mutableIntStateOf(0) }
    val miles = units == Units.MPH
    val perKm = if (miles) 1 / 1.609344 else 1.0
    val odo = remember(rev) { Maintenance.odometerKm(ctx) }
    val fromCar = remember(rev) { Maintenance.fromCar(ctx) }
    var typed by remember(rev, units) { mutableStateOf(odo?.let { "%.0f".format(it * perKm) } ?: "") }
    SettingsGroup(
        "Odometer",
        footer = if (fromCar) {
            "Read from the car itself."
        } else {
            "Type it in once from the dashboard. The app then adds the distance it measures by GPS while it's running, which misses drives made without it, so correct it now and then."
        },
    ) {
        GroupBody {
            if (fromCar) {
                Text("%,d %s".format((odo!! * perKm).roundToInt(), units.distanceLabel), style = MaterialTheme.typography.titleMedium, color = Ui.fg)
            } else {
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it.filter { c -> c.isDigit() } },
                    label = { Text("Odometer (${units.distanceLabel})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                val entered = typed.toDoubleOrNull()
                PrimaryButton("Save Odometer", {
                    entered?.let { Maintenance.setOdometer(ctx, it / perKm) }
                    rev++
                }, enabled = entered != null)
            }
        }
    }
    for (item in Maintenance.Item.entries) {
        val status = remember(rev) { Maintenance.status(ctx, item) }
        var km by remember(rev) { mutableIntStateOf(Maintenance.intervalKm(ctx, item)) }
        var months by remember(rev) { mutableIntStateOf(Maintenance.intervalMonths(ctx, item)) }
        val step = if (miles) 500 / 1.609344 else 500.0
        val shownDistance = "%,d %s".format(((km * perKm) / 100).roundToInt() * 100, units.distanceLabel)
        SettingsGroup(item.title, footer = "Whichever comes first. These start at common intervals, not Mazda's schedule: check your owner's manual.") {
            GroupBody {
                Text(
                    when {
                        status != null -> Maintenance.describe(status, units)
                        else -> "Not marked done yet. Press Done Today after the next one, and the app counts from there."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = status?.let { colorOf(it.health) } ?: Ui.dim,
                )
                Maintenance.lastDone(ctx, item).second?.let { Text("Last done ${day(it)}", style = MaterialTheme.typography.bodySmall, color = Ui.dim) }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (km > 0) "Every $shownDistance" else "Not by distance", style = MaterialTheme.typography.bodyMedium, color = Ui.fg, modifier = Modifier.weight(1f))
                    SecondaryButton("−", {
                        km = (km - step).roundToInt().coerceAtLeast(0)
                        Maintenance.setInterval(ctx, item, km, months)
                        rev++
                    })
                    SecondaryButton("+", {
                        km = (km + step).roundToInt()
                        Maintenance.setInterval(ctx, item, km, months)
                        rev++
                    })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (months > 0) "Every $months months" else "Not by time", style = MaterialTheme.typography.bodyMedium, color = Ui.fg, modifier = Modifier.weight(1f))
                    SecondaryButton("−", {
                        months = (months - 1).coerceAtLeast(0)
                        Maintenance.setInterval(ctx, item, km, months)
                        rev++
                    })
                    SecondaryButton("+", {
                        months += 1
                        Maintenance.setInterval(ctx, item, km, months)
                        rev++
                    })
                }
                Spacer(Modifier.height(10.dp))
                PrimaryButton("Done Today", {
                    Maintenance.markDone(ctx, item)
                    rev++
                })
            }
        }
    }
}
