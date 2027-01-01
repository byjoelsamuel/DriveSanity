package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import androidx.core.content.res.ResourcesCompat
import io.github.byjoelsamuel.drivesanity.media.MediaWatcher
import io.github.byjoelsamuel.drivesanity.nav.SpeedLimit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A quiet palette: warm off-white on graphite, one dusty blue, and earthy warning colours. */
object Colors {
    val BG = Color.rgb(18, 20, 22)
    val FG = Color.rgb(232, 230, 225)

    // Brighter than it was, so small labels stay readable on a car screen in daylight (about 7:1 on BG).
    val DIM = Color.rgb(150, 154, 160)
    val GRID = Color.rgb(43, 47, 51)
    val BOX = Color.rgb(26, 29, 32)
    val ACCENT = Color.rgb(143, 179, 194)   // dusty blue: the g-meter dot, a cold engine
    val GOOD = Color.rgb(143, 174, 139)     // sage: OBD2 connected
    val SAND = Color.rgb(212, 181, 119)
    val CLAY = Color.rgb(208, 139, 99)
    val RED = Color.rgb(201, 96, 90)
    val RED_DIM = Color.rgb(59, 42, 42)

    /** The lights: lit ticks and bars in the chosen colour preset. */
    val LIGHT get() = CarTheme.current.light
    val REC = RED

    // Quiet tints that tell the four boxes apart.
    val COOLANT = Color.rgb(160, 140, 184)
    val INTAKE = Color.rgb(201, 138, 138)
    val BATTERY = ACCENT
    val TRIP = GOOD

    fun brake(level: BrakeLevel) = when (level) {
        BrakeLevel.NONE -> DIM
        BrakeLevel.LIGHT -> Color.rgb(168, 181, 154)
        BrakeLevel.MODERATE -> SAND
        BrakeLevel.HARD -> CLAY
        BrakeLevel.VERY_HARD -> RED
    }

    /** Off-white, fading to sand, then red at the redline. */
    fun rpm(rpm: Float): Int {
        val h = Revs.heat(rpm)
        return if (h <= 1f) mix(FG, SAND, h) else mix(SAND, RED, h - 1f)
    }

    /** A rev tick's colour: the lights' colour, turning red over the last stretch before the redline. */
    fun revLight(rpm: Float): Int {
        val f = rpm / Revs.REDLINE
        return when {
            f < 0.82f -> LIGHT
            f < 1f -> mix(LIGHT, RED, (f - 0.82f) / 0.18f)
            else -> RED
        }
    }

    fun mix(a: Int, b: Int, t: Float): Int {
        fun ch(x: Int, y: Int) = (x + (y - x) * t).roundToInt()
        return Color.rgb(
            ch(Color.red(a), Color.red(b)),
            ch(Color.green(a), Color.green(b)),
            ch(Color.blue(a), Color.blue(b)),
        )
    }
}

/**
 * Draws the car's screens; the phone and the car both use it. Every size comes from the space it's given, and each
 * screen picks a layout for the shape of that space ([CarKit.Pane]), so it fits any display and the part of one that's
 * left when Android Auto puts other cards beside it.
 */
class DashPainter(context: Context) {
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val numbers = Fonts.dashNumbers(context)

    private val gauges = GaugesPainter(context)
    private val bracket = BracketPainter(context)
    private val midnight = MidnightPainter(context)
    private val eighties = EightiesPainter(context)
    private val map = MapScreenPainter(context)
    private val clock = ClockPainter(context)
    private val diag = DiagPainter(context)
    private val music = MusicPainter(context)
    private val retro = RetroPainter(context)
    private val launch = LaunchPainter(context)

    private val appContext = context.applicationContext

    private val smooth = Smoother()

    /** Screens without the shift strip along the top edge. */
    private val noStrip = setOf(Prefs.Layout.RETRO, Prefs.Layout.EIGHTIES, Prefs.Layout.MIDNIGHT)

