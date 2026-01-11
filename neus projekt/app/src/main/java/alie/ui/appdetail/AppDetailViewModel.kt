package alie.ui.appdetail

import android.app.Application
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import alie.TrafficMonitorApplication
import alie.data.model.AppInfo
import alie.data.model.TrafficRecord
import alie.data.model.TrafficStatistics
import alie.data.repository.TrafficRepository
import alie.utils.NetworkStatsHelper
import alie.utils.NetworkDetectionUtils
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ViewModel for AppDetailFragment
 * Provides centralized data loading for app details, permissions, and traffic statistics
 */
class AppDetailViewModel(
    application: Application,
    private val packageName: String,
    private val repository: TrafficRepository,
    private val networkStatsHelper: NetworkStatsHelper
) : AndroidViewModel(application) {

    private val _appInfo = MutableLiveData<AppInfo?>()
    val appInfo: LiveData<AppInfo?> = _appInfo

    private val _permissions = MutableLiveData<List<PermissionsFragment.PermissionItem>>()
    val permissions: LiveData<List<PermissionsFragment.PermissionItem>> = _permissions

    private val _trafficStatistics = MutableLiveData<TrafficStatistics?>()
    val trafficStatistics: LiveData<TrafficStatistics?> = _trafficStatistics

    // Live traffic statistics flow
    private val _liveTrafficStatistics = MutableStateFlow<TrafficStatistics?>(null)
    val liveTrafficStatistics: StateFlow<TrafficStatistics?> = _liveTrafficStatistics.asStateFlow()

    // Live traffic data (incoming/outgoing bytes from monitoring service)
    // Keep last known values instead of resetting to zero
    private val _liveTrafficData = MutableStateFlow<Pair<Long, Long>>(Pair(0L, 0L))
    val liveTrafficData: StateFlow<Pair<Long, Long>> = _liveTrafficData.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    // Traffic flows
    fun getIncomingTraffic(limit: Int = 100): Flow<List<TrafficRecord>> {
        return repository.getIncomingTraffic(packageName, limit)
    }

    fun getOutgoingTraffic(limit: Int = 100): Flow<List<TrafficRecord>> {
        return repository.getOutgoingTraffic(packageName, limit)
    }

    fun getTotalIncomingBytes(): Flow<Long> {
        return repository.getTotalIncomingBytes(packageName)
    }

    fun getTotalOutgoingBytes(): Flow<Long> {
        return repository.getTotalOutgoingBytes(packageName)
    }

    init {
        loadAppInfo()
        loadAppPermissions()
        loadTrafficData()
        startLiveTrafficUpdates()
    }

    /**
     * Start live updates for traffic statistics
     */
    private fun startLiveTrafficUpdates() {
        viewModelScope.launch {
            try {
                // Collect live traffic updates from monitoring service
                val app = getApplication<TrafficMonitorApplication>()
                Log.d("AppDetailViewModel", "Starting live traffic updates for $packageName")
                
                // Get initial value from replay cache if available
                app.liveTrafficUpdates.replayCache.lastOrNull()?.let { initialMap ->
                    initialMap[packageName]?.let { traffic ->
                        Log.d("AppDetailViewModel", "Initial traffic for $packageName: incoming=${traffic.first}, outgoing=${traffic.second}")
                        _liveTrafficData.value = traffic
                    }
                }
                
                app.liveTrafficUpdates.collect { trafficMap ->
                    val traffic = trafficMap[packageName]
                    // Always update, even if null (means 0 traffic or app not monitored yet)
                    val finalTraffic = traffic ?: Pair(0L, 0L)
                    Log.d("AppDetailViewModel", "Received traffic for $packageName: incoming=${finalTraffic.first}, outgoing=${finalTraffic.second}")
                    _liveTrafficData.value = finalTraffic
                }
            } catch (e: Exception) {
                Log.e("AppDetailViewModel", "Error collecting live traffic updates", e)
                _error.value = "Fehler beim Empfangen von Live-Traffic-Updates: ${e.message}"
            }
        }
        
        viewModelScope.launch {
            // Update statistics from database every 5 seconds
            while (true) {
                kotlinx.coroutines.delay(5000)
                loadTrafficStatisticsFromDatabase()
            }
        }
    }

    /**
     * Load app information
     */
    fun loadAppInfo() {
        viewModelScope.launch {
            try {
                val packageManager = getApplication<Application>().packageManager
                val packageInfo = withContext(Dispatchers.IO) {
                    packageManager.getPackageInfo(packageName, PackageManager.GET_META_DATA)
                }
                val appInfo = packageInfo.applicationInfo ?: return@launch

                val appInfoData = AppInfo(
                    packageName = packageInfo.packageName,
                    appName = appInfo.loadLabel(packageManager).toString(),
                    icon = appInfo.loadIcon(packageManager),
                    versionName = packageInfo.versionName ?: "Unknown",
                    versionCode = packageInfo.longVersionCode,
                    isSystemApp = (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0,
                    installTime = packageInfo.firstInstallTime,
                    updateTime = packageInfo.lastUpdateTime
                )

                _appInfo.postValue(appInfoData)
            } catch (e: Exception) {
                _error.value = "Fehler beim Laden der App-Informationen: ${e.message}"
            }
        }
    }

    /**
     * Load app permissions with status
     */
    fun loadAppPermissions() {
        viewModelScope.launch {
            try {
                val packageManager = getApplication<Application>().packageManager
                val packageInfo = withContext(Dispatchers.IO) {
                    packageManager.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
                }

                val requestedPermissions = packageInfo.requestedPermissions ?: emptyArray()
                val permissionsList = requestedPermissions.mapNotNull { permission ->
                    try {
                        val permissionInfo = packageManager.getPermissionInfo(permission, 0)
                        val isGranted = checkPermissionStatus(packageManager, permission, permissionInfo)
                        val permissionType = determinePermissionType(permissionInfo)

                        PermissionsFragment.PermissionItem(
                            name = permission,
                            label = permissionInfo.loadLabel(packageManager).toString(),
                            description = permissionInfo.loadDescription(packageManager)?.toString() ?: "",
                            isGranted = isGranted,
                            isRequested = true,
                            permissionType = permissionType
                        )
                    } catch (e: Exception) {
                        null
                    }
                }

                _permissions.postValue(permissionsList)
            } catch (e: Exception) {
                _error.value = "Fehler beim Laden der Berechtigungen: ${e.message}"
                _permissions.postValue(emptyList())
            }
        }
    }

    /**
     * Load traffic data from database and NetworkStatsManager
     */
    fun loadTrafficData() {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                // Load from database first (cached data)
                loadTrafficStatisticsFromDatabase()

                // Then try to get current data from NetworkStatsManager
                withContext(Dispatchers.IO) {
                    val currentTraffic = networkStatsHelper.getCurrentTrafficForApp(packageName)

                    if (currentTraffic != null) {
                        val uid = networkStatsHelper.getUidForPackage(packageName)

                        if (uid != null) {
                            val now = System.currentTimeMillis()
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

                            // Reload statistics after inserting
                            loadTrafficStatisticsFromDatabase()
                        }
                    }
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

    /**
     * Load traffic statistics from database
     */
    private suspend fun loadTrafficStatisticsFromDatabase() {
        try {
            // Get statistics for last 30 days
            val endTime = System.currentTimeMillis()
            val startTime = endTime - (30 * 24 * 60 * 60 * 1000L)

            val statistics = withContext(Dispatchers.IO) {
                repository.getTrafficStatistics(packageName, startTime, endTime)
            }

            _trafficStatistics.postValue(statistics)
        } catch (e: Exception) {
            _error.value = "Fehler beim Laden der Traffic-Statistiken: ${e.message}"
        }
    }

    /**
     * Get traffic statistics for a specific time range
     */
    fun getTrafficStatisticsForRange(startTime: Long, endTime: Long) {
        viewModelScope.launch {
            try {
                val statistics = withContext(Dispatchers.IO) {
                    repository.getTrafficStatistics(packageName, startTime, endTime)
                }
                _trafficStatistics.postValue(statistics)
            } catch (e: Exception) {
                _error.value = "Fehler beim Laden der Traffic-Statistiken: ${e.message}"
            }
        }
    }

    /**
     * Refresh all data
     */
    fun refresh() {
        loadAppInfo()
        loadAppPermissions()
        loadTrafficData()
    }

    /**
     * Check if a permission is granted for the target app
     */
    private fun checkPermissionStatus(
        packageManager: PackageManager,
        permission: String,
        permissionInfo: PermissionInfo
    ): Boolean {
        val checkResult = packageManager.checkPermission(permission, packageName)

        return when (checkResult) {
            PackageManager.PERMISSION_GRANTED -> true
            PackageManager.PERMISSION_DENIED -> false
            else -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val protectionLevel = permissionInfo.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE
                    val isDangerous = protectionLevel == PermissionInfo.PROTECTION_DANGEROUS

                    if (isDangerous) {
                        // For runtime permissions, we can't reliably check the status
                        false
                    } else {
                        checkResult == PackageManager.PERMISSION_GRANTED
                    }
                } else {
                    checkResult == PackageManager.PERMISSION_GRANTED
                }
            }
        }
    }

    /**
     * Determine if permission is runtime or install-time
     */
    private fun determinePermissionType(permissionInfo: PermissionInfo): PermissionsFragment.PermissionType {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val protectionLevel = permissionInfo.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE
            return when (protectionLevel) {
                PermissionInfo.PROTECTION_DANGEROUS -> PermissionsFragment.PermissionType.RUNTIME
                PermissionInfo.PROTECTION_NORMAL,
                PermissionInfo.PROTECTION_SIGNATURE,
                PermissionInfo.PROTECTION_SIGNATURE_OR_SYSTEM -> PermissionsFragment.PermissionType.INSTALL_TIME
                else -> PermissionsFragment.PermissionType.UNKNOWN
            }
        } else {
            return PermissionsFragment.PermissionType.INSTALL_TIME
        }
    }

    /**
     * Get network type (simplified)
     */
    private fun getNetworkType(): String {
        return try {
            val connectivityManager = getApplication<Application>().getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val network = connectivityManager?.activeNetwork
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
    
    /**
     * Get network name using advanced NetworkDetectionUtils
     */
    private suspend fun getNetworkName(): String? {
        return try {
            NetworkDetectionUtils.getNetworkName(getApplication())
        } catch (e: Exception) {
            "Unbekanntes Netzwerk"
        }
    }

}
