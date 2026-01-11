package alie.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Index

@Entity(
    tableName = "traffic_records",
    indices = [Index(value = ["packageName", "timestamp"]), Index(value = ["uid"])]
)
data class TrafficRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val packageName: String,
    val uid: Int,
    val bytesReceived: Long,
    val bytesSent: Long,
    val networkType: String, // "WIFI" or "MOBILE"
    val networkName: String? = null, // WLAN-Name (SSID) or Mobile Network Name
    val protocolType: String? = null, // "HTTP", "HTTPS", "TCP", "UDP", "DNS", etc.
    val port: Int? = null, // Port number
    val destinationIp: String? = null, // Destination IP address
    val destinationCountry: String? = null, // Country code (e.g., "DE", "US")
    val explanation: String? = null, // Explanation why this traffic occurs
    val relatedPermissions: String? = null, // Comma-separated list of related permissions
    val timestamp: Long,
    val direction: String // "INCOMING" or "OUTGOING"
)
