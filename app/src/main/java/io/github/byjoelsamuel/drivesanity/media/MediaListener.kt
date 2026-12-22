package io.github.byjoelsamuel.drivesanity.media

import android.service.notification.NotificationListenerService

/**
 * What the person switches on in Settings → Notification access. Android only lets an app read other apps'
 * media sessions if it is an enabled notification listener, so this has to exist, but it does nothing itself:
 * no notification is read.
 */
class MediaListener : NotificationListenerService()
