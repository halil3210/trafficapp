package alie.data.model

/**
 * Aggregated traffic data for a specific time period
 */
data class TrafficAggregation(
    val packageName: String,
    val period: AggregationPeriod,
    val periodStart: Long,      // Timestamp of period start
    val periodEnd: Long,        // Timestamp of period end
    val incomingBytes: Long,
    val outgoingBytes: Long,
    val incomingPackets: Long = 0,
    val outgoingPackets: Long = 0,
    val wifiBytes: Long = 0,
    val mobileBytes: Long = 0
) {
    val totalBytes: Long
        get() = incomingBytes + outgoingBytes
}

enum class AggregationPeriod {
    HOUR,
    DAY,
    WEEK,
    MONTH,
    YEAR
}
