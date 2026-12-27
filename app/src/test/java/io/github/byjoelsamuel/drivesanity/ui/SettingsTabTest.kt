package io.github.byjoelsamuel.drivesanity.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.DriveEngine
import io.github.byjoelsamuel.drivesanity.Prefs
import java.io.File
import java.lang.reflect.Proxy
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Opens Settings, taps through to a page and back. Set SHOTS_DIR to also save pictures of each page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class SettingsTabTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val called = mutableListOf<String>()

    private val actions: PhoneActions = Proxy.newProxyInstance(
        PhoneActions::class.java.classLoader, arrayOf(PhoneActions::class.java),
    ) { p, m, a ->
        called += m.name
        when (m.name) {
            "equals" -> p === a?.firstOrNull()
            "hashCode" -> 0
            "toString" -> "FakeActions"
            else -> when (m.returnType) {
                java.lang.Boolean.TYPE -> false
                Integer.TYPE -> 0
                else -> null
            }
        }
    } as PhoneActions

    private var draft: SettingsDraft? = null

    private fun show() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val d = SettingsDraft(ctx).also { draft = it }
        rule.setContent {
            DriveTheme {
                Box(Modifier.fillMaxSize().background(Ui.bg)) {
                    SettingsTab(DriveEngine.snapshot(), d, null, 0L, actions)
                }
            }
        }
    }

    private fun shot(name: String) {
        val dir = System.getenv("SHOTS_DIR") ?: return
        rule.waitForIdle()
        // Draw the window by hand; the test framework's own screen capture waits on a real display.
        val view = rule.activity.findViewById<android.view.View>(android.R.id.content)
        val w = (411 * 2.0).toInt()
        val h = (891 * 2.0).toInt()
        view.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun unsavedChangesShowTheBar() {
        show()
        rule.onNodeWithText("Units").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("km/h · °C · km").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("1 unsaved change").onFirst().assertIsDisplayed()
        shot("unsaved-bar")
        rule.onNodeWithText("Apply").performClick()
        rule.waitForIdle()
        shot("apply-dialog")
    }

    @Test
    fun phoneCheckShowsTheCarSideToo() {
        show()
        rule.onAllNodesWithText("Phone check").onFirst().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Car connection").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Car screen errors").assertExists()
        shot("page-phone-check")
        rule.onNodeWithText("Show Report").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Hide Report").assertExists()
        rule.onNodeWithText("Share Report").assertExists()
        rule.onNode(hasText("== Questions for you ==", substring = true)).assertExists()
    }

    @Test
    fun recordingAndFuelPriceAreStagedUntilApply() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        Prefs.setAutoRecord(ctx, true)
        Prefs.setFuelPricePerL(ctx, null)
        show()
        rule.onNodeWithText("Recording and fuel price").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Record drives on its own").assertIsDisplayed().performClick()
        rule.onNode(hasSetTextAction()).performTextInput("7.25")
        rule.waitForIdle()
        shot("page-trips")
        val d = draft!!
        assertTrue(d.values.fuelPricePerL != null)
        assertTrue(Prefs.autoRecord(ctx)) // not yet applied
        d.apply(actions)
        assertTrue(!Prefs.autoRecord(ctx))
        // The page shows prices per gallon when the app is in MPH.
        val perL = Prefs.fuelPricePerL(ctx)!!
        val expected = if (Prefs.units(ctx) == io.github.byjoelsamuel.drivesanity.Units.MPH) 7.25 / LITRES_PER_GALLON else 7.25
        assertTrue("$perL", kotlin.math.abs(perL - expected) < 0.001)
        Prefs.setAutoRecord(ctx, true)
        Prefs.setFuelPricePerL(ctx, null)
    }

    @Test
    fun systemBackReturnsToTheList() {
        show()
        rule.onNodeWithText("Units").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("km/h · °C · km").assertIsDisplayed()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithText("Everyday", ignoreCase = true).assertIsDisplayed()
    }

    @Test
    fun rowsOpenTheirPagesAndBackReturns() {
        show()
        rule.onNodeWithText("Everyday", ignoreCase = true).assertIsDisplayed()
        shot("home")
        val pages = listOf(
            "My car" to "Redline", "Units" to "km/h · °C · km",
            "OBD2 adapter" to "Setting up", "Fault codes" to "Read codes",
            "Battery and read-only" to "Let the car sleep", "Maintenance" to "Save Odometer", "Car screens" to "Gauges",
            "Recording and fuel price" to "Record drives on its own",
            "Colours" to "Car screen lights", "Alerts and shift light" to "banner for a hot engine",
            "Android Auto" to "Shizuku", "About and updates" to "Check for updates",
        )
        for ((row, marker) in pages) {
            rule.onNodeWithText(row).performScrollTo().performClick()
            rule.waitForIdle()
            rule.onAllNodesWithText(marker, substring = true, ignoreCase = true).onFirst().assertIsDisplayed()
            shot("page-" + row.lowercase().replace(Regex("[^a-z0-9]+"), "-"))
            rule.onNodeWithContentDescription("Back").performClick()
            rule.waitForIdle()
            rule.onNodeWithText("Everyday", ignoreCase = true).assertIsDisplayed()
        }
    }

    @Test
    fun theListIsFifteenRowsAndTheRestIsUnderExtras() {
        show()
        rule.onAllNodesWithTag("settingsRow").assertCountEquals(15)
        for (gone in listOf("Startup", "Music", "Google Maps", "Calibration", "Storage and data", "Demo and recordings")) {
            rule.onNodeWithText(gone).assertDoesNotExist()
        }
        val extras = listOf(
            "Startup" to "Startup animation", "Music" to "How it works", "Google Maps" to "Share", "Storage and data" to "Map cache",
            "Demo and recordings" to "Start demo", "Calibration" to "Calibrate",
        )
        for ((row, marker) in extras) {
            rule.onNodeWithText("Extras").performScrollTo().performClick()
            rule.waitForIdle()
            rule.onNodeWithText(row).performScrollTo().performClick()
            rule.waitForIdle()
            rule.onAllNodesWithText(marker, substring = true, ignoreCase = true).onFirst().assertIsDisplayed()
            shot("page-extras-" + row.lowercase().replace(Regex("[^a-z0-9]+"), "-"))
            // Back goes to Extras first, then to the list.
            rule.onNodeWithContentDescription("Back").performClick()
            rule.waitForIdle()
            rule.onNodeWithText("Demo and recordings").assertIsDisplayed()
            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
            rule.waitForIdle()
            rule.onNodeWithText("Everyday", ignoreCase = true).assertIsDisplayed()
        }
        // The car screens page lists the main ones, then the extras.
        rule.onNodeWithText("Car screens").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Still here", substring = true).performScrollTo().assertIsDisplayed()
    }
}
