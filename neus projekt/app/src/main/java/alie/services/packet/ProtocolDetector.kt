package alie.services.packet

import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Advanced protocol detector using Deep Packet Inspection (DPI)
 * Analyzes packet payload to detect application-layer protocols
 */
object ProtocolDetector {
    
    private const val TAG = "ProtocolDetector"
    
    /**
     * Detect protocol from packet data using DPI
     * Returns protocol name, port, and additional metadata
     */
    fun detectProtocol(
        packet: ByteArray,
        length: Int,
        sourcePort: Int,
        destPort: Int,
        isTcp: Boolean
    ): ProtocolInfo {
        if (length < 20) {
            return ProtocolInfo("UNKNOWN", null, null)
        }
        
        try {
            val buffer = ByteBuffer.wrap(packet, 0, length).order(ByteOrder.BIG_ENDIAN)
            
            // Calculate IP header length
            val ipHeaderLength = (buffer[0].toInt() and 0x0F) * 4
            if (length < ipHeaderLength) {
                return ProtocolInfo("UNKNOWN", null, null)
            }
            
            // Get transport protocol offset
            val transportOffset = ipHeaderLength
            val payloadOffset = if (isTcp) {
                // TCP header length (minimum 20 bytes, can be up to 60)
                val tcpHeaderLength = ((buffer[transportOffset + 12].toInt() shr 4) and 0xF0) / 4
                transportOffset + tcpHeaderLength
            } else {
                // UDP header is always 8 bytes
                transportOffset + 8
            }
            
            if (length <= payloadOffset) {
                // No payload, use port-based detection
                return detectFromPort(sourcePort, destPort, isTcp)
            }
            
            val payloadLength = length - payloadOffset
            if (payloadLength < 4) {
                return detectFromPort(sourcePort, destPort, isTcp)
            }
            
            // Read payload for DPI
            val payload = ByteArray(minOf(payloadLength, 512)) // Read first 512 bytes max
            buffer.position(payloadOffset)
            buffer.get(payload, 0, payload.size)
            
            // Try to detect protocol from payload
            val detected = detectFromPayload(payload, sourcePort, destPort, isTcp)
            if (detected.protocol != "UNKNOWN") {
                return detected
            }
            
            // Fallback to port-based detection
            return detectFromPort(sourcePort, destPort, isTcp)
            
        } catch (e: Exception) {
            Log.e(TAG, "Error detecting protocol", e)
            return detectFromPort(sourcePort, destPort, isTcp)
        }
    }
    
    /**
     * Detect protocol from packet payload using pattern matching
     */
    private fun detectFromPayload(
        payload: ByteArray,
        sourcePort: Int,
        destPort: Int,
        isTcp: Boolean
    ): ProtocolInfo {
        val payloadString = String(payload, Charsets.ISO_8859_1)
        val payloadHex = payload.joinToString("") { "%02x".format(it) }
        
        // HTTP/HTTPS detection
        if (payloadString.startsWith("GET ") || payloadString.startsWith("POST ") ||
            payloadString.startsWith("PUT ") || payloadString.startsWith("DELETE ") ||
            payloadString.startsWith("HEAD ") || payloadString.startsWith("OPTIONS ")) {
            return ProtocolInfo("HTTP", destPort, "HTTP Request")
        }
        
        if (payloadString.startsWith("HTTP/")) {
            return ProtocolInfo("HTTP", sourcePort, "HTTP Response")
        }
        
        // HTTPS detection (TLS handshake)
        if (payload.size >= 5 && payload[0] == 0x16.toByte() && payload[1] == 0x03.toByte()) {
            // TLS handshake
            return ProtocolInfo("HTTPS", destPort, "TLS/HTTPS")
        }
        
        // DNS detection
        if (payload.size >= 12 && payload[2].toInt() and 0x80 == 0) {
            // DNS query/response
            return ProtocolInfo("DNS", destPort, "DNS Query/Response")
        }
        
        // FTP detection
        if (payloadString.startsWith("220 ") || payloadString.startsWith("331 ") ||
            payloadString.startsWith("230 ")) {
            return ProtocolInfo("FTP", destPort, "FTP")
        }
        
        // SMTP detection
        if (payloadString.startsWith("220 ") && payloadString.contains("SMTP")) {
            return ProtocolInfo("SMTP", destPort, "SMTP")
        }
        
        // POP3 detection
        if (payloadString.startsWith("+OK")) {
            return ProtocolInfo("POP3", destPort, "POP3")
        }
        
        // IMAP detection
        if (payloadString.startsWith("* OK") || payloadString.startsWith("* CAPABILITY")) {
            return ProtocolInfo("IMAP", destPort, "IMAP")
        }
        
        // SSH detection
        if (payloadString.startsWith("SSH-")) {
            return ProtocolInfo("SSH", destPort, "SSH")
        }
        
        // BitTorrent detection
        if (payloadString.contains("BitTorrent") || payloadHex.contains("13") && 
            payloadString.contains("BitTorrent protocol")) {
            return ProtocolInfo("BitTorrent", destPort, "BitTorrent")
        }
        
        // RTSP detection
        if (payloadString.startsWith("RTSP/")) {
            return ProtocolInfo("RTSP", destPort, "RTSP Streaming")
        }
        
        return ProtocolInfo("UNKNOWN", null, null)
    }
    
    /**
     * Fallback: Detect protocol from port number
     */
    private fun detectFromPort(sourcePort: Int, destPort: Int, isTcp: Boolean): ProtocolInfo {
        val port = destPort
        val protocol = when {
            port == 80 && isTcp -> "HTTP"
            port == 443 && isTcp -> "HTTPS"
            port == 53 -> "DNS"
            port == 21 && isTcp -> "FTP"
            port == 22 && isTcp -> "SSH"
            port == 25 && isTcp -> "SMTP"
            port == 110 && isTcp -> "POP3"
            port == 143 && isTcp -> "IMAP"
            port == 993 && isTcp -> "IMAPS"
            port == 995 && isTcp -> "POP3S"
            port == 587 && isTcp -> "SMTP"
            port == 465 && isTcp -> "SMTPS"
            port == 23 && isTcp -> "Telnet"
            port == 3389 && isTcp -> "RDP"
            port == 8080 && isTcp -> "HTTP"
            port == 8443 && isTcp -> "HTTPS"
            port in 6881..6890 -> "BitTorrent"
            port == 554 && isTcp -> "RTSP"
            port == 5060 -> "SIP"
            port == 5061 -> "SIPS"
            isTcp -> "TCP"
            else -> "UDP"
        }
        
        return ProtocolInfo(protocol, port, null)
    }
    
    data class ProtocolInfo(
        val protocol: String,
        val port: Int?,
        val metadata: String?
    )
}

