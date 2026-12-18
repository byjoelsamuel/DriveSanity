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
import io.github.byjoelsamuel.drivesanity.DriveEngine

/**
 * Android Auto's way in. The app registers as a weather app (the Clock screen's forecast), one of the kinds
 * Android Auto lets draw its own screen, and not as a navigation app. Android Auto runs one navigation app at
 * a time, so as a navigation app, opening DriveSanity ended Google Maps' route. It doesn't answer
 * "navigate to" requests either, so those always go to Google Maps.
 * Since it isn't on the Play Store, Android Auto only shows it if it was installed with the Play
 * mark (see the README), or with "Unknown sources" turned on in its developer settings.
 */
class DriveCarAppService : CarAppService() {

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
        CarHealth.sessionStarted(carContext)
        DriveEngine.hold(carContext, DriveEngine.CAR)
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) = DriveEngine.release(DriveEngine.CAR)
        })
        return DashScreen(carContext)
    }
}
