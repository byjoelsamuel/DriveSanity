package io.github.byjoelsamuel.drivesanity.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.byjoelsamuel.drivesanity.DriveEngine
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.StartupSoundMode
import io.github.byjoelsamuel.drivesanity.TripLog
import io.github.byjoelsamuel.drivesanity.update.Updater
import java.io.File
import kotlinx.coroutines.delay

/** Everything the phone screens can ask the activity to do. */
interface PhoneActions {
    fun calibrate()
    fun toggleRecording()
    fun swapUnits()
    fun setCarLayout(layout: Prefs.Layout)
    fun setStartupAnim(on: Boolean)
    fun setCar(id: String)
    fun setAlerts(on: Boolean)
    fun setStartupSound(mode: StartupSoundMode)
    fun chooseSoundFile()
    fun playStartupSound()
    fun setRedline(rpm: Float)
    fun pickObd()
    fun readCodes()
    fun probeCar()
    fun setDemo(on: Boolean)
    fun setRawRecording(on: Boolean)
    fun playRaw(file: File)
    fun forgetObd()
    fun speak()
    fun endRoute()
    fun askLocation()
    fun share(file: File)
    fun delete(file: File)
}

/**
 * The phone app: three tabs, Home, Trips and Settings. The 0–60 timer opens from a card on Home, since it's only
 * for a closed road or a track and doesn't need a tab of its own. Separate from the car screen, which keeps
 * its own dashboards. The live numbers refresh ten times a second. The power-on animation plays
 * over it once when the app opens.
 */
@Composable
fun PhoneApp(actions: PhoneActions, startTab: Int = 0) {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(startTab) }
    var timerOpen by rememberSaveable { mutableStateOf(false) }
    var introDone by rememberSaveable { mutableStateOf(!Prefs.startupAnim(ctx)) }
    // Kept here, not inside Settings, so a change you haven't applied survives a visit to another tab.
    val settings = remember { SettingsDraft(ctx) }
    val tick = Live.tick
    // Look for a newer release once, in the background, when the app opens.
    LaunchedEffect(Unit) { Updater.checkOnOpen(ctx) }
    // A share from Google Maps or voice typing opens the map, wherever you were.
    LaunchedEffect(MapSearch.open) { if (MapSearch.open) tab = 0 }
    LaunchedEffect(Unit) {
        while (true) {
            delay(100)
            Live.tick++
        }
    }
    // A fresh snapshot every tick; screens also get the tick so cards that read live values
    // straight from the engine (route, OBD2, recording time) refresh too.
    val s = remember(tick) { DriveEngine.snapshot() }
    val units = Prefs.units(ctx)
    val recordings = remember(tick / 10) {
        // The one being recorded now joins the list when it's finished: until then its numbers would be half a drive's.
        val running = DriveEngine.recordingFile
        TripLog.dir(ctx.filesDir).listFiles { f -> f.name.endsWith(".csv") && f != running }?.sortedByDescending { it.name }.orEmpty() // names are timestamps
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Ui.bg,
            bottomBar = {
                TabBar(
                    listOf("Home" to TabIcon.DRIVE, "Trips" to TabIcon.TRIPS, "Settings" to TabIcon.SETUP),
                    selected = tab,
                    onSelect = {
                        // The Home tab always brings back Home itself, even if the timer was left open.
                        if (it == 0) {
                            timerOpen = false
                            MapSearch.open = false
                        }
                        tab = it
                    },
                )
            },
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(pad)) {
                Crossfade(targetState = tab, animationSpec = tween(180), label = "tab") { t ->
                    when (t) {
                        0 -> if (MapSearch.open) {
                            MapPage(units, onBack = { MapSearch.open = false }, onSpeak = actions::speak)
                        } else if (timerOpen) {
                            LaunchTab(s, units, onBack = { timerOpen = false })
                        } else {
                            DriveTab(s, units, tick, actions, openSetup = { tab = 2 }, recordings = recordings, openTrips = { tab = 1 }, openTimer = { timerOpen = true })
                        }
                        1 -> TripsTab(units, recordings, tick, actions)
                        else -> SettingsTab(s, settings, Prefs.obdDevice(ctx)?.name, tick, actions)
                    }
                }
            }
        }
        if (!introDone) StartupOverlay { introDone = true }
        if (introDone) UpdateDialog()
    }
}
