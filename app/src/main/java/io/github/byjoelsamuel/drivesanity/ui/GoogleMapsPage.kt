package io.github.byjoelsamuel.drivesanity.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.media.MediaWatcher
import io.github.byjoelsamuel.drivesanity.nav.GoogleNav

/** Settings → Extras → Google Maps, also opened from the map page: whether to carry on its route, what it says now, and the way that always works. */
@Composable
fun GoogleMapsPage() {
    Live.beat() // what Google Maps says changes as it drives
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Prefs.googleRoute(ctx)) }
    val access = MediaWatcher.hasAccess(ctx)
    SettingsGroup(
        footer = "Reads Google Maps' own navigation notification, and no other app's. It stays in the phone's memory; only the name of the place is looked up on OpenStreetMap, to find where it is.",
    ) {
        SwitchRow("Carry on Google Maps' route", "When you open DriveSanity while Google Maps is navigating", on) {
            on = it
            Prefs.setGoogleRoute(ctx, it)
            GoogleNav.enabled = it
            if (!it) GoogleNav.clear()
        }
    }
    if (on) {
        SettingsGroup("Now") {
            GroupBody {
                val last = GoogleNav.last
                Text(
                    when {
                        !access -> "Needs notification access, the same one the Music screen uses."
                        last == null -> "Google Maps isn't navigating."
                        last.destination == null -> "Google Maps is navigating, but its notification doesn't say where to. Share the place instead."
                        else -> "Google Maps is going to ${last.destination}."
                    },
                    style = Type.body,
                    color = if (access) Ui.label else Ui.sand,
                )
                if (!access) {
                    Spacer(Modifier.height(Space.m))
                    PrimaryButton("Allow Notification Access", {
                        runCatching { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    })
                }
            }
        }
    }
    SettingsGroup("Share a place") {
        GroupBody {
            Text(
                "In Google Maps, open the place or the directions, tap Share and pick DriveSanity. The link has the exact spot in it, so this works even when the notification doesn't say where you're going.",
                style = Type.subheadline,
                color = Ui.secondaryLabel,
            )
        }
    }
    SettingsGroup("In the car") {
        GroupBody {
            Text(
                "Android Auto runs one navigation app at a time, so opening DriveSanity there ends Google Maps' route. DriveSanity then makes its own route to the same place. The roads can differ, and it doesn't know about traffic.",
                style = Type.subheadline,
                color = Ui.secondaryLabel,
            )
        }
    }
}
