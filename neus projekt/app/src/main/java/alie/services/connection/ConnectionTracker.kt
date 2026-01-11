package alie.services.connection

import alie.services.packet.PacketParser
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max

/**
 * Tracks network connections using 5-tuple mapping (src IP, src port, dst IP, dst port, protocol)
 * Maps connections to UIDs for accurate packet-to-app attribution
 */
class ConnectionTracker {

    companion object {
        // Connection timeout (milliseconds)
        private const val CONNECTION_TIMEOUT_MS = 300_000L // 5 minutes
        private const val UDP_TIMEOUT_MS = 60_000L // 1 minute for UDP
        private const val TCP_TIMEOUT_MS = 300_000L // 5 minutes for TCP
        
        // Cleanup interval
        const val CLEANUP_INTERVAL_MS = 30_000L // 30 seconds
    }

    /**
     * 5-Tuple connection key
     */
    data class ConnectionKey(
        val sourceIp: String,
        val sourcePort: Int,
        val destIp: String,
        val destPort: Int,
        val protocol: Int // 6 for TCP, 17 for UDP
    ) {
        /**
         * Create reverse key for bidirectional matching
         */
        fun reverse(): ConnectionKey {
            return ConnectionKey(
                sourceIp = destIp,
                sourcePort = destPort,
                destIp = sourceIp,
                destPort = sourcePort,
                protocol = protocol
            )
        }
    }

    /**
     * Connection entry with UID and metadata
     */
    data class ConnectionEntry(
        val uid: Int,
        val firstSeen: Long,
        var lastSeen: Long,
        var packetCount: Long = 0,
        var totalBytes: Long = 0,
        var tcpState: TcpState? = null
    ) {
        fun updateActivity() {
            lastSeen = System.currentTimeMillis()
            packetCount++
        }
    }

    /**
     * TCP connection states
     */
    enum class TcpState {
        SYN_SENT,      // Client sent SYN
        SYN_RECEIVED,  // Server received SYN, sent SYN-ACK
        ESTABLISHED,   // Connection established
        FIN_WAIT,      // FIN sent, waiting for FIN-ACK
        CLOSING,       // Both sides sent FIN
        CLOSED         // Connection closed
    }

    // Connection table: 5-tuple -> ConnectionEntry
    private val connectionTable = ConcurrentHashMap<ConnectionKey, ConnectionEntry>()
    
    // Reverse lookup: reverse 5-tuple -> original key (for bidirectional matching)
    private val reverseLookup = ConcurrentHashMap<ConnectionKey, ConnectionKey>()
    
    // Statistics
    private val totalConnections = AtomicLong(0)
    private val activeConnections = AtomicLong(0)

    /**
     * Register a new connection or update existing one
     */
    fun registerConnection(
        packetInfo: PacketParser.PacketInfo,
        uid: Int
    ): ConnectionEntry? {
        if (packetInfo.sourcePort == 0 || packetInfo.destPort == 0) {
            // Can't track connection without ports
            return null
        }

        val key = ConnectionKey(
            sourceIp = packetInfo.sourceIp,
            sourcePort = packetInfo.sourcePort,
            destIp = packetInfo.destIp,
            destPort = packetInfo.destPort,
            protocol = packetInfo.protocol
        )

        // Try direct match first
        var entry = connectionTable[key]
        
        // If not found, try reverse key (for incoming packets)
        if (entry == null) {
            val reverseKey = key.reverse()
            val originalKey = reverseLookup[reverseKey]
            if (originalKey != null) {
                entry = connectionTable[originalKey]
            }
        }

        // Create new entry if not found
        if (entry == null) {
            val now = System.currentTimeMillis()
            entry = ConnectionEntry(
                uid = uid,
                firstSeen = now,
                lastSeen = now,
                packetCount = 1,
                totalBytes = packetInfo.packetSize,
                tcpState = if (packetInfo.isTcp) TcpState.SYN_SENT else null
            )
            
            connectionTable[key] = entry
            totalConnections.incrementAndGet()
            activeConnections.incrementAndGet()
            
            // Store reverse lookup for bidirectional matching
            reverseLookup[key.reverse()] = key
        } else {
            // Update existing entry
            entry.updateActivity()
            entry.totalBytes += packetInfo.packetSize
            
            // Update TCP state if applicable
            if (packetInfo.isTcp && entry.tcpState != null) {
                updateTcpState(entry, packetInfo)
            }
        }

        return entry
    }

