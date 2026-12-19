package io.github.byjoelsamuel.drivesanity.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import io.github.byjoelsamuel.drivesanity.BuildConfig
import io.github.byjoelsamuel.drivesanity.CarHealth
import io.github.byjoelsamuel.drivesanity.CarReport
import io.github.byjoelsamuel.drivesanity.DriveEngine

/**
 * Android Auto's way in, as "DriveSanity + Maps". It registers as a weather app (the Clock screen's forecast), one of
 * the kinds Android Auto lets draw its own screen, and not as a navigation app, so Google Maps keeps its route
 * alongside; the cost is a list of screens beside the dashboard. [DriveFullCarAppService] is the full-screen entry.
 * Since it isn't on the Play Store, Android Auto only shows it if it was installed with the Play
 * mark (see the README), or with "Unknown sources" turned on in its developer settings.
 */
open class DriveCarAppService : CarAppService() {
    /** Whether the dashboard fills the display (a navigation app) or shares it with Google Maps. */
    protected open val full = false

    override fun createHostValidator(): HostValidator =
        if (BuildConfig.DEBUG) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator.Builder(applicationContext)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }

    override fun onCreateSession(sessionInfo: SessionInfo): Session = DriveSession(full)
}

/**
 * The "DriveSanity" entry: the dashboard over the whole display. It registers as a navigation app, which is the only
 * kind Android Auto gives the whole screen to. Android Auto runs one navigation app at a time, so opening this ends a
 * Google Maps route, and starting one in Maps takes the screen back. It never starts navigation itself and doesn't
 * answer "navigate to" requests, so those go to Google Maps.
 */
class DriveFullCarAppService : DriveCarAppService() {
    override val full = true
}

class DriveSession(private val full: Boolean = false) : Session() {
    override fun onCreateScreen(intent: Intent): Screen {
        CarHealth.sessionStarted(carContext)
        CarReport.startSession(
            carContext,
            if (full) "DriveSanity (full screen)" else "DriveSanity + Maps",
            runCatching { carContext.hostInfo?.packageName }.getOrNull(),
            runCatching { carContext.carAppApiLevel }.getOrNull(),
        )
        DriveEngine.hold(carContext, DriveEngine.CAR)
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                CarReport.endSession(carContext)
                DriveEngine.release(DriveEngine.CAR)
            }
        })
        return DashScreen(carContext, full)
    }
}
