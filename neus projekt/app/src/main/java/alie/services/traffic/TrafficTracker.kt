package alie.services.traffic

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import alie.services.packet.PacketParser
import alie.services.packet.ProtocolDetector
import alie.TrafficMonitorApplication
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Tracks traffic per UID/App
 * Maps IP addresses and ports to UIDs using Socket-based approach
 */
class TrafficTracker(private val context: Context) {

    private val application = context.applicationContext as TrafficMonitorApplication

    private val packageManager: PackageManager = context.packageManager
    
    // Map UID to package name (cached)
    private val uidToPackageCache = ConcurrentHashMap<Int, String?>()

    // Traffic aggregation: UID -> TrafficStats
    private val trafficStats = ConcurrentHashMap<Int, MutableTrafficStats>()
    
    // Protocol tracking: UID -> Map of (protocol, port, destIp) -> bytes (legacy, deprecated)
    private val protocolStats = ConcurrentHashMap<Int, MutableMap<Triple<String, Int, String>, Long>>()
    
    // Detailed protocol tracking: UID -> Map of (protocol, port, destIp) -> DirectionStats
    // This allows tracking bytes separately for INCOMING and OUTGOING per protocol/port/IP combination
    private val detailedProtocolStats = ConcurrentHashMap<Int, MutableMap<Triple<String, Int, String>, DirectionStats>>()
    
    // IP tracking: UID -> Map of destIp -> bytes
    private val ipStats = ConcurrentHashMap<Int, MutableMap<String, Long>>()

    // Live traffic updates for UI
    private val _liveTrafficUpdates = MutableSharedFlow<Map<String, Pair<Long, Long>>>(
        replay = 1,
        extraBufferCapacity = 1
    )
    val liveTrafficUpdates: SharedFlow<Map<String, Pair<Long, Long>>> = _liveTrafficUpdates.asSharedFlow()

    // Throttling for live updates (send update max once per second per UID)
    private val lastUpdateTime = ConcurrentHashMap<Int, Long>()

    /**
     * Get package name for UID
     */
    fun getPackageNameForUid(uid: Int): String? {
        return uidToPackageCache.getOrPut(uid) {
            try {
                val packages = packageManager.getPackagesForUid(uid)
                packages?.firstOrNull()
            } catch (e: Exception) {
                null
            }
        }
    }

    /**
     * Record packet traffic
     */
    fun recordPacket(packetInfo: PacketParser.PacketInfo, uid: Int, protocolInfo: ProtocolDetector.ProtocolInfo? = null) {
        val stats = trafficStats.getOrPut(uid) { MutableTrafficStats() }

        // Use detected protocol or fallback to basic detection
        val protocolName = protocolInfo?.protocol ?: when {
            packetInfo.isTcp -> "TCP"
            packetInfo.isUdp -> "UDP"
            else -> "UNKNOWN"
        }
        val port = protocolInfo?.port ?: packetInfo.destPort
        val destIp = if (packetInfo.direction == PacketParser.PacketDirection.OUTGOING) {
            packetInfo.destIp
        } else {
            packetInfo.sourceIp
        }

        // Track protocol with IP (detailed tracking with direction separation)
        val protocolKey = Triple(protocolName, port, destIp)
        val detailedMap = detailedProtocolStats.getOrPut(uid) { mutableMapOf() }
        val directionStats = detailedMap.getOrPut(protocolKey) { DirectionStats() }
        
        // Track IP separately
        val ipMap = ipStats.getOrPut(uid) { mutableMapOf() }
        ipMap[destIp] = (ipMap[destIp] ?: 0L) + packetInfo.packetSize

        // Update direction-specific stats
        when (packetInfo.direction) {
            PacketParser.PacketDirection.INCOMING -> {
                stats.incomingBytes += packetInfo.packetSize
                stats.incomingPackets++
                directionStats.incomingBytes += packetInfo.packetSize
            }
            PacketParser.PacketDirection.OUTGOING -> {
                stats.outgoingBytes += packetInfo.packetSize
                stats.outgoingPackets++
                directionStats.outgoingBytes += packetInfo.packetSize
            }
            PacketParser.PacketDirection.UNKNOWN -> {
                // Default to outgoing if unknown
                stats.outgoingBytes += packetInfo.packetSize
                stats.outgoingPackets++
                directionStats.outgoingBytes += packetInfo.packetSize
            }
        }
        
        // Legacy tracking (deprecated, kept for backward compatibility)
        val protocolMap = protocolStats.getOrPut(uid) { mutableMapOf() }
        protocolMap[protocolKey] = (protocolMap[protocolKey] ?: 0L) + packetInfo.packetSize

        // Send live traffic update (throttled to avoid too frequent updates)
        sendLiveTrafficUpdateIfNeeded(uid)
    }

