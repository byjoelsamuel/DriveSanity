package io.github.byjoelsamuel.drivesanity.ui

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.byjoelsamuel.drivesanity.Alerts
import io.github.byjoelsamuel.drivesanity.BrakeLevel
import io.github.byjoelsamuel.drivesanity.BuildConfig
import io.github.byjoelsamuel.drivesanity.CarProfiles
import io.github.byjoelsamuel.drivesanity.CarTheme
import io.github.byjoelsamuel.drivesanity.Colors
import io.github.byjoelsamuel.drivesanity.DashView
import io.github.byjoelsamuel.drivesanity.DriveEngine
import io.github.byjoelsamuel.drivesanity.PhoneCheck
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.Revs
import io.github.byjoelsamuel.drivesanity.Session
import io.github.byjoelsamuel.drivesanity.Snapshot
import io.github.byjoelsamuel.drivesanity.Tpms
import io.github.byjoelsamuel.drivesanity.Units
import io.github.byjoelsamuel.drivesanity.hms
import io.github.byjoelsamuel.drivesanity.install.PlayInstaller
import io.github.byjoelsamuel.drivesanity.map.MapPainter
import io.github.byjoelsamuel.drivesanity.map.MapView
import io.github.byjoelsamuel.drivesanity.nav.Nav
import io.github.byjoelsamuel.drivesanity.nav.SpeedLimit
import io.github.byjoelsamuel.drivesanity.oneDecimal
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The phone's home screen: what the car is showing (and a way to change it), then what matters right now. */
@Composable
fun DriveTab(
    s: Snapshot,
    units: Units,
    tick: Long,
    actions: PhoneActions,
    openSetup: () -> Unit,
    recordings: List<File> = emptyList(),
    openTrips: () -> Unit = {},
    openTimer: () -> Unit = {},
) {
    TabScreen(
        "Home",
        subtitle = CarProfiles.byId(Prefs.carId(LocalContext.current)).name,
        bottomPadding = 100.dp, // room for the record button
        overlay = {
            // A soft fade under the button, so the cards slide away behind it instead of cutting off.
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Ui.bg.copy(alpha = 0.94f))))
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 28.dp),
            ) {
                RecordButton(Modifier.align(Alignment.Center), tick, actions)
            }
        },
    ) {
        Spacer(Modifier.height(10.dp))
        StatusRow(s, actions, openSetup)

        val ctx = LocalContext.current
        // A debug build is always installed by hand, so only a release build says anything here.
        val playMark = remember { if (BuildConfig.DEBUG) null else PhoneCheck.hasPlayMark(ctx) }
        val shizuku = remember { PlayInstaller.state(ctx) }
        val enable = { PlayInstaller.start(ctx) { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() } }
        val installSteps = { PhoneCheck.fix(ctx, PhoneCheck.Fix.INSTALL_HELP) }
        var choosingCar by remember { mutableStateOf(false) }
        if (choosingCar) CarPicker(actions) { choosingCar = false }
        var guideHidden by remember { mutableStateOf(Prefs.guideHidden(ctx)) }
        val steps = setupSteps(playMark, shizuku, actions, enable, installSteps, adapterPaired = s.obdLive || Prefs.obdDevice(ctx) != null, carChosen = Prefs.carChosen(ctx)) { choosingCar = true }
        // Until it's all done or put away, the steps are in one card, and the separate prompts below stay quiet.
        val guide = !guideHidden && steps.any { !it.done }
        if (guide) {
            Spacer(Modifier.height(12.dp))
            GettingStarted(
                steps,
                demoOn = s.demo,
                onDemo = { actions.setDemo(!s.demo) },
                onHide = {
                    Prefs.setGuideHidden(ctx, true)
                    guideHidden = true
                },
            )
        } else {
            if (playMark == false) Spacer(Modifier.height(12.dp))
            CarInstallBanner(playMark, shizuku, onEnable = enable, onSteps = installSteps)
        }

        // What the car is showing, live, and a way to change it without opening Settings.
        CarScreenCard(actions)

        // Calibrating is optional now (g-force comes from the car's speed and GPS), so this only shows while it runs.
        if (s.calibrating) {
            Spacer(Modifier.height(12.dp))
            CalibrateCallout(s, actions)
        }
        Spacer(Modifier.height(12.dp))
        SpeedCard(s, units, actions)
        AttentionCard(s, units)
        Spacer(Modifier.height(12.dp))
        NavCard(units, tick, actions)

        // Without an adapter, the Getting started card already has the button for it, so this waits until that's put away.
        if (s.obdLive || !guide) {
            SectionTitle("Engine")
            if (s.obdLive) EngineCards(s, units) else ConnectObdCard(actions)
        }

        SectionTitle("This trip")
        TripGlance(units, openTrips)
        LastDriveCard(recordings, units, openTrips)

        SectionTitle("Driving")
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BrakeCard(s, Modifier.weight(1f).fillMaxHeight())
            GForceCard(s, Modifier.weight(1f).fillMaxHeight())
        }

        // An extra: kept, but below everything used on an ordinary drive.
        SectionTitle("Extras")
        InfoCard(onClick = openTimer) {
            Text("0–60 timer", style = Type.headline, color = Ui.label)
            Text(
                "Times a run from a standstill to 60 mph and 100 km/h, with an optional 3-2-1. For a closed road or a track only.",
                style = Type.subheadline,
                color = Ui.secondaryLabel,
            )
            Spacer(Modifier.height(Space.s))
            SecondaryButton("Open the Timer", openTimer)
        }
    }
}

