package alie.data.model

/**
 * Traffic statistics for a time range
 * Used as return type for Room aggregation queries
 */
data class TrafficStatistics(
    val totalIncoming: Long = 0L,
    val totalOutgoing: Long = 0L,
    val incomingCount: Int = 0,
    val outgoingCount: Int = 0
) {
    val totalBytes: Long
        get() = totalIncoming + totalOutgoing
}

/**
 * Top app traffic entry
 */
data class TopAppTraffic(
    val packageName: String,
    val totalBytes: Long
)

/**
 * Traffic breakdown by network type
 */
data class NetworkTypeTraffic(
    val networkType: String,
    val incomingBytes: Long,
    val outgoingBytes: Long
) {
    val totalBytes: Long
        get() = incomingBytes + outgoingBytes
}
