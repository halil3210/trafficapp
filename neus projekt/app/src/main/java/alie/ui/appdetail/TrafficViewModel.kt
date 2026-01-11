package alie.ui.appdetail

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import alie.data.model.TrafficRecord
import alie.data.repository.TrafficRepository
import alie.utils.NetworkStatsHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TrafficViewModel(
    application: Application,
    private val repository: TrafficRepository,
    private val networkStatsHelper: NetworkStatsHelper
) : AndroidViewModel(application) {

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun getIncomingTraffic(packageName: String): Flow<List<TrafficRecord>> {
        return repository.getIncomingTraffic(packageName)
    }

    fun getOutgoingTraffic(packageName: String): Flow<List<TrafficRecord>> {
        return repository.getOutgoingTraffic(packageName)
    }

    fun loadTrafficData(packageName: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                // Get current traffic from NetworkStatsManager
                val currentTraffic = withContext(Dispatchers.IO) {
                    networkStatsHelper.getCurrentTrafficForApp(packageName)
                }

                if (currentTraffic != null) {
                    // Get UID for the package
                    val uid = networkStatsHelper.getUidForPackage(packageName)

                    if (uid != null) {
                        val now = System.currentTimeMillis()

                        // Create traffic records
                        val records = mutableListOf<TrafficRecord>()

                        val networkType = getNetworkType()
                        val networkName = getNetworkName()
                        
                        // Incoming traffic record
                        if (currentTraffic.bytesReceived > 0) {
                            records.add(
                                TrafficRecord(
                                    packageName = packageName,
                                    uid = uid,
                                    bytesReceived = currentTraffic.bytesReceived,
                                    bytesSent = 0,
                                    networkType = networkType,
                                    networkName = networkName,
                                    timestamp = now,
                                    direction = "INCOMING"
                                )
                            )
                        }

                        // Outgoing traffic record
                        if (currentTraffic.bytesSent > 0) {
                            records.add(
                                TrafficRecord(
                                    packageName = packageName,
                                    uid = uid,
                                    bytesReceived = 0,
                                    bytesSent = currentTraffic.bytesSent,
                                    networkType = networkType,
                                    networkName = networkName,
                                    timestamp = now,
                                    direction = "OUTGOING"
                                )
                            )
                        }

                        // Save to database
                        if (records.isNotEmpty()) {
                            repository.insertTrafficRecords(records)
                        }
                    }
                } else {
                    _error.value = "Keine Traffic-Daten verfügbar. Berechtigungen prüfen."
                }
            } catch (e: SecurityException) {
                _error.value = "Berechtigung für NetworkStats fehlt"
            } catch (e: Exception) {
                _error.value = "Fehler beim Laden der Traffic-Daten: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun refreshTrafficData(packageName: String) {
        loadTrafficData(packageName)
    }
    
    private fun getNetworkType(): String {
        return try {
            val connectivityManager = getApplication<android.app.Application>().getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val network = connectivityManager?.activeNetwork ?: return "UNKNOWN"
            val capabilities = network?.let { connectivityManager.getNetworkCapabilities(it) }
            
            when {
                capabilities?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true -> "WIFI"
                capabilities?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "MOBILE"
                else -> "UNKNOWN"
            }
        } catch (e: Exception) {
            "UNKNOWN"
        }
    }
    
    private fun getNetworkName(): String? {
        return try {
            val connectivityManager = getApplication<android.app.Application>().getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val network = connectivityManager?.activeNetwork ?: return null
            val capabilities = network?.let { connectivityManager.getNetworkCapabilities(it) } ?: return null
            
            when {
                capabilities.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> {
                    val wifiManager = getApplication<android.app.Application>().getSystemService(android.content.Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
                    val wifiInfo = wifiManager?.connectionInfo
                    val ssid = wifiInfo?.ssid
                    ssid?.removeSurrounding("\"") ?: "Unbekanntes WLAN"
                }
                capabilities.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> {
                    val telephonyManager = getApplication<android.app.Application>().getSystemService(android.content.Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
                    telephonyManager?.networkOperatorName ?: "Mobiles Netzwerk"
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }
}
