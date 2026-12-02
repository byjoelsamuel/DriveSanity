package io.github.byjoelsamuel.drivesanity.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.byjoelsamuel.drivesanity.install.PlayInstaller.State

/**
 * Shown on Home when this copy of the app was installed without the Google Play mark. The phone app
 * works fine, but Android Auto quietly refuses to list it, which looks like "the app doesn't work in the car".
 * One tap installs the app again with the mark, once Shizuku is running. Nothing is shown when the mark is
 * there, or when it can't be told.
 */
@Composable
fun CarInstallBanner(playMark: Boolean?, shizuku: State, onEnable: () -> Unit, onSteps: () -> Unit) {
    if (playMark != false) return
    val ready = shizuku == State.READY || shizuku == State.NEEDS_PERMISSION
    InfoCard(title = "Android Auto can't see DriveSanity") {
        Text(
            "This copy was installed without the Google Play mark, so the car won't list it. The phone app works as normal. " +
                if (ready) {
                    "Tap Enable and DriveSanity installs itself again with the mark. Your settings stay."
                } else {
                    "Shizuku, a helper app you start once, lets DriveSanity fix that itself. The steps show how."
                },
            style = MaterialTheme.typography.bodyMedium,
            color = Ui.fg,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ready) {
                PrimaryButton("Enable for Android Auto", onEnable)
                TintButton("Show the Steps", onSteps)
            } else {
                PrimaryButton("Show the Steps", onSteps)
            }
        }
    }
}
