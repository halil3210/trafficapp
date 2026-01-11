package alie.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import alie.MainActivity
import alie.R
import alie.data.database.TrafficDatabase
import alie.data.model.TrafficRecord
import alie.data.repository.BlockingRepository
import alie.data.repository.TrafficRepository
import alie.services.packet.PacketParser
import alie.services.traffic.TrafficTracker
import alie.services.traffic.UidResolver
import alie.services.connection.ConnectionTracker
import alie.services.packet.ProtocolDetector
import alie.utils.NotificationHelper
import alie.utils.ProtocolHelper
import alie.utils.GeoIPHelper
import kotlinx.coroutines.*
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicLong

class TrafficMonitorVpnService : VpnService() {

    companion object {
        const val ACTION_STOP_VPN = "alie.services.TrafficMonitorVpnService.STOP"
        
        private const val TAG = "TrafficMonitorVPN"
        private const val NOTIFICATION_ID = 1
        private const val NOTIFICATION_CHANNEL_ID = "traffic_monitor_channel"
        
        // Traffic aggregation interval (milliseconds)
        private const val AGGREGATION_INTERVAL_MS = 5000L // 5 seconds
        
        // Traffic warning threshold (bytes)
        private const val TRAFFIC_WARNING_THRESHOLD = 100 * 1024 * 1024L // 100 MB
    }

    private var vpnInterface: ParcelFileDescriptor? = null
    private var isRunning = AtomicLong(0)
    
    private lateinit var trafficTracker: TrafficTracker
    private lateinit var trafficRepository: TrafficRepository
    private lateinit var blockingRepository: BlockingRepository
    private lateinit var connectionTracker: ConnectionTracker
    
    // Cache for UID to package name mapping
    private val uidToPackageCache = mutableMapOf<Int, String?>()
    
    // Statistics for notifications
    private var blockedPacketsCount = AtomicLong(0)
    private var monitoredAppsCount = AtomicLong(0)
    private val lastTrafficWarningTime = mutableMapOf<String, Long>()
    
