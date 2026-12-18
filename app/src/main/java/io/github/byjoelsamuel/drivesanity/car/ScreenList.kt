package io.github.byjoelsamuel.drivesanity.car

import androidx.car.app.model.Header
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import io.github.byjoelsamuel.drivesanity.Prefs

/**
 * The panel beside the car's dashboard: every screen in one list, the current one picked, so any of them is
 * one press away. The screens for driving come first; the ones for when you're parked come last and say so.
 */
object ScreenList {
    /**
     * The screens the car lists. 0–60 is set up on the phone (its tab has the countdown switch), so the car only
     * lists it while it's the one showing; picking it there puts it here.
     */
    fun shown(current: Prefs.Layout) = Prefs.Layout.byUse.filter { it != Prefs.Layout.LAUNCH || current == Prefs.Layout.LAUNCH }

    /** The list of [rows] with [current] picked. [onPick] is called with the one chosen. */
    fun panel(rows: List<Prefs.Layout>, current: Prefs.Layout, onPick: (Prefs.Layout) -> Unit): ListTemplate {
        val list = ItemList.Builder()
        for (l in rows) list.addItem(Row.Builder().setTitle(l.title).addText(blurb(l)).build())
        list.setSelectedIndex(rows.indexOf(current).coerceAtLeast(0))
        list.setOnSelectedListener { i -> onPick(rows[i]) }
        return ListTemplate.Builder()
            .setHeader(Header.Builder().setTitle("Screens").build())
            .setSingleList(list.build())
            .build()
    }

    private fun blurb(l: Prefs.Layout) = when (l) {
        Prefs.Layout.GAUGES -> "Revs, throttle, temperatures"
        Prefs.Layout.MAP -> "Map, speed, next turn"
        Prefs.Layout.RETRO -> "Saab-green digital dash"
        Prefs.Layout.DIAG -> "Parked: fault codes, live readings"
        Prefs.Layout.LAUNCH -> "Closed road: 0–60 timer"
        Prefs.Layout.MUSIC -> "What's playing"
        Prefs.Layout.CLOCK -> "Time, weather, temperatures"
    }
}