/**
 * A sheet that slides up with choices under a title. The choices scroll, since they can be taller than the phone. The text
 * colour is given because Material decides from it whether the phone's own bars are dark, and its guess for this
 * background turned them white.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickSheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Ui.card, contentColor = Ui.label) {
        Text(title, style = Type.headline, color = Ui.label, modifier = Modifier.padding(start = Space.l, bottom = Space.s))
        Column(Modifier.testTag("sheet").verticalScroll(rememberScrollState()).padding(bottom = Space.xl)) { content() }
    }
}

/** The screen the car is showing, drawn live, and a row that opens a list of screens to switch to. */
@Composable
private fun CarScreenCard(actions: PhoneActions) {
    Live.beat() // follows the car's own Screens button too
    val ctx = LocalContext.current
    val current = Prefs.layout(ctx)
    var picking by remember { mutableStateOf(false) }
    var pickingColour by remember { mutableStateOf(false) }
    SectionTitle("On the car screen")
    Surface(Modifier.fillMaxWidth(), shape = CardShape, color = Ui.groupedCell) {
        Column {
            AndroidView(
                factory = { DashView(it) },
                modifier = Modifier.padding(Space.m).fillMaxWidth().aspectRatio(2.3f).clip(RoundedCornerShape(Radius.control)),
            )
            RowDivider(indent = Space.l)
            ValueRow("Screen", current.title, onClick = { picking = true })
            RowDivider(indent = Space.l)
            ValueRow("Colours", Prefs.carTheme(ctx).title, onClick = { pickingColour = true })
        }
    }
    Text(
        "Android Auto shows this. The car's Screens button changes the screen too.",
        style = Type.footnote,
        color = Ui.secondaryLabel,
        modifier = Modifier.padding(start = Space.l, end = Space.l, top = 6.dp),
    )
    if (picking) {
        PickSheet("Car screen", onDismiss = { picking = false }) {
            Prefs.Layout.byUse.forEachIndexed { i, l ->
                if (i > 0) RowDivider(indent = Space.l)
                ChoiceRow(l.title, layoutNote(l), selected = l == current) {
                    actions.setCarLayout(l)
                    picking = false
                }
            }
        }
    }
    if (pickingColour) {
        PickSheet("Colours", onDismiss = { pickingColour = false }) { LightPicker() }
    }
}

