package io.github.byjoelsamuel.drivesanity.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.TripSummary
import io.github.byjoelsamuel.drivesanity.Units
import java.io.File
import java.lang.reflect.Proxy
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Trips → Share Your Month opens the month picture; Back returns to Trips. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class MonthShareUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule val tmp = TemporaryFolder()

    private val actions = Proxy.newProxyInstance(PhoneActions::class.java.classLoader, arrayOf(PhoneActions::class.java)) { p, m, a ->
        when (m.name) {
            "equals" -> p === a?.firstOrNull()
            "hashCode" -> 0
            "toString" -> "FakeActions"
            else -> null
        }
    } as PhoneActions

    /** A recording from earlier today, with its summary next to it. */
    private fun recording(): File {
        val f = File(tmp.root, "drive-20261219-080000.csv").apply { writeText("time_s\n") }
        val start = System.currentTimeMillis() - 3_600_000
        TripSummary.save(
            f,
            TripSummary(
                startMs = start, endMs = start + 1_500_000, distanceM = 23_400.0, movingSec = 1_380.0, fuelL = 1.9, pricePerL = 1.6,
                topKmh = 104f, hardBrakes = 0, hardLaunches = 0, hardTurns = 1, peakBrakeG = 0.38f, peakAccelG = 0.22f, peakTurnG = 0.41f, auto = true,
            ),
        )
        return f
    }

    private fun waitFor(text: String, description: Boolean = false) {
        repeat(300) {
            val nodes = if (description) rule.onAllNodesWithContentDescription(text) else rule.onAllNodesWithText(text, substring = true)
            if (nodes.fetchSemanticsNodes().isNotEmpty()) return
            Thread.sleep(20)
            shadowOf(android.os.Looper.getMainLooper()).idle()
            rule.waitForIdle()
        }
        throw AssertionError("\"$text\" never showed")
    }

    @Test
    fun shareYourMonthOpensThePictureAndBackReturns() {
        val recs = listOf(recording())
        rule.setContent {
            DriveTheme { Box(Modifier.fillMaxSize().background(Ui.bg)) { TripsTab(Units.KMH, recs, 0L, actions) } }
        }
        waitFor("Share Your Month")
        rule.onNodeWithText("Share Your Month").performScrollTo().performClick()
        waitFor("The picture that will be shared", description = true)
        rule.onNodeWithText("This month").assertExists()
        rule.onNodeWithText("Instagram").assertExists()
        shot("trips-share-month")
        // Last month has no drives: it says so instead of an empty picture.
        rule.onNodeWithText("Last month").performClick()
        waitFor("No drives recorded last month.")
        rule.onNodeWithContentDescription("Back").performClick()
        waitFor("Totals")
    }

    private fun shot(name: String) {
        val dir = System.getenv("SHOTS_DIR") ?: return
        rule.waitForIdle()
        val view = rule.activity.findViewById<android.view.View>(android.R.id.content)
        val w = 822
        val h = 1782
        view.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
