package alie.ui.visualization

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import alie.data.model.TrafficRecord
import alie.data.repository.TrafficRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.*

class TrafficVisualizationViewModel(
    application: Application,
    private val repository: TrafficRepository
) : AndroidViewModel(application) {

    private val _apps = MutableStateFlow<List<String>>(emptyList())
    val apps: StateFlow<List<String>> = _apps.asStateFlow()

    private val _trafficData = MutableStateFlow<List<TrafficRecord>>(emptyList())
    val trafficData: StateFlow<List<TrafficRecord>> = _trafficData.asStateFlow()

    private val _networkTypeData = MutableStateFlow<Map<String, Long>>(emptyMap())
    val networkTypeData: StateFlow<Map<String, Long>> = _networkTypeData.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun loadApps() {
        viewModelScope.launch {
            try {
                val endTime = System.currentTimeMillis()
                val startTime = endTime - (30 * 24 * 60 * 60 * 1000L) // Last 30 days
                val uniquePackages = withContext(Dispatchers.IO) {
                    repository.getUniquePackageNames(startTime, endTime)
                }
                _apps.value = uniquePackages
            } catch (e: Exception) {
                _error.value = "Fehler beim Laden der Apps: ${e.message}"
            }
        }
    }

    fun loadAllTrafficData(timeRange: TimeRange) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                val (startTime, endTime) = getTimeRange(timeRange)
                val records = withContext(Dispatchers.IO) {
                    repository.getAllRecordsForExport(startTime, endTime, limit = 10000)
                }
                _trafficData.value = records
            } catch (e: Exception) {
                _error.value = "Fehler beim Laden der Traffic-Daten: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun loadTrafficDataForApp(packageName: String, timeRange: TimeRange) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                val (startTime, endTime) = getTimeRange(timeRange)
                val records = withContext(Dispatchers.IO) {
                    repository.getRecordsForApp(packageName, startTime, endTime)
                }
                _trafficData.value = records
            } catch (e: Exception) {
                _error.value = "Fehler beim Laden der Traffic-Daten: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun loadNetworkTypeData(timeRange: TimeRange) {
        viewModelScope.launch {
            try {
                val (startTime, endTime) = getTimeRange(timeRange)
                val records = withContext(Dispatchers.IO) {
                    repository.getAllRecordsForExport(startTime, endTime, limit = 10000)
                }

                val networkTypeMap = mutableMapOf<String, Long>()
                records.forEach { record ->
                    val networkType = record.networkType
                    val bytes = when (record.direction) {
                        "INCOMING" -> record.bytesReceived
                        "OUTGOING" -> record.bytesSent
                        else -> 0L
                    }
                    networkTypeMap[networkType] = networkTypeMap.getOrDefault(networkType, 0L) + bytes
                }

                _networkTypeData.value = networkTypeMap
            } catch (e: Exception) {
                _error.value = "Fehler beim Laden der Netzwerktyp-Daten: ${e.message}"
            }
        }
    }

    private var liveUpdatesJob: Job? = null

    /**
     * Start live updates for traffic data
     */
    fun startLiveUpdates(timeRange: TimeRange, selectedApp: String? = null) {
        // Cancel existing updates
        liveUpdatesJob?.cancel()
        
        liveUpdatesJob = viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(5000) // Update every 5 seconds
                
                if (selectedApp == null || selectedApp == "Alle Apps") {
                    loadAllTrafficData(timeRange)
                } else {
                    loadTrafficDataForApp(selectedApp, timeRange)
                }
                loadNetworkTypeData(timeRange)
            }
        }
    }

    /**
     * Stop live updates
     */
    fun stopLiveUpdates() {
        liveUpdatesJob?.cancel()
        liveUpdatesJob = null
    }

    private fun getTimeRange(timeRange: TimeRange): Pair<Long, Long> {
        val endTime = System.currentTimeMillis()
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = endTime

        val startTime = when (timeRange) {
            TimeRange.TODAY -> {
                calendar.set(Calendar.HOUR_OF_DAY, 0)
                calendar.set(Calendar.MINUTE, 0)
                calendar.set(Calendar.SECOND, 0)
                calendar.set(Calendar.MILLISECOND, 0)
                calendar.timeInMillis
            }
            TimeRange.WEEK -> {
                calendar.add(Calendar.DAY_OF_YEAR, -7)
                calendar.set(Calendar.HOUR_OF_DAY, 0)
                calendar.set(Calendar.MINUTE, 0)
                calendar.set(Calendar.SECOND, 0)
                calendar.set(Calendar.MILLISECOND, 0)
                calendar.timeInMillis
            }
            TimeRange.MONTH -> {
                calendar.add(Calendar.MONTH, -1)
                calendar.set(Calendar.HOUR_OF_DAY, 0)
                calendar.set(Calendar.MINUTE, 0)
                calendar.set(Calendar.SECOND, 0)
                calendar.set(Calendar.MILLISECOND, 0)
                calendar.timeInMillis
            }
        }

        return Pair(startTime, endTime)
    }

    enum class TimeRange {
        TODAY, WEEK, MONTH
    }
}
