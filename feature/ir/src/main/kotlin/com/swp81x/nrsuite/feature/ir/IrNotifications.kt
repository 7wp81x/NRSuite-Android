package com.swp81x.nrsuite.feature.ir

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * IR-specific notification helpers owned by :feature:ir.
 *
 * Channel identifiers match the app's shared channel setup; [ensureChannels]
 * only creates them as a fallback when the feature service starts before app
 * notification initialization.
 */
object IrNotifications {
    const val CHANNEL_OPERATIONS = "nrsuite_operations"
    const val CHANNEL_DOWNLOADS = "nrsuite_downloads"

    private const val IR_DATABASE_NOTIFICATION_ID = 3001
    private const val IR_SEARCH_NOTIFICATION_ID = 3002

    fun irDatabaseNotificationId(): Int = IR_DATABASE_NOTIFICATION_ID

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_DOWNLOADS) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_DOWNLOADS,
                    "NRSuite downloads",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Background database and update downloads."
                    setShowBadge(false)
                },
            )
        }
        if (manager.getNotificationChannel(CHANNEL_OPERATIONS) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_OPERATIONS,
                    "NRSuite operations",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Keeps long-running NRSuite radio and USB operations alive."
                    setShowBadge(false)
                },
            )
        }
    }

    fun buildIrDatabaseNotification(
        context: Context,
        title: String,
        text: String,
        progressPercent: Int? = null,
        indeterminate: Boolean = false,
        ongoing: Boolean = true,
    ): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_stat_ir)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        appLaunchIntent(context)?.let { builder.setContentIntent(it) }
        if (ongoing) {
            if (progressPercent == null) {
                builder.setProgress(0, 0, indeterminate)
            } else {
                builder.setProgress(100, progressPercent.coerceIn(0, 100), false)
            }
        }
        return builder.build()
    }

    @SuppressLint("MissingPermission")
    fun notifyDatabaseProgress(
        context: Context,
        title: String,
        text: String,
        progressPercent: Int? = null,
        indeterminate: Boolean = false,
    ) {
        if (!notificationsAllowed(context)) return
        NotificationManagerCompat.from(context).notify(
            IR_DATABASE_NOTIFICATION_ID,
            buildIrDatabaseNotification(
                context = context,
                title = title,
                text = text,
                progressPercent = progressPercent,
                indeterminate = indeterminate,
                ongoing = true,
            ),
        )
    }

    @SuppressLint("MissingPermission")
    fun notifySearchProgress(
        context: Context,
        title: String,
        text: String,
        progressPercent: Int?,
    ) {
        if (!notificationsAllowed(context)) return
        val builder = NotificationCompat.Builder(context, CHANNEL_OPERATIONS)
            .setSmallIcon(R.drawable.ic_stat_ir)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        appLaunchIntent(context)?.let { builder.setContentIntent(it) }
        if (progressPercent == null) {
            builder.setProgress(0, 0, true)
        } else {
            builder.setProgress(100, progressPercent.coerceIn(0, 100), false)
        }
        NotificationManagerCompat.from(context).notify(
            IR_SEARCH_NOTIFICATION_ID,
            builder.build(),
        )
    }

    @SuppressLint("MissingPermission")
    fun notifySearchResult(context: Context, title: String, text: String) {
        if (!notificationsAllowed(context)) return
        val builder = NotificationCompat.Builder(context, CHANNEL_OPERATIONS)
            .setSmallIcon(R.drawable.ic_stat_ir)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(false)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        appLaunchIntent(context)?.let { builder.setContentIntent(it) }
        NotificationManagerCompat.from(context).notify(
            IR_SEARCH_NOTIFICATION_ID,
            builder.build(),
        )
    }

    private fun notificationsAllowed(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun appLaunchIntent(context: Context): PendingIntent? {
        val launchIntent = context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?.apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            ?: return null
        return PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
