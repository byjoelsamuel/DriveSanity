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
 * many rows and drops the rest without saying so, so when they don't all fit the extras get a page of their own,
 * behind a button at the top.
 */
class ScreenPickerScreen(carContext: CarContext, private val extrasOnly: Boolean = false) : Screen(carContext) {
    /** How many rows this car shows; 6 is the least Android Auto promises. */
    private val limit = runCatching {
        carContext.getCarService(ConstraintManager::class.java).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
    }.getOrDefault(LEAST_ROWS)

    override fun onGetTemplate(): Template {
        val now = Prefs.layout(carContext)
        val split = ScreenList.shown(now).size > limit
        val rows = when {
            extrasOnly -> ScreenList.shown(now).filter { it in Prefs.Layout.extras }
            split -> Prefs.Layout.main
            else -> ScreenList.shown(now)
        }
        val list = ScreenList.list(rows, now) { picked ->
            Prefs.setLayout(carContext, picked)
            screenManager.popToRoot()
        }
        val header = Header.Builder().setTitle(if (extrasOnly) "Extras" else "Screens").setStartHeaderAction(Action.BACK)
        if (split && !extrasOnly) {
            header.addEndHeaderAction(
                Action.Builder().setTitle("Extras").setOnClickListener { screenManager.push(ScreenPickerScreen(carContext, extrasOnly = true)) }.build(),
            )
        }
        return ListTemplate.Builder().setHeader(header.build()).setSingleList(list).build()
    }

    private companion object {
        const val LEAST_ROWS = 6
    }
}
