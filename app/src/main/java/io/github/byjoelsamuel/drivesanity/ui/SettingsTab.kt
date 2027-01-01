package io.github.byjoelsamuel.drivesanity.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.byjoelsamuel.drivesanity.AppColour
import io.github.byjoelsamuel.drivesanity.BuildConfig
import io.github.byjoelsamuel.drivesanity.CarProfiles
import io.github.byjoelsamuel.drivesanity.CarTheme
import io.github.byjoelsamuel.drivesanity.DashView
import io.github.byjoelsamuel.drivesanity.DriveEngine
import io.github.byjoelsamuel.drivesanity.PhoneCheck
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.Snapshot
import io.github.byjoelsamuel.drivesanity.StartupSound
import io.github.byjoelsamuel.drivesanity.StartupSoundMode
import io.github.byjoelsamuel.drivesanity.TripLog
import io.github.byjoelsamuel.drivesanity.TripSummary
import io.github.byjoelsamuel.drivesanity.Units
import io.github.byjoelsamuel.drivesanity.demo.RawRecorder
import io.github.byjoelsamuel.drivesanity.map.Tiles
import io.github.byjoelsamuel.drivesanity.media.MediaWatcher
import io.github.byjoelsamuel.drivesanity.obd.Dtc
import io.github.byjoelsamuel.drivesanity.obd.MazdaReads
import io.github.byjoelsamuel.drivesanity.obd.Obd
import io.github.byjoelsamuel.drivesanity.update.Updater
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** The pages of Settings. HOME is the list; every other one opens from a row on it. */
private enum class Page(val title: String, val inExtras: Boolean = false) {
    HOME("Settings"),
    CAR("My car"),
    CALIBRATION("Calibration", inExtras = true),
    UNITS("Units"),
    ADAPTER("OBD2 adapter"),
    FAULTS("Fault codes"),
    BATTERY("Battery and read-only"),
    MAINTENANCE("Maintenance"),
    PHONE_CHECK("Phone check"),
    SCREENS("Car screens"),
    COLOURS("Colours"),
    ALERTS("Alerts and shift light"),
    STARTUP("Startup", inExtras = true),
    MUSIC("Music", inExtras = true),
    GOOGLE("Google Maps", inExtras = true),
    TRIPS("Recording and fuel price"),
    STORAGE("Storage and data", inExtras = true),
    DEMO("Demo and recordings", inExtras = true),
    AUTO("Android Auto"),
    ABOUT("About and updates"),
    EXTRAS("Extras"),
    ;

    /** Where Back goes: the Extras page for the pages listed there, the list for the rest. */
    val parent get() = if (inExtras) EXTRAS else HOME

    val depth: Int get() = when {
        this == HOME -> 0
        inExtras -> 2
        else -> 1
    }
}

/**
 * Settings, laid out like a phone's own settings app: a short list of grouped rows, each showing
 * its current state, and each opening its own page. Back (the arrow or the system gesture) returns
 * to the list.
 */
@Composable
fun SettingsTab(
    s: Snapshot,
    draft: SettingsDraft,
    obdName: String?,
    tick: Long, // the OBD2 status line and the phone check are live
    actions: PhoneActions,
) {
    // The fault codes and extra readings are only asked for while this screen is open.
    DisposableEffect(Unit) {
        Obd.wantDiagnostics("phone", true)
        onDispose { Obd.wantDiagnostics("phone", false) }
    }
    // Pick up changes made elsewhere, like the car's own button switching the screen.
    LaunchedEffect(draft) {
        while (true) {
            draft.refresh()
            delay(500)
        }
    }
    LaunchedEffect(draft.notice) {
        if (draft.notice != null) {
            delay(2400)
            draft.notice = null
        }
    }
    var saved by rememberSaveable { mutableStateOf(Page.HOME.name) }
    var confirmApply by remember { mutableStateOf(false) }
    val page = Page.entries.firstOrNull { it.name == saved } ?: Page.HOME
    BackHandler(enabled = page != Page.HOME) { saved = page.parent.name }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = page,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val forward = targetState.depth > initialState.depth
                if (forward) {
                    (slideInHorizontally(tween()) { it / 5 } + fadeIn(tween())) togetherWith (slideOutHorizontally(tween()) { -it / 8 } + fadeOut(tween())) using SizeTransform(clip = false)
                } else {
                    (slideInHorizontally(tween()) { -it / 8 } + fadeIn(tween())) togetherWith (slideOutHorizontally(tween()) { it / 5 } + fadeOut(tween())) using SizeTransform(clip = false)
                }
            },
            label = "settings",
        ) { p ->
            if (p == Page.HOME) {
                Home(s, draft, obdName, tick, actions) { saved = it.name }
            } else {
                PageFrame(p.title, backLabel = p.parent.title, onBack = { saved = p.parent.name }, bottomRoom = draft.dirty) {
                    when (p) {
                        Page.CAR -> CarPage(draft)
                        Page.CALIBRATION -> CalibrationPage(s, actions)
                        Page.UNITS -> UnitsPage(draft)
                        Page.ADAPTER -> AdapterPage(obdName, tick, actions)
                        Page.FAULTS -> FaultsPage(tick, actions)
                        Page.BATTERY -> BatteryPage(draft, tick)
                        Page.MAINTENANCE -> MaintenancePage(draft.values.units)
                        Page.PHONE_CHECK -> {
                            PhoneCheckCard(tick)
                            Spacer(Modifier.height(12.dp))
                            CarCheckCard(tick)
                            Spacer(Modifier.height(12.dp))
                            CarReportCard(tick)
                        }
                        Page.SCREENS -> ScreensPage(draft)
                        Page.COLOURS -> ColoursPage(draft)
                        Page.ALERTS -> AlertsPage(draft)
                        Page.GOOGLE -> GoogleMapsPage()
                        Page.STARTUP -> StartupPage(draft, actions)
                        Page.MUSIC -> MusicPage(tick)
                        Page.TRIPS -> TripsPage(draft)
                        Page.STORAGE -> StoragePage(actions)
                        Page.DEMO -> DemoPage(s, tick, actions)
                        Page.AUTO -> AutoPage()
                        Page.ABOUT -> AboutPage()
                        Page.EXTRAS -> ExtrasPage(s, draft) { saved = it.name }
                        Page.HOME -> {}
                    }
                }
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val notice = draft.notice
            AnimatedVisibility(notice != null && !draft.dirty, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
                NoticePill(notice ?: "")
            }
            AnimatedVisibility(draft.dirty, enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
                ApplyBar(draft.changes().size, onDiscard = draft::discard, onApply = { confirmApply = true })
            }
        }
    }

    if (confirmApply) {
        val changes = draft.changes()
        ConfirmDialog(
            title = "Apply changes?",
            confirmLabel = "Apply",
            onConfirm = { confirmApply = false; draft.apply(actions) },
            onDismiss = { confirmApply = false },
        ) {
            Column {
                Text("These take effect now, on the phone and in the car.", style = MaterialTheme.typography.bodyMedium, color = Ui.dim)
                Spacer(Modifier.height(12.dp))
                for (c in changes) {
                    Column(Modifier.padding(vertical = 5.dp)) {
                        Text(c.label, style = MaterialTheme.typography.labelMedium, color = Ui.dim)
                        Text("${c.from}  →  ${c.to}", style = MaterialTheme.typography.bodyMedium, color = Ui.fg)
                    }
                }
            }
        }
    }
}

