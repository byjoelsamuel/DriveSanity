package io.github.byjoelsamuel.drivesanity.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.Header
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Template
import io.github.byjoelsamuel.drivesanity.Prefs

/**
 * The Screens button opens this list; picking one switches to it and goes back to the dashboard. A car only shows so
 * many rows and drops the rest without saying so, so what doesn't fit is on a second page, behind a More button at the top.
 */
class ScreenPickerScreen(carContext: CarContext, private val more: Boolean = false) : Screen(carContext) {
    /** How many rows this car shows; 6 is the least Android Auto promises. */
    private val limit = runCatching {
        carContext.getCarService(ConstraintManager::class.java).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
    }.getOrDefault(LEAST_ROWS)

    override fun onGetTemplate(): Template {
        val now = Prefs.layout(carContext)
        // As many as the car shows, in order; the rest go on a second page rather than being dropped without a word.
        val all = ScreenList.shown(now)
        val split = all.size > limit
        val rows = if (more) all.drop(limit) else all.take(limit)
        val list = ScreenList.list(rows, now) { picked ->
            Prefs.setLayout(carContext, picked)
            screenManager.popToRoot()
        }
        val header = Header.Builder().setTitle(if (more) "More screens" else "Screens").setStartHeaderAction(Action.BACK)
        if (split && !more) {
            header.addEndHeaderAction(
                Action.Builder().setTitle("More").setOnClickListener { screenManager.push(ScreenPickerScreen(carContext, more = true)) }.build(),
            )
        }
        return ListTemplate.Builder().setHeader(header.build()).setSingleList(list).build()
    }

    private companion object {
        const val LEAST_ROWS = 6
    }
}
