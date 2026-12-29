package io.github.byjoelsamuel.drivesanity.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import io.github.byjoelsamuel.drivesanity.Prefs
import java.io.File
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** The sheets on Home hold more than a phone's height, so a finger has to be able to reach the last choice. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-xhdpi")
class PickSheetTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var picked: Any? = null
    private val actions = Proxy.newProxyInstance(PhoneActions::class.java.classLoader, arrayOf(PhoneActions::class.java)) { _, m, args ->
        if (m.name == "setCarLayout") picked = args[0]
        if (m.returnType == java.lang.Boolean.TYPE) false else null
    } as PhoneActions

    /** Lets a second and a half of animation play, in the page and in the sheet's own window. */
    private fun play() = repeat(15) {
        rule.mainClock.advanceTimeBy(100)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun choice(text: String) = rule.onNode(hasText(text) and hasAnyAncestor(hasTestTag("sheet")))

    @Test
    fun `swiping the car screen list reaches the last screen, and it can be picked`() {
        Prefs.setAutoUpdateCheck(ApplicationProvider.getApplicationContext(), false)
        rule.mainClock.autoAdvance = false // the live preview never settles
        rule.setContent { DriveTheme { PhoneApp(actions, startTab = 0) } }
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("Screen").performSemanticsAction(SemanticsActions.OnClick)
        play()

        val last = Prefs.Layout.byUse.last()
        choice(Prefs.Layout.byUse.first().title).assertIsDisplayed()
        choice(last.title).assertIsNotDisplayed()
        repeat(4) {
            rule.onNodeWithTag("sheet").performTouchInput { swipeUp() }
            play()
        }
        choice(last.title).assertIsDisplayed()

        val window = ShadowDialog.getLatestDialog().window!!
        System.getenv("SHOTS_DIR")?.let { dir ->
            val v = window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            File(dir, "sheet-car-screen.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        assertEquals("the phone's bars stay dark", 0, window.insetsController!!.systemBarsAppearance and light)

        choice(last.title).performClick()
        rule.mainClock.advanceTimeBy(300)
        assertEquals(last, picked)
    }
}