private fun <T> tween() = androidx.compose.animation.core.tween<T>(durationMillis = 260, easing = androidx.compose.animation.core.FastOutSlowInEasing)

@Composable
private fun PageFrame(title: String, backLabel: String, onBack: () -> Unit, bottomRoom: Boolean, content: @Composable () -> Unit) {
    NavPage(title, backLabel = backLabel, onBack = onBack, bottomPadding = if (bottomRoom) 110.dp else Space.xxl) {
        content()
    }
}

@Composable
private fun MazdaGroups(actions: PhoneActions) {
    val ctx = LocalContext.current
    SettingsGroup(
        "Mazda-specific readings",
        footer = "Not confirmed on your car. Only the ones it answers with a believable number are used.",
    ) {
        GroupBody {
            val found = Obd.mazdaFound
            val text = when {
                !Prefs.advancedReads(ctx) -> "Off. With \"Manufacturer-specific reads\" on, the app asks for transmission fluid and engine oil temperature once each time it connects, and keeps reading the ones that answer."
                found.isEmpty() -> "Tried once the adapter connects."
                else -> MazdaReads.describe(found).joinToString("\n")
            }
            Text(text, style = MaterialTheme.typography.bodySmall, color = Ui.dim)
        }
    }
    SettingsGroup(
        "Fuel and tires",
        footer = if (!Prefs.advancedReads(ctx)) "Turn on \"Manufacturer-specific reads\" under Battery and read-only first." else null,
    ) {
        GroupBody {
            Text(
                "Fuel level and tire pressure aren't in the standard data your Mazda shares. This asks the instrument cluster for the few readings other Mazdas have answered with. It only reads, and changes nothing. Do it parked with the engine running; the replies appear in Diagnostics above.",
                style = MaterialTheme.typography.bodySmall,
                color = Ui.dim,
            )
            Spacer(Modifier.height(10.dp))
            PrimaryButton("Ask the Car for Fuel and Tires", actions::probeCar, enabled = Obd.status.link == Obd.Link.LIVE && Prefs.advancedReads(ctx))
        }
    }
}

// --- The list ---------------------------------------------------------------------------------

@Composable
private fun Home(
    s: Snapshot,
    draft: SettingsDraft,
    obdName: String?,
    tick: Long,
    actions: PhoneActions,
    open: (Page) -> Unit,
) {
    Live.beat() // redraw with the engine's live values
    val ctx = LocalContext.current
    val v = draft.values
    val car = CarProfiles.byId(v.carId)
    val link = Obd.status.link
    val phoneItems = remember(tick / 10) { PhoneCheck.items(ctx) }
    val toFix = phoneItems.count { !it.ok }
    val report = Obd.dtcReport
    val access = MediaWatcher.hasAccess(ctx)
    var confirmReset by remember { mutableStateOf(false) }

    TabScreen("Settings", bottomPadding = if (draft.dirty) 120.dp else Space.xxl) {
        Spacer(Modifier.height(Space.l))

        // A summary of the car and whether everything is ready.
        Surface(Modifier.fillMaxWidth(), shape = CardShape, color = Ui.groupedCell) {
            Column(Modifier.padding(Space.l)) {
                Text(car.name, style = MaterialTheme.typography.titleLarge, color = Ui.fg)
                Text(car.subtitle, style = MaterialTheme.typography.bodyMedium, color = Ui.dim)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (link) {
                        Obd.Link.LIVE -> StateChip("Adapter live", Ui.good) { open(Page.ADAPTER) }
                        Obd.Link.SLEEPING -> StateChip("Car asleep", Ui.accent) { open(Page.ADAPTER) }
                        Obd.Link.CONNECTING -> StateChip("Connecting", Ui.sand) { open(Page.ADAPTER) }
                        Obd.Link.NOT_SET -> StateChip("No adapter", Ui.sand) { open(Page.ADAPTER) }
                        else -> StateChip("Adapter offline", Ui.sand) { open(Page.ADAPTER) }
                    }
                    if (toFix == 0) StateChip("Phone ready", Ui.good) { open(Page.PHONE_CHECK) }
                    else StateChip("$toFix to fix", Ui.sand) { open(Page.PHONE_CHECK) }
                }
            }
        }

        SettingsGroup("Everyday") {
            SettingsRow(SettingsIcon.SCREEN, "Car screens", v.layout.title, Ui.accent) { open(Page.SCREENS) }
            RowDivider()
            SettingsRow(SettingsIcon.COLOUR, "Colours", coloursSummary(v), Ui.clay) { open(Page.COLOURS) }
            RowDivider()
            SettingsRow(SettingsIcon.UNITS, "Units", if (v.units == Units.MPH) "MPH · °F · mi" else "km/h · °C · km", Ui.sand) { open(Page.UNITS) }
            RowDivider()
            SettingsRow(SettingsIcon.BELL, "Alerts and shift light", if (v.alerts) "On" else "Off", Ui.clay) { open(Page.ALERTS) }
            RowDivider()
            SettingsRow(
                SettingsIcon.STORAGE, "Recording and fuel price",
                (if (v.autoRecord) "Records drives on its own" else "Record button only") + (v.fuelPricePerL?.let { " · " + fuelPriceText(it, v.units) } ?: ""),
                Ui.accent,
            ) { open(Page.TRIPS) }
        }

        SettingsGroup("Setting up") {
            SettingsRow(SettingsIcon.WHEEL, "Android Auto", "Installing for the car", Ui.accent) { open(Page.AUTO) }
            RowDivider()
            SettingsRow(SettingsIcon.PLUG, "OBD2 adapter", obdShort(obdName), Ui.accent, if (link == Obd.Link.LIVE) Ui.good else Ui.dim) { open(Page.ADAPTER) }
            RowDivider()
            SettingsRow(SettingsIcon.CAR, "My car", "Gear logic and redline", Ui.accent) { open(Page.CAR) }
            RowDivider()
            SettingsRow(
                SettingsIcon.PHONE, "Phone check",
                if (toFix == 0) "All good" else "$toFix to fix",
                Ui.accent, if (toFix == 0) Ui.good else Ui.sand,
            ) { open(Page.PHONE_CHECK) }
        }

        SettingsGroup("Car health") {
            SettingsRow(
                SettingsIcon.CODES, "Fault codes",
                when {
                    link != Obd.Link.LIVE && !io.github.byjoelsamuel.drivesanity.demo.Demo.active -> "Connect the adapter to read"
                    report == null -> when (Obd.codesState) {
                        Obd.CodesState.NOT_ASKED -> "Tap to check the car"
                        Obd.CodesState.READING -> "Reading…"
                        Obd.CodesState.FAILED -> "The car didn't answer"
                        Obd.CodesState.DONE -> "None in the demo"
                    }
                    report.all.isEmpty() -> "None"
                    else -> "${report.all.size} found"
                },
                Ui.clay,
            ) { open(Page.FAULTS) }
            RowDivider()
            val service = remember(tick / 10, v.units) { maintenanceSummary(ctx, v.units) }
            SettingsRow(
                SettingsIcon.CAR, "Maintenance", service.first, Ui.accent,
                when (service.second) { io.github.byjoelsamuel.drivesanity.Health.BAD -> Ui.red; io.github.byjoelsamuel.drivesanity.Health.WATCH -> Ui.sand; else -> Ui.dim },
            ) { open(Page.MAINTENANCE) }
            RowDivider()
            SettingsRow(
                SettingsIcon.SHIELD, "Battery and read-only",
                if (v.letCarSleep) "Car sleeps when off" else "Car stays awake",
                Ui.good,
            ) { open(Page.BATTERY) }
        }

        SettingsGroup {
            SettingsRow(
                SettingsIcon.FLASK, "Extras",
                if (s.demo) "Demo is playing" else "Startup, music, demo, storage, calibration",
                Ui.sand, if (s.demo) Ui.good else Ui.dim,
            ) { open(Page.EXTRAS) }
            RowDivider()
            val update = Updater.status as? Updater.Status.Available
            SettingsRow(
                SettingsIcon.INFO, "About and updates",
                if (update != null) "Update available: ${update.release.version}" else "DriveSanity ${BuildConfig.VERSION_NAME}",
                if (update != null) Ui.accent else Ui.dim, if (update != null) Ui.accent else Ui.dim,
            ) { open(Page.ABOUT) }
        }

        SettingsGroup(footer = "Puts the car, units, screens, map, alerts and startup settings back to how the app first came. Your adapter, calibration and recordings stay.") {
            SettingsRow(SettingsIcon.RESET, "Reset all settings", null, Ui.red) { confirmReset = true }
        }
    }

    if (confirmReset) {
        ConfirmDialog(
            title = "Reset all settings?",
            confirmLabel = "Reset",
            destructive = true,
            onConfirm = { confirmReset = false; draft.resetAll(actions) },
            onDismiss = { confirmReset = false },
        ) {
            Text(
                "This puts every setting back to its default straight away, and drops any change you haven't applied. Your adapter, calibration, trips and recordings are kept.",
                style = MaterialTheme.typography.bodyMedium,
                color = Ui.dim,
            )
        }
    }
}

