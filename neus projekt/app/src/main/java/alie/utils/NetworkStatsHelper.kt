package alie.utils

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.RemoteException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class NetworkStatsHelper(private val context: Context) {

    private val networkStatsManager: NetworkStatsManager =
        context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
    private val packageManager: PackageManager = context.packageManager

    /**
     * Get UID for a package name
     */
    fun getUidForPackage(packageName: String): Int? {
        return try {
            val packageInfo = packageManager.getPackageInfo(packageName, 0)
            packageInfo.applicationInfo?.uid
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Get traffic statistics for a specific app (UID) within a time range
     */
    suspend fun getTrafficForUid(
        uid: Int,
        startTime: Long,
        endTime: Long
    ): TrafficStats? = withContext(Dispatchers.IO) {
        try {
            var totalRxBytes = 0L
            var totalTxBytes = 0L

            // Query WiFi traffic
            val wifiStats = networkStatsManager.queryDetailsForUid(
                ConnectivityManager.TYPE_WIFI, // Deprecated but still works
                null, // subscriberId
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
                ConnectivityManager.TYPE_MOBILE, // Deprecated but still works
                null, // subscriberId - null for all mobile networks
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

            TrafficStats(
                bytesReceived = totalRxBytes,
                bytesSent = totalTxBytes,
                startTime = startTime,
                endTime = endTime
            )
        } catch (e: RemoteException) {
            null
        } catch (e: SecurityException) {
            // Permission denied
            null
        }
    }

    /**
     * Get current traffic statistics for an app
     */
    suspend fun getCurrentTrafficForApp(packageName: String): TrafficStats? {
        val uid = getUidForPackage(packageName) ?: return null
        val endTime = System.currentTimeMillis()
        val startTime = endTime - (24 * 60 * 60 * 1000L) // Last 24 hours
        return getTrafficForUid(uid, startTime, endTime)
    }

    /**
     * Get traffic statistics for multiple time periods
     */
    suspend fun getTrafficHistory(
        packageName: String,
        hours: Int = 24
    ): List<TrafficStats> = withContext(Dispatchers.IO) {
        val uid = getUidForPackage(packageName) ?: return@withContext emptyList()
        val endTime = System.currentTimeMillis()
        val startTime = endTime - (hours * 60 * 60 * 1000L)

        val stats = mutableListOf<TrafficStats>()

        // Get hourly stats
        val hourInMillis = 60 * 60 * 1000L
        var currentStart = startTime

        while (currentStart < endTime) {
            val currentEnd = minOf(currentStart + hourInMillis, endTime)
            val hourStats = getTrafficForUid(uid, currentStart, currentEnd)
            if (hourStats != null) {
                stats.add(hourStats)
            }
            currentStart = currentEnd
        }

        stats
    }

    data class TrafficStats(
        val bytesReceived: Long,
        val bytesSent: Long,
        val startTime: Long,
        val endTime: Long
    )
}
