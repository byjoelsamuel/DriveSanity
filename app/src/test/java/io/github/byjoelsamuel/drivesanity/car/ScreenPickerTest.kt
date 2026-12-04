package io.github.byjoelsamuel.drivesanity.car

import androidx.car.app.OnDoneCallback
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import io.github.byjoelsamuel.drivesanity.Prefs
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScreenPickerTest {
    @Test
    fun listsEveryScreenButZeroToSixtyWithTheCurrentOneSelected() {
        val t = ScreenPickerScreen.template(Prefs.Layout.DIAG) {} as ListTemplate
        val list = t.singleList!!
        val expected = Prefs.Layout.entries - Prefs.Layout.LAUNCH
        assertEquals(expected.map { it.title }, list.items.map { (it as Row).title.toString() })
        assertEquals(expected.indexOf(Prefs.Layout.DIAG), list.selectedIndex)
    }

    @Test
    fun zeroToSixtyIsListedOnlyWhileItWasPickedOnThePhone() {
        val list = (ScreenPickerScreen.template(Prefs.Layout.LAUNCH) {} as ListTemplate).singleList!!
        assertEquals(Prefs.Layout.entries.size, list.items.size)
        assertEquals(Prefs.Layout.entries.indexOf(Prefs.Layout.LAUNCH), list.selectedIndex)
    }

    @Test
    fun choosingARowPicksThatScreen() {
        var picked: Prefs.Layout? = null
        val t = ScreenPickerScreen.template(Prefs.Layout.GAUGES) { picked = it } as ListTemplate
        val shown = ScreenPickerScreen.shown(Prefs.Layout.GAUGES)
        t.singleList!!.onSelectedDelegate!!.sendSelected(shown.indexOf(Prefs.Layout.CLOCK), object : OnDoneCallback {
            override fun onSuccess(response: androidx.car.app.serialization.Bundleable?) {}
            override fun onFailure(response: androidx.car.app.serialization.Bundleable) {}
        })
        assertEquals(Prefs.Layout.CLOCK, picked)
    }
}
