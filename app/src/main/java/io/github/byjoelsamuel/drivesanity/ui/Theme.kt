package io.github.byjoelsamuel.drivesanity.ui

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.byjoelsamuel.drivesanity.AppColour
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.R

/**
 * The phone app's colours: the same quiet palette as the dashboard. The second half names them by job, the way
 * Apple's interface guidelines do, so a screen says "secondary label" instead of picking a grey by eye.
 */
object Ui {
    val bg = Color(0xFF121416)
    val card = Color(0xFF1A1D20)
    val raised = Color(0xFF23272B)
    val fg = Color(0xFFE8E6E1)
    val dim = Color(0xFF8A8E94)
    val line = Color(0xFF2B2F33)

    /** The app's own colour: quiet blue unless another is picked in Settings → Colours. */
    val accent: Color get() = AppTint.color
    val good = Color(0xFF8FAE8B)
    val sand = Color(0xFFD4B577)
    val clay = Color(0xFFD08B63)
    val red = Color(0xFFC9605A)

    /** Main text. */
    val label = fg

    /** Supporting text: subtitles, units, footers. */
    val secondaryLabel = dim

    /** The quietest text and the chevrons on list rows. */
    val tertiaryLabel = Color(0xFF5C6066)

    /** The hairline between rows. */
    val separator = line

    /** Behind everything. */
    val groupedBackground = bg

    /** A group of rows, or a card. */
    val groupedCell = card

    /** Fills inside a cell: the track of a segmented control, a progress bar. */
    val fill = raised

    /** The selected segment of a segmented control. */
    val fillSelected = Color(0xFF3A3F45)

    /** The one colour for everything you can press. */
    val tint: Color get() = accent

    /** Deleting, resetting and other things that can't be undone. */
    val destructive = red
}

/** The colour [Ui.accent] stands for. It's Compose state, so every screen repaints the moment it changes. */
object AppTint {
    var color by mutableStateOf(Color(AppColour.QUIET_BLUE))
        private set

    /** Reads the saved choice again; call after changing it, or the car's light colour it may follow. */
    fun refresh(ctx: Context) {
        val light = Prefs.carTheme(ctx).lightWith(Prefs.ownLight(ctx))
        color = Color(Prefs.appColour(ctx).resolve(light, Prefs.ownAppColour(ctx)))
    }
}

/** Spacing in steps of 4, as in Apple's layout grid. Screen edges use [margin]. */
object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val margin = 16.dp
}

/** One corner radius per kind of shape, so cards, groups and controls nest neatly inside each other. */
object Radius {
    val group = 14.dp
    val control = 10.dp
    val tile = 7.dp
}

val ChakraPetch = FontFamily(
    Font(R.font.chakra_petch_medium, FontWeight.Normal),
    Font(R.font.chakra_petch_medium, FontWeight.Medium),
    Font(R.font.chakra_petch_semibold, FontWeight.SemiBold),
    Font(R.font.chakra_petch_semibold, FontWeight.Bold),
)

/**
 * Apple's text styles (Large Title down to Caption 2), sized for Chakra Petch, a squared face that runs wider than SF Pro, so each is a
 * point or so smaller than Apple's. No extra letter-spacing: Material adds it, and it made the face look loose.
 */
object Type {
    private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, tracking: Double = 0.0) =
        TextStyle(fontFamily = ChakraPetch, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = tracking.sp)

    val largeTitle = style(32, 40, FontWeight.SemiBold, -0.4)
    val title1 = style(26, 32, FontWeight.SemiBold, -0.2)
    val title2 = style(21, 27, FontWeight.SemiBold)
    val title3 = style(18, 24, FontWeight.SemiBold)
    val headline = style(16, 22, FontWeight.SemiBold)
    val body = style(16, 22)
    val callout = style(15, 21)
    val subheadline = style(14, 19)
    val footnote = style(13, 18)
    val caption1 = style(12, 16)
    val caption2 = style(11, 13)
}

@Composable
fun DriveTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Ui.tint,
            onPrimary = Ui.bg,
            secondary = Ui.good,
            background = Ui.bg,
            onBackground = Ui.fg,
            surface = Ui.bg,
            onSurface = Ui.fg,
            surfaceVariant = Ui.card,
            onSurfaceVariant = Ui.dim,
            surfaceContainer = Ui.card,
            surfaceContainerHigh = Ui.raised,
            surfaceContainerHighest = Ui.raised,
            secondaryContainer = Ui.raised,
            onSecondaryContainer = Ui.fg,
            outline = Ui.line,
            outlineVariant = Ui.line,
            error = Ui.red,
        ),
        // Material's slots mapped onto Apple's styles, so older screens follow the same ramp.
        typography = Typography(
            displayLarge = Type.largeTitle.copy(fontSize = 48.sp, lineHeight = 54.sp),
            displayMedium = Type.largeTitle.copy(fontSize = 40.sp, lineHeight = 46.sp),
            displaySmall = Type.largeTitle,
            headlineLarge = Type.largeTitle,
            headlineMedium = Type.title1,
            headlineSmall = Type.title2,
            titleLarge = Type.title2,
            titleMedium = Type.headline,
            titleSmall = Type.subheadline.copy(fontWeight = FontWeight.SemiBold),
            bodyLarge = Type.body,
            bodyMedium = Type.subheadline,
            bodySmall = Type.footnote,
            labelLarge = Type.callout.copy(fontWeight = FontWeight.SemiBold),
            labelMedium = Type.caption1,
            labelSmall = Type.caption2,
        ),
        content = content,
    )
}