/** The cars the app knows, and the two for any other. */
@Composable
private fun CarPicker(actions: PhoneActions, onDone: () -> Unit) {
    val ctx = LocalContext.current
    PickSheet("What do you drive?", onDismiss = onDone) {
        CarProfiles.all.forEachIndexed { i, p ->
            if (i > 0) RowDivider(indent = Space.l)
            ChoiceRow(p.name, p.subtitle, selected = Prefs.carChosen(ctx) && p.id == Prefs.carId(ctx)) {
                actions.setCar(p.id)
                onDone()
            }
        }
    }
}

/** The car lights' colour, changed on the spot: the preview behind the sheet and the car both follow. */
@Composable
internal fun LightPicker() {
    val ctx = LocalContext.current
    var theme by remember { mutableStateOf(Prefs.carTheme(ctx)) }
    var own by remember { mutableStateOf(Prefs.ownLight(ctx)) }
    Column(Modifier.padding(horizontal = Space.l)) {
        Swatches(lightSwatches(own), theme.ordinal) { i ->
            theme = CarTheme.entries[i]
            Prefs.setCarTheme(ctx, theme)
            AppTint.refresh(ctx)
        }
        if (theme == CarTheme.OWN) {
            ColourSliders(own) { c ->
                own = c
                Prefs.setOwnLight(ctx, c)
                AppTint.refresh(ctx)
            }
        }
    }
}

/** Anything the car is warning about (a hot engine, a low battery or tire), so it isn't only a flash on the car screen. */
@Composable
private fun AttentionCard(s: Snapshot, units: Units) {
    val ctx = LocalContext.current
    if (!Prefs.alerts(ctx)) return
    val alerts = Alerts.active(s, units, SpeedLimit.current)
    if (alerts.isEmpty()) return
    Spacer(Modifier.height(12.dp))
    InfoCard(title = "Needs attention") {
        for (a in alerts) {
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (a.severe) Ui.red else Ui.clay))
                Spacer(Modifier.width(10.dp))
                Text(a.text.lowercase().replaceFirstChar { it.uppercase() }.replace(Regex("\\s{2,}"), " · "), style = MaterialTheme.typography.bodyLarge, color = Ui.fg)
            }
        }
    }
}

/** This trip so far, at a glance; tap for the rest on the Trips tab. */
@Composable
private fun TripGlance(units: Units, openTrips: () -> Unit) {
    Live.beat()
    val st = DriveEngine.stats
    InfoCard(onClick = openTrips) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column {
                Text("Distance", style = MaterialTheme.typography.labelMedium, color = Ui.dim)
                BigValue(oneDecimal(units.distance(st.distanceM)), units.distanceLabel)
            }
            Column {
                Text("Driving time", style = MaterialTheme.typography.labelMedium, color = Ui.dim)
                BigValue(hms(st.movingSec), "")
            }
            Column {
                Text("Top speed", style = MaterialTheme.typography.labelMedium, color = Ui.dim)
                BigValue("${units.speed(st.topSpeedMps).toInt()}", units.label)
            }
        }
        Text("More on the Trips tab", style = MaterialTheme.typography.bodySmall, color = Ui.accent, modifier = Modifier.padding(top = 8.dp))
    }
}

/** The latest recording; tap to open the Trips tab. */
@Composable
private fun LastDriveCard(recordings: List<File>, units: Units, openTrips: () -> Unit) {
    val f = recordings.firstOrNull() ?: return
    SectionTitle("Last drive")
    DriveCard(f, units, tag = "last drive", onOpen = openTrips)
}

/**
 * GPS, OBD2 and setup in one strip of equal parts, like the summary at the top of a phone's own settings: a dot, a
 * name and a word or two each. A part that needs doing can be pressed.
 */
