package io.github.byjoelsamuel.drivesanity.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.byjoelsamuel.drivesanity.AppColour
import io.github.byjoelsamuel.drivesanity.CarProfiles
import io.github.byjoelsamuel.drivesanity.CarTheme
import io.github.byjoelsamuel.drivesanity.DriveEngine
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.StartupSoundMode
import io.github.byjoelsamuel.drivesanity.Units
import kotlin.math.roundToInt

/**
 * The settings people change on the Settings tab, held as a draft until they're applied: what you
 * tap shows at once on the page, a bar at the bottom offers Apply or Discard, and nothing reaches
 * the car or the saved settings until Apply is confirmed. Because the draft is Compose state, every
 * page redraws the moment it changes.
 */
class SettingsDraft(context: Context) {
    private val ctx = context.applicationContext

    /** One value for each setting that's staged. [redline] is only set once it's been moved. */
    data class Values(
        val carId: String,
        val redline: Float?,
        val units: Units,
        val layout: Prefs.Layout,
        val theme: CarTheme,
        /** The colours behind "Your own colour", for the car lights and for the app. */
        val ownLight: Int,
        val appColour: AppColour,
        val ownApp: Int,
        val retroPanel: Prefs.RetroPanel,
        val songOnScreens: Boolean,
        val dayMap: Boolean,
        val alerts: Boolean,
        val startupAnim: Boolean,
        val sound: StartupSoundMode,
        val letCarSleep: Boolean,
        val advancedReads: Boolean,
        val autoRecord: Boolean,
        /** Fuel price per litre, or null when none is entered. */
        val fuelPricePerL: Double?,
    )

    /** What each part of the draft covers, for "Reset to Default". */
    enum class Group { CAR, UNITS, SCREEN, COLOURS, ALERTS, STARTUP, BATTERY, TRIPS, ALL }

    class Change(val label: String, val from: String, val to: String)

    private fun read() = Values(
        carId = CarProfiles.byId(Prefs.carId(ctx)).id,
        redline = null,
        units = Prefs.units(ctx),
        layout = Prefs.layout(ctx),
        theme = Prefs.carTheme(ctx),
        ownLight = Prefs.ownLight(ctx),
        appColour = Prefs.appColour(ctx),
        ownApp = Prefs.ownAppColour(ctx),
        retroPanel = Prefs.retroPanel(ctx),
        songOnScreens = Prefs.songOnScreens(ctx),
        dayMap = Prefs.dayMap(ctx),
        alerts = Prefs.alerts(ctx),
        startupAnim = Prefs.startupAnim(ctx),
        sound = Prefs.startupSound(ctx),
        letCarSleep = Prefs.letCarSleep(ctx),
        advancedReads = Prefs.advancedReads(ctx),
        autoRecord = Prefs.autoRecord(ctx),
        fuelPricePerL = Prefs.fuelPricePerL(ctx),
    )

    /** What the app is using right now. */
    var applied by mutableStateOf(read())
        private set

    /** What the pages show: [applied] plus whatever has been tapped since. */
    var values by mutableStateOf(applied)
        private set

    /** A short line to show after applying or resetting, then clear. */
    var notice by mutableStateOf<String?>(null)

    val dirty get() = values != applied

    /** The redline a car shows: the owner's if they set one, else the profile's. */
    fun redlineOf(v: Values): Float = v.redline ?: savedRedline(v.carId)

    private fun savedRedline(carId: String): Float = Prefs.redline(ctx, carId) ?: CarProfiles.byId(carId).redline

    /** A redline that matches what's already saved for that car counts as no change. */
    private fun normalized(v: Values): Values =
        if (v.redline != null && v.carId == applied.carId && v.redline == savedRedline(v.carId)) v.copy(redline = null) else v

    fun edit(change: (Values) -> Values) {
        values = normalized(change(values))
    }

    fun setCar(id: String) = edit { it.copy(carId = id, redline = null) }

    fun nudgeRedline(by: Float) = edit { it.copy(redline = (redlineOf(it) + by).coerceIn(3_000f, 9_000f)) }

    /** Picks up changes made elsewhere (the car's own buttons change the screen, say) while nothing is staged. */
    fun refresh() {
        val now = read()
        if (!dirty) values = now
        applied = now
    }

