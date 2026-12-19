package io.github.byjoelsamuel.drivesanity.car

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.MapController
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import io.github.byjoelsamuel.drivesanity.CarHealth
import io.github.byjoelsamuel.drivesanity.CarReport
import io.github.byjoelsamuel.drivesanity.Colors
import io.github.byjoelsamuel.drivesanity.DashPainter
import io.github.byjoelsamuel.drivesanity.DriveEngine
import io.github.byjoelsamuel.drivesanity.FramePacer
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.R
import io.github.byjoelsamuel.drivesanity.RetroPainter
import io.github.byjoelsamuel.drivesanity.StartupPainter
import io.github.byjoelsamuel.drivesanity.StartupSound
import io.github.byjoelsamuel.drivesanity.media.MediaWatcher
import io.github.byjoelsamuel.drivesanity.obd.Obd
import io.github.byjoelsamuel.drivesanity.track.Launch

/**
 * The car screen: the same dashboard as the phone, drawn onto the surface Android Auto gives
 * map-drawing apps, with a record button at the top. It comes two ways, one per entry in Android Auto:
 *
 * - [fullScreen]: a navigation screen. The dashboard fills the display and a Screens button opens the list. Android
 *   Auto runs one navigation app at a time, so opening this ends a Google Maps route.
 * - otherwise: a map-with-content screen, so Google Maps keeps its route alongside. Android Auto always shows a
 *   panel on this kind of screen, so the list of screens sits beside the dashboard.
 */
class DashScreen(carContext: CarContext, private val fullScreen: Boolean = false) : Screen(carContext), SurfaceCallback {
    private val painter = DashPainter(carContext)
    private val handler = Handler(Looper.getMainLooper())
    private var surface: Surface? = null
    private var full = Rect()
    private var visible = Rect()
    private var shownRecording = false
    private var shownLayout = Prefs.Layout.GAUGES
    private var shownPlaying: Boolean? = null
    private val intro = StartupPainter(carContext)
    private var introStartMs: Long? = null
    private var introPlayed = false

    /** The screens listed in the panel. Kept the same while the car is connected, so switching is a refresh, not a new step. */
    private var rows = ScreenList.shown(Prefs.layout(carContext))

    private val tick = object : Runnable {
        override fun run() {
            val started = SystemClock.uptimeMillis()
            // One bad frame must never take the car screen (and the whole app) down with it.
            try {
                draw()
            } catch (e: Exception) {
                CarHealth.error(carContext, "car screen", e)
            }
            CarReport.frame(SystemClock.uptimeMillis() - started)
            CarReport.sample(carContext, DriveEngine.snapshot().accuracyM)
            // At most 30 frames a second while something moves, 10 once it's all still; counting the time the drawing took.
            handler.postDelayed(this, maxOf(4L, frameMs(started) - (SystemClock.uptimeMillis() - started)))
        }
    }

    init {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                handler.post(tick)
            }

