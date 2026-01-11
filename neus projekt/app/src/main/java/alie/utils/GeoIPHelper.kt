package alie.utils

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Helper class for GeoIP lookups to determine country from IP address
 * Uses free GeoIP services for country detection
 */
object GeoIPHelper {
    
    private const val TAG = "GeoIPHelper"
    private val ipToCountryCache = mutableMapOf<String, String?>()
    
    /**
     * Get country code for an IP address
     * Uses multiple fallback services for reliability
     */
    suspend fun getCountryForIp(ipAddress: String): String? {
        // Skip private/local IPs
        if (isPrivateIp(ipAddress)) {
            return "LOCAL"
        }
        
        // Check cache first
        if (ipToCountryCache.containsKey(ipAddress)) {
            return ipToCountryCache[ipAddress]
        }
        
        return withContext(Dispatchers.IO) {
            try {
                // Try multiple services for reliability
                getCountryFromIpApi(ipAddress)
                    ?: getCountryFromIpApiCom(ipAddress)
                    ?: getCountryFromIpify(ipAddress)
                    ?: "UNKNOWN"
            } catch (e: Exception) {
                Log.e(TAG, "Error getting country for IP: $ipAddress", e)
                "UNKNOWN"
            }.also { country ->
                ipToCountryCache[ipAddress] = country
            }
        }
    }
    
    /**
     * Get country using ip-api.com (free, no API key required)
     */
    private suspend fun getCountryFromIpApi(ipAddress: String): String? {
        return try {
            val url = URL("http://ip-api.com/json/$ipAddress?fields=status,countryCode")
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 3000
            connection.readTimeout = 3000
            connection.requestMethod = "GET"
            
            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK) {
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(response)
                if (json.getString("status") == "success") {
                    json.getString("countryCode")
                } else {
                    null
                }
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Get country using ip-api.com alternative endpoint
     */
    private suspend fun getCountryFromIpApiCom(ipAddress: String): String? {
        return try {
            val url = URL("https://ipapi.co/$ipAddress/country_code/")
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 3000
            connection.readTimeout = 3000
            connection.requestMethod = "GET"
            
            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK) {
                val countryCode = connection.inputStream.bufferedReader().use { it.readText() }.trim()
                if (countryCode.isNotEmpty() && countryCode != "null") {
                    countryCode
                } else {
                    null
                }
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Get country using ipify.org (simple service)
     */
    private suspend fun getCountryFromIpify(ipAddress: String): String? {
        return try {
            val url = URL("https://api.ipify.org?format=json")
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 3000
            connection.readTimeout = 3000
            connection.requestMethod = "GET"
            
            // This service doesn't provide country, so we return null to use as fallback
            null
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Check if IP is private/local
     */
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
            part1 == 169 && part2 == 254 -> true // link-local
            else -> false
        }
    }
    
    /**
     * Get country name from country code
     */
    fun getCountryName(countryCode: String): String {
        return countryNames[countryCode] ?: countryCode
    }
    
    /**
     * Clear cache
     */
    fun clearCache() {
        ipToCountryCache.clear()
    }
    
    // Common country codes to names mapping
    private val countryNames = mapOf(
        "US" to "Vereinigte Staaten",
        "DE" to "Deutschland",
        "GB" to "Vereinigtes Königreich",
        "FR" to "Frankreich",
        "IT" to "Italien",
        "ES" to "Spanien",
        "NL" to "Niederlande",
        "BE" to "Belgien",
        "AT" to "Österreich",
        "CH" to "Schweiz",
        "PL" to "Polen",
        "SE" to "Schweden",
        "NO" to "Norwegen",
        "DK" to "Dänemark",
        "FI" to "Finnland",
        "CN" to "China",
        "JP" to "Japan",
        "KR" to "Südkorea",
        "IN" to "Indien",
        "BR" to "Brasilien",
        "RU" to "Russland",
        "AU" to "Australien",
        "CA" to "Kanada",
        "MX" to "Mexiko",
        "LOCAL" to "Lokal",
        "UNKNOWN" to "Unbekannt"
    )
}