    /**
     * Send live traffic update if enough time has passed (throttled)
     */
    private fun sendLiveTrafficUpdateIfNeeded(uid: Int) {
        val now = System.currentTimeMillis()
        val lastUpdate = lastUpdateTime[uid] ?: 0L

        // Update max once per second per UID to avoid UI spam
        if (now - lastUpdate >= 1000L) {
            lastUpdateTime[uid] = now

            // Create traffic map for all UIDs
            val trafficMap = trafficStats.mapNotNull { (uid, stats) ->
                val packageName = getPackageNameForUid(uid)
                packageName?.let {
                    it to Pair(stats.incomingBytes, stats.outgoingBytes)
                }
            }.toMap()

            // Send update if we have data
            if (trafficMap.isNotEmpty()) {
                _liveTrafficUpdates.tryEmit(trafficMap)
                // Also send to global application flow for UI updates
                application.sendLiveTrafficUpdate(trafficMap)
            }
        }
    }
    
    /**
     * Get most common protocol for a UID (legacy method)
     */
    fun getMostCommonProtocol(uid: Int): Triple<String, Int, String>? {
        val protocolMap = protocolStats[uid] ?: return null
        return protocolMap.maxByOrNull { it.value }?.key
    }
    
    /**
     * Get most common destination IP for a UID
     */
    fun getMostCommonDestinationIp(uid: Int): String? {
        val ipMap = ipStats[uid] ?: return null
        return ipMap.maxByOrNull { it.value }?.key
    }
    
    /**
     * Get all protocol/port/IP combinations with bytes per direction for a UID
     * Returns a map of (protocol, port, destIp) -> (incomingBytes, outgoingBytes)
     */
    fun getAllProtocolStats(uid: Int): Map<Triple<String, Int, String>, Pair<Long, Long>> {
        val detailedMap = detailedProtocolStats[uid] ?: return emptyMap()
        return detailedMap.mapValues { (_, directionStats) ->
            Pair(directionStats.incomingBytes, directionStats.outgoingBytes)
        }
    }

    /**
     * Get aggregated traffic for all UIDs
     */
    fun getTrafficSnapshot(): Map<Int, TrafficSnapshot> {
        return trafficStats.mapValues { (uid, stats) ->
            TrafficSnapshot(
                uid = uid,
                packageName = getPackageNameForUid(uid),
                incomingBytes = stats.incomingBytes,
                outgoingBytes = stats.outgoingBytes,
                incomingPackets = stats.incomingPackets,
                outgoingPackets = stats.outgoingPackets,
                lastUpdateTime = System.currentTimeMillis(),
                mostCommonProtocol = getMostCommonProtocol(uid),
                mostCommonDestinationIp = getMostCommonDestinationIp(uid)
            )
        }
    }

    /**
     * Clear aggregated stats (call after saving to database)
     */
    fun clearStats() {
        trafficStats.clear()
        protocolStats.clear()
        detailedProtocolStats.clear()
        ipStats.clear()
    }

    /**
     * Clear stats for specific UID
     */
    fun clearStatsForUid(uid: Int) {
        trafficStats.remove(uid)
        protocolStats.remove(uid)
        detailedProtocolStats.remove(uid)
        ipStats.remove(uid)
    }

    data class TrafficSnapshot(
        val uid: Int,
        val packageName: String?,
        val incomingBytes: Long,
        val outgoingBytes: Long,
        val incomingPackets: Long,
        val outgoingPackets: Long,
        val lastUpdateTime: Long,
        val mostCommonProtocol: Triple<String, Int, String>? = null, // (protocolName, port, destIp)
        val mostCommonDestinationIp: String? = null
    )

    private class MutableTrafficStats {
        var incomingBytes: Long = 0L
        var outgoingBytes: Long = 0L
        var incomingPackets: Long = 0L
        var outgoingPackets: Long = 0L
    }
    
    /**
     * Tracks bytes separately for INCOMING and OUTGOING directions
     */
    private class DirectionStats {
        var incomingBytes: Long = 0L
        var outgoingBytes: Long = 0L
    }
}