            override fun onStop(owner: LifecycleOwner) {
                handler.removeCallbacks(tick)
                Obd.wantDiagnostics("car", false)
            }
        })
    }

    override fun onGetTemplate(): Template = try {
        buildTemplate()
    } catch (e: Exception) {
        // If the full set of buttons can't be built, still show a working screen with the one that matters.
        CarHealth.error(carContext, "car buttons", e)
        if (fullScreen) {
            NavigationTemplate.Builder().setActionStrip(ActionStrip.Builder().addAction(screensAction()).build()).build()
        } else {
            MapWithContentTemplate.Builder().setContentTemplate(panel(Prefs.layout(carContext))).build()
        }
    }

    /** Full screen only: the list of screens, one press away. */
    private fun screensAction() = iconAction(R.drawable.ic_screens) { screenManager.push(ScreenPickerScreen(carContext)) }

    /** The panel beside the dashboard: every screen, the current one picked. Choosing one switches to it. */
    private fun panel(now: Prefs.Layout): Template {
        if (now !in rows) rows = ScreenList.shown(now)
        return ScreenList.panel(rows, now) { picked ->
            Prefs.setLayout(carContext, picked)
            invalidate()
        }
    }

    private fun buildTemplate(): Template {
        shownRecording = DriveEngine.recording
        val now = Prefs.layout(carContext)
        shownLayout = now
        shownPlaying = MediaWatcher.now?.playing
        val onDiag = now == Prefs.Layout.DIAG
        val onLaunch = now == Prefs.Layout.LAUNCH
        val onMusic = now == Prefs.Layout.MUSIC
        val countdown = Prefs.launchCountdown(carContext)
        // Icons where an icon says it plainly, so Android Auto draws small round buttons instead of wide pills.
        // Words stay only where an icon would be a guess: reading fault codes, and the 0–60 run.
        val first: Action? = when {
            onMusic -> iconAction(R.drawable.ic_lyrics) {
                Prefs.setLyrics(carContext, !Prefs.lyrics(carContext))
                invalidate()
            }
            onDiag -> Action.Builder().setTitle("Read codes").setOnClickListener {
                Obd.requestReadCodes()
                CarToast.makeText(carContext, "Reading fault codes…", CarToast.LENGTH_SHORT).show()
            }.build()
            onLaunch -> Action.Builder().setTitle(if (countdown) "Start 3-2-1" else "Clear run").setOnClickListener {
                if (countdown) {
                    Launch.startCountdown()
                    CarToast.makeText(carContext, if (Launch.countingDown) "3, 2, 1…" else "Come to a stop first", CarToast.LENGTH_SHORT).show()
                } else {
                    Launch.reset()
                    CarToast.makeText(carContext, "Cleared", CarToast.LENGTH_SHORT).show()
                }
            }.build()
            // Calibrating is a phone job (it only sets up the phone's own motion sensor), so it's on the phone only.
            else -> null
        }
        // A red dot to start, a red square to stop.
        val record = iconAction(if (shownRecording) R.drawable.ic_stop else R.drawable.ic_record, CarColor.RED) {
            DriveEngine.toggleRecording(carContext)
            CarToast.makeText(carContext, DriveEngine.status, CarToast.LENGTH_SHORT).show()
            invalidate()
        }
        val mapStrip = mapActionStrip(now)
        if (fullScreen) return fullTemplate(first, record, mapStrip)
        val strip = ActionStrip.Builder().apply { first?.let { addAction(it) } }.addAction(record).build()
        val template = MapWithContentTemplate.Builder().setContentTemplate(panel(now)).setActionStrip(strip)
        // A car whose screen won't take the corner buttons still gets the ones at the top.
        if (mapStrip != null) {
            try {
                return template.setMapController(MapController.Builder().setMapActionStrip(mapStrip).build()).build()
            } catch (_: IllegalArgumentException) {
            }
        }
        return template.build()
    }

    /** The dashboard over the whole display, with the buttons floating on top of it. */
    private fun fullTemplate(first: Action?, record: Action, mapStrip: ActionStrip?): Template {
        val strip = ActionStrip.Builder().apply { first?.let { addAction(it) } }.addAction(record).addAction(screensAction()).build()
        // A car whose screen won't take the corner buttons still gets the ones at the top.
        if (mapStrip != null) {
            try {
                return NavigationTemplate.Builder().setActionStrip(strip).setMapActionStrip(mapStrip).build()
            } catch (_: IllegalArgumentException) {
            }
        }
        return NavigationTemplate.Builder().setActionStrip(strip).build()
    }

    /** An icon-only button; Android Auto draws it as a small round button. */
    private fun iconAction(res: Int, tint: CarColor? = null, press: () -> Unit): Action {
        val icon = CarIcon.Builder(IconCompat.createWithResource(carContext, res)).apply { tint?.let { setTint(it) } }.build()
        return Action.Builder().setIcon(icon).setOnClickListener { press() }.build()
    }

    /**
     * The icon buttons over the dashboard, which a knob can press: the music controls on the Music screen, or on
     * the map while something is playing. They are Android Auto's own and appear at the corner when the knob is
     * turned or the screen touched.
     */
    private fun mapActionStrip(now: Prefs.Layout): ActionStrip? {
        fun ActionStrip.Builder.addMusicButtons() = apply {
            addAction(iconAction(R.drawable.ic_skip_previous) { MediaWatcher.previous(); invalidate() })
            addAction(
                iconAction(if (MediaWatcher.now?.playing == true) R.drawable.ic_pause else R.drawable.ic_play) {
                    MediaWatcher.playPause(); invalidate()
                },
            )
            addAction(iconAction(R.drawable.ic_skip_next) { MediaWatcher.next(); invalidate() })
        }
        return when (now) {
            Prefs.Layout.MUSIC -> ActionStrip.Builder().addMusicButtons().build()
            Prefs.Layout.MAP -> if (MediaWatcher.now != null) ActionStrip.Builder().addMusicButtons().build() else null
            else -> null
        }
    }

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        surface = container.surface
        full = Rect(0, 0, container.width, container.height)
        CarReport.surface(container.width, container.height, container.dpi)
        if (!introPlayed) {
            if (Prefs.startupAnim(carContext)) {
                intro.begin()
                introStartMs = SystemClock.elapsedRealtime()
            }
            try {
                StartupSound.play(carContext)
            } catch (e: Exception) {
                CarHealth.error(carContext, "start-up sound", e)
            }
        }
        introPlayed = true
        draw()
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        visible = Rect(visibleArea)
        CarReport.visible(visibleArea.toShortString())
        draw()
    }

    override fun onStableAreaChanged(stableArea: Rect) {
        CarReport.stable(stableArea.toShortString())
    }

    override fun onSurfaceDestroyed(container: SurfaceContainer) {
        surface = null
    }

    private val pacer = FramePacer()

    /** See [FramePacer]. The startup animation and gliding lyrics count as moving. */
    private fun frameMs(now: Long): Long {
        val layout = Prefs.layout(carContext)
        val busy = introStartMs != null || (layout == Prefs.Layout.MUSIC && Prefs.lyrics(carContext))
        val key = layout.ordinal * 4 + (if (DriveEngine.recording) 1 else 0) + (if (MediaWatcher.now?.playing == true) 2 else 0)
        return pacer.next(now, DriveEngine.snapshot(), busy, key)
    }

    /** Every way into drawing goes through here, so a failure is recorded, not fatal. */
    private fun draw() {
        try {
            drawNow()
        } catch (e: Exception) {
            CarHealth.error(carContext, "car screen", e)
        }
    }

    private fun drawNow() {
        // The phone changed something the buttons show.
        if (DriveEngine.recording != shownRecording || Prefs.layout(carContext) != shownLayout ||
            ((Prefs.layout(carContext) == Prefs.Layout.MUSIC || Prefs.layout(carContext) == Prefs.Layout.MAP) && MediaWatcher.now?.playing != shownPlaying)
        ) invalidate()

        // The OBD2 screen's extra readings are only asked for while it's showing.
        Obd.wantDiagnostics("car", Prefs.layout(carContext) == Prefs.Layout.DIAG)
        val s = surface ?: return
        if (!s.isValid) return
        val canvas = try {
            s.lockCanvas(null)
        } catch (_: Exception) {
            return
        }
        try {
            drawFrame(canvas)
        } catch (e: Exception) {
            // Say so on the screen, and in Settings → Phone check, instead of crashing.
            CarHealth.error(carContext, "${Prefs.layout(carContext).title} screen", e)
            canvas.drawColor(Colors.BG)
            canvas.drawText("Couldn't draw this screen.", full.width() * 0.06f, full.height() * 0.45f, errorPaint)
            canvas.drawText("Pick another with Screens.", full.width() * 0.06f, full.height() * 0.55f, errorPaintSmall)
        } finally {
            s.unlockCanvasAndPost(canvas)
        }
    }

    private val errorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Colors.FG; textSize = 44f }
    private val errorPaintSmall = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Colors.DIM; textSize = 30f }

    /** Lets a test make a frame fail, to check the car screen carries on. */
    internal var faultForTest: (() -> Unit)? = null

    private fun drawFrame(canvas: Canvas) {
        faultForTest?.invoke()
        run {
            canvas.drawColor(if (Prefs.layout(carContext) == Prefs.Layout.RETRO) RetroPainter.BG else Colors.BG)
            // Android Auto's "visible area" leaves room at the top for the button strip even while it's
            // hidden, which left a blank band. Draw up to the top edge; the buttons float over it when shown.
            val area = if (visible.isEmpty) full else Rect(visible.left, full.top, visible.right, visible.bottom)
            painter.draw(canvas, RectF(area), DriveEngine.snapshot(), Prefs.units(carContext), Prefs.layout(carContext), RectF(full))
            introStartMs?.let { start ->
                val t = (SystemClock.elapsedRealtime() - start) / 1000f
                if (t >= intro.duration) introStartMs = null else intro.draw(canvas, RectF(full), t)
            }
        }
    }
}
