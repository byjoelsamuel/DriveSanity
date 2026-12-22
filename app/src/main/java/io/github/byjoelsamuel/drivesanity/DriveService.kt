package io.github.byjoelsamuel.drivesanity

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat

/**
 * A foreground service with nothing in it but a notification. It tells Android the app is
 * still in use, so GPS keeps coming while you switch to another app on the phone. The work
 * itself happens in [DriveEngine].
 */
class DriveService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "While driving", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_drive)
            .setContentTitle("DriveSanity is reading speed and g-force")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        try {
            ServiceCompat.startForeground(this, 1, notification, type)
        } catch (_: RuntimeException) { // the app went to the background, or lost the location permission, meanwhile
            stopSelf()
        }
        starting = false
        if (stopWhenUp) stopSelf()
        stopWhenUp = false
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL = "drive"

        /** Asked for with startForegroundService and not up yet. Stopping it in that state would crash the app. */
        private var starting = false
        private var stopWhenUp = false

        /**
         * While the app is on screen an ordinary start is allowed, and it has no deadline. startForegroundService does:
         * Android closes the app if the service isn't up within seconds, which a slow phone drawing its first screen
         * can miss. So that's only for when the ordinary start is refused, such as when the car opens the app.
         */
        fun start(ctx: Context): Boolean {
            stopWhenUp = false
            val intent = Intent(ctx, DriveService::class.java)
            return try {
                ctx.startService(intent) != null
            } catch (_: IllegalStateException) {
                try {
                    ctx.startForegroundService(intent)
                    starting = true
                    true
                } catch (_: Exception) { // not allowed from the background; GPS still works while on screen
                    false
                }
            } catch (_: SecurityException) {
                false
            }
        }

        fun stop(ctx: Context) {
            if (starting) stopWhenUp = true else ctx.stopService(Intent(ctx, DriveService::class.java))
        }
    }
}
