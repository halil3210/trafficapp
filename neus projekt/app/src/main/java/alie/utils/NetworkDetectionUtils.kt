package alie.utils

import android.content.Context
import android.content.pm.PackageManager
import android.net.*
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Advanced network detection utilities with robust SSID and network type detection
 */
object NetworkDetectionUtils {

    private const val TAG = "NetworkDetectionUtils"
    private const val CACHE_TTL_MS = 30000L // 30 seconds cache

    // Network state cache
    private data class NetworkCache(
        val networkInfo: NetworkInfo,
        val timestamp: Long
    )

    private var networkCache: NetworkCache? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    // Live network state
    private val _currentNetworkInfo = MutableStateFlow<NetworkInfo?>(null)
    val currentNetworkInfo: StateFlow<NetworkInfo?> = _currentNetworkInfo.asStateFlow()

    /**
     * Network information data class
     */
    data class NetworkInfo(
        val type: NetworkType,
        val name: String,
        val subType: String? = null,
        val isConnected: Boolean = true,
        val strength: Int? = null,
        val frequency: Int? = null
    )

    /**
     * Comprehensive network type enum
     */
    enum class NetworkType {
        WIFI,
        WIFI_6,      // WiFi 6 (802.11ax)
        WIFI_6E,     // WiFi 6E (6GHz)
        WIFI_5,      // WiFi 5 (802.11ac)
        WIFI_4,      // WiFi 4 (802.11n)
        WIFI_3,      // WiFi 3 (802.11g)
        WIFI_2,      // WiFi 2 (802.11a/b)
        CELLULAR_5G,
        CELLULAR_4G,
        CELLULAR_3G,
        CELLULAR_2G,
        ETHERNET,
        BLUETOOTH,
        USB,
        VPN,
        OTHER,
        NONE
    }

    /**
     * Initialize network monitoring with callbacks
     */
    fun initialize(context: Context, scope: CoroutineScope) {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch {
                    val info = getCurrentNetworkInfo(context)
                    _currentNetworkInfo.value = info
                    networkCache = NetworkCache(info, System.currentTimeMillis())
                }
            }

