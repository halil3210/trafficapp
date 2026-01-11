package alie.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import alie.MainActivity
import alie.R
import alie.data.preferences.AppPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Helper class for managing notifications
 */
object NotificationHelper {

    // Notification Channels
    private const val CHANNEL_VPN = "traffic_monitor_vpn"
    private const val CHANNEL_BLOCKED_APPS = "traffic_monitor_blocked"
    private const val CHANNEL_TRAFFIC_WARNINGS = "traffic_monitor_warnings"
    private const val CHANNEL_STATUS = "traffic_monitor_status"

    // Notification IDs
    private const val NOTIFICATION_ID_VPN = 1
    private const val NOTIFICATION_ID_BLOCKED_APP = 100
    private const val NOTIFICATION_ID_TRAFFIC_WARNING = 200
    private const val NOTIFICATION_ID_STATUS = 300

    // Request codes for PendingIntents
    private const val REQUEST_CODE_VPN = 1
    private const val REQUEST_CODE_BLOCKED_APP = 100
    private const val REQUEST_CODE_TRAFFIC_WARNING = 200
    private const val REQUEST_CODE_STATUS = 300

    /**
     * Initialize all notification channels
     */
    fun initializeChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Monitoring Channel
            val vpnChannel = NotificationChannel(
                CHANNEL_VPN,
                "Traffic Monitoring",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Traffic monitoring service status"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(vpnChannel)

            // Blocked Apps Channel
            val blockedChannel = NotificationChannel(
                CHANNEL_BLOCKED_APPS,
                "Blockierte Apps",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Benachrichtigungen wenn Apps blockiert werden"
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(blockedChannel)

            // Traffic Warnings Channel
            val warningChannel = NotificationChannel(
                CHANNEL_TRAFFIC_WARNINGS,
                "Traffic-Warnungen",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Warnungen bei hohem Traffic oder ungewöhnlichem Verhalten"
                enableVibration(true)
                enableLights(true)
            }
            notificationManager.createNotificationChannel(warningChannel)

            // Status Channel
            val statusChannel = NotificationChannel(
                CHANNEL_STATUS,
                "Status-Updates",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Allgemeine Status-Updates und Informationen"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(statusChannel)
        }
    }

    /**
     * Show notification for blocked app
     */
    suspend fun showBlockedAppNotification(
        context: Context,
        packageName: String,
        appName: String,
        reason: String? = null
    ) {
        // Check if notifications are enabled and blocked app notifications are enabled
        val preferences = AppPreferences(context)
        val notificationsEnabled = preferences.notificationEnabled.first()
        val notifyBlockedApps = preferences.notifyBlockedApps.first()

        if (!notificationsEnabled || !notifyBlockedApps) {
            return
        }
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("navigate_to", "blocking")
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_BLOCKED_APP + packageName.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_BLOCKED_APPS)
            .setContentTitle("App blockiert: $appName")
            .setContentText(reason ?: "App wurde blockiert")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        notificationManager.notify(NOTIFICATION_ID_BLOCKED_APP + packageName.hashCode(), notification)
    }

    /**
     * Show traffic warning notification
     */
    suspend fun showTrafficWarningNotification(
        context: Context,
        packageName: String,
        appName: String,
        trafficBytes: Long,
        threshold: Long
    ) {
        // Check if notifications are enabled and traffic warnings are enabled
        val preferences = AppPreferences(context)
        val notificationsEnabled = preferences.notificationEnabled.first()
        val notifyTrafficWarnings = preferences.notifyTrafficWarnings.first()

        if (!notificationsEnabled || !notifyTrafficWarnings) {
            return
        }
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("navigate_to", "app_detail")
            putExtra("packageName", packageName)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_TRAFFIC_WARNING + packageName.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val trafficFormatted = formatBytes(trafficBytes)
        val thresholdFormatted = formatBytes(threshold)

        val notification = NotificationCompat.Builder(context, CHANNEL_TRAFFIC_WARNINGS)
            .setContentTitle("Hoher Traffic: $appName")
            .setContentText("$trafficFormatted überschreitet Schwellwert von $thresholdFormatted")
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("Die App $appName hat $trafficFormatted verbraucht, was den Schwellwert von $thresholdFormatted überschreitet."))
            .build()

        notificationManager.notify(NOTIFICATION_ID_TRAFFIC_WARNING + packageName.hashCode(), notification)
    }

    /**
     * Show status update notification
     */
    fun showStatusNotification(
        context: Context,
        title: String,
        message: String,
        isOngoing: Boolean = false
    ) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_STATUS,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setContentTitle(title)
            .setContentText(message)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(pendingIntent)
            .setOngoing(isOngoing)
            .setAutoCancel(!isOngoing)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        notificationManager.notify(NOTIFICATION_ID_STATUS, notification)
    }

    /**
     * Show monitoring service notification (foreground service)
     */
    fun showMonitoringServiceNotification(
        context: Context,
        isRunning: Boolean,
        blockedPackets: Int = 0,
        monitoredApps: Int = 0
    ): android.app.Notification {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_VPN,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (isRunning) {
            when {
                monitoredApps > 0 -> "$monitoredApps Apps werden überwacht"
                else -> "Monitoring aktiv..."
            }
        } else {
            "Monitoring Service gestoppt"
        }

        return NotificationCompat.Builder(context, CHANNEL_VPN)
            .setContentTitle("Traffic Monitor")
            .setContentText(contentText)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(pendingIntent)
            .setOngoing(isRunning)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    /**
     * Cancel notification by ID
     */
    fun cancelNotification(context: Context, notificationId: Int) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(notificationId)
    }

    /**
     * Cancel all notifications
     */
    fun cancelAllNotifications(context: Context) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancelAll()
    }

    /**
     * Cancel blocked app notification
     */
    fun cancelBlockedAppNotification(context: Context, packageName: String) {
        cancelNotification(context, NOTIFICATION_ID_BLOCKED_APP + packageName.hashCode())
    }

    /**
     * Cancel traffic warning notification
     */
    fun cancelTrafficWarningNotification(context: Context, packageName: String) {
        cancelNotification(context, NOTIFICATION_ID_TRAFFIC_WARNING + packageName.hashCode())
    }

    /**
     * Format bytes to human-readable string
     */
    private fun formatBytes(bytes: Long): String {
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unitIndex = 0

        while (value >= 1024 && unitIndex < units.size - 1) {
            value /= 1024
            unitIndex++
        }

        return String.format("%.2f %s", value, units[unitIndex])
    }
}

