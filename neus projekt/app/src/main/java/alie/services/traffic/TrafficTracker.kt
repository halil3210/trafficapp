package alie.services.traffic

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import alie.services.packet.PacketParser
import alie.services.packet.ProtocolDetector
import java.util.concurrent.ConcurrentHashMap

/**
 * Tracks traffic per UID/App
 * Maps IP addresses and ports to UIDs using Socket-based approach
 */
class TrafficTracker(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager
    
    // Map UID to package name (cached)
    private val uidToPackageCache = ConcurrentHashMap<Int, String?>()

    // Traffic aggregation: UID -> TrafficStats
    private val trafficStats = ConcurrentHashMap<Int, MutableTrafficStats>()
    
    // Protocol tracking: UID -> Map of (protocol, port, destIp) -> bytes
    private val protocolStats = ConcurrentHashMap<Int, MutableMap<Triple<String, Int, String>, Long>>()
    
    // IP tracking: UID -> Map of destIp -> bytes
    private val ipStats = ConcurrentHashMap<Int, MutableMap<String, Long>>()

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
        
        // Track protocol with IP
        val protocolKey = Triple(protocolName, port, destIp)
        val protocolMap = protocolStats.getOrPut(uid) { mutableMapOf() }
        protocolMap[protocolKey] = (protocolMap[protocolKey] ?: 0L) + packetInfo.packetSize
        
        // Track IP separately
        val ipMap = ipStats.getOrPut(uid) { mutableMapOf() }
        ipMap[destIp] = (ipMap[destIp] ?: 0L) + packetInfo.packetSize

        when (packetInfo.direction) {
            PacketParser.PacketDirection.INCOMING -> {
                stats.incomingBytes += packetInfo.packetSize
                stats.incomingPackets++
            }
            PacketParser.PacketDirection.OUTGOING -> {
                stats.outgoingBytes += packetInfo.packetSize
                stats.outgoingPackets++
            }
            PacketParser.PacketDirection.UNKNOWN -> {
                // Default to outgoing if unknown
                stats.outgoingBytes += packetInfo.packetSize
                stats.outgoingPackets++
            }
        }
    }
    
    /**
     * Get most common protocol for a UID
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
        ipStats.clear()
    }

    /**
     * Clear stats for specific UID
     */
    fun clearStatsForUid(uid: Int) {
        trafficStats.remove(uid)
        protocolStats.remove(uid)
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
}
