package alie.services

import android.app.*
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import alie.MainActivity
import alie.R
import alie.TrafficMonitorApplication
import alie.data.database.TrafficDatabase
import alie.data.model.TrafficRecord
import alie.data.repository.TrafficRepository
import alie.utils.NetworkDetectionUtils
import alie.utils.NotificationHelper
import alie.utils.ProtocolHelper
import kotlinx.coroutines.*
import java.util.concurrent.ConcurrentHashMap

/**
 * Background service for live traffic monitoring using NetworkStatsManager
 * This is a better alternative to VPN-based monitoring as it doesn't block internet connections
 */
class TrafficMonitorService : Service() {

    companion object {
        const val ACTION_START_MONITORING = "alie.services.TrafficMonitorService.START"
        const val ACTION_STOP_MONITORING = "alie.services.TrafficMonitorService.STOP"
        
        private const val TAG = "TrafficMonitorService"
        private const val NOTIFICATION_ID = 1
        private const val NOTIFICATION_CHANNEL_ID = "traffic_monitor_channel"
        
        // Polling interval (milliseconds)
        private const val POLLING_INTERVAL_MS = 5000L // 5 seconds for live updates
        
        // Traffic aggregation interval (milliseconds)
        private const val AGGREGATION_INTERVAL_MS = 30000L // 30 seconds
        
        // Traffic warning threshold (bytes)
        private const val TRAFFIC_WARNING_THRESHOLD = 100 * 1024 * 1024L // 100 MB
    }

    private var isMonitoring = false
    private var monitoringJob: Job? = null
    private var aggregationJob: Job? = null
    
    private lateinit var networkStatsManager: NetworkStatsManager
    private lateinit var trafficRepository: TrafficRepository
    
    // Track last known absolute traffic values per UID (from start of monitoring)
    private val lastAbsoluteTrafficValues = ConcurrentHashMap<Int, Pair<Long, Long>>()
    
    // Live traffic updates (package name -> (incoming, outgoing))
    // This stores cumulative traffic since monitoring started
    private val liveTrafficUpdates = ConcurrentHashMap<String, Pair<Long, Long>>()
    
    // Track when monitoring started per UID
    private val monitoringStartTime = ConcurrentHashMap<Int, Long>()
    
