package io.github.byjoelsamuel.drivesanity

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.edit
import io.github.byjoelsamuel.drivesanity.obd.Dtc

/**
 * Phone notifications about the car's health: a fault code the app hasn't seen before, a battery or fuel trim reading
 * that needs attention, and a service coming due. Each is sent once, not every drive.
 */
object HealthAlerts {
    private const val CHANNEL = "car_health"
    private const val FILE = "health_alerts"

    /** What was sent, for tests and the car report. */
    val sent = java.util.concurrent.CopyOnWriteArrayList<String>()

    fun newCodes(ctx: Context, codes: List<String>) {
        for (code in codes) post(ctx, "code_$code", "New fault code $code", "${Dtc.describe(code)}. The app only reads codes; it never clears them. Settings → Fault codes has the details.")
    }

    /** After each drive: anything in the battery or fuel trim that's worth acting on. */
    fun drive(ctx: Context, d: DriveHealth) {
        val bad = listOfNotNull(
            d.restingV?.let { HealthRules.resting(it) }?.takeIf { it.health == Health.BAD }?.let { "Battery parked at %.1f V. ".format(d.restingV) + it.text },
            d.crankV?.let { HealthRules.crank(it) }?.takeIf { it.health == Health.BAD }?.let { "Battery dipped to %.1f V starting. ".format(d.crankV) + it.text },
            d.chargingV?.let { HealthRules.charging(it) }?.takeIf { it.health == Health.BAD }?.let { "%.1f V while driving. ".format(d.chargingV) + it.text },
        )
        if (bad.isNotEmpty()) post(ctx, "battery_${d.atMs}", "Battery: worth a look", bad.joinToString(" "), once = false)
        d.trimPct?.let { HealthRules.trim(it) }?.takeIf { it.health == Health.BAD }?.let {
            post(ctx, "trim_${d.atMs}", "Fuel trim: worth a look", it.text, once = false)
        }
    }

    /** A service due soon or overdue; sent once for each time it's done. */
    fun maintenance(ctx: Context, units: Units, now: Long = System.currentTimeMillis()) {
        for (item in Maintenance.Item.entries) {
            val s = Maintenance.status(ctx, item, now) ?: continue
            if (s.health == Health.GOOD) continue
            val (_, doneAt) = Maintenance.lastDone(ctx, item)
            post(ctx, "service_${item.name}_${doneAt}_${s.health}", item.title, Maintenance.describe(s, units) + ".")
        }
    }

    private fun post(ctx: Context, key: String, title: String, text: String, once: Boolean = true) {
        val p = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (once && p.getBoolean(key, false)) return
        p.edit { putBoolean(key, true) }
        sent += "$title: $text"
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        runCatching {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Car health", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val n = Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_drive)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            nm.notify(key.hashCode(), n)
        }
    }
}