    /** The driving screens that show what's playing. */
    private val withSong = setOf(Prefs.Layout.GAUGES, Prefs.Layout.CLUSTER, Prefs.Layout.MAP)

    /**
     * [r] is the area Android Auto says is clear; [full] is the whole surface, for backdrops that should reach its
     * edges. [day] is whether the car asks for its daytime colours, which only the map has.
     */
    fun draw(
        c: Canvas,
        r: RectF,
        s: Snapshot,
        units: Units,
        layout: Prefs.Layout = Prefs.Layout.GAUGES,
        full: RectF = r,
        theme: CarTheme? = null,
        retroPanel: Prefs.RetroPanel? = null,
        ownLight: Int? = null,
        day: Boolean = false,
    ) {
        smooth.frame()
        CarTheme.own = ownLight ?: Prefs.ownLight(appContext)
        CarTheme.current = theme ?: Prefs.carTheme(appContext)
        retro.panel = retroPanel ?: Prefs.retroPanel(appContext)
        drawScreen(c, r, eased(s), units, layout, full, day)
        // Warnings go by the real readings, not the eased ones.
        if (Prefs.alerts(appContext)) drawAlerts(c, r, s, units, layout)
    }

    /**
     * The readings come a few times a second; this fills in the frames between, so every bar and
     * number on every screen glides to its new value. The speed does its own rolling.
     */
    private fun eased(s: Snapshot): Snapshot {
        val lon = smooth.ease("lon", s.g?.lon, 0.05f)
        val lat = smooth.ease("lat", s.g?.lat, 0.05f)
        return s.copy(
            rpm = smooth.ease("rpm", s.rpm, 0.07f),
            throttlePct = smooth.ease("pedal", s.throttlePct, 0.07f),
            loadPct = smooth.ease("load", s.loadPct, 0.15f),
            coolantC = smooth.ease("coolant", s.coolantC, 0.5f),
            intakeC = smooth.ease("intake", s.intakeC, 0.5f),
            oilC = smooth.ease("oil", s.oilC, 0.5f),
            volts = smooth.ease("volts", s.volts, 0.5f),
            fuelPct = smooth.ease("fuel", s.fuelPct, 0.8f),
            lambda = smooth.ease("lambda", s.lambda, 0.25f),
            fuelLph = smooth.ease("lph", s.fuelLph, 0.4f),
            fuelLper100 = smooth.ease("l100", s.fuelLper100, 0.4f),
            g = if (lon != null && lat != null) CarG(lon, lat) else null,
        )
    }

    /** The shift light along the top edge, and the most important warning as a flashing banner. */
    private fun drawAlerts(c: Canvas, r: RectF, s: Snapshot, units: Units, layout: Prefs.Layout) {
        // Retro and 80s Digital keep to their own colours, and Midnight has shift lamps of its own.
        if (layout !in noStrip) {
            val level = Alerts.shiftLevel(s.rpm, Revs.REDLINE)
            if (level == 1 || (level == 2 && (Alerts.now() / 100) % 2 == 0L)) {
                fill.color = if (level == 2) Colors.RED else Colors.SAND
                c.drawRect(r.left, r.top, r.right, r.top + max(4f, r.height() * 0.014f), fill)
            }
        }
        val alert = Alerts.active(s, units, SpeedLimit.current).firstOrNull() ?: return
        if (Alerts.now() % 900 > 620) return // the banner flashes
        text.typeface = numbers
        text.letterSpacing = 0.04f
        // As wide as the screen allows, so a long warning fits a narrow pane.
        text.textSize = 100f
        val size = min(r.height() * 0.06f, r.width() * 0.86f / (text.measureText(alert.text) / 100f + 1.8f))
        text.textSize = size
        text.textAlign = Paint.Align.CENTER
        val half = text.measureText(alert.text) / 2 + size * 0.9f
        val top = r.top + r.height() * 0.025f
        fill.color = if (alert.severe) Colors.RED else Colors.CLAY
        c.drawRoundRect(RectF(r.centerX() - half, top, r.centerX() + half, top + size * 1.9f), size, size, fill)
        text.color = Colors.BG
        c.drawText(alert.text, r.centerX(), top + size * 1.3f, text)
    }

