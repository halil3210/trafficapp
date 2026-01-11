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

    // Advanced Analytics Data
    private val _hourlyUsagePattern = MutableStateFlow<Map<Int, Long>>(emptyMap())
    val hourlyUsagePattern: StateFlow<Map<Int, Long>> = _hourlyUsagePattern.asStateFlow()

    private val _dailyUsagePattern = MutableStateFlow<Map<String, Long>>(emptyMap())
    val dailyUsagePattern: StateFlow<Map<String, Long>> = _dailyUsagePattern.asStateFlow()

    private val _topAppsByTraffic = MutableStateFlow<List<Pair<String, Long>>>(emptyList())
    val topAppsByTraffic: StateFlow<List<Pair<String, Long>>> = _topAppsByTraffic.asStateFlow()

    private val _trafficTrends = MutableStateFlow<List<Triple<Long, Long, Long>>>(emptyList()) // timestamp, incoming, outgoing
    val trafficTrends: StateFlow<List<Triple<Long, Long, Long>>> = _trafficTrends.asStateFlow()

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

    /**
     * Load advanced analytics data
     */
    fun loadAdvancedAnalytics(timeRange: TimeRange = TimeRange.MONTH) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                // Load all package names first
                val packageNames = withContext(Dispatchers.IO) {
                    repository.getUniquePackageNames(0L, System.currentTimeMillis())
                }

                if (packageNames.isEmpty()) {
                    _error.value = "Keine Daten verfügbar für Analyse"
                    return@launch
                }

                // Load traffic data for all apps in the specified time range
                val allTrafficData = mutableListOf<TrafficRecord>()
                val startTime = getStartTimeForRange(timeRange)

                // For now, use a simpler approach - get all records and filter by time
                // This is not optimal but works for the demo
                val allRecords = withContext(Dispatchers.IO) {
                    repository.getAllRecordsForExport(startTime, System.currentTimeMillis())
                }
                allTrafficData.addAll(allRecords)

                // Calculate analytics from the collected data
                calculateHourlyUsagePattern(allTrafficData)
                calculateDailyUsagePattern(allTrafficData)
                calculateTopAppsByTraffic(allTrafficData)
                calculateTrafficTrends(allTrafficData, timeRange)

            } catch (e: Exception) {
                _error.value = "Fehler beim Laden der erweiterten Analyse: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun getStartTimeForRange(timeRange: TimeRange): Long {
        val calendar = Calendar.getInstance()
        when (timeRange) {
            TimeRange.TODAY -> {
                calendar.set(Calendar.HOUR_OF_DAY, 0)
                calendar.set(Calendar.MINUTE, 0)
                calendar.set(Calendar.SECOND, 0)
                calendar.set(Calendar.MILLISECOND, 0)
            }
            TimeRange.WEEK -> {
                calendar.add(Calendar.DAY_OF_YEAR, -7)
                calendar.set(Calendar.HOUR_OF_DAY, 0)
                calendar.set(Calendar.MINUTE, 0)
                calendar.set(Calendar.SECOND, 0)
                calendar.set(Calendar.MILLISECOND, 0)
            }
            TimeRange.MONTH -> {
                calendar.add(Calendar.MONTH, -1)
                calendar.set(Calendar.HOUR_OF_DAY, 0)
                calendar.set(Calendar.MINUTE, 0)
                calendar.set(Calendar.SECOND, 0)
                calendar.set(Calendar.MILLISECOND, 0)
            }
        }
        return calendar.timeInMillis
    }

    private fun calculateHourlyUsagePattern(trafficData: List<TrafficRecord>) {
        val hourlyPattern = mutableMapOf<Int, Long>()

        // Initialize all hours with 0
        for (hour in 0..23) {
            hourlyPattern[hour] = 0L
        }

        // Aggregate traffic by hour of day
        trafficData.forEach { record ->
            val calendar = Calendar.getInstance().apply {
                timeInMillis = record.timestamp
            }
            val hour = calendar.get(Calendar.HOUR_OF_DAY)
            val totalBytes = record.bytesReceived + record.bytesSent
            hourlyPattern[hour] = (hourlyPattern[hour] ?: 0L) + totalBytes
        }

        _hourlyUsagePattern.value = hourlyPattern
    }

    private fun calculateDailyUsagePattern(trafficData: List<TrafficRecord>) {
        val dailyPattern = mutableMapOf<String, Long>()

        // Days of week mapping
        val dayNames = arrayOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

        // Initialize all days with 0
        dayNames.forEach { day ->
            dailyPattern[day] = 0L
        }

        // Aggregate traffic by day of week
        trafficData.forEach { record ->
            val calendar = Calendar.getInstance().apply {
                timeInMillis = record.timestamp
            }
            val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
            val dayName = dayNames[dayOfWeek - 1] // Calendar.DAY_OF_WEEK starts from 1 (Sunday)
            val totalBytes = record.bytesReceived + record.bytesSent
            dailyPattern[dayName] = (dailyPattern[dayName] ?: 0L) + totalBytes
        }

        _dailyUsagePattern.value = dailyPattern
    }

    private fun calculateTopAppsByTraffic(trafficData: List<TrafficRecord>) {
        val appTrafficMap = mutableMapOf<String, Long>()

        // Aggregate traffic by app
        trafficData.forEach { record ->
            val appName = record.packageName
            val totalBytes = record.bytesReceived + record.bytesSent
            appTrafficMap[appName] = (appTrafficMap[appName] ?: 0L) + totalBytes
        }

        // Sort by traffic and take top 10
        val topApps = appTrafficMap.entries
            .sortedByDescending { it.value }
            .take(10)
            .map { it.key to it.value }

        _topAppsByTraffic.value = topApps
    }

    private fun calculateTrafficTrends(trafficData: List<TrafficRecord>, timeRange: TimeRange) {
        // For now, we'll skip the complex trend calculation and just provide basic data
        // This can be enhanced later with proper time-series analysis
        val trends = mutableListOf<Triple<Long, Long, Long>>()

        // Simple daily aggregation for the selected time range
        val groupedByDay = trafficData.groupBy { record ->
            val calendar = Calendar.getInstance().apply {
                timeInMillis = record.timestamp
            }
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            calendar.timeInMillis
        }

        groupedByDay.entries
            .sortedBy { it.key }
            .forEach { (dayTimestamp, records) ->
                val incoming = records.sumOf { it.bytesReceived }
                val outgoing = records.sumOf { it.bytesSent }
                trends.add(Triple(dayTimestamp, incoming, outgoing))
            }

        _trafficTrends.value = trends
    }

    enum class TimeRange {
        TODAY, WEEK, MONTH
    }
}