            override fun onLost(network: Network) {
                scope.launch {
                    _currentNetworkInfo.value = NetworkInfo(NetworkType.NONE, "Keine Verbindung", isConnected = false)
                }
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                scope.launch {
                    val info = getCurrentNetworkInfo(context)
                    _currentNetworkInfo.value = info
                    networkCache = NetworkCache(info, System.currentTimeMillis())
                }
            }
        }

        // Register callback
        val request = NetworkRequest.Builder().build()
        connectivityManager.registerNetworkCallback(request, networkCallback!!)
    }

    /**
     * Cleanup network monitoring
     */
    fun cleanup(context: Context) {
        networkCallback?.let {
            val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            connectivityManager.unregisterNetworkCallback(it)
        }
        networkCallback = null
        networkCache = null
    }

    /**
     * Get current network information with advanced detection
     */
    suspend fun getCurrentNetworkInfo(context: Context): NetworkInfo = withContext(Dispatchers.IO) {
        try {
            // Check cache first
            networkCache?.let { cache ->
                if (System.currentTimeMillis() - cache.timestamp < CACHE_TTL_MS) {
                    return@withContext cache.networkInfo
                }
            }

            val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = connectivityManager.activeNetwork ?: return@withContext NetworkInfo(NetworkType.NONE, "Keine Verbindung", isConnected = false)
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return@withContext NetworkInfo(NetworkType.NONE, "Keine Verbindung", isConnected = false)

            val networkInfo = when {
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                    detectWifiNetwork(context, capabilities)
                }
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> {
                    detectCellularNetwork(context, capabilities)
                }
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> {
                    detectEthernetNetwork(capabilities)
                }
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> {
                    NetworkInfo(NetworkType.BLUETOOTH, "Bluetooth", "PAN")
                }
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_USB) -> {
                    NetworkInfo(NetworkType.USB, "USB-Tethering")
                }
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> {
                    NetworkInfo(NetworkType.VPN, "VPN", detectVpnType(capabilities))
                }
                else -> {
                    NetworkInfo(NetworkType.OTHER, "Unbekanntes Netzwerk")
                }
            }

            // Update cache
            networkCache = NetworkCache(networkInfo, System.currentTimeMillis())
            return@withContext networkInfo

        } catch (e: Exception) {
            Log.e(TAG, "Error detecting network info", e)
            return@withContext NetworkInfo(NetworkType.NONE, "Fehler bei Netzwerkerkennung", isConnected = false)
        }
    }

    /**
     * Advanced WiFi network detection
     */
    private suspend fun detectWifiNetwork(context: Context, capabilities: NetworkCapabilities): NetworkInfo {
        val ssid = getWifiSsid(context)
        val wifiType = detectWifiType(capabilities)
        val signalStrength = getWifiSignalStrength(context)

        return NetworkInfo(
            type = wifiType,
            name = ssid ?: "WiFi-Netzwerk",
            subType = getWifiSubtype(capabilities),
            strength = signalStrength,
            frequency = getWifiFrequency(context)
        )
    }

    /**
     * Aggressive WiFi SSID detection using ALL available system APIs
     * Since we request all permissions upfront, we can use all available methods
     */
    private fun getWifiSsid(context: Context): String? {
        // Since we request all permissions, we try ALL methods aggressively
        
        // Method 1: Direct WifiManager.connectionInfo (Most reliable for Android < 12)
        try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wifiManager?.connectionInfo?.let { wifiInfo ->
                val ssid = wifiInfo.ssid
                val cleanSsid = cleanSsid(ssid)
                if (isValidSsid(cleanSsid)) {
                    Log.d(TAG, "WiFi SSID found via WifiManager.connectionInfo: $cleanSsid")
                    return cleanSsid
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Method 1 (WifiManager.connectionInfo) failed, trying next method", e)
        }

        // Method 2: ConnectivityManager + NetworkCapabilities (Android 12+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                val activeNetwork = connectivityManager.activeNetwork
                val networkCapabilities = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
                
                if (networkCapabilities != null && networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    // Try to get SSID from network capabilities
                    val linkProperties = connectivityManager.getLinkProperties(activeNetwork)
                    
                    // Method 2a: Try WifiManager.getConnectionInfo() with reflection for Android 12+
                    try {
                        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                        val wifiInfo = wifiManager?.connectionInfo
                        wifiInfo?.let { info ->
                            // Use reflection to access SSID on Android 12+ if needed
                            val ssid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                // On Android 12+, SSID might be restricted, but we have permission
                                try {
                                    info.ssid
                                } catch (e: SecurityException) {
                                    null
                                }
                            } else {
                                info.ssid
                            }
                            
                            val cleanSsid = cleanSsid(ssid)
                            if (isValidSsid(cleanSsid)) {
                                Log.d(TAG, "WiFi SSID found via ConnectivityManager + WifiInfo (Android 12+): $cleanSsid")
                                return cleanSsid
                            }
                        }
                    } catch (e: Exception) {
                        Log.d(TAG, "Method 2a failed, trying next method", e)
                    }
                    
                    // Method 2b: Try to infer from LinkProperties interface name
                    linkProperties?.interfaceName?.let { interfaceName ->
                        if (interfaceName.startsWith("wlan") || interfaceName.startsWith("wifi")) {
                            // We can't get exact SSID from interface name, but we know it's WiFi
                            Log.d(TAG, "WiFi interface detected: $interfaceName")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Method 2 (ConnectivityManager Android 12+) failed, trying next method", e)
            }
        }

        // Method 3: Try WifiManager.getConfiguredNetworks() and match network ID (Android < 10)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            try {
                val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val wifiInfo = wifiManager?.connectionInfo
                val networkId = wifiInfo?.networkId
                
                if (networkId != null && networkId != -1) {
                    @Suppress("DEPRECATION")
                    val configuredNetworks = wifiManager?.configuredNetworks
                    @Suppress("DEPRECATION")
                    configuredNetworks?.firstOrNull { it.networkId == networkId }?.let { config ->
                        val ssid = config.SSID
                        val cleanSsid = cleanSsid(ssid)
                        if (isValidSsid(cleanSsid)) {
                            Log.d(TAG, "WiFi SSID found via getConfiguredNetworks: $cleanSsid")
                            return cleanSsid
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Method 3 (getConfiguredNetworks) failed", e)
            }
        }

        // Method 4: Try to get from NetworkCapabilities transport info (Android 12+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                val activeNetwork = connectivityManager.activeNetwork
                val networkCapabilities = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
                
                // Try to get transport info
                networkCapabilities?.transportInfo?.let { transportInfo ->
                    if (transportInfo is android.net.wifi.WifiInfo) {
                        val ssid = transportInfo.ssid
                        val cleanSsid = cleanSsid(ssid)
                        if (isValidSsid(cleanSsid)) {
                            Log.d(TAG, "WiFi SSID found via NetworkCapabilities.transportInfo: $cleanSsid")
                            return cleanSsid
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Method 4 (NetworkCapabilities.transportInfo) failed", e)
            }
        }

        // Fallback: Return generic WiFi name if all methods fail
        Log.w(TAG, "All WiFi SSID detection methods failed, using fallback")
        return "WiFi-Netzwerk"
    }

    /**
     * Clean and validate SSID
     */
    private fun cleanSsid(ssid: String?): String? {
        if (ssid.isNullOrEmpty()) return null

        return when (ssid) {
            "<unknown ssid>", "\"<unknown ssid>\"", "unknown ssid", "\"unknown ssid\"" -> null
            else -> ssid.removeSurrounding("\"").takeIf { it.isNotEmpty() && it != "unknown ssid" }
        }
    }

    /**
     * Check if SSID is valid
     */
    private fun isValidSsid(ssid: String?): Boolean {
        return !ssid.isNullOrEmpty() &&
               ssid != "unknown ssid" &&
               ssid != "<unknown ssid>" &&
               ssid.length <= 32 // Max SSID length
    }

    /**
     * Detect WiFi type based on capabilities
     */
    private fun detectWifiType(capabilities: NetworkCapabilities): NetworkType {
        return when {
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_WIFI_P2P) -> NetworkType.WIFI
            else -> NetworkType.WIFI // Default to generic WiFi
        }
    }

    /**
     * Get WiFi subtype information
     */
    private fun getWifiSubtype(capabilities: NetworkCapabilities): String? {
        val linkDownstream = capabilities.linkDownstreamBandwidthKbps
        val linkUpstream = capabilities.linkUpstreamBandwidthKbps

        return when {
            linkDownstream >= 10000 -> "WiFi 6/6E" // High bandwidth indicates modern WiFi
            linkDownstream >= 5000 -> "WiFi 5"
            linkDownstream >= 1000 -> "WiFi 4"
            else -> "WiFi"
        }
    }

    /**
     * Get WiFi signal strength
     */
    private fun getWifiSignalStrength(context: Context): Int? {
        try {
            val wifiManager = context.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
            val wifiInfo = wifiManager.connectionInfo ?: return null

            return WifiManager.calculateSignalLevel(wifiInfo.rssi, 5) // 0-4 scale
        } catch (e: Exception) {
            Log.w(TAG, "Error getting WiFi signal strength", e)
            return null
        }
    }

    /**
     * Get WiFi frequency
     */
    private fun getWifiFrequency(context: Context): Int? {
        try {
            val wifiManager = context.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
            val wifiInfo = wifiManager.connectionInfo ?: return null

            return wifiInfo.frequency
        } catch (e: Exception) {
            Log.w(TAG, "Error getting WiFi frequency", e)
            return null
        }
    }

    /**
     * Advanced cellular network detection
     */
    private suspend fun detectCellularNetwork(context: Context, capabilities: NetworkCapabilities): NetworkInfo {
        val networkName = getCellularNetworkName(context)
        val cellularType = detectCellularType(capabilities)

        return NetworkInfo(
            type = cellularType,
            name = networkName ?: "Mobiles Netzwerk",
            subType = getCellularSubtype(context)
        )
    }

    /**
     * Get cellular network name with fallback methods
     */
    private fun getCellularNetworkName(context: Context): String? {
        try {
            val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return null

            // Try network operator name first
            telephonyManager.networkOperatorName?.let { name ->
                if (name.isNotEmpty() && name != "null") {
                    return name
                }
            }

            // Try SIM operator name
            telephonyManager.simOperatorName?.let { name ->
                if (name.isNotEmpty() && name != "null") {
                    return name
                }
            }

            // Try network operator
            telephonyManager.networkOperator?.let { operator ->
                if (operator.length >= 3) {
                    // MCC + MNC format
                    val mcc = operator.substring(0, 3)
                    val mnc = operator.substring(3)
                    return "MCC:$mcc MNC:$mnc"
                }
            }

            return "Mobiles Netzwerk"

        } catch (e: SecurityException) {
            Log.w(TAG, "Security exception getting cellular network name", e)
            return "Mobil (Berechtigung erforderlich)"
        } catch (e: Exception) {
            Log.w(TAG, "Error getting cellular network name", e)
            return "Mobiles Netzwerk"
        }
    }

    /**
     * Detect cellular network type
     */
    private fun detectCellularType(capabilities: NetworkCapabilities): NetworkType {
        val linkDownstream = capabilities.linkDownstreamBandwidthKbps

        return when {
            linkDownstream >= 50000 -> NetworkType.CELLULAR_5G  // 5G typical speeds
            linkDownstream >= 10000 -> NetworkType.CELLULAR_4G  // LTE speeds
            linkDownstream >= 1000 -> NetworkType.CELLULAR_3G   // 3G speeds
            else -> NetworkType.CELLULAR_2G                     // 2G fallback
        }
    }

    /**
     * Get cellular subtype information
     */
    private fun getCellularSubtype(context: Context): String? {
        try {
            val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return null

            return when (telephonyManager.networkType) {
                TelephonyManager.NETWORK_TYPE_NR -> "5G NR"
                TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
                TelephonyManager.NETWORK_TYPE_HSPAP -> "3G HSPA+"
                TelephonyManager.NETWORK_TYPE_HSPA -> "3G HSPA"
                TelephonyManager.NETWORK_TYPE_UMTS -> "3G UMTS"
                TelephonyManager.NETWORK_TYPE_EDGE -> "2G EDGE"
                TelephonyManager.NETWORK_TYPE_GPRS -> "2G GPRS"
                TelephonyManager.NETWORK_TYPE_CDMA -> "CDMA"
                TelephonyManager.NETWORK_TYPE_EVDO_0 -> "EVDO"
                TelephonyManager.NETWORK_TYPE_EVDO_A -> "EVDO-A"
                TelephonyManager.NETWORK_TYPE_EVDO_B -> "EVDO-B"
                else -> null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error getting cellular subtype", e)
            return null
        }
    }

    /**
     * Ethernet network detection
     */
    private fun detectEthernetNetwork(capabilities: NetworkCapabilities): NetworkInfo {
        return NetworkInfo(
            type = NetworkType.ETHERNET,
            name = "Ethernet",
            subType = "LAN"
        )
    }

    /**
     * Detect VPN type
     */
    private fun detectVpnType(capabilities: NetworkCapabilities): String? {
        // VPN type detection is limited by Android APIs
        return "VPN"
    }

    /**
     * Check if location permission is granted (required for WiFi SSID)
     */
    private fun hasLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Get simple network name (backward compatibility)
     */
    suspend fun getNetworkName(context: Context): String? {
        return getCurrentNetworkInfo(context).name
    }

    /**
     * Get network type enum
     */
    suspend fun getNetworkType(context: Context): NetworkType {
        return getCurrentNetworkInfo(context).type
    }
}
