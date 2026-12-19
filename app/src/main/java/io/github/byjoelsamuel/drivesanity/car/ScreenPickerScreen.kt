package io.github.byjoelsamuel.drivesanity.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.Header
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Template
import io.github.byjoelsamuel.drivesanity.Prefs

/** Full screen only: the Screens button opens this list; picking one switches to it and goes back to the dashboard. */
class ScreenPickerScreen(carContext: CarContext) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val now = Prefs.layout(carContext)
        val list = ScreenList.panel(ScreenList.shown(now), now) { picked ->
            Prefs.setLayout(carContext, picked)
            screenManager.pop()
        }
        return ListTemplate.Builder()
            .setHeader(Header.Builder().setTitle("Screens").setStartHeaderAction(Action.BACK).build())
            .setSingleList(list.singleList!!)
            .build()
    }
}