    fun discard() {
        values = applied
    }

    private fun defaults() = Values(
        carId = CarProfiles.DEFAULT_ID,
        redline = CarProfiles.byId(CarProfiles.DEFAULT_ID).redline,
        units = Units.MPH,
        layout = Prefs.Layout.GAUGES,
        theme = CarTheme.CLASSIC,
        // The colours someone mixed are kept, just not used, so picking "Your own colour" brings them back.
        ownLight = values.ownLight,
        appColour = AppColour.BLUE,
        ownApp = values.ownApp,
        retroPanel = Prefs.RetroPanel.GFORCE,
        songOnScreens = true,
        dayMap = true,
        alerts = true,
        startupAnim = true,
        sound = StartupSoundMode.READER,
        letCarSleep = true,
        advancedReads = false,
        autoRecord = true,
        // A price is the owner's own figure, not a setting with a default, so a reset keeps it.
        fuelPricePerL = values.fuelPricePerL,
    )

    private fun withDefaults(v: Values, g: Group): Values {
        val d = defaults()
        return when (g) {
            Group.CAR -> v.copy(carId = d.carId, redline = d.redline)
            Group.UNITS -> v.copy(units = d.units)
            Group.SCREEN -> v.copy(layout = d.layout, retroPanel = d.retroPanel, songOnScreens = d.songOnScreens, dayMap = d.dayMap)
            Group.COLOURS -> v.copy(theme = d.theme, appColour = d.appColour)
            Group.ALERTS -> v.copy(alerts = d.alerts)
            Group.STARTUP -> v.copy(startupAnim = d.startupAnim, sound = d.sound)
            Group.BATTERY -> v.copy(letCarSleep = d.letCarSleep, advancedReads = d.advancedReads)
            Group.TRIPS -> v.copy(autoRecord = d.autoRecord)
            Group.ALL -> d
        }
    }

    fun isDefault(g: Group) = normalized(withDefaults(values, g)) == values

    /** Stages the defaults for one part of the settings. It still needs Apply. */
    fun resetStaged(g: Group) = edit { withDefaults(it, g) }

    /** What Apply will do, one line each. */
    fun changes(): List<Change> = buildList {
        val a = applied
        val v = values
        if (v.carId != a.carId) add(Change("Car", CarProfiles.byId(a.carId).name, CarProfiles.byId(v.carId).name))
        if (v.redline != null) add(Change("Redline", rpm(redlineOf(a)), rpm(redlineOf(v))))
        if (v.units != a.units) add(Change("Units", unitsName(a.units), unitsName(v.units)))
        if (v.layout != a.layout) add(Change("Car screen", a.layout.title, v.layout.title))
        if (v.theme != a.theme) add(Change("Car screen colours", a.theme.title, v.theme.title))
        else if (v.theme == CarTheme.OWN && v.ownLight != a.ownLight) add(Change("Car screen colours", hex(a.ownLight), hex(v.ownLight)))
        if (v.appColour != a.appColour) add(Change("App colour", a.appColour.title, v.appColour.title))
        else if (v.appColour == AppColour.OWN && v.ownApp != a.ownApp) add(Change("App colour", hex(a.ownApp), hex(v.ownApp)))
        if (v.retroPanel != a.retroPanel) add(Change("Retro side panel", a.retroPanel.title, v.retroPanel.title))
        addAll(drivingSwitches(a, v))
        if (v.alerts != a.alerts) add(Change("Alerts and shift light", onOff(a.alerts), onOff(v.alerts)))
        if (v.startupAnim != a.startupAnim) add(Change("Startup animation", onOff(a.startupAnim), onOff(v.startupAnim)))
        if (v.sound != a.sound) add(Change("Startup sound", a.sound.title, v.sound.title))
        if (v.letCarSleep != a.letCarSleep) add(Change("Let the car sleep", onOff(a.letCarSleep), onOff(v.letCarSleep)))
        if (v.advancedReads != a.advancedReads) add(Change("Manufacturer-specific reads", onOff(a.advancedReads), onOff(v.advancedReads)))
        if (v.autoRecord != a.autoRecord) add(Change("Record drives on its own", onOff(a.autoRecord), onOff(v.autoRecord)))
        if (priceOf(v) != priceOf(a)) {
            add(Change("Fuel price", a.fuelPricePerL?.let { fuelPriceText(it, a.units) } ?: "Not set", v.fuelPricePerL?.let { fuelPriceText(it, v.units) } ?: "Not set"))
        }
    }

