package alie.ui.appdetail

enum class TrafficDirection {
    INCOMING, OUTGOING
}

data class TrafficItem(
    val networkType: String,
    val networkName: String? = null,
    val protocolType: String? = null,
    val port: Int? = null,
    val destinationIp: String? = null,
    val destinationCountry: String? = null,
    val explanation: String? = null,
    val relatedPermissions: String? = null,
    val bytes: Long,
    val timestamp: Long,
    val direction: TrafficDirection
)
