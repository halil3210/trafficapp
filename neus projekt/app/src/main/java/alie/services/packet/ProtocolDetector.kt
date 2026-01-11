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
        // Always try port-based detection first, even for small packets
        if (length < 20) {
            return detectFromPort(sourcePort, destPort, isTcp)
        }
        
        try {
            val buffer = ByteBuffer.wrap(packet, 0, length).order(ByteOrder.BIG_ENDIAN)
            
            // Calculate IP header length
            val ipHeaderLength = (buffer[0].toInt() and 0x0F) * 4
            if (length < ipHeaderLength) {
                return detectFromPort(sourcePort, destPort, isTcp)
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
        
        // HTTPS detection (TLS handshake) - improved
        if (payload.size >= 5) {
            val recordType = payload[0].toInt() and 0xFF
            val versionMajor = payload[1].toInt() and 0xFF
            val versionMinor = payload[2].toInt() and 0xFF
            
            // TLS Handshake (0x16) or Application Data (0x17)
            if ((recordType == 0x16 || recordType == 0x17) && 
                versionMajor == 0x03 && 
                (versionMinor == 0x01 || versionMinor == 0x02 || versionMinor == 0x03 || versionMinor == 0x04)) {
                // Try to extract SNI (Server Name Indication) from TLS Client Hello
                if (recordType == 0x16 && payload.size >= 43) {
                    // TLS Client Hello starts at offset 5 (after TLS record header)
                    val handshakeType = payload[5].toInt() and 0xFF
                    if (handshakeType == 0x01) { // Client Hello
                        // Look for SNI extension (type 0x0000)
                        val sniInfo = extractSNI(payload)
                        if (sniInfo != null) {
                            return ProtocolInfo("HTTPS", destPort, "HTTPS: $sniInfo")
                        }
                    }
                }
                return ProtocolInfo("HTTPS", destPort, "TLS/HTTPS")
            }
        }
        
        // DNS detection - improved
        if (payload.size >= 12 && !isTcp) {
            val flags = payload[2].toInt() and 0xFF
            val qr = (flags shr 7) and 0x01 // Query/Response bit
            val opcode = (flags shr 3) and 0x0F // Opcode
            
            // DNS packet structure: ID (2) + Flags (2) + Questions (2) + Answers (2) + ...
            if (opcode == 0) { // Standard query
                if (qr == 0) {
                    return ProtocolInfo("DNS", destPort, "DNS Query")
                } else {
                    return ProtocolInfo("DNS", sourcePort, "DNS Response")
                }
            }
        }
        
        // DNS over TCP (has 2-byte length prefix)
        if (payload.size >= 14 && isTcp) {
            val dnsLength = ((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF)
            if (dnsLength > 0 && dnsLength <= payload.size - 2) {
                val flags = payload[2 + 2].toInt() and 0xFF
                val opcode = (flags shr 3) and 0x0F
                if (opcode == 0) {
                    return ProtocolInfo("DNS", destPort, "DNS-over-TCP")
                }
            }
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
        
        // SIP detection
        if (payloadString.startsWith("INVITE ") || payloadString.startsWith("REGISTER ") || 
            payloadString.startsWith("SIP/")) {
            return ProtocolInfo("SIP", destPort, "SIP")
        }
        
        // RTP detection (for media streams)
        if (payload.size >= 12 && (payload[0].toInt() and 0xC0) == 0x80) {
            // RTP header: Version (2 bits) should be 2 (0x80)
            return ProtocolInfo("RTP", destPort, "RTP Media")
        }
        
        // If we reach here, we couldn't identify from payload
        // Return null to fall back to port-based detection (which should never return UNKNOWN)
        return ProtocolInfo("UNKNOWN", null, null)
    }
    
    /**
     * Fallback: Detect protocol from port number
     */
    private fun detectFromPort(sourcePort: Int, destPort: Int, isTcp: Boolean): ProtocolInfo {
        // Try destination port first (most common case for client connections)
        val destProtocol = detectProtocolFromPort(destPort, isTcp)
        if (destProtocol != null) {
            return ProtocolInfo(destProtocol, destPort, null)
        }
        
        // Try source port (for server responses)
        val sourceProtocol = detectProtocolFromPort(sourcePort, isTcp)
        if (sourceProtocol != null) {
            return ProtocolInfo(sourceProtocol, sourcePort, null)
        }
        
        // Heuristic: High ports (>49152) are usually ephemeral/dynamic ports
        // Low ports (<1024) are usually system services
        // Medium ports (1024-49151) are usually registered services
        val port = destPort
        val protocol = when {
            port < 1024 && isTcp -> "TCP-System"
            port < 1024 && !isTcp -> "UDP-System"
            port in 1024..49151 && isTcp -> "TCP-Service"
            port in 1024..49151 && !isTcp -> "UDP-Service"
            port > 49151 && isTcp -> "TCP-Client"
            port > 49151 && !isTcp -> "UDP-Client"
            isTcp -> "TCP"
            else -> "UDP"
        }
        
        return ProtocolInfo(protocol, port, null)
    }
    
    private fun detectProtocolFromPort(port: Int, isTcp: Boolean): String? {
        return when {
            // HTTP/HTTPS
            port == 80 && isTcp -> "HTTP"
            port == 443 && isTcp -> "HTTPS"
            port == 8080 && isTcp -> "HTTP"
            port == 8443 && isTcp -> "HTTPS"
            port == 8000 && isTcp -> "HTTP"
            port == 8888 && isTcp -> "HTTP"
            port == 8008 && isTcp -> "HTTP"
            port == 8880 && isTcp -> "HTTP"
            
            // DNS
            port == 53 -> "DNS"
            
            // Email
            port == 25 && isTcp -> "SMTP"
            port == 587 && isTcp -> "SMTP"
            port == 465 && isTcp -> "SMTPS"
            port == 110 && isTcp -> "POP3"
            port == 995 && isTcp -> "POP3S"
            port == 143 && isTcp -> "IMAP"
            port == 993 && isTcp -> "IMAPS"
            
            // Remote Access
            port == 22 && isTcp -> "SSH"
            port == 23 && isTcp -> "Telnet"
            port == 3389 && isTcp -> "RDP"
            port == 5900 && isTcp -> "VNC"
            port == 5901 && isTcp -> "VNC"
            
            // File Transfer
            port == 21 && isTcp -> "FTP"
            port == 20 && isTcp -> "FTP-Data"
            port == 989 && isTcp -> "FTPS"
            port == 990 && isTcp -> "FTPS"
            
            // Media Streaming
            port == 554 && isTcp -> "RTSP"
            port == 8554 && isTcp -> "RTSP"
            port == 1935 && isTcp -> "RTMP"
            port == 1936 && isTcp -> "RTMP"
            port == 5004 -> "RTP"
            port == 5005 -> "RTP"
            
            // VoIP
            port == 5060 -> "SIP"
            port == 5061 -> "SIPS"
            
            // P2P
            port in 6881..6890 -> "BitTorrent"
            
            // Database
            port == 3306 && isTcp -> "MySQL"
            port == 5432 && isTcp -> "PostgreSQL"
            port == 1433 && isTcp -> "MSSQL"
            port == 27017 && isTcp -> "MongoDB"
            port == 6379 && isTcp -> "Redis"
            
            // Gaming/Real-time
            port == 25565 && isTcp -> "Minecraft"
            port == 27015 -> "Steam"
            port == 27016 -> "Steam"
            
            // Messaging
            port == 5222 && isTcp -> "XMPP"
            port == 5223 && isTcp -> "XMPPS"
            
            // Cloud Services
            port == 443 && isTcp -> "HTTPS" // Already covered but explicit
            port == 993 && isTcp -> "IMAPS" // Already covered
            
            // NTP
            port == 123 -> "NTP"
            
            // DHCP
            port == 67 -> "DHCP"
            port == 68 -> "DHCP"
            
            // SNMP
            port == 161 -> "SNMP"
            port == 162 -> "SNMP"
            
            // LDAP
            port == 389 && isTcp -> "LDAP"
            port == 636 && isTcp -> "LDAPS"
            
            else -> null
        }
    }
    
    /**
     * Extract Server Name Indication (SNI) from TLS Client Hello
     * This helps identify which domain is being accessed via HTTPS
     */
    private fun extractSNI(payload: ByteArray): String? {
        try {
            // TLS Client Hello structure:
            // - Record header: 5 bytes (type, version, length)
            // - Handshake header: 4 bytes (type, length)
            // - Client Hello: version, random, session_id, cipher_suites, compression_methods
            // - Extensions start after compression methods
            
            if (payload.size < 50) return null
            
            // Skip TLS record header (5 bytes) and handshake header (4 bytes)
            var offset = 9
            
            // Skip Client Hello version (2 bytes)
            offset += 2
            
            // Skip random (32 bytes)
            offset += 32
            
            // Skip session_id length (1 byte) and session_id
            if (offset >= payload.size) return null
            val sessionIdLength = payload[offset].toInt() and 0xFF
            offset += 1 + sessionIdLength
            
            // Skip cipher_suites length (2 bytes) and cipher_suites
            if (offset + 1 >= payload.size) return null
            val cipherSuitesLength = ((payload[offset].toInt() and 0xFF) shl 8) or (payload[offset + 1].toInt() and 0xFF)
            offset += 2 + cipherSuitesLength
            
            // Skip compression_methods length (1 byte) and compression_methods
            if (offset >= payload.size) return null
            val compressionMethodsLength = payload[offset].toInt() and 0xFF
            offset += 1 + compressionMethodsLength
            
            // Now we should be at extensions
            if (offset + 2 >= payload.size) return null
            val extensionsLength = ((payload[offset].toInt() and 0xFF) shl 8) or (payload[offset + 1].toInt() and 0xFF)
            offset += 2
            
            val extensionsEnd = offset + extensionsLength
            while (offset + 4 < extensionsEnd && offset < payload.size) {
                // Extension type (2 bytes)
                val extType = ((payload[offset].toInt() and 0xFF) shl 8) or (payload[offset + 1].toInt() and 0xFF)
                offset += 2
                
                // Extension length (2 bytes)
                val extLength = ((payload[offset].toInt() and 0xFF) shl 8) or (payload[offset + 1].toInt() and 0xFF)
                offset += 2
                
                // SNI extension type is 0x0000
                if (extType == 0x0000 && extLength > 0 && offset + extLength <= payload.size) {
                    // SNI structure: server_name_list length (2) + server_name entries
                    if (offset + 2 >= payload.size) break
                    val serverNameListLength = ((payload[offset].toInt() and 0xFF) shl 8) or (payload[offset + 1].toInt() and 0xFF)
                    offset += 2
                    
                    if (serverNameListLength > 0 && offset + 3 < payload.size) {
                        // Skip name_type (1 byte, should be 0x00 for hostname)
                        offset += 1
                        
                        // Hostname length (2 bytes)
                        val hostnameLength = ((payload[offset].toInt() and 0xFF) shl 8) or (payload[offset + 1].toInt() and 0xFF)
                        offset += 2
                        
                        if (hostnameLength > 0 && offset + hostnameLength <= payload.size) {
                            val hostname = String(payload, offset, hostnameLength, Charsets.UTF_8)
                            return hostname
                        }
                    }
                } else {
                    offset += extLength
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Error extracting SNI", e)
        }
        return null
    }
    
    data class ProtocolInfo(
        val protocol: String,
        val port: Int?,
        val metadata: String?
    )
}

