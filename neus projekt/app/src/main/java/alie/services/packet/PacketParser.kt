package alie.services.packet

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Parser for IP, TCP, and UDP packets
 */
object PacketParser {

    // IP Protocol Constants
    private const val IP_PROTOCOL_TCP = 6
    private const val IP_PROTOCOL_UDP = 17
    private const val IP_HEADER_LENGTH_OFFSET = 0
    private const val IP_VERSION_OFFSET = 0
    private const val IP_HEADER_LENGTH_MASK = 0x0F
    private const val IP_PROTOCOL_OFFSET = 9
    private const val IP_SOURCE_ADDR_OFFSET = 12
    private const val IP_DEST_ADDR_OFFSET = 16
    private const val IP_MIN_HEADER_LENGTH = 20

    // TCP Header Constants
    private const val TCP_SOURCE_PORT_OFFSET = 0
    private const val TCP_DEST_PORT_OFFSET = 2
    private const val TCP_DATA_OFFSET_OFFSET = 12
    private const val TCP_MIN_HEADER_LENGTH = 20

    // UDP Header Constants
    private const val UDP_SOURCE_PORT_OFFSET = 0
    private const val UDP_DEST_PORT_OFFSET = 2
    private const val UDP_LENGTH_OFFSET = 4
    private const val UDP_HEADER_LENGTH = 8

    /**
     * Parse packet and extract information
     */
    fun parsePacket(packet: ByteArray, length: Int): PacketInfo? {
        if (length < IP_MIN_HEADER_LENGTH) {
            return null
        }

        val buffer = ByteBuffer.wrap(packet, 0, length).order(ByteOrder.BIG_ENDIAN)

        // Parse IP Header
        val ipVersion = (buffer[IP_VERSION_OFFSET].toInt() shr 4) and 0x0F
        if (ipVersion != 4) {
            // Only IPv4 for now
            return null
        }

        val ipHeaderLength = (buffer[IP_HEADER_LENGTH_OFFSET].toInt() and IP_HEADER_LENGTH_MASK) * 4
        if (length < ipHeaderLength) {
            return null
        }

        val protocol = buffer[IP_PROTOCOL_OFFSET].toInt() and 0xFF

        // Extract IP addresses
        val sourceIp = getIpAddress(buffer, IP_SOURCE_ADDR_OFFSET)
        val destIp = getIpAddress(buffer, IP_DEST_ADDR_OFFSET)

        // Get packet size (IP total length)
        buffer.position(2)
        val totalLength = buffer.short.toInt() and 0xFFFF
        val dataLength = totalLength - ipHeaderLength

        // Determine direction (simplified: compare with common private IP ranges)
        val direction = determineDirection(sourceIp, destIp)

        // Parse transport protocol
        val transportInfo = when (protocol) {
            IP_PROTOCOL_TCP -> parseTcpHeader(buffer, ipHeaderLength)
            IP_PROTOCOL_UDP -> parseUdpHeader(buffer, ipHeaderLength)
            else -> null
        }

        return PacketInfo(
            protocol = protocol,
            sourceIp = sourceIp,
            destIp = destIp,
            sourcePort = transportInfo?.sourcePort ?: 0,
            destPort = transportInfo?.destPort ?: 0,
            packetSize = length.toLong(),
            dataSize = dataLength.toLong(),
            direction = direction,
            isTcp = protocol == IP_PROTOCOL_TCP,
            isUdp = protocol == IP_PROTOCOL_UDP,
            tcpFlags = transportInfo?.tcpFlags
        )
    }

    private fun getIpAddress(buffer: ByteBuffer, offset: Int): String {
        buffer.position(offset)
        val ip1 = buffer.get().toInt() and 0xFF
        val ip2 = buffer.get().toInt() and 0xFF
        val ip3 = buffer.get().toInt() and 0xFF
        val ip4 = buffer.get().toInt() and 0xFF
        return "$ip1.$ip2.$ip3.$ip4"
    }