    /** Which of the Music screen's drawn buttons is at ([x], [y]). */
    fun musicHit(x: Float, y: Float): MusicTouch? = music.hit(x, y)

    /** Whether ([x], [y]) is on the song shown on one of the driving screens. */
    fun songHit(layout: Prefs.Layout, x: Float, y: Float): Boolean = when (layout) {
        Prefs.Layout.GAUGES -> gauges.songAt
        Prefs.Layout.CLUSTER -> bracket.songAt
        Prefs.Layout.MAP -> map.songAt
        else -> null
    }?.contains(x, y) == true

    private fun drawScreen(c: Canvas, r: RectF, s: Snapshot, units: Units, layout: Prefs.Layout, full: RectF, day: Boolean) {
        // Asked for here, or the song would only ever be the one the Music screen last saw.
        val wanted = layout in withSong && Prefs.songOnScreens(appContext)
        if (wanted) MediaWatcher.poll(appContext)
        val loaded = MediaWatcher.now?.takeIf { wanted }
        val song = loaded?.takeIf { it.playing }
        when (layout) {
            Prefs.Layout.GAUGES -> gauges.draw(c, r, s, units, song)
            Prefs.Layout.CLUSTER -> bracket.draw(c, r, s, units, song)
            Prefs.Layout.MIDNIGHT -> midnight.draw(c, r, s, units, full)
            Prefs.Layout.EIGHTIES -> eighties.draw(c, r, s, units, full)
            Prefs.Layout.MAP -> map.draw(c, r, s, units, full, loaded, day, noAccess = wanted && !MediaWatcher.access)
            Prefs.Layout.CLOCK -> clock.draw(c, r, s, units, full)
            Prefs.Layout.DIAG -> diag.draw(c, r, s, units)
            Prefs.Layout.MUSIC -> music.draw(c, r, full)
            Prefs.Layout.RETRO -> retro.draw(c, r, s, units)
            Prefs.Layout.LAUNCH -> launch.draw(c, r, s, units)
        }
    }
}

/** Rounds to one decimal without dragging in a formatter per frame. */
internal fun oneDecimal(v: Double) = ((v * 10).roundToInt() / 10.0).toString()

internal fun hms(sec: Double): String {
    val t = sec.toLong()
    return "%d:%02d:%02d".format(t / 3600, (t / 60) % 60, t % 60)
}

/** Chakra Petch, bundled in res/font (SIL Open Font License, see licenses/ChakraPetch-OFL.txt). */
object Fonts {
    @Volatile private var medium: Typeface? = null

    @Volatile private var semibold: Typeface? = null

    @Volatile private var light: Typeface? = null

    /** The type the dashboards use: Chakra Petch, the same as the rest of the app. */
    fun dashLabels(ctx: Context): Typeface = medium(ctx)
    fun dashNumbers(ctx: Context): Typeface = semibold(ctx)

    fun medium(ctx: Context): Typeface = medium ?: load(ctx, R.font.chakra_petch_medium).also { medium = it }
    fun semibold(ctx: Context): Typeface = semibold ?: load(ctx, R.font.chakra_petch_semibold).also { semibold = it }

    /** The thin weight, for the big clock face: at that size the heavier weights look clumsy. */
    fun light(ctx: Context): Typeface = light ?: load(ctx, R.font.chakra_petch_light).also { light = it }

    private fun load(ctx: Context, id: Int): Typeface =
        runCatching { ResourcesCompat.getFont(ctx.applicationContext, id) }.getOrNull() ?: Typeface.DEFAULT_BOLD
}