@Composable
private fun StatusRow(s: Snapshot, actions: PhoneActions, openSetup: () -> Unit) {
    val ctx = LocalContext.current
    val located = remember(SystemClock.elapsedRealtime() / 2000) { DriveEngine.locationOn(ctx) } // the phone's own switch, looked at every two seconds
    data class Part(val name: String, val value: String, val color: Color, val onClick: (() -> Unit)?)
    val gps = when {
        // The demo stands in for the GPS, so don't tell someone trying it that location is off.
        s.demo -> Part("GPS", "Demo drive", Ui.accent, null)
        !s.gpsOn -> Part("GPS", "Off", Ui.red, actions::askLocation)
        !located -> Part("GPS", "Switched off", Ui.red, actions::askLocation)
        s.accuracyM == null -> Part("GPS", "Finding…", Ui.sand, null)
        else -> Part("GPS", "±${s.accuracyM.roundToInt()} m", Ui.good, null)
    }
    val obd = if (s.obdLive) Part("OBD2", "Connected", Ui.good, null) else Part("OBD2", "Not connected", Ui.dim, actions::pickObd)
    val src = s.gSource
    val setup = when {
        s.calibrating -> Part("G-force", "Hold still…", Ui.sand, null)
        src == null -> Part("G-force", "Waiting", Ui.dim, null)
        src.contains("car") -> Part("G-force", "Car speed", Ui.good, openSetup)
        src.contains("GPS") -> Part("G-force", "GPS", Ui.good, openSetup)
        src.contains("demo") -> Part("G-force", "Demo", Ui.accent, null)
        else -> Part("G-force", "Phone", Ui.sand, openSetup)
    }
    Surface(Modifier.fillMaxWidth(), shape = CardShape, color = Ui.groupedCell) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            listOf(gps, obd, setup).forEachIndexed { i, part ->
                if (i > 0) Box(Modifier.padding(vertical = Space.m).width(0.5.dp).fillMaxHeight().background(Ui.separator))
                Column(
                    Modifier
                        .weight(1f)
                        .then(if (part.onClick != null) Modifier.clickable(role = Role.Button, onClick = part.onClick) else Modifier)
                        .padding(horizontal = Space.m, vertical = Space.m),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(part.color))
                        Spacer(Modifier.width(6.dp))
                        Text(part.name, style = Type.caption1, color = Ui.secondaryLabel)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(part.value, style = Type.subheadline, color = Ui.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The steps on the Getting started card, each with whether it's done and the button that does it. */
private fun setupSteps(
    playMark: Boolean?,
    shizuku: PlayInstaller.State,
    actions: PhoneActions,
    enable: () -> Unit,
    installSteps: () -> Unit,
    adapterPaired: Boolean,
    carChosen: Boolean,
    chooseCar: () -> Unit,
): List<SetupStep> {
    val ready = shizuku == PlayInstaller.State.READY || shizuku == PlayInstaller.State.NEEDS_PERMISSION
    return listOf(
        SetupStep(
            "Set it up for Android Auto",
            "Android Auto only lists DriveSanity when it was installed with the Google Play mark. " +
                if (ready) "Tap the button and it installs itself again with the mark. Your settings stay." else "Shizuku, a helper app you start once, lets DriveSanity do that itself.",
            // A debug build can't tell, so it doesn't ask.
            done = playMark != false,
            action = if (ready) "Enable for Android Auto" else "Show the Steps",
            onAction = if (ready) enable else installSteps,
        ),
        SetupStep(
            "Say what you drive",
            "It sets the gears and the red zone. If your car isn't listed, pick petrol or diesel and the app learns the gears as you drive.",
            done = carChosen,
            action = "Choose Your Car",
            onAction = chooseCar,
        ),
        SetupStep(
            "Connect an OBD2 adapter (optional)",
            "For revs, fuel and engine temperatures: plug a Bluetooth OBD2 adapter in under the dashboard and turn the car on. Speed, braking and trips work without one.",
            done = adapterPaired,
            action = "Connect Adapter",
            onAction = actions::pickObd,
        ),
    )
}

@Composable
private fun CalibrateCallout(s: Snapshot, actions: PhoneActions) {
    InfoCard(title = "One-time setup") {
        Text(
            if (s.calibrating) "Hold still for a second…"
            else "Put your phone in its mount, stop the car and tap Calibrate. The app learns which way is forward, so braking and turns read correctly.",
            style = MaterialTheme.typography.bodyMedium,
            color = Ui.fg,
        )
        Spacer(Modifier.height(12.dp))
        PrimaryButton("Calibrate", actions::calibrate, enabled = !s.calibrating)
    }
}

@Composable
private fun SpeedCard(s: Snapshot, units: Units, actions: PhoneActions) {
    val limit = SpeedLimit.current
    val speed = s.speedMps?.let { units.speed(it).roundToInt() }
    val limitInUnits = limit?.let { if (units == Units.MPH) it.inMph() else it.inKmh() }
    val over = speed != null && limitInUnits != null && speed > limitInUnits + (if (units == Units.MPH) 5 else 8)
    InfoCard(onClick = actions::swapUnits) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (speed == null) {
                    Text(
                        if (s.gpsOn) "Waiting for GPS…" else "Location is off",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Ui.dim,
                        modifier = Modifier.padding(top = 14.dp, bottom = if (s.gpsOn) 14.dp else 4.dp),
                    )
                    if (!s.gpsOn) {
                        Text("Speed comes from the phone's location.", style = MaterialTheme.typography.bodySmall, color = Ui.dim)
                        TintButton("Allow Location", actions::askLocation)
                    }
                } else Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        speed.toString(),
                        fontSize = 84.sp,
                        lineHeight = 84.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (over) Ui.clay else Ui.fg,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(units.label, style = MaterialTheme.typography.titleMedium, color = Ui.dim, modifier = Modifier.padding(bottom = 14.dp))
                }
                if (speed != null) {
                    val other = units.other
                    Text(
                        "${s.speedMps?.let { other.speed(it).roundToInt() } ?: "–"} ${other.label}  ·  tap to swap",
                        style = MaterialTheme.typography.bodySmall,
                        color = Ui.dim,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallStat("Gear", s.gearText)
                if (limitInUnits != null) SmallStat("Limit", limitInUnits.toString(), if (over) Ui.clay else Ui.fg)
            }
        }
    }
}

@Composable
private fun SmallStat(label: String, value: String, color: Color = Ui.fg) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.End,
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Ui.dim)
        Text(value, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
@Suppress("UNUSED_PARAMETER") // tick: refreshes with the live route
private fun NavCard(units: Units, tick: Long, actions: PhoneActions) {
    Live.beat() // redraw with the engine's live values
    if (!Nav.active && !MapPainter.hasDirections) {
        // Looks like a search field, as Maps' "Search Maps" does; the whole bar opens the map page.
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(Radius.control))
                .background(Ui.fill)
                .clickable { MapSearch.open = true }
                .padding(horizontal = Space.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size(16.dp)) {
                val st = Stroke(width = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(Ui.secondaryLabel, size.width * 0.34f, Offset(size.width * 0.42f, size.height * 0.42f), style = st)
                drawLine(Ui.secondaryLabel, Offset(size.width * 0.68f, size.height * 0.68f), Offset(size.width * 0.95f, size.height * 0.95f), strokeWidth = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            Spacer(Modifier.width(Space.s))
            Text("Where to?", style = Type.body, color = Ui.secondaryLabel, modifier = Modifier.weight(1f))
            Text("Navigate", style = Type.callout.copy(fontWeight = FontWeight.SemiBold), color = Ui.tint)
        }
        return
    }
    InfoCard(title = "Navigation") {
        Directions(units)
        if (Nav.route != null) {
            Spacer(Modifier.height(12.dp))
            AndroidView(
                factory = { MapView(it) },
                modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(14.dp)),
            )
        }
        Row {
            TintButton("Open Map", { MapSearch.open = true })
            if (Nav.active) TintButton("End Route", actions::endRoute, destructive = true)
        }
    }
}

private fun brakeWords(level: BrakeLevel) = when (level) {
    BrakeLevel.NONE -> "Not braking"
    BrakeLevel.LIGHT -> "Light"
    BrakeLevel.MODERATE -> "Moderate"
    BrakeLevel.HARD -> "Hard"
    BrakeLevel.VERY_HARD -> "Very hard"
}

@Composable
private fun BrakeCard(s: Snapshot, modifier: Modifier) {
    val brake = s.g?.brake ?: 0f
    val level = BrakeLevel.of(brake)
    InfoCard(modifier, title = "Braking") {
        Text(if (s.g == null) "–" else brakeWords(level), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = if (level == BrakeLevel.NONE) Ui.fg else Color(Colors.brake(level)))
        Text(
            when {
                s.g == null -> "Waiting for speed"
                else -> "%.2f g".format(brake)
            },
            style = MaterialTheme.typography.bodySmall,
            color = Ui.dim,
        )
        Spacer(Modifier.height(10.dp))
        Bar(brake / 0.8f, Color(Colors.brake(level)))
    }
}

@Composable
private fun GForceCard(s: Snapshot, modifier: Modifier) {
    InfoCard(modifier, title = "G-force") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.g?.let { "%.2f".format(it.total) } ?: "–", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Ui.fg, modifier = Modifier.weight(1f))
            Canvas(Modifier.size(56.dp)) {
                val r = size.minDimension / 2
                val c = center
                drawCircle(Ui.line, r, c, style = Stroke(2f))
                drawCircle(Ui.line, r / 2, c, style = Stroke(2f))
                drawLine(Ui.line, Offset(c.x - r, c.y), Offset(c.x + r, c.y), 2f)
                drawLine(Ui.line, Offset(c.x, c.y - r), Offset(c.x, c.y + r), 2f)
                val g = s.g ?: return@Canvas
                val k = 1.2f / maxOf(g.total, 1.2f)
                drawCircle(Ui.accent, r * 0.16f, Offset(c.x + g.lat * k * r, c.y - g.lon * k * r))
            }
        }
        Text("Up = speeding up, down = braking", style = MaterialTheme.typography.bodySmall, color = Ui.dim)
    }
}

