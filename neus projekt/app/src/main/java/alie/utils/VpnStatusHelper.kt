package alie.utils

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import alie.services.TrafficMonitorVpnService

/**
 * Helper class to check VPN service status
 */
object VpnStatusHelper {

    /**
     * Check if the VPN service is currently running
     */
    fun isVpnServiceRunning(context: Context): Boolean {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return false

        // Get all running services
        val runningServices = activityManager.getRunningServices(Integer.MAX_VALUE)

        // Check if our VPN service is running
        return runningServices.any { serviceInfo ->
            serviceInfo.service.className == TrafficMonitorVpnService::class.java.name
        }
    }

    /**
     * Check if a VPN connection is active (any VPN, not just ours)
     * This checks the system-level VPN status
     */
    fun isVpnConnectionActive(context: Context): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false

        // Check if VPN is active (requires API 23+)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = connectivityManager.activeNetwork ?: return false
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
            // TRANSPORT_VPN is available from API 23 (M)
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        } else {
            // Fallback for older Android versions (API < 23)
            // We can't reliably check VPN status on older versions
            // Return false and rely on service status check instead
            false
        }
    }

    /**
     * Check if our specific VPN service is running and has an active interface
     * This is the most reliable check for our app's VPN status
     */
    fun isOurVpnActive(context: Context): Boolean {
        // First check if service is running
        if (!isVpnServiceRunning(context)) {
            return false
        }

        // Then check if VPN connection is active
        // Note: This might return true for other VPNs too, but combined with service check
        // it's a good indicator
        return isVpnConnectionActive(context)
    }

    /**
     * Get VPN status as a string for debugging
     */
    fun getVpnStatusString(context: Context): String {
        val serviceRunning = isVpnServiceRunning(context)
        val vpnActive = isVpnConnectionActive(context)
        return "Service Running: $serviceRunning, VPN Active: $vpnActive"
    }
}