    private fun determineDirection(sourceIp: String, destIp: String): PacketDirection {
        // Simple heuristic: if destination is private IP, it's likely incoming
        // If source is private IP and dest is public, it's likely outgoing
        val isPrivateSource = isPrivateIp(sourceIp)
        val isPrivateDest = isPrivateIp(destIp)

        return when {
            !isPrivateSource && isPrivateDest -> PacketDirection.INCOMING
            isPrivateSource && !isPrivateDest -> PacketDirection.OUTGOING
            else -> PacketDirection.UNKNOWN
        }
    }

    private fun isPrivateIp(ip: String): Boolean {
        val parts = ip.split(".")
        if (parts.size != 4) return false

        val part1 = parts[0].toIntOrNull() ?: return false
        val part2 = parts[1].toIntOrNull() ?: return false

        return when {
            part1 == 10 -> true
            part1 == 172 && part2 in 16..31 -> true
            part1 == 192 && part2 == 168 -> true
            part1 == 127 -> true // localhost
            else -> false
        }
    }

    private fun parseTcpHeader(buffer: ByteBuffer, ipHeaderOffset: Int): TransportInfo? {
        if (buffer.capacity() < ipHeaderOffset + TCP_MIN_HEADER_LENGTH) {
            return null
        }

        buffer.position(ipHeaderOffset + TCP_SOURCE_PORT_OFFSET)
        val sourcePort = buffer.short.toInt() and 0xFFFF

        buffer.position(ipHeaderOffset + TCP_DEST_PORT_OFFSET)
        val destPort = buffer.short.toInt() and 0xFFFF

        // Parse TCP flags (offset 13 in TCP header)
        val flagsOffset = ipHeaderOffset + 13
        if (buffer.capacity() >= flagsOffset + 1) {
            buffer.position(flagsOffset)
            val flagsByte = buffer.get().toInt() and 0xFF
            
            // TCP flags are in bits: URG, ACK, PSH, RST, SYN, FIN
            val tcpFlags = TcpFlags(
                syn = (flagsByte and 0x02) != 0,
                ack = (flagsByte and 0x10) != 0,
                fin = (flagsByte and 0x01) != 0,
                rst = (flagsByte and 0x04) != 0,
                psh = (flagsByte and 0x08) != 0,
                urg = (flagsByte and 0x20) != 0
            )
            
            return TransportInfo(sourcePort, destPort, tcpFlags)
        }

        return TransportInfo(sourcePort, destPort, null)
    }

    private fun parseUdpHeader(buffer: ByteBuffer, ipHeaderOffset: Int): TransportInfo? {
        if (buffer.capacity() < ipHeaderOffset + UDP_HEADER_LENGTH) {
            return null
        }

        buffer.position(ipHeaderOffset + UDP_SOURCE_PORT_OFFSET)
        val sourcePort = buffer.short.toInt() and 0xFFFF

        buffer.position(ipHeaderOffset + UDP_DEST_PORT_OFFSET)
        val destPort = buffer.short.toInt() and 0xFFFF

        return TransportInfo(sourcePort, destPort)
    }

    data class PacketInfo(
        val protocol: Int,
        val sourceIp: String,
        val destIp: String,
        val sourcePort: Int,
        val destPort: Int,
        val packetSize: Long,
        val dataSize: Long,
        val direction: PacketDirection,
        val isTcp: Boolean,
        val isUdp: Boolean,
        val tcpFlags: TcpFlags? = null
    )

    /**
     * TCP flags extracted from packet
     */
    data class TcpFlags(
        val syn: Boolean,
        val ack: Boolean,
        val fin: Boolean,
        val rst: Boolean,
        val psh: Boolean,
        val urg: Boolean
    )

    enum class PacketDirection {
        INCOMING,
        OUTGOING,
        UNKNOWN
    }

    private data class TransportInfo(
        val sourcePort: Int,
        val destPort: Int,
        val tcpFlags: TcpFlags? = null
    )
}