    private var monitoringJob: Job? = null
    private var aggregationJob: Job? = null
    private var cleanupJob: Job? = null
    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    override fun onCreate() {
        super.onCreate()
        
        // Initialize components
        trafficTracker = TrafficTracker(this)
        connectionTracker = ConnectionTracker()
        val database = TrafficDatabase.getDatabase(this)
        trafficRepository = TrafficRepository(database.trafficDao())
        blockingRepository = BlockingRepository(database.blockingDao())
        
        // Initialize notification channels
        NotificationHelper.initializeChannels(this)
        
        // Create notification channel (for backward compatibility)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: android.content.Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        
        when (action) {
            ACTION_STOP_VPN -> {
                stopVpn()
                return START_NOT_STICKY
            }
            else -> {
                if (isRunning.compareAndSet(0, 1)) {
                    startVpn()
                }
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopVpn()
        serviceScope.cancel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Traffic Monitor VPN",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "VPN service for traffic monitoring"
            }
            
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun showNotification() {
        val notification = NotificationHelper.showVpnServiceNotification(
            this,
            isRunning = true,
            blockedPackets = blockedPacketsCount.get().toInt(),
            monitoredApps = monitoredAppsCount.get().toInt()
        )
        startForeground(NOTIFICATION_ID, notification)
    }

    /**
     * Update notification periodically with current statistics
     */
    private suspend fun updateNotificationPeriodically() {
        while (isRunning.get() == 1L) {
            delay(10000) // Update every 10 seconds
            if (isRunning.get() == 1L) {
                val notification = NotificationHelper.showVpnServiceNotification(
                    this,
                    isRunning = true,
                    blockedPackets = blockedPacketsCount.get().toInt(),
                    monitoredApps = monitoredAppsCount.get().toInt()
                )
                startForeground(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun startVpn() {
        try {
            val builder = Builder()
                .addAddress("10.0.0.2", 30) // /30 subnet
                .addRoute("0.0.0.0", 0)
                .addDnsServer("8.8.8.8")
                .addDnsServer("8.8.4.4")
                .setSession("Traffic Monitor VPN")
                .setMtu(1500)

            vpnInterface = builder.establish()

            if (vpnInterface != null) {
                showNotification()
                
                // Start monitoring thread
                monitoringJob = serviceScope.launch {
                    monitorTraffic()
                }
                
                // Start aggregation job
                aggregationJob = serviceScope.launch {
                    aggregateAndSaveTraffic()
                }
                
                // Start connection cleanup job
                cleanupJob = serviceScope.launch {
                    cleanupConnections()
                }
                
                // Start notification update job
                serviceScope.launch {
                    updateNotificationPeriodically()
                }
                
                Log.d(TAG, "VPN Service started successfully")
            } else {
                Log.e(TAG, "Failed to establish VPN interface")
                stopSelf()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error starting VPN", e)
            stopSelf()
        }
    }

    private fun stopVpn() {
        if (isRunning.compareAndSet(1, 0)) {
            monitoringJob?.cancel()
            aggregationJob?.cancel()
            cleanupJob?.cancel()
            
            connectionTracker.clear()
            
            vpnInterface?.close()
            vpnInterface = null
            
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            
            Log.d(TAG, "VPN Service stopped")
        }
    }

    private suspend fun monitorTraffic() {
        val interfaceFd = vpnInterface?.fileDescriptor ?: return
        
        val inputStream = FileInputStream(interfaceFd)
        val outputStream = FileOutputStream(interfaceFd)
        val buffer = ByteArray(32767)

        try {
            while (isRunning.get() == 1L && vpnInterface != null) {
                val length = inputStream.read(buffer)
                
                if (length > 0) {
                    // Parse packet
                    val packetInfo = PacketParser.parsePacket(buffer, length)
                    
                    if (packetInfo != null) {
                        // Resolve UID using connection tracking
                        var uid = resolveUidForPacket(packetInfo)
                        
                        // If connection tracking didn't find UID, try to register new connection
                        // This happens for the first packet of a connection
                        if (uid <= 0) {
                            // Try to get UID from packet characteristics
                            // For outgoing packets, we can try to match with known connections
                            uid = tryResolveUidFromPacket(packetInfo)
                            
                            // If still no UID, we'll track it with UID 0 and update later
                            if (uid > 0) {
                                connectionTracker.registerConnection(packetInfo, uid)
                            }
                        } else {
                            // Update connection activity
                            connectionTracker.registerConnection(packetInfo, uid)
                        }
                        
                        // Check for TCP FIN/RST to mark connection as closed
                        if (packetInfo.isTcp && packetInfo.tcpFlags != null) {
                            if (packetInfo.tcpFlags.fin || packetInfo.tcpFlags.rst) {
                                connectionTracker.markConnectionClosed(packetInfo)
                            }
                        }
                        
                        if (uid > 0) {
                            // Get package name for this UID
                            val packageName = getPackageNameForUid(uid)
                            
                            if (packageName != null) {
                                // Check if app should be blocked
                                val networkType = getNetworkType()
                                val shouldBlock = withContext(Dispatchers.IO) {
                                    blockingRepository.shouldBlockApp(packageName, networkType)
                                }
                                
                                if (shouldBlock) {
                                    // Block packet - don't forward it
                                    blockedPacketsCount.incrementAndGet()
                                    Log.d(TAG, "Blocked packet from $packageName")
                                    
                                    // Show notification for blocked app (throttled)
                                    val now = System.currentTimeMillis()
                                    val lastWarning = lastTrafficWarningTime[packageName] ?: 0
                                    if (now - lastWarning > 60000) { // Max once per minute per app
                                        lastTrafficWarningTime[packageName] = now
                                        val appName = try {
                                        val pm = packageManager
                                        val appInfo = pm.getApplicationInfo(packageName, 0)
                                        pm.getApplicationLabel(appInfo).toString()
                                    } catch (e: Exception) {
                                        packageName
                                    }
                                        NotificationHelper.showBlockedAppNotification(
                                            this,
                                            packageName,
                                            appName,
                                            "App wurde blockiert"
                                        )
                                    }
                                    
                                    continue // Skip forwarding this packet
                                }
                                
                                // Detect protocol using DPI
                                val protocolInfo = ProtocolDetector.detectProtocol(
                                    buffer,
                                    length,
                                    packetInfo.sourcePort,
                                    packetInfo.destPort,
                                    packetInfo.isTcp
                                )
                                
                                // Record traffic for non-blocked apps with protocol info
                                trafficTracker.recordPacket(packetInfo, uid, protocolInfo)
                                
                                // Update monitored apps count
                                if (packageName !in uidToPackageCache.values) {
                                    monitoredAppsCount.incrementAndGet()
                                }
                            } else {
                                // Detect protocol using DPI
                                val protocolInfo = ProtocolDetector.detectProtocol(
                                    buffer,
                                    length,
                                    packetInfo.sourcePort,
                                    packetInfo.destPort,
                                    packetInfo.isTcp
                                )
                                
                                // Record traffic even if package name is unknown
                                trafficTracker.recordPacket(packetInfo, uid, protocolInfo)
                            }
                        }
                    }

                    // Forward packet (passthrough) - only if not blocked
                    outputStream.write(buffer, 0, length)
                }
            }
        } catch (e: Exception) {
            if (isRunning.get() == 1L) {
                Log.e(TAG, "Error in monitorTraffic", e)
            }
        } finally {
            try {
                inputStream.close()
                outputStream.close()
            } catch (e: Exception) {
                Log.e(TAG, "Error closing streams", e)
            }
        }
    }

    /**
     * Get package name for UID (with caching)
     */
    private fun getPackageNameForUid(uid: Int): String? {
        return uidToPackageCache.getOrPut(uid) {
            try {
                val packages = this.packageManager.getPackagesForUid(uid)
                packages?.firstOrNull()
            } catch (e: Exception) {
                null
            }
        }
    }

    /**
     * Resolve UID for packet using connection tracking (5-tuple mapping)
     */
    private fun resolveUidForPacket(packetInfo: PacketParser.PacketInfo): Int {
        // Use connection tracker to lookup UID based on 5-tuple
        return connectionTracker.lookupUid(packetInfo) ?: 0
    }

    /**
     * Try to resolve UID from packet characteristics when connection is not yet tracked
     * This is a fallback method for the first packet of a connection
     */
    private fun tryResolveUidFromPacket(packetInfo: PacketParser.PacketInfo): Int {
        // For now, return 0 - in a full implementation, you could:
        // 1. Query /proc/net/tcp and /proc/net/udp to find matching connections
        // 2. Use NetworkStatsManager to query recent connections
        // 3. Use socket protection and reflection to get UID from socket
        // 4. Use heuristics based on port ranges (privileged ports, etc.)
        
        // This is a placeholder - real implementation would require more complex system-level queries
        return 0
    }

    /**
     * Cleanup stale connections periodically
     */
    private suspend fun cleanupConnections() {
        while (isRunning.get() == 1L) {
            delay(ConnectionTracker.CLEANUP_INTERVAL_MS)
            try {
                connectionTracker.cleanupStaleConnections()
                val stats = connectionTracker.getStatistics()
                Log.d(TAG, "Connection stats: active=${stats.activeConnections}, total=${stats.totalConnections}")
            } catch (e: Exception) {
                Log.e(TAG, "Error cleaning up connections", e)
            }
        }
    }

    private suspend fun aggregateAndSaveTraffic() {
        while (isRunning.get() == 1L) {
            delay(AGGREGATION_INTERVAL_MS)
            
            try {
                val snapshot = trafficTracker.getTrafficSnapshot()
                
                if (snapshot.isNotEmpty()) {
                    val networkType = getNetworkType()
                    val networkName = getNetworkName()
                    val records = mutableListOf<TrafficRecord>()
                    
                    snapshot.values.forEach { stats ->
                        if (stats.packageName != null) {
                            val totalBytes = stats.incomingBytes + stats.outgoingBytes
                            
                            // Check for traffic warning
                            if (totalBytes > TRAFFIC_WARNING_THRESHOLD) {
                                val now = System.currentTimeMillis()
                                val lastWarning = lastTrafficWarningTime[stats.packageName] ?: 0
                                if (now - lastWarning > 300000) { // Max once per 5 minutes per app
                                    lastTrafficWarningTime[stats.packageName] = now
                                    val appName = try {
                                        val pm = packageManager
                                        val appInfo = pm.getApplicationInfo(stats.packageName, 0)
                                        pm.getApplicationLabel(appInfo).toString()
                                    } catch (e: Exception) {
                                        stats.packageName
                                    }
                                    NotificationHelper.showTrafficWarningNotification(
                                        this,
                                        stats.packageName,
                                        appName,
                                        totalBytes,
                                        TRAFFIC_WARNING_THRESHOLD
                                    )
                                }
                            }
                            
                            // Get protocol information
                            val protocolInfo = stats.mostCommonProtocol
                            val protocolName = protocolInfo?.first ?: "UNKNOWN"
                            val port = protocolInfo?.second
                            val destIp = protocolInfo?.third ?: stats.mostCommonDestinationIp
                            
                            // Get country for destination IP (async, may be null initially)
                            var destinationCountry: String? = null
                            if (destIp != null && !destIp.startsWith("192.168.") && !destIp.startsWith("10.") && !destIp.startsWith("172.")) {
                                try {
                                    destinationCountry = withContext(Dispatchers.IO) {
                                        GeoIPHelper.getCountryForIp(destIp)
                                    }
                                } catch (e: Exception) {
                                    Log.e(TAG, "Error getting country for IP: $destIp", e)
                                }
                            }
                            
                            // Get app permissions for explanation
                            val appPermissions = try {
                                val pm = packageManager
                                val packageInfo = pm.getPackageInfo(stats.packageName, android.content.pm.PackageManager.GET_PERMISSIONS)
                                packageInfo.requestedPermissions?.toList() ?: emptyList()
                            } catch (e: Exception) {
                                emptyList()
                            }
                            
                            // Create incoming record if applicable
                            if (stats.incomingBytes > 0) {
                                val explanation = ProtocolHelper.getTrafficExplanation(protocolName, port ?: 0, "INCOMING")
                                val relatedPerms = ProtocolHelper.getRelatedPermissions(protocolName, port ?: 0)
                                    .filter { perm -> appPermissions.contains(perm) }
                                    .joinToString(", ")
                                
                                records.add(
                                    TrafficRecord(
                                        packageName = stats.packageName,
                                        uid = stats.uid,
                                        bytesReceived = stats.incomingBytes,
                                        bytesSent = 0,
                                        networkType = networkType,
                                        networkName = networkName,
                                        protocolType = protocolName,
                                        port = port,
                                        destinationIp = destIp,
                                        destinationCountry = destinationCountry,
                                        explanation = explanation,
                                        relatedPermissions = relatedPerms.takeIf { it.isNotEmpty() },
                                        timestamp = stats.lastUpdateTime,
                                        direction = "INCOMING"
                                    )
                                )
                            }
                            
                            // Create outgoing record if applicable
                            if (stats.outgoingBytes > 0) {
                                val explanation = ProtocolHelper.getTrafficExplanation(protocolName, port ?: 0, "OUTGOING")
                                val relatedPerms = ProtocolHelper.getRelatedPermissions(protocolName, port ?: 0)
                                    .filter { perm -> appPermissions.contains(perm) }
                                    .joinToString(", ")
                                
                                records.add(
                                    TrafficRecord(
                                        packageName = stats.packageName,
                                        uid = stats.uid,
                                        bytesReceived = 0,
                                        bytesSent = stats.outgoingBytes,
                                        networkType = networkType,
                                        networkName = networkName,
                                        protocolType = protocolName,
                                        port = port,
                                        destinationIp = destIp,
                                        destinationCountry = destinationCountry,
                                        explanation = explanation,
                                        relatedPermissions = relatedPerms.takeIf { it.isNotEmpty() },
                                        timestamp = stats.lastUpdateTime,
                                        direction = "OUTGOING"
                                    )
                                )
                            }
                        }
                    }
                    
                    if (records.isNotEmpty()) {
                        trafficRepository.insertTrafficRecords(records)
                        Log.d(TAG, "Saved ${records.size} traffic records")
                    }
                    
                    // Clear aggregated stats after saving
                    trafficTracker.clearStats()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error aggregating traffic", e)
            }
        }
    }

    private fun getNetworkType(): String {
        val connectivityManager = getSystemService(ConnectivityManager::class.java)
        val network = connectivityManager?.activeNetwork ?: return "UNKNOWN"
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return "UNKNOWN"
        
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "MOBILE"
            else -> "UNKNOWN"
        }
    }
    
    /**
     * Get network name (WLAN SSID or Mobile Network Name)
     */
    private fun getNetworkName(): String? {
        return try {
            val connectivityManager = getSystemService(ConnectivityManager::class.java)
            val network = connectivityManager?.activeNetwork ?: return null
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return null
            
            when {
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                    // Get WLAN SSID
                    val wifiManager = applicationContext.getSystemService(android.content.Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
                    val wifiInfo = wifiManager?.connectionInfo
                    val ssid = wifiInfo?.ssid
                    // Remove quotes if present (Android adds quotes to SSID)
                    ssid?.removeSurrounding("\"") ?: "Unbekanntes WLAN"
                }
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> {
                    // Get mobile network name
                    val telephonyManager = applicationContext.getSystemService(android.content.Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
                    telephonyManager?.networkOperatorName ?: "Mobiles Netzwerk"
                }
                else -> null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting network name", e)
            null
        }
    }
}
