package io.github.byjoelsamuel.drivesanity.media

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.byjoelsamuel.drivesanity.Prefs
import io.github.byjoelsamuel.drivesanity.nav.GoogleNav

/**
 * What the person switches on in Settings → Notification access. Android only lets an app read other apps' media
 * sessions if it is an enabled notification listener. It's also how the app knows where Google Maps is going: it looks
 * only at Google Maps' own navigation notification, and only while "Carry on Google Maps' route" is on. What it reads
 * stays in memory; other apps' notifications are never looked at.
 */
class MediaListener : NotificationListenerService() {
    override fun onListenerConnected() = look()

    override fun onListenerDisconnected() = GoogleNav.clear()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == GoogleNav.PKG) look()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.packageName == GoogleNav.PKG) look()
    }

    private fun look() {
        if (!Prefs.googleRoute(this)) return GoogleNav.clear()
        try {
            GoogleNav.refresh(activeNotifications)
        } catch (_: Exception) {
            GoogleNav.clear()
        }
    }
}