/** The things most people set once or never: each still works, they're just not on the first list. */
@Composable
private fun ExtrasPage(s: Snapshot, draft: SettingsDraft, open: (Page) -> Unit) {
    val ctx = LocalContext.current
    val v = draft.values
    val access = MediaWatcher.hasAccess(ctx)
    SettingsGroup(footer = "The Retro, Music and 0–60 car screens are under Car screens → Extras.") {
        SettingsRow(
            SettingsIcon.SOUND, "Startup",
            (if (v.startupAnim) "Animation on" else "Animation off") + " · " + v.sound.title,
            Ui.sand,
        ) { open(Page.STARTUP) }
        RowDivider()
        SettingsRow(
            SettingsIcon.MUSIC, "Music",
            if (access) "Notification access on" else "Needs notification access",
            Ui.accent, if (access) Ui.good else Ui.sand,
        ) { open(Page.MUSIC) }
        RowDivider()
        SettingsRow(
            SettingsIcon.LINK, "Google Maps",
            when { !Prefs.googleRoute(ctx) -> "Off"; access -> "Carries on its route"; else -> "Needs notification access" },
            Ui.good, if (Prefs.googleRoute(ctx) && !access) Ui.sand else Ui.dim,
        ) { open(Page.GOOGLE) }
        RowDivider()
        SettingsRow(SettingsIcon.FLASK, "Demo and recordings", if (s.demo) "Demo is playing" else "Try the app without a car", Ui.sand, if (s.demo) Ui.good else Ui.dim) { open(Page.DEMO) }
        RowDivider()
        SettingsRow(SettingsIcon.STORAGE, "Storage and data", "Trips, recordings and the map cache", Ui.accent) { open(Page.STORAGE) }
        RowDivider()
        SettingsRow(
            SettingsIcon.CALIBRATE, "Calibration",
            when { s.calibrating -> "Hold still…"; s.calibrated -> "Optional · calibrated"; else -> "Optional" },
            Ui.good, Ui.dim,
        ) { open(Page.CALIBRATION) }
    }
}

private fun obdShort(name: String?): String = when (Obd.status.link) {
    Obd.Link.LIVE -> "Connected" + (name?.let { " · $it" } ?: "")
    Obd.Link.CONNECTING -> "Connecting…"
    Obd.Link.RETRYING -> "Not connected, retrying"
    Obd.Link.SLEEPING -> "Car is off, so it's asleep"
    Obd.Link.NOT_SET -> "None chosen yet"
    Obd.Link.NO_PERMISSION -> "Needs the Nearby devices permission"
    Obd.Link.BLUETOOTH_OFF -> "Bluetooth is off"
    Obd.Link.OFF -> "Not running"
}

/** "Reset to Default" for one part of the settings, shown at the foot of its page. */
@Composable
private fun ResetGroup(draft: SettingsDraft, group: SettingsDraft.Group) {
    SettingsGroup(footer = "Puts this page back to its default. It still needs Apply.") {
        ResetRow(enabled = !draft.isDefault(group)) { draft.resetStaged(group) }
    }
}

// --- Car and sensors --------------------------------------------------------------------------