    /**
     * Lookup UID for a packet using 5-tuple
     */
    fun lookupUid(packetInfo: PacketParser.PacketInfo): Int? {
        if (packetInfo.sourcePort == 0 || packetInfo.destPort == 0) {
            return null
        }

        val key = ConnectionKey(
            sourceIp = packetInfo.sourceIp,
            sourcePort = packetInfo.sourcePort,
            destIp = packetInfo.destIp,
            destPort = packetInfo.destPort,
            protocol = packetInfo.protocol
        )

        // Try direct match
        val entry = connectionTable[key] ?: connectionTable[key.reverse()]
        
        return entry?.uid
    }

    /**
     * Update TCP connection state based on packet flags
     */
    private fun updateTcpState(entry: ConnectionEntry, packetInfo: PacketParser.PacketInfo) {
        // Note: We would need to parse TCP flags (SYN, ACK, FIN, RST) from the packet
        // For now, we use a simplified state machine
        // In a full implementation, you would parse the TCP header flags
        
        when (entry.tcpState) {
            TcpState.SYN_SENT -> {
                // If we see more packets, assume connection is established
                if (entry.packetCount > 2) {
                    entry.tcpState = TcpState.ESTABLISHED
                }
            }
            TcpState.ESTABLISHED -> {
                // Connection is active
            }
            else -> {
                // Other states
            }
        }
    }

    /**
     * Clean up stale connections
     */
    fun cleanupStaleConnections() {
        val now = System.currentTimeMillis()
        val keysToRemove = mutableListOf<ConnectionKey>()

        connectionTable.forEach { (key, entry) ->
            val timeout = when {
                entry.tcpState == TcpState.CLOSED -> 10_000L // 10 seconds for closed
                entry.tcpState != null -> TCP_TIMEOUT_MS
                else -> UDP_TIMEOUT_MS
            }

            if (now - entry.lastSeen > timeout) {
                keysToRemove.add(key)
            }
        }

        keysToRemove.forEach { key ->
            connectionTable.remove(key)
            reverseLookup.remove(key.reverse())
            activeConnections.decrementAndGet()
        }

        if (keysToRemove.isNotEmpty()) {
            // Log cleanup if needed
        }
    }

    /**
     * Mark connection as closed (for TCP FIN/RST)
     */
    fun markConnectionClosed(packetInfo: PacketParser.PacketInfo) {
        if (!packetInfo.isTcp) return

        val key = ConnectionKey(
            sourceIp = packetInfo.sourceIp,
            sourcePort = packetInfo.sourcePort,
            destIp = packetInfo.destIp,
            destPort = packetInfo.destPort,
            protocol = packetInfo.protocol
        )

        val entry = connectionTable[key] ?: connectionTable[key.reverse()]
        entry?.tcpState = TcpState.CLOSED
    }

    /**
     * Get connection statistics
     */
    fun getStatistics(): ConnectionStatistics {
        return ConnectionStatistics(
            totalConnections = totalConnections.get(),
            activeConnections = activeConnections.get(),
            tableSize = connectionTable.size
        )
    }

    /**
     * Clear all connections
     */
    fun clear() {
        connectionTable.clear()
        reverseLookup.clear()
        totalConnections.set(0)
        activeConnections.set(0)
    }

    data class ConnectionStatistics(
        val totalConnections: Long,
        val activeConnections: Long,
        val tableSize: Int
    )
}