    private fun drivingSwitches(a: Values, v: Values) = listOf(
        Triple("Song on the driving screens", a.songOnScreens, v.songOnScreens),
        Triple("Light map by day", a.dayMap, v.dayMap),
    ).filter { (_, was, now) -> was != now }.map { (name, was, now) -> Change(name, onOff(was), onOff(now)) }

    /** Makes the draft real. Returns how many things changed. */
    fun apply(actions: PhoneActions): Int {
        val a = applied
        val v = values
        val count = changes().size
        if (v.carId != a.carId) actions.setCar(v.carId)
        // A new car starts on its own saved redline, so the redline only moves if the draft moved it.
        v.redline?.let { r ->
            if (r == CarProfiles.byId(v.carId).redline) DriveEngine.resetRedline(ctx) else actions.setRedline(r)
        }
        if (v.units != a.units) actions.swapUnits()
        if (v.layout != a.layout) actions.setCarLayout(v.layout)
        if (v.ownLight != a.ownLight) Prefs.setOwnLight(ctx, v.ownLight)
        if (v.theme != a.theme) Prefs.setCarTheme(ctx, v.theme)
        if (v.ownApp != a.ownApp) Prefs.setOwnAppColour(ctx, v.ownApp)
        if (v.appColour != a.appColour) Prefs.setAppColour(ctx, v.appColour)
        AppTint.refresh(ctx)
        if (v.retroPanel != a.retroPanel) Prefs.setRetroPanel(ctx, v.retroPanel)
        if (v.songOnScreens != a.songOnScreens) Prefs.setSongOnScreens(ctx, v.songOnScreens)
        if (v.dayMap != a.dayMap) Prefs.setDayMap(ctx, v.dayMap)
        if (v.alerts != a.alerts) actions.setAlerts(v.alerts)
        if (v.startupAnim != a.startupAnim) actions.setStartupAnim(v.startupAnim)
        if (v.sound != a.sound) actions.setStartupSound(v.sound)
        if (v.letCarSleep != a.letCarSleep) Prefs.setLetCarSleep(ctx, v.letCarSleep)
        if (v.advancedReads != a.advancedReads) Prefs.setAdvancedReads(ctx, v.advancedReads)
        if (v.autoRecord != a.autoRecord) Prefs.setAutoRecord(ctx, v.autoRecord)
        if (priceOf(v) != priceOf(a)) Prefs.setFuelPricePerL(ctx, v.fuelPricePerL)
        val now = read()
        applied = now
        values = now
        notice = if (count == 1) "1 change applied" else "$count changes applied"
        return count
    }

    /** Puts every setting back to how the app first came, straight away. The adapter, calibration and recordings stay. */
    fun resetAll(actions: PhoneActions) {
        values = normalized(defaults())
        apply(actions)
        notice = "Settings reset to default"
    }

    /** The price as a plain number (0 when none is set), so two prices compare by value. */
    private fun priceOf(v: Values): Double = v.fuelPricePerL ?: 0.0

    private fun hex(color: Int) = "#%06X".format(color and 0xFFFFFF)
    private fun rpm(r: Float) = "%,d rpm".format(r.roundToInt())
    private fun onOff(b: Boolean) = if (b) "On" else "Off"
    private fun unitsName(u: Units) = if (u == Units.MPH) "MPH · °F · mi" else "km/h · °C · km"
}

/** Litres in a US gallon, for showing a price per gallon. */
const val LITRES_PER_GALLON = 3.78541

/** "$1.85/L" or "$7.00/gal", in the units the app is showing. */
fun fuelPriceText(perL: Double, units: Units): String =
    if (units == Units.MPH) io.github.byjoelsamuel.drivesanity.TripSummary.money(perL * LITRES_PER_GALLON) + "/gal"
    else io.github.byjoelsamuel.drivesanity.TripSummary.money(perL) + "/L"
