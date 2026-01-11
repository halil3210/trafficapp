package alie.utils

/**
 * Helper class to identify protocols and provide explanations based on ports and protocol types
 */
object ProtocolHelper {

    /**
     * Get protocol name from port number
     */
    fun getProtocolName(port: Int, isTcp: Boolean): String {
        val protocolMap = if (isTcp) tcpPorts else udpPorts
        return protocolMap[port] ?: if (isTcp) "TCP" else "UDP"
    }

    /**
     * Get explanation for why traffic occurs based on protocol and port
     */
    fun getTrafficExplanation(protocolName: String, port: Int, direction: String): String {
        return when {
            protocolName.contains("HTTP", ignoreCase = true) -> {
                if (direction == "INCOMING") {
                    "Empfang von Web-Inhalten (HTML, Bilder, Videos)"
                } else {
                    "Senden von Web-Anfragen und Daten"
                }
            }
            protocolName.contains("HTTPS", ignoreCase = true) -> {
                if (direction == "INCOMING") {
                    "Empfang von verschlüsselten Web-Inhalten"
                } else {
                    "Senden von verschlüsselten Web-Anfragen"
                }
            }
            protocolName == "DNS" -> {
                "DNS-Auflösung (Domain-Namen zu IP-Adressen)"
            }
            protocolName == "FTP" -> {
                if (direction == "INCOMING") {
                    "Empfang von Dateien über FTP"
                } else {
                    "Hochladen von Dateien über FTP"
                }
            }
            protocolName == "SMTP" -> {
                "E-Mail-Versand"
            }
            protocolName == "POP3" || protocolName == "IMAP" -> {
                "E-Mail-Empfang"
            }
            protocolName == "SSH" -> {
                "Sichere Remote-Verbindung"
            }
            protocolName == "Telnet" -> {
                "Remote-Terminal-Verbindung"
            }
            protocolName == "NTP" -> {
                "Zeitsynchronisation"
            }
            protocolName == "DHCP" -> {
                "Netzwerk-Konfiguration"
            }
            protocolName == "SNMP" -> {
                "Netzwerk-Verwaltung"
            }
            protocolName == "LDAP" -> {
                "Verzeichnisdienst-Abfrage"
            }
            protocolName == "RDP" -> {
                "Remote-Desktop-Verbindung"
            }
            protocolName == "SMB" || protocolName == "CIFS" -> {
                "Dateifreigabe"
            }
            protocolName == "BitTorrent" -> {
                "Peer-to-Peer Dateitransfer"
            }
            protocolName == "VoIP" || protocolName == "SIP" -> {
                "Sprach-/Video-Telefonie"
            }
            protocolName == "RTSP" -> {
                "Streaming-Medien"
            }
            protocolName == "TCP" -> {
                if (direction == "INCOMING") {
                    "Empfang von Daten über TCP-Verbindung"
                } else {
                    "Senden von Daten über TCP-Verbindung"
                }
            }
            protocolName == "UDP" -> {
                if (direction == "INCOMING") {
                    "Empfang von Daten über UDP-Verbindung"
                } else {
                    "Senden von Daten über UDP-Verbindung"
                }
            }
            else -> {
                if (direction == "INCOMING") {
                    "Empfang von Netzwerk-Daten"
                } else {
                    "Senden von Netzwerk-Daten"
                }
            }
        }
    }

    /**
     * Get related permissions for a protocol/port combination
     */
    fun getRelatedPermissions(protocolName: String, port: Int): List<String> {
        val permissions = mutableListOf<String>()
        
        when {
            protocolName.contains("HTTP", ignoreCase = true) || protocolName.contains("HTTPS", ignoreCase = true) -> {
                permissions.add("android.permission.INTERNET")
                permissions.add("android.permission.ACCESS_NETWORK_STATE")
            }
            protocolName == "DNS" -> {
                permissions.add("android.permission.INTERNET")
            }
            protocolName == "SMTP" || protocolName == "POP3" || protocolName == "IMAP" -> {
                permissions.add("android.permission.INTERNET")
                permissions.add("android.permission.ACCESS_NETWORK_STATE")
            }
            protocolName == "SSH" || protocolName == "Telnet" -> {
                permissions.add("android.permission.INTERNET")
            }
            protocolName == "VoIP" || protocolName == "SIP" -> {
                permissions.add("android.permission.INTERNET")
                permissions.add("android.permission.RECORD_AUDIO")
                permissions.add("android.permission.CAMERA")
            }
            protocolName == "RTSP" -> {
                permissions.add("android.permission.INTERNET")
                permissions.add("android.permission.ACCESS_NETWORK_STATE")
            }
            else -> {
                permissions.add("android.permission.INTERNET")
            }
        }
        
        return permissions.distinct()
    }

    // Common TCP ports
    private val tcpPorts = mapOf(
        20 to "FTP",
        21 to "FTP",
        22 to "SSH",
        23 to "Telnet",
        25 to "SMTP",
        53 to "DNS",
        80 to "HTTP",
        110 to "POP3",
        143 to "IMAP",
        443 to "HTTPS",
        465 to "SMTPS",
        587 to "SMTP",
        993 to "IMAPS",
        995 to "POP3S",
        1433 to "SQL Server",
        3306 to "MySQL",
        3389 to "RDP",
        5432 to "PostgreSQL",
        8080 to "HTTP",
        8443 to "HTTPS",
        8888 to "HTTP",
        9000 to "HTTP",
        6881 to "BitTorrent",
        6882 to "BitTorrent",
        6883 to "BitTorrent",
        6884 to "BitTorrent",
        6885 to "BitTorrent",
        6886 to "BitTorrent",
        6887 to "BitTorrent",
        6888 to "BitTorrent",
        6889 to "BitTorrent",
        6890 to "BitTorrent"
    )

    // Common UDP ports
    private val udpPorts = mapOf(
        53 to "DNS",
        67 to "DHCP",
        68 to "DHCP",
        123 to "NTP",
        161 to "SNMP",
        162 to "SNMP",
        389 to "LDAP",
        514 to "Syslog",
        1900 to "UPnP",
        5060 to "SIP",
        5061 to "SIP",
        5353 to "mDNS",
        6881 to "BitTorrent",
        6882 to "BitTorrent",
        6883 to "BitTorrent",
        6884 to "BitTorrent",
        6885 to "BitTorrent",
        6886 to "BitTorrent",
        6887 to "BitTorrent",
        6888 to "BitTorrent",
        6889 to "BitTorrent",
        6890 to "BitTorrent"
    )
}