@Composable
private fun ConnectObdCard(actions: PhoneActions) {
    InfoCard {
        Text("See RPM, fuel and engine temperatures", style = MaterialTheme.typography.titleSmall, color = Ui.fg)
        Spacer(Modifier.height(4.dp))
        Text(
            "Plug a Bluetooth OBD2 adapter into the port under the dashboard, turn the car on, then connect it here. You only do this once.",
            style = MaterialTheme.typography.bodyMedium,
            color = Ui.dim,
        )
        Spacer(Modifier.height(12.dp))
        PrimaryButton("Connect Adapter", actions::pickObd)
    }
}

@Composable
private fun EngineCards(s: Snapshot, units: Units) {
    fun temp(c: Float?) = c?.let { if (units == Units.MPH) (it * 9 / 5 + 32).roundToInt() else it.roundToInt() }
    val tUnit = if (units == Units.MPH) "°F" else "°C"
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        InfoCard(title = "RPM") {
            BigValue(s.rpm?.let { "%,d".format((it / 50f).roundToInt() * 50) } ?: "–", "", s.rpm?.let { Color(Colors.rpm(it)) } ?: Ui.dim)
            Spacer(Modifier.height(10.dp))
            RpmBar(s.rpm)
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val fuel = s.fuelPct
            InfoCard(Modifier.weight(1f).fillMaxHeight(), title = "Fuel") {
                BigValue(fuel?.roundToInt()?.toString() ?: "–", "%")
                Text(
                    when {
                        !s.fuelSupported -> "Your car doesn't report it"
                        fuel == null -> "Waiting…"
                        fuel < 12.5f -> "Fill up soon"
                        fuel < 25f -> "Under a quarter"
                        else -> "OK"
                    },
                    style = MaterialTheme.typography.bodySmall, color = Ui.dim,
                )
                Spacer(Modifier.height(8.dp))
                Bar((fuel ?: 0f) / 100f, if ((fuel ?: 100f) < 25f) Ui.sand else Ui.fg)
            }
            val c = s.coolantC
            InfoCard(Modifier.weight(1f).fillMaxHeight(), title = "Coolant") {
                BigValue(temp(c)?.toString() ?: "–", tUnit, if (c != null && c > 105f) Ui.red else Ui.fg)
                Text(
                    when {
                        c == null -> "Waiting…"
                        c < 60f -> "Warming up, go easy"
                        c > 105f -> "Running hot"
                        else -> "Normal"
                    },
                    style = MaterialTheme.typography.bodySmall, color = if (c != null && c < 60f) Ui.accent else Ui.dim,
                )
            }
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val v = s.volts
            InfoCard(Modifier.weight(1f).fillMaxHeight(), title = "Battery") {
                BigValue(v?.let { "%.1f".format(it) } ?: "–", "V")
                Text(
                    when {
                        v == null -> "Waiting…"
                        v > 15.2f -> "Too high"
                        v >= 13.2f -> "Charging"
                        v >= 12.2f -> "OK"
                        else -> "Low"
                    },
                    style = MaterialTheme.typography.bodySmall, color = Ui.dim,
                )
            }
            InfoCard(Modifier.weight(1f).fillMaxHeight(), title = "Intake air") {
                BigValue(temp(s.intakeC)?.toString() ?: "–", tUnit)
                Text("Air going into the engine", style = MaterialTheme.typography.bodySmall, color = Ui.dim)
            }
        }
        InfoCard(title = "Fuel economy (estimate)") {
            BigValue(units.economyText(s.fuelLper100, s.fuelLph), "")
            Text(
                when {
                    !s.petrol -> "Petrol engines only for now"
                    s.fuelLph == null -> "Needs the car's air flow reading"
                    else -> "Trip average ${units.economyText(s.tripLper100, null)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = Ui.dim,
            )
        }
        InfoCard(title = "Tires (${Tpms.unit(units)})") {
            Row(Modifier.fillMaxWidth()) {
                for (i in 0 until 4) {
                    val psi = s.tires.getOrNull(i)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            Tpms.text(psi, units),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                psi == null -> Ui.dim
                                Tpms.level(psi) == 2 -> Ui.red
                                Tpms.level(psi) == 1 -> Ui.sand
                                else -> Ui.fg
                            },
                        )
                        Text(Tpms.NAMES[i], style = MaterialTheme.typography.labelSmall, color = Ui.dim)
                    }
                }
            }
            if (s.tires.all { it == null }) {
                Text(
                    "Not readable from this car yet. Try Ask the Car for Fuel and Tires under Settings → OBD2 adapter.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ui.dim,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun RpmBar(rpm: Float?) {
    Canvas(Modifier.fillMaxWidth().height(18.dp)) {
        val n = (Revs.MAX / 250f).toInt()
        val step = size.width / n
        for (i in 0 until n) {
            val from = i * 250f
            val color = when {
                rpm != null && rpm > from -> Color(Colors.rpm(from + 125f))
                from + 250f > Revs.REDLINE -> Color(Colors.RED_DIM)
                else -> Ui.line
            }
            drawRect(color, Offset(i * step + step * 0.12f, 0f), androidx.compose.ui.geometry.Size(step * 0.76f, size.height))
        }
    }
}

@Composable
@Suppress("UNUSED_PARAMETER") // tick: keeps the timer running
private fun RecordButton(modifier: Modifier, tick: Long, actions: PhoneActions) {
    Live.beat() // redraw with the engine's live values
    val since = DriveEngine.recordingSinceMs
    val rec = since != null
    Button(
        onClick = actions::toggleRecording,
        modifier = modifier.height(54.dp).widthIn(min = 220.dp),
        shape = CircleShape,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (rec) Ui.destructive else Ui.fillSelected,
            contentColor = Ui.label,
        ),
    ) {
        if (rec) {
            val sec = (SystemClock.elapsedRealtime() - since!!) / 1000
            Text("Stop Recording  ·  %d:%02d".format(sec / 60, sec % 60), style = Type.headline.copy(fontFeatureSettings = "tnum"))
        } else {
            Canvas(Modifier.size(12.dp)) { drawCircle(Ui.destructive, min(size.width, size.height) / 2) }
            Spacer(Modifier.width(10.dp))
            Text("Start Recording", style = Type.headline)
        }
    }
}
