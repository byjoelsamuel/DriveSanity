package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.view.View

/** The car dashboard drawn in a phone view: the preview of the Android Auto screen in Setup. */
class DashView(context: Context) : View(context) {
    private val painter = DashPainter(context)
    private val rect = RectF()
    private val pacer = FramePacer()

    /** A screen to show instead of the one that's applied, for previews of a choice that hasn't been applied yet. */
    var layoutOverride: Prefs.Layout? = null

    /** A colour preset to show instead of the saved one, for previewing a choice before it's applied. */
    var themeOverride: CarTheme? = null

    /** The person's own light colour while they're still picking it. */
    var ownLightOverride: Int? = null

    /** The Retro side panel to show instead of the saved one, for the settings preview. */
    var retroPanelOverride: Prefs.RetroPanel? = null

    /** Readings to draw while there's no car to read, so a preview shows its lights lit. */
    var example: Snapshot? = null

    override fun onDraw(canvas: Canvas) {
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        val live = DriveEngine.snapshot()
        val s = example?.takeIf { !live.obdLive && !live.demo } ?: live
        val layout = layoutOverride ?: Prefs.layout(context)
        painter.draw(canvas, rect, s, Prefs.units(context), layout, theme = themeOverride, retroPanel = retroPanelOverride, ownLight = ownLightOverride)
        // The same pacing as the car: 30 frames a second while something moves, 10 when it's all still.
        val key = layout.ordinal * 16 + (themeOverride?.ordinal ?: 15) + (retroPanelOverride?.ordinal ?: 0) * 256 + (ownLightOverride ?: 0) * 31
        postInvalidateDelayed(pacer.next(android.os.SystemClock.uptimeMillis(), s, key = key))
    }

    companion object {
        /** A steady motorway drive, for [example]. */
        val EXAMPLE = Snapshot(
            speedMps = 26.8f, accuracyM = 4f, g = null, trail = emptyList(), calibrated = true, calibrating = false, recording = false, gpsOn = true,
            rpm = 3400f, coolantC = 90f, intakeC = 28f, oilC = 95f, ambientC = 19f, volts = 14.1f, fuelPct = 68f, obdLive = true, tripM = 18_400.0,
            gear = 5, throttlePct = 34f, loadPct = 46f, lambda = 1f, fuelLph = 7.1f, fuelLper100 = 7.4f, tripLper100 = 7.8f,
        )
    }
}