    // Statistics for notifications
    private val lastTrafficWarningTime = mutableMapOf<String, Long>()
    private val monitoredAppsCount = ConcurrentHashMap<String, Long>()

    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    override fun onCreate() {
        super.onCreate()
        
        networkStatsManager = getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
        
        val database = TrafficDatabase.getDatabase(this)
        trafficRepository = TrafficRepository(database.trafficDao())
        
        // Initialize notification channels
        NotificationHelper.initializeChannels(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_MONITORING -> {
                startMonitoring()
            }
            ACTION_STOP_MONITORING -> {
                stopMonitoring()
            }
            else -> {
                // Default: start monitoring
                startMonitoring()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Traffic Monitor",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Live traffic monitoring"
                setShowBadge(false)
            }
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun showNotification() {
        val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("Traffic Monitoring")
            .setContentText("Monitoring traffic...")
            .setSmallIcon(R.drawable.ic_nav_home)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            .build()
        
        startForeground(NOTIFICATION_ID, notification)
    }

    private fun startMonitoring() {
        if (isMonitoring) return
        
        isMonitoring = true
        showNotification()
        
        // Clear previous values
        lastAbsoluteTrafficValues.clear()
        liveTrafficUpdates.clear()
        monitoredAppsCount.clear()
        monitoringStartTime.clear()
        
        Log.d(TAG, "Traffic monitoring started")
        
        // Start live monitoring job
        monitoringJob = serviceScope.launch {
            monitorLiveTraffic()
        }
        
        // Start aggregation job
        aggregationJob = serviceScope.launch {
            aggregateAndSaveTraffic()
        }
    }

    private fun stopMonitoring() {
        if (!isMonitoring) return
        
        isMonitoring = false
        
        monitoringJob?.cancel()
        aggregationJob?.cancel()
        monitoringJob = null
        aggregationJob = null
        
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        
        Log.d(TAG, "Traffic monitoring stopped")
    }

    /**
     * Monitor live traffic using NetworkStatsManager
     * Polls network stats periodically and calculates differences for live updates
     */
    private suspend fun monitorLiveTraffic() {
        while (isMonitoring) {
            try {
                val now = System.currentTimeMillis()
                val startTime = now - POLLING_INTERVAL_MS
                
                // Get all installed packages
                val packages = withContext(Dispatchers.IO) {
                    this@TrafficMonitorService.packageManager.getInstalledPackages(0)
                }
                
                val currentTraffic = ConcurrentHashMap<String, Pair<Long, Long>>()
                
                // Use a temporary map to collect all updates first
                val updatesMap = ConcurrentHashMap<String, Pair<Long, Long>>()
                
                packages.forEach { packageInfo ->
                    try {
                        val uid = packageInfo.applicationInfo?.uid
                        if (uid == null) return@forEach
                        
                        val packageName = packageInfo.packageName
                        
                        // Initialize monitoring start time if first time seeing this UID
                        if (!monitoringStartTime.containsKey(uid)) {
                            monitoringStartTime[uid] = now
                            lastAbsoluteTrafficValues[uid] = Pair(0L, 0L)
                        }
                        
                        val monitoringStart = monitoringStartTime[uid] ?: now
                        
                        // Get traffic for this UID since monitoring started
                        val trafficSinceStart = getTrafficForUid(uid, monitoringStart, now)
                        
                        if (trafficSinceStart != null) {
                            // This is the absolute traffic since monitoring started
                            val absoluteIncoming = trafficSinceStart.first
                            val absoluteOutgoing = trafficSinceStart.second
                            
                            // Calculate difference from last polling interval
                            val lastAbsolute = lastAbsoluteTrafficValues[uid] ?: Pair(0L, 0L)
                            val incomingDiff = maxOf(0L, absoluteIncoming - lastAbsolute.first)
                            val outgoingDiff = maxOf(0L, absoluteOutgoing - lastAbsolute.second)
                            
                            // Update last known absolute values
                            lastAbsoluteTrafficValues[uid] = Pair(absoluteIncoming, absoluteOutgoing)
                            
                            // Always include in updates map (even if 0) to ensure UI gets updates
                            updatesMap[packageName] = Pair(absoluteIncoming, absoluteOutgoing)
                            
                            // Always update the persistent map to show current values
                            liveTrafficUpdates[packageName] = Pair(absoluteIncoming, absoluteOutgoing)
                            
                            if (incomingDiff > 0 || outgoingDiff > 0) {
                                monitoredAppsCount[packageName] = (monitoredAppsCount[packageName] ?: 0L) + 1
                            }
                            
                            currentTraffic[packageName] = Pair(incomingDiff, outgoingDiff)
                        } else {
                            // No traffic data available - use last known values or 0
                            val lastAbsolute = lastAbsoluteTrafficValues[uid]
                            if (lastAbsolute != null) {
                                updatesMap[packageName] = lastAbsolute
                                liveTrafficUpdates[packageName] = lastAbsolute
                            } else {
                                updatesMap[packageName] = Pair(0L, 0L)
                                liveTrafficUpdates[packageName] = Pair(0L, 0L)
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error getting traffic for ${packageInfo.packageName}", e)
                    }
                }
                
                // Merge updates into the main map (keep existing values for apps not in current batch)
                liveTrafficUpdates.putAll(updatesMap)
                
                // Send live updates to application - send the complete map with all apps
                val application = applicationContext as? TrafficMonitorApplication
                application?.sendLiveTrafficUpdate(liveTrafficUpdates.toMap())
                
                // Log for debugging
                if (liveTrafficUpdates.isNotEmpty()) {
                    Log.d(TAG, "Sent live traffic updates for ${liveTrafficUpdates.size} apps")
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error in monitorLiveTraffic", e)
            }
            
            delay(POLLING_INTERVAL_MS)
        }
    }

    /**
     * Get traffic statistics for a UID using NetworkStatsManager
     */
    private suspend fun getTrafficForUid(
        uid: Int,
        startTime: Long,
        endTime: Long
    ): Pair<Long, Long>? = withContext(Dispatchers.IO) {
        try {
            var totalRxBytes = 0L
            var totalTxBytes = 0L

            // Query WiFi traffic
            val wifiStats = networkStatsManager.queryDetailsForUid(
                ConnectivityManager.TYPE_WIFI,
                null,
                startTime,
                endTime,
                uid
            )

            try {
                val wifiBucket = NetworkStats.Bucket()
                while (wifiStats.hasNextBucket()) {
                    wifiStats.getNextBucket(wifiBucket)
                    totalRxBytes += wifiBucket.rxBytes
                    totalTxBytes += wifiBucket.txBytes
                }
            } finally {
                wifiStats.close()
            }

            // Query Mobile traffic
            val mobileStats = networkStatsManager.queryDetailsForUid(
                ConnectivityManager.TYPE_MOBILE,
                null,
                startTime,
                endTime,
                uid
            )

            try {
                val mobileBucket = NetworkStats.Bucket()
                while (mobileStats.hasNextBucket()) {
                    mobileStats.getNextBucket(mobileBucket)
                    totalRxBytes += mobileBucket.rxBytes
                    totalTxBytes += mobileBucket.txBytes
                }
            } finally {
                mobileStats.close()
            }

            Pair(totalRxBytes, totalTxBytes)
        } catch (e: Exception) {
            Log.e(TAG, "Error querying network stats for UID $uid", e)
            null
        }
    }

    /**
     * Aggregate and save traffic to database periodically
     */
    private suspend fun aggregateAndSaveTraffic() {
        while (isMonitoring) {
            delay(AGGREGATION_INTERVAL_MS)
            
            try {
                val networkInfo = NetworkDetectionUtils.getCurrentNetworkInfo(applicationContext)
                val networkType = networkInfo.type.name
                val networkName = networkInfo.name
                val now = System.currentTimeMillis()
                val startTime = now - AGGREGATION_INTERVAL_MS
                
                val records = mutableListOf<TrafficRecord>()
                val packages = withContext(Dispatchers.IO) {
                    this@TrafficMonitorService.packageManager.getInstalledPackages(0)
                }
                
                packages.forEach { packageInfo ->
                    try {
                        val uid = packageInfo.applicationInfo?.uid
                        if (uid == null) return@forEach
                        
                        val packageName = packageInfo.packageName
                        
                        val traffic = getTrafficForUid(uid, startTime, now)
                        
                        if (traffic != null && (traffic.first > 0 || traffic.second > 0)) {
                            // Check for traffic warning
                            val totalBytes = traffic.first + traffic.second
                            if (totalBytes > TRAFFIC_WARNING_THRESHOLD) {
                                val lastWarning = lastTrafficWarningTime[packageName] ?: 0
                                if (now - lastWarning > 300000) { // Max once per 5 minutes
                                    lastTrafficWarningTime[packageName] = now
                                    val appName = packageInfo.applicationInfo?.loadLabel(this@TrafficMonitorService.packageManager)?.toString() ?: packageName
                                    NotificationHelper.showTrafficWarningNotification(
                                        this@TrafficMonitorService,
                                        packageName,
                                        appName,
                                        totalBytes,
                                        TRAFFIC_WARNING_THRESHOLD
                                    )
                                }
                            }
                            
                            // Get app permissions for explanation
                            val appPermissions = try {
                                val packageInfoFull = this@TrafficMonitorService.packageManager.getPackageInfo(packageName, android.content.pm.PackageManager.GET_PERMISSIONS)
                                packageInfoFull.requestedPermissions?.toList() ?: emptyList()
                            } catch (e: Exception) {
                                emptyList()
                            }
                            
                            // Create records (simplified - no protocol/port/IP details with NetworkStatsManager)
                            if (traffic.first > 0) {
                                records.add(
                                    TrafficRecord(
                                        packageName = packageName,
                                        uid = uid,
                                        bytesReceived = traffic.first,
                                        bytesSent = 0,
                                        networkType = networkType,
                                        networkName = networkName,
                                        protocolType = "MONITORED", // Generic label
                                        port = null,
                                        destinationIp = null,
                                        destinationCountry = null,
                                        explanation = "Traffic monitored via NetworkStatsManager",
                                        relatedPermissions = null,
                                        timestamp = now,
                                        direction = "INCOMING"
                                    )
                                )
                            }
                            
                            if (traffic.second > 0) {
                                records.add(
                                    TrafficRecord(
                                        packageName = packageName,
                                        uid = uid,
                                        bytesReceived = 0,
                                        bytesSent = traffic.second,
                                        networkType = networkType,
                                        networkName = networkName,
                                        protocolType = "MONITORED",
                                        port = null,
                                        destinationIp = null,
                                        destinationCountry = null,
                                        explanation = "Traffic monitored via NetworkStatsManager",
                                        relatedPermissions = null,
                                        timestamp = now,
                                        direction = "OUTGOING"
                                    )
                                )
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error processing package ${packageInfo.packageName}", e)
                    }
                }
                
                if (records.isNotEmpty()) {
                    trafficRepository.insertTrafficRecords(records)
                    Log.d(TAG, "Saved ${records.size} traffic records")
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error aggregating traffic", e)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopMonitoring()
        serviceScope.cancel()
    }
}

