package io.github.byjoelsamuel.drivesanity.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.Header
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import io.github.byjoelsamuel.drivesanity.nav.Nav
import io.github.byjoelsamuel.drivesanity.nav.Place
import io.github.byjoelsamuel.drivesanity.nav.Places

/** Where to, on the car: end the route, Home, Work and the last places, a press each. Typing an address stays on the phone. */
class WhereToScreen(carContext: CarContext) : Screen(carContext) {
    private val limit = runCatching {
        carContext.getCarService(ConstraintManager::class.java).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
    }.getOrDefault(LEAST_ROWS)

    override fun onGetTemplate(): Template {
        val saved = Places.all(carContext)
        val rows = buildList {
            Nav.destination?.let { d ->
                add(row("End route", d.name) { Nav.stop() })
            }
            for (p in listOfNotNull(saved.home, saved.work) + saved.recent) add(place(p))
        }.take(limit)
        val list = ItemList.Builder().apply {
            rows.forEach(::addItem)
            setNoItemsMessage("Pick a place on the phone's map first. It's listed here from then on.")
        }
        val header = Header.Builder().setTitle("Where to?").setStartHeaderAction(Action.BACK).build()
        return ListTemplate.Builder().setHeader(header).setSingleList(list.build()).build()
    }

    /** "Name, street, town": the name on top and the rest under it. */
    private fun place(p: Place) = row(p.name.substringBefore(','), p.name.substringAfter(',', "").trim()) { Nav.go(carContext, p) }

    private fun row(title: String, under: String, press: () -> Unit): Row = Row.Builder()
        .setTitle(title.ifBlank { "Place" })
        .apply { if (under.isNotBlank()) addText(under) }
        .setOnClickListener {
            press()
            screenManager.popToRoot()
        }
        .build()

    private companion object {
        const val LEAST_ROWS = 6
    }
}