@Composable
private fun CarPage(draft: SettingsDraft) {
    val v = draft.values
    val car = CarProfiles.byId(v.carId)
    SettingsGroup(footer = car.note) {
        CarProfiles.all.forEachIndexed { i, p ->
            if (i > 0) RowDivider()
            ChoiceRow(p.name, p.subtitle, p.id == car.id) { draft.setCar(p.id) }
        }
    }
    SettingsGroup("Redline", footer = "Sets where the red zone starts on the rev bar.") {
        GroupBody {
            val rpm = draft.redlineOf(v)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("%,d rpm".format(rpm.roundToInt()), style = MaterialTheme.typography.titleLarge, color = Ui.fg)
                }
                SecondaryButton("−", { draft.nudgeRedline(-100f) })
                Spacer(Modifier.width(8.dp))
                SecondaryButton("+", { draft.nudgeRedline(100f) })
            }
            if (!car.redlineChecked && v.redline == null && Prefs.redline(LocalContext.current, car.id) == null) {
                Text(
                    "This is a starting guess. Use − and + to match the red zone on your tachometer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ui.sand,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
    ResetGroup(draft, SettingsDraft.Group.CAR)
}

@Composable
private fun CalibrationPage(s: Snapshot, actions: PhoneActions) {
    SettingsGroup {
        GroupBody {
            Text(
                when {
                    s.calibrating -> "Hold still…"
                    s.calibrated -> "Calibrated. Do it again if you move the phone mount."
                    else -> "Not calibrated. That's fine."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = if (s.calibrated) Ui.good else Ui.fg,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Braking, speeding up and cornering come from the car: how fast its speed changes (from the adapter, or GPS without one) and how fast the GPS heading turns. Calibrating only lets the phone's motion sensor fill in when neither is coming in, in a tunnel say. Right now: ${s.gSource ?: "waiting for speed"}.",
                style = MaterialTheme.typography.bodyMedium,
                color = Ui.dim,
            )
            Spacer(Modifier.height(10.dp))
            Steps(
                "Mount the phone firmly: facing you, or flat with its top pointing forward.",
                "Stop the car, ideally on level ground.",
                "Tap Calibrate and keep still for a second.",
            )
            Spacer(Modifier.height(14.dp))
            PrimaryButton("Calibrate", actions::calibrate, enabled = !s.calibrating)
        }
    }
}

@Composable
private fun UnitsPage(draft: SettingsDraft) {
    val units = draft.values.units
    SettingsGroup(footer = "Applies to the phone, the car screen, trips and the pictures you share.") {
        ChoiceRow("MPH · °F · mi", "Miles per hour, Fahrenheit, miles", units == Units.MPH) { draft.edit { it.copy(units = Units.MPH) } }
        RowDivider()
        ChoiceRow("km/h · °C · km", "Kilometres per hour, Celsius, kilometres", units == Units.KMH) { draft.edit { it.copy(units = Units.KMH) } }
    }
    ResetGroup(draft, SettingsDraft.Group.UNITS)
}

// --- Connection -------------------------------------------------------------------------------

@Composable
private fun AdapterPage(obdName: String?, tick: Long, actions: PhoneActions) {
    Live.beat() // redraw with the engine's live values
    val ctx = LocalContext.current
    var confirmForget by remember { mutableStateOf(false) }
    SettingsGroup {
        GroupBody {
            Text(obdSentence(), style = MaterialTheme.typography.bodyLarge, color = if (Obd.status.link == Obd.Link.LIVE) Ui.good else Ui.fg)
            Spacer(Modifier.height(12.dp))
            Row {
                PrimaryButton(if (obdName == null) "Choose Adapter" else "Change Adapter", actions::pickObd)
                if (obdName != null) {
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { confirmForget = true }) { Text("Forget $obdName", color = Ui.clay) }
                }
            }
        }
    }
    SettingsGroup("Setting up") {
        GroupBody {
            Steps(
                "Plug the adapter into the OBD2 port under the dashboard and turn the car on.",
                "Classic Bluetooth adapters: pair it in your phone's Bluetooth settings first (PIN 1234 or 0000). Bluetooth LE ones don't need this.",
                "Choose it above. After that it connects by itself.",
            )
        }
    }
    SettingsGroup("Diagnostics") {
        GroupBody {
            Text(Obd.report(), style = MaterialTheme.typography.bodySmall, color = Ui.dim)
        }
    }
    // Only a Mazda is known to answer these, so other cars aren't offered them.
    if (CarProfiles.byId(Prefs.carId(ctx)) == CarProfiles.MAZDA3) MazdaGroups(actions)
    if (confirmForget) {
        ConfirmDialog(
            title = "Forget this adapter?",
            confirmLabel = "Forget",
            destructive = true,
            onConfirm = { confirmForget = false; actions.forgetObd() },
            onDismiss = { confirmForget = false },
        ) {
            Text(
                "The app stops connecting to ${obdName ?: "it"} until you choose an adapter again. Nothing on the adapter or in the car changes.",
                style = MaterialTheme.typography.bodyMedium,
                color = Ui.dim,
            )
        }
    }
}

@Composable
private fun FaultsPage(tick: Long, actions: PhoneActions) {
    Live.beat() // redraw with the engine's live values
    val report = Obd.dtcReport
    val demo = io.github.byjoelsamuel.drivesanity.demo.Demo.active
    val live = Obd.status.link == Obd.Link.LIVE
    SettingsGroup {
        GroupBody {
            when {
                !live && !demo -> Text("Connect the adapter to read the car's fault codes.", style = MaterialTheme.typography.bodyMedium, color = Ui.dim)
                report == null -> Text(
                    when (Obd.codesState) {
                        Obd.CodesState.NOT_ASKED -> "Not checked yet. The app reads the fault codes once at the start of each drive, and whenever you press Read Codes."
                        Obd.CodesState.READING -> "Reading…"
                        Obd.CodesState.FAILED -> "The car didn't answer. Try again."
                        Obd.CodesState.DONE -> "The demo has no fault codes to read."
                    },
                    style = MaterialTheme.typography.bodyMedium, color = Ui.dim,
                )
                else -> {
                    val lamp = when (report.milOn) { true -> "on"; false -> "off"; null -> "unknown" }
                    Text(
                        if (report.all.isEmpty()) "No fault codes. Check-engine lamp $lamp." else "${report.all.size} fault code(s). Check-engine lamp $lamp.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (report.all.isEmpty()) Ui.good else Ui.fg,
                    )
                    for (code in report.all) {
                        Row(Modifier.padding(top = 8.dp)) {
                            Text(code, style = MaterialTheme.typography.titleSmall, color = Ui.sand, modifier = Modifier.width(72.dp))
                            Text(Dtc.describe(code), style = MaterialTheme.typography.bodyMedium, color = Ui.dim)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            PrimaryButton(if (report == null) "Read Codes" else "Read Codes Again", actions::readCodes, enabled = live || demo)
        }
    }
    CodeHistoryGroup(tick)
    TrimGroup(tick)
}

@Composable
private fun BatteryPage(draft: SettingsDraft, tick: Long) {
    val ctx = LocalContext.current
    val v = draft.values
    SettingsGroup {
        GroupBody {
            Text(
                "The app only ever asks the car questions. It never clears fault codes, changes a setting or starts a test; anything like that is blocked inside the app.",
                style = MaterialTheme.typography.bodyMedium,
                color = Ui.fg,
            )
        }
    }
    SettingsGroup(
        "The car's battery",
        footer = "Asking a car questions keeps its computers awake, which drains the battery and can stop a dashcam from going into parking mode. With this on, the app stops asking once the engine has been off for 2 minutes and only reads the adapter's own voltage, then wakes when you open the app, drive off, or the voltage shows the engine running. Leave it on.",
    ) {
        SwitchRow("Let the car sleep", "Stop asking once the engine is off", v.letCarSleep) { on -> draft.edit { it.copy(letCarSleep = on) } }
    }
    BatteryHistoryGroup(tick)
    SettingsGroup(
        "Extra readings",
        footer = "Fuel level and tire pressure aren't in the standard data. This lets the app send the few extra read requests other Mazdas have answered. They are still only reads, and they are off until you turn them on.",
    ) {
        SwitchRow("Manufacturer-specific reads", "Off by default", v.advancedReads) { on -> draft.edit { it.copy(advancedReads = on) } }
    }
    SettingsGroup {
        GroupBody {
            Text(
                "Adapter: ${Prefs.obdDevice(ctx)?.name ?: "none chosen"}. Unplug it if the car sits for days, since cheap adapters keep drawing a little current.",
                style = MaterialTheme.typography.bodySmall,
                color = Ui.dim,
            )
        }
    }
    ResetGroup(draft, SettingsDraft.Group.BATTERY)
}

// --- On the car screen ------------------------------------------------------------------------

@Composable
private fun ScreensPage(draft: SettingsDraft) {
    val layout = draft.values.layout
    SettingsGroup(footer = "What Android Auto shows. The phone app keeps its own layout. In the car, the Screens button switches between them.") {
        Prefs.Layout.main.forEachIndexed { i, l ->
            if (i > 0) RowDivider()
            ChoiceRow(l.title, layoutNote(l), l == layout) { draft.edit { it.copy(layout = l) } }
        }
    }
    SettingsGroup("Extras", footer = "Still here and still in the car's list, after the ones above.") {
        Prefs.Layout.extras.forEachIndexed { i, l ->
            if (i > 0) RowDivider()
            ChoiceRow(l.title, layoutNote(l), l == layout) { draft.edit { it.copy(layout = l) } }
        }
    }
    val panel = draft.values.retroPanel
    if (layout == Prefs.Layout.RETRO) {
        SettingsGroup("Retro side panel", footer = "The road panel follows this app's route when you have one. Without a route it's the road straight ahead.") {
            Prefs.RetroPanel.entries.forEachIndexed { i, p ->
                if (i > 0) RowDivider()
                ChoiceRow(p.title, retroPanelNote(p), p == panel) { draft.edit { it.copy(retroPanel = p) } }
            }
        }
    }
    SettingsGroup(
        "While you drive",
        footer = "The song shows on Gauges, Cluster and Map while something is playing, and goes away when you pause. The map turns light when your car switches Android Auto to its daytime colours, the way other map apps do.",
    ) {
        SwitchRow("Song on the driving screens", null, draft.values.songOnScreens) { on -> draft.edit { it.copy(songOnScreens = on) } }
        RowDivider()
        SwitchRow("Light map by day", null, draft.values.dayMap) { on -> draft.edit { it.copy(dayMap = on) } }
    }
    SettingsGroup("Preview", footer = EXAMPLE_NOTE) {
        ScreenPreview(draft.values)
    }
    ResetGroup(draft, SettingsDraft.Group.SCREEN)
}

private const val EXAMPLE_NOTE = "Example readings, unless the car is connected."

/** The car screen as it would look with [v], even before it's applied. */
@Composable
private fun ScreenPreview(v: SettingsDraft.Values) {
    AndroidView(
        factory = { DashView(it).apply { example = DashView.EXAMPLE } },
        update = {
            it.layoutOverride = v.layout
            it.themeOverride = v.theme
            it.ownLightOverride = v.ownLight
            it.retroPanelOverride = v.retroPanel
        },
        modifier = Modifier.fillMaxWidth().aspectRatio(2f).clip(RoundedCornerShape(20.dp)),
    )
}

private fun coloursSummary(v: SettingsDraft.Values) = v.theme.title + if (v.appColour == AppColour.BLUE) "" else " · app: " + v.appColour.title.lowercase()

/** Every colour someone can change: the lights on the car screens, and the phone app's own colour. */
@Composable
private fun ColoursPage(draft: SettingsDraft) {
    val v = draft.values
    SettingsGroup("Preview", footer = EXAMPLE_NOTE) { ScreenPreview(v) }
    SettingsGroup(
        "Car screen lights",
        footer = "The rev bar, the gauge bars and the highlights. Warnings stay amber and red whatever you pick. Retro and 80s Digital keep their own colours.",
    ) {
        GroupBody {
            Swatches(lightSwatches(v.ownLight), v.theme.ordinal) { i -> draft.edit { it.copy(theme = CarTheme.entries[i]) } }
            if (v.theme == CarTheme.OWN) ColourSliders(v.ownLight) { c -> draft.edit { it.copy(ownLight = c) } }
        }
    }
    SettingsGroup("This app", footer = "The buttons, switches and highlights on the phone. A colour too dark to read is lightened a little.") {
        GroupBody {
            val light = v.theme.lightWith(v.ownLight)
            Swatches(
                AppColour.entries.map { Swatch(it.title, it.resolve(light, v.ownApp), mixed = it == AppColour.OWN) }, v.appColour.ordinal,
            ) { i -> draft.edit { it.copy(appColour = AppColour.entries[i]) } }
            if (v.appColour == AppColour.OWN) ColourSliders(v.ownApp) { c -> draft.edit { it.copy(ownApp = c) } }
        }
    }
    ResetGroup(draft, SettingsDraft.Group.COLOURS)
}

/** The car's light colours as swatches, the person's own last. */
internal fun lightSwatches(own: Int) = CarTheme.entries.map { Swatch(it.title, it.lightWith(own), mixed = it == CarTheme.OWN) }

internal fun retroPanelNote(p: Prefs.RetroPanel) = when (p) {
    Prefs.RetroPanel.GFORCE -> "A round scope of the car's g-force, with a short trail."
    Prefs.RetroPanel.ROAD -> "A small dot-matrix screen: your car as an arrow, the road ahead, and your speed in km/h and mph."
}

internal fun layoutNote(l: Prefs.Layout) = when (l) {
    Prefs.Layout.GAUGES -> "Plain and flat: one rev bar across the top, a big speed and gear, and the readings in columns. The strip at the bottom shows your next turn or the song when there is one, and the throttle when there isn't."
    Prefs.Layout.CLUSTER -> "Experimental. The revs climb both sides of the speed and meet over it at the redline. Beside it are the readings, and a panel with your next turn, the song, or the last 20 seconds of throttle and speed."
    Prefs.Layout.MIDNIGHT -> "Night-time footage from TORCS, an open-source racing game, fills the screen. It speeds up with your car and stops when you stop. Speed, gear, oil, water, intake and volts sit along the bottom, with the revs in your colour."
    Prefs.Layout.EIGHTIES -> "Round dials lit magenta, with red needles: revs and speed on two large ones, water, oil and intake on three small ones, and fuel and volts on green wedges. Two LCDs show your exact speed and the trip distance. Keeps its own colours."
    Prefs.Layout.MAP -> "A live map across the screen, with revs and gear in one corner, speed in the other, what's playing between them, and the next turn on the right."
    Prefs.Layout.RETRO -> "Everything in Saab green, with an early-2000s digital dash. Its side panel shows g-force or a dot-matrix road."
    Prefs.Layout.DIAG -> "The check-engine lamp, fault codes, live engine readings and car info. For parked moments."
    Prefs.Layout.LAUNCH -> "READY, an optional 3-2-1, then your 0–60 mph and 0–100 km/h time. For parked set-up and a closed road; the countdown switch is on Home under 0–60 timer."
    Prefs.Layout.MUSIC -> "The cover on its own blurred colours, with the song, big play and skip buttons and how far through it is. The lyrics button swaps in the words."
    Prefs.Layout.CLOCK -> "The oil, intake and outside temperatures across the top; under them the time, and the weather where you are on a flip board that turns between now, the hours ahead and today. The background takes its colour from the weather. The weather needs an internet connection."
}

@Composable
private fun AlertsPage(draft: SettingsDraft) {
    SettingsGroup(footer = "A flashing banner for a hot engine, low battery, low tire, low fuel or speeding, and a shift light along the top of the car screen as the revs near the redline.") {
        SwitchRow("Alerts and shift light", null, draft.values.alerts) { on -> draft.edit { it.copy(alerts = on) } }
    }
    ResetGroup(draft, SettingsDraft.Group.ALERTS)
}

@Composable
private fun StartupPage(draft: SettingsDraft, actions: PhoneActions) {
    val ctx = LocalContext.current
    val v = draft.values
    SettingsGroup(footer = "Plays when the app opens and when Android Auto connects.") {
        SwitchRow("Startup animation", null, v.startupAnim) { on -> draft.edit { it.copy(startupAnim = on) } }
        if (v.startupAnim) {
            GroupBody {
                Text(
                    "An old TV switching on: a bright line opens into a glowing picture and the name flickers in.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ui.dim,
                )
            }
        }
    }
    val mode = v.sound
    SettingsGroup(
        "Sound",
        footer = "Reader is a real recording (credited under About). Chime and Sparkle are made for this app. My file plays any sound file you choose.",
    ) {
        GroupBody {
            Text(
                when (mode) {
                    StartupSoundMode.OFF -> "No sound."
                    StartupSoundMode.READER -> "A recording of a Japanese Toyota ETC card reader switching on. In the car it plays through the speakers."
                    StartupSoundMode.CHIME -> "A short synthesised rising chime, in the style of a Japanese ETC card reader. In the car it plays through the speakers."
                    StartupSoundMode.SPARKLE -> "A bright run of bell notes with a shimmer on top. In the car it plays through the speakers."
                    StartupSoundMode.VOICE -> "The chime, then \"ETC card inserted\" in Japanese, spoken by your phone's Japanese voice if it has one. Without one you just get the chime."
                    StartupSoundMode.CUSTOM -> if (Prefs.customSound(ctx) == null) "Choose a sound file below." else "Plays the sound file you chose."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Ui.dim,
            )
            Spacer(Modifier.height(12.dp))
            Segments(StartupSoundMode.entries.map { it.title }, mode.ordinal) { i -> draft.edit { it.copy(sound = StartupSoundMode.entries[i]) } }
            Spacer(Modifier.height(12.dp))
            Row {
                SecondaryButton("Play It", { StartupSound.preview(ctx, mode) })
                if (mode == StartupSoundMode.CUSTOM) {
                    Spacer(Modifier.width(8.dp))
                    PrimaryButton("Choose File", actions::chooseSoundFile)
                }
            }
        }
    }
    ResetGroup(draft, SettingsDraft.Group.STARTUP)
}

@Composable
private fun MusicPage(tick: Long) {
    Live.beat() // redraw with the engine's live values
    val ctx = LocalContext.current
    MediaWatcher.poll(ctx)
    val granted = MediaWatcher.hasAccess(ctx)
    val np = MediaWatcher.now
    SettingsGroup {
        GroupBody {
            Text(
                when {
                    !granted -> "Notification access is off."
                    np == null -> "Notification access is on. Nothing is playing."
                    else -> "Now playing: ${np.title}${if (np.artist.isNotEmpty()) " · ${np.artist}" else ""} (${np.appName.ifEmpty { np.pkg }})"
                },
                style = MaterialTheme.typography.bodyLarge,
                color = if (granted) Ui.good else Ui.sand,
            )
            Spacer(Modifier.height(12.dp))
            PrimaryButton(if (granted) "Notification Access Settings" else "Allow Notification Access", {
                runCatching { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            })
        }
    }
    SettingsGroup("How it works") {
        GroupBody {
            Text(
                "The Music screen shows what's playing in YouTube Music or any other music app, with the cover, the app's icon and a backdrop in the cover's colours. To read it, Android needs you to allow DriveSanity under notification access. For music it looks only at what's playing. The one notification it reads is Google Maps' directions, and you can turn that off under Extras, Google Maps.",
                style = MaterialTheme.typography.bodyMedium,
                color = Ui.dim,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "In the car, tap the buttons on the picture if your screen takes touches. A knob can't reach those, so turn it to bring up Android Auto's own copies at the corner of the screen.",
                style = MaterialTheme.typography.bodySmall,
                color = Ui.dim,
            )
        }
    }
    var lyricsOn by remember { mutableStateOf(Prefs.lyrics(ctx)) }
    SettingsGroup(
        "Lyrics",
        footer = "Shows the words beside the cover, three lines at a time, in step with the song. The car's Lyrics button on the Music screen does the same. " +
            "They come from LRCLIB (lrclib.net): turning this on sends each song's title, artist, album and length there, and nothing else. Songs it has no timed lyrics for say so.",
    ) {
        SwitchRow("Lyrics on the Music screen", null, lyricsOn) {
            lyricsOn = it
            Prefs.setLyrics(ctx, it)
        }
    }
}

// --- More -------------------------------------------------------------------------------------

private fun bytesText(b: Long): String = when {
    b >= 1L shl 20 -> "%.1f MB".format(b / 1048576.0)
    b >= 1L shl 10 -> "%d KB".format(b shr 10)
    else -> "$b bytes"
}

@Composable
private fun TripsPage(draft: SettingsDraft) {
    val v = draft.values
    SettingsGroup(
        "Recording",
        footer = "A drive starts recording when Android Auto opens the app, when the adapter sees the engine start, or after about 20 seconds above walking pace. It stops a minute after the engine goes off, or after 4 minutes standing still (10 if the engine is still running). The app has to be running for this: open, in the background, or on the car screen. The Record button still starts and stops a recording whenever you like.",
    ) {
        SwitchRow("Record drives on its own", "Drives that never get past 200 m aren't kept", v.autoRecord) { on -> draft.edit { it.copy(autoRecord = on) } }
    }
    val gallons = v.units == Units.MPH
    val shown = v.fuelPricePerL?.let { if (gallons) it * LITRES_PER_GALLON else it }
    var text by remember(v.units) { mutableStateOf(shown?.let { "%.2f".format(it) } ?: "") }
    SettingsGroup(
        "Fuel price",
        footer = "Used to work out what each drive cost, from the fuel the adapter's air flow reading suggests was used. That fuel figure is an estimate, so the cost is too. Without an adapter there's no fuel figure, so no cost.",
    ) {
        GroupBody {
            OutlinedTextField(
                value = text,
                onValueChange = { typed ->
                    text = typed
                    val n = typed.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
                    draft.edit { it.copy(fuelPricePerL = n?.let { p -> if (gallons) p / LITRES_PER_GALLON else p }) }
                },
                label = { Text(if (gallons) "Price per gallon" else "Price per litre") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    ResetGroup(draft, SettingsDraft.Group.TRIPS)
}

@Composable
private fun StoragePage(actions: PhoneActions) {
    Live.beat() // redraw with the engine's live values
    val ctx = LocalContext.current
    var rev by remember { mutableStateOf(0) }
    var confirm by remember { mutableStateOf<String?>(null) }
    val trips = remember(rev) { TripLog.dir(ctx.filesDir).listFiles { f -> f.name.endsWith(".csv") }?.toList().orEmpty() }
    val raws = remember(rev) { RawRecorder.dir(ctx.filesDir).listFiles()?.toList().orEmpty() }
    val tiles = remember(rev) { Tiles.cacheBytes(ctx) }
    val recording = DriveEngine.recordingFile

    SettingsGroup(footer = "Everything stays on this phone. The only things fetched from the internet are the map, directions, search results, speed limits, links you share from Google Maps, the weather on the Clock screen, lyrics when they're on, app updates, and once a day the addresses of those services.") {
        StorageRow("Trips", "${trips.size} recorded · ${bytesText(trips.sumOf { it.length() })}", "Delete all", trips.isNotEmpty()) { confirm = "trips" }
        RowDivider()
        StorageRow("Raw recordings", "${raws.size} saved · ${bytesText(raws.sumOf { it.length() })}", "Delete all", raws.isNotEmpty() && !RawRecorder.on) { confirm = "raw" }
        RowDivider()
        StorageRow("Map cache", bytesText(tiles), "Clear", tiles > 0) { confirm = "tiles" }
    }

    confirm?.let { what ->
        ConfirmDialog(
            title = when (what) { "trips" -> "Delete all trips?"; "raw" -> "Delete all raw recordings?"; else -> "Clear the map cache?" },
            confirmLabel = if (what == "tiles") "Clear" else "Delete",
            destructive = what != "tiles",
            onConfirm = {
                when (what) {
                    "trips" -> trips.filter { it != recording }.forEach { it.delete(); TripSummary.delete(it) }
                    "raw" -> raws.forEach { it.delete() }
                    else -> Tiles.clear(ctx)
                }
                rev++
                confirm = null
            },
            onDismiss = { confirm = null },
        ) {
            Text(
                when (what) {
                    "trips" -> "Every saved trip is removed from this phone${if (recording != null) " (the one being recorded now is kept)" else ""}. This can't be undone."
                    "raw" -> "Every raw recording is removed from this phone. This can't be undone."
                    else -> "The saved map pictures are removed. They're fetched again as the map needs them."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Ui.dim,
            )
        }
    }
}

@Composable
private fun StorageRow(title: String, value: String, button: String, enabled: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Ui.fg)
            Text(value, style = MaterialTheme.typography.bodySmall, color = Ui.dim)
        }
        TextButton(onClick = onClick, enabled = enabled) { Text(button, color = if (enabled) Ui.clay else Ui.dim.copy(alpha = 0.5f)) }
    }
}

@Composable
private fun DemoPage(s: Snapshot, tick: Long, actions: PhoneActions) {
    Live.beat() // redraw with the engine's live values
    SettingsGroup {
        GroupBody {
            Text(
                "Demo mode plays a made-up drive through the whole app in place of the car, the GPS and the motion sensor: a standing start, then a loop. Every screen, the 0–60 timer and the car screen run off it, so you can try the app or show it to someone with no car.",
                style = MaterialTheme.typography.bodyMedium,
                color = Ui.dim,
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (s.demo) {
                    PrimaryButton("Stop Demo", { actions.setDemo(false) })
                    Spacer(Modifier.width(10.dp))
                    Text("Playing", style = MaterialTheme.typography.bodyMedium, color = Ui.good)
                } else {
                    PrimaryButton("Start Demo", { actions.setDemo(true) })
                }
            }
        }
    }
    val rawOn = RawRecorder.on
    SettingsGroup("Raw recording") {
        GroupBody {
            Text(
                "Writes everything the GPS, the motion sensor and the adapter report into a small file you can attach to a bug report, or play back as a demo. It's off until you start it.",
                style = MaterialTheme.typography.bodySmall,
                color = Ui.dim,
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PrimaryButton(if (rawOn) "Stop Recording" else "Start Recording", { actions.setRawRecording(!rawOn) })
                val last = RawRecorder.file
                if (!rawOn && last != null && last.exists()) {
                    Spacer(Modifier.width(8.dp))
                    TintButton("Share Last", { actions.share(last) })
                    TintButton("Play It", { actions.playRaw(last) })
                }
            }
        }
    }
}

@Composable
private fun AutoPage() {
    SettingsGroup {
        GroupBody {
            Text(
                "Android Auto only shows this app if it was installed with the Google Play mark. DriveSanity does that itself through Shizuku, so install updates from the update box here. The bar on the left with the clock belongs to Android Auto and can't be hidden.",
                style = MaterialTheme.typography.bodyMedium,
                color = Ui.dim,
            )
        }
    }
}

private const val REPO = "https://github.com/byjoelsamuel/DriveSanity"

@Composable
private fun AboutPage() {
    val ctx = LocalContext.current
    fun open(url: String) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    SettingsGroup {
        GroupBody {
            Text("DriveSanity ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = Ui.fg)
            Spacer(Modifier.height(6.dp))
            Text(
                "A dashboard for your car on the phone and on Android Auto. It only reads from the car and keeps everything on this phone.",
                style = MaterialTheme.typography.bodySmall,
                color = Ui.dim,
            )
        }
    }
    UpdatesGroup()
    SettingsGroup("Help") {
        SettingsRow(SettingsIcon.LINK, "Report a problem", "Opens GitHub", Ui.clay) { open("$REPO/issues/new") }
        RowDivider()
        SettingsRow(SettingsIcon.SHIELD, "Privacy", "What stays on the phone and what doesn't", Ui.good) { open("$REPO/blob/main/docs/privacy.md") }
        RowDivider()
        SettingsRow(SettingsIcon.LINK, "Fix the map", "A road missing or wrong? OpenStreetMap is edited by anyone", Ui.clay) { open("https://www.openstreetmap.org/fixthemap") }
        RowDivider()
        SettingsRow(SettingsIcon.LINK, "What's new", "Release notes and downloads", Ui.accent) { open("$REPO/releases") }
        RowDivider()
        SettingsRow(SettingsIcon.LINK, "Source code", "github.com/byjoelsamuel/DriveSanity", Ui.dim) { open(REPO) }
    }
    SettingsGroup("Credits") {
        GroupBody {
            Text(
                "Map data © OpenStreetMap contributors, © OpenMapTiles, served by OpenFreeMap. Directions by OSRM (FOSSGIS), search by Nominatim, speed limits via Overpass, weather by Open-Meteo.com (CC BY 4.0), lyrics from LRCLIB. Font: Chakra Petch (SIL Open Font License). Midnight's footage: recorded in TORCS and changed to night-time, with a track by Andrew Sumner and a car by Eric Espié, Jean-Christophe Durieu and Bernhard Wymann (Free Art License). Startup sound: \"JDM Toyota ETC card reader turning on\" by qopsinonstudios, from Freesound.",
                style = MaterialTheme.typography.bodySmall,
                color = Ui.dim,
            )
        }
    }
}

// --- Shared bits ------------------------------------------------------------------------------

@Composable
private fun Steps(vararg steps: String) {
    steps.forEachIndexed { i, step ->
        Row(Modifier.padding(vertical = 3.dp)) {
            Text("${i + 1}.", style = MaterialTheme.typography.bodyMedium, color = Ui.accent, modifier = Modifier.width(22.dp))
            Text(step, style = MaterialTheme.typography.bodyMedium, color = Ui.dim)
        }
    }
}

private fun obdSentence(): String {
    val st = Obd.status
    return when (st.link) {
        Obd.Link.OFF -> "Not running."
        Obd.Link.NOT_SET -> "No adapter chosen yet."
        Obd.Link.NO_PERMISSION -> "Needs the Nearby devices permission. Tap Choose Adapter."
        Obd.Link.BLUETOOTH_OFF -> "Bluetooth is off."
        Obd.Link.CONNECTING -> "Connecting to ${st.detail}…"
        Obd.Link.LIVE -> "Connected: ${st.detail}"
        Obd.Link.RETRYING -> "Not connected: ${st.detail}. Retrying every few seconds."
        Obd.Link.SLEEPING -> "The car is off, so the app isn't asking it anything and the car can sleep. It wakes when you open the app or drive off."
    }
}

/** Checking for a newer version by hand, and whether the app looks by itself when it opens. */
@Composable
private fun UpdatesGroup() {
    Live.beat() // redraw with the engine's live values
    val ctx = LocalContext.current
    val status = Updater.status
    var auto by remember { mutableStateOf(Prefs.autoUpdateCheck(ctx)) }
    SettingsGroup(
        "Updates",
        footer = "Checking for updates only asks GitHub for the latest release's details. Nothing about you or the car is sent.",
    ) {
        GroupBody {
            Text(
                when (status) {
                    is Updater.Status.Checking -> "Checking…"
                    is Updater.Status.UpToDate -> "You're on the latest version (${BuildConfig.VERSION_NAME})."
                    is Updater.Status.Available -> "Version ${status.release.version} is available. You have ${BuildConfig.VERSION_NAME}."
                    is Updater.Status.Downloading -> "Downloading ${status.release.version}…"
                    is Updater.Status.Ready -> "Version ${status.release.version} is downloaded and ready to install."
                    is Updater.Status.Failed -> status.message
                    else -> "You have ${BuildConfig.VERSION_NAME}."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (status is Updater.Status.Available || status is Updater.Status.Ready) Ui.accent else Ui.fg,
            )
            Spacer(Modifier.height(12.dp))
            Row {
                Button(
                    onClick = {
                        when (status) {
                            is Updater.Status.Available, is Updater.Status.Ready -> Updater.dismissed = false
                            else -> Updater.check(ctx, manual = true)
                        }
                    },
                    enabled = status !is Updater.Status.Checking && status !is Updater.Status.Downloading,
                ) { Text(if (status is Updater.Status.Available || status is Updater.Status.Ready) "Update…" else "Check for updates") }
            }
        }
        RowDivider()
        SwitchRow("Check when the app opens", "At most every few hours", auto) { on -> auto = on; Prefs.setAutoUpdateCheck(ctx, on) }
    }
}
