package alie.utils

import android.app.AppOpsManager
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Helper class to check and request required permissions for the app
 */
object PermissionHelper {

    /**
     * Permission status
     */
    enum class PermissionStatus {
        GRANTED,        // Permission is granted
        DENIED,         // Permission is denied
        NOT_REQUESTED   // Permission hasn't been requested yet
    }

    /**
     * Required permission types
     */
    enum class RequiredPermission {
        PACKAGE_USAGE_STATS,  // For NetworkStatsManager
        VPN,                  // For VpnService
        NOTIFICATION          // For notifications (Android 13+)
    }

    /**
     * Check if PACKAGE_USAGE_STATS permission is granted
     */
    fun checkUsageStatsPermission(context: Context): PermissionStatus {
        return try {
            val appOpsManager = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            val mode = appOpsManager?.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                context.packageName
            )
            
            when (mode) {
                AppOpsManager.MODE_ALLOWED -> PermissionStatus.GRANTED
                AppOpsManager.MODE_DEFAULT -> PermissionStatus.NOT_REQUESTED
                else -> PermissionStatus.DENIED
            }
        } catch (e: Exception) {
            PermissionStatus.NOT_REQUESTED
        }
    }

    /**
     * Check if VPN permission is granted
     */
    fun checkVpnPermission(context: Context): PermissionStatus {
        val intent = VpnService.prepare(context)
        return if (intent == null) {
            PermissionStatus.GRANTED
        } else {
            PermissionStatus.NOT_REQUESTED
        }
    }

    /**
     * Check if notification permission is granted (Android 13+)
     */
    fun checkNotificationPermission(context: Context): PermissionStatus {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            
            if (granted) PermissionStatus.GRANTED else PermissionStatus.NOT_REQUESTED
        } else {
            PermissionStatus.GRANTED // Not required on older versions
        }
    }

    /**
     * Get intent to open Usage Stats settings
     */
    fun getUsageStatsSettingsIntent(): Intent {
        return Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
    }

    /**
     * Get intent to open VPN settings
     */
    fun getVpnSettingsIntent(context: Context): Intent? {
        return VpnService.prepare(context)
    }

    /**
     * Check all required permissions
     */
    fun checkAllPermissions(context: Context): Map<RequiredPermission, PermissionStatus> {
        return mapOf(
            RequiredPermission.PACKAGE_USAGE_STATS to checkUsageStatsPermission(context),
            RequiredPermission.VPN to checkVpnPermission(context),
            RequiredPermission.NOTIFICATION to checkNotificationPermission(context)
        )
    }

    /**
     * Get missing permissions
     */
    fun getMissingPermissions(context: Context): List<RequiredPermission> {
        val allPermissions = checkAllPermissions(context)
        return allPermissions.filter { it.value != PermissionStatus.GRANTED }.keys.toList()
    }

    /**
     * Check if all critical permissions are granted
     */
    fun hasAllCriticalPermissions(context: Context): Boolean {
        val missing = getMissingPermissions(context)
        // VPN is optional (can work without it), but USAGE_STATS is critical
        return !missing.contains(RequiredPermission.PACKAGE_USAGE_STATS)
    }

    /**
     * Get permission description for user
     */
    fun getPermissionDescription(permission: RequiredPermission): String {
        return when (permission) {
            RequiredPermission.PACKAGE_USAGE_STATS -> 
                "Diese Berechtigung ist erforderlich, um den Netzwerk-Traffic pro App zu überwachen."
            RequiredPermission.VPN -> 
                "Die VPN-Berechtigung ermöglicht eine detaillierte Paket-Analyse und App-Blockierung."
            RequiredPermission.NOTIFICATION -> 
                "Benachrichtigungen informieren Sie über wichtige Ereignisse und Traffic-Alerts."
        }
    }

    /**
     * Get permission title for user
     */
    fun getPermissionTitle(permission: RequiredPermission): String {
        return when (permission) {
            RequiredPermission.PACKAGE_USAGE_STATS -> "Nutzungsstatistiken"
            RequiredPermission.VPN -> "VPN-Zugriff"
            RequiredPermission.NOTIFICATION -> "Benachrichtigungen"
        }
    }
}

