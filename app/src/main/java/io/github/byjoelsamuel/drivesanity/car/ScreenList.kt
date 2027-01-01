package io.github.byjoelsamuel.drivesanity.car

import androidx.car.app.model.ItemList
import androidx.car.app.model.Row
import io.github.byjoelsamuel.drivesanity.Prefs

/** The car's list of screens, behind the Screens button. The main ones come first; the extras come last and say so. */
object ScreenList {
    /**
     * The screens the car lists. 0–60 is set up on the phone (its tab has the countdown switch), so the car only
     * lists it while it's the one showing; picking it there puts it here.
     */
    fun shown(current: Prefs.Layout) = Prefs.Layout.byUse.filter { it != Prefs.Layout.LAUNCH || current == Prefs.Layout.LAUNCH }

    /** The list of [rows], saying which one is [current]. [onPick] is called with the one pressed. */
    fun list(rows: List<Prefs.Layout>, current: Prefs.Layout, onPick: (Prefs.Layout) -> Unit): ItemList {
        val list = ItemList.Builder()
        for (l in rows) {
            val note = if (l == current) "Showing now" else blurb(l)
            list.addItem(Row.Builder().setTitle(l.title).addText(note).setOnClickListener { onPick(l) }.build())
        }
        return list.build()
    }

    private fun blurb(l: Prefs.Layout) = when (l) {
        Prefs.Layout.GAUGES -> "Plain: revs, speed, readings"
        Prefs.Layout.CLUSTER -> "Experimental: revs around the speed"
        Prefs.Layout.MIDNIGHT -> "Night-drive footage, speed, revs"
        Prefs.Layout.EIGHTIES -> "Round dials lit magenta"
        Prefs.Layout.MAP -> "Map, speed, song, next turn"
        Prefs.Layout.RETRO -> "Extra: green digital dash"
        Prefs.Layout.DIAG -> "Parked: fault codes, live readings"
        Prefs.Layout.LAUNCH -> "Extra, closed road: 0–60 timer"
        Prefs.Layout.MUSIC -> "Extra: what's playing"
        Prefs.Layout.CLOCK -> "Time, weather, temperatures"
    }
}
