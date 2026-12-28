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
import io.github.byjoelsamuel.drivesanity.Prefs

/**
 * Android Auto's way in: the dashboard over the whole display. It registers as a navigation app, which is the only
 * kind Android Auto gives the whole screen to. Android Auto runs one navigation app at a time, so opening this ends a
 * route in another one, and starting one there takes the screen back.
 *
 * Since it isn't on the Play Store, Android Auto only shows it if it was installed with the Play mark (see the
 * README), or with "Unknown sources" turned on in its developer settings. The class keeps its old name so that Android
 * Auto still knows it as the same app after an update.
 */
class DriveFullCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator =
        if (BuildConfig.DEBUG) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator.Builder(applicationContext)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }

    override fun onCreateSession(sessionInfo: SessionInfo): Session = DriveSession()
}

class DriveSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen {
        Prefs.firstOpen(carContext)
        CarHealth.sessionStarted(carContext)
        CarReport.startSession(
            carContext,
            "DriveSanity",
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
        return DashScreen(carContext)
    }
}
