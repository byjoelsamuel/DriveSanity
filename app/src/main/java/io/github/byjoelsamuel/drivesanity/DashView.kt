package io.github.byjoelsamuel.drivesanity

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.view.View

/** The car dashboard drawn in a phone view: the preview of the Android Auto screen in Setup. */
class DashView(context: Context) : View(context) {
    private val painter = DashPainter(context)
    private val rect = RectF()

    /** A screen to show instead of the one that's applied, for previews of a choice that hasn't been applied yet. */
    var layoutOverride: Prefs.Layout? = null

    /** A colour preset to show instead of the saved one, for previewing a choice before it's applied. */
    var themeOverride: CarTheme? = null

    /** The Retro side panel to show instead of the saved one, for the settings preview. */
    var retroPanelOverride: Prefs.RetroPanel? = null

    override fun onDraw(canvas: Canvas) {
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        painter.draw(canvas, rect, DriveEngine.snapshot(), Prefs.units(context), layoutOverride ?: Prefs.layout(context), theme = themeOverride, retroPanel = retroPanelOverride)
        postInvalidateDelayed(33)
    }
}
