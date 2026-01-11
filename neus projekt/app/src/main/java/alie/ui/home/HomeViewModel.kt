package alie.ui.home

import android.app.Application
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import alie.data.database.TrafficDatabase
import alie.data.model.AppInfo
import alie.data.repository.TrafficRepository
import alie.TrafficMonitorApplication

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val trafficMonitorApp = application as TrafficMonitorApplication

    private val _apps = MutableLiveData<List<AppInfo>>()
    val apps: LiveData<List<AppInfo>> = _apps
    
    private val _allApps = MutableLiveData<List<AppInfo>>()
    private val _searchQuery = MutableLiveData<String>("")
    
    fun setSearchQuery(query: String) {
        _searchQuery.value = query
        filterApps()
    }
    
    private fun filterApps() {
        val query = _searchQuery.value?.lowercase() ?: ""
        val allAppsList = _allApps.value ?: emptyList()
        
        if (query.isEmpty()) {
            _apps.value = allAppsList
        } else {
            val filtered = allAppsList.filter { app ->
                app.appName.lowercase().contains(query) ||
                app.packageName.lowercase().contains(query)
            }
            _apps.value = filtered
        }
    }

    private val _isLoading = MutableLiveData<Boolean>()
    val isLoading: LiveData<Boolean> = _isLoading

    // Live traffic data per app
    private val _appTrafficData = MutableStateFlow<Map<String, Pair<Long, Long>>>(emptyMap())
    val appTrafficData: StateFlow<Map<String, Pair<Long, Long>>> = _appTrafficData.asStateFlow()

    private lateinit var repository: TrafficRepository

    fun loadInstalledApps(packageManager: PackageManager) {
        viewModelScope.launch {
            _isLoading.value = true

            try {
                // Initialize repository
                val db = TrafficDatabase.getDatabase(getApplication())
                repository = TrafficRepository(db.trafficDao())

                val appList = withContext(Dispatchers.IO) {
                    packageManager.getInstalledPackages(PackageManager.GET_META_DATA)
                        .mapNotNull { packageInfo ->
                            try {
                                val appInfo = packageInfo.applicationInfo ?: return@mapNotNull null

                                // Skip system apps if desired (optional)
                                if ((appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0) {
                                    return@mapNotNull null
                                }

                                AppInfo(
                                    packageName = packageInfo.packageName,
                                    appName = appInfo.loadLabel(packageManager).toString(),
                                    icon = appInfo.loadIcon(packageManager),
                                    versionName = packageInfo.versionName ?: "Unknown",
                                    versionCode = packageInfo.longVersionCode,
                                    isSystemApp = (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0,
                                    installTime = packageInfo.firstInstallTime,
                                    updateTime = packageInfo.lastUpdateTime
                                )
                            } catch (e: Exception) {
                                null // Skip apps with errors
                            }
                        }
                        .sortedBy { it.appName.lowercase() }
                }

                _allApps.value = appList
                _apps.value = appList

                // Start observing traffic data for all apps
                observeTrafficDataForApps(appList.map { it.packageName })

                // Start observing live traffic updates from monitoring service
                observeLiveTrafficUpdates()
            } catch (e: Exception) {
                _apps.value = emptyList()
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun observeLiveTrafficUpdates() {
        viewModelScope.launch {
            trafficMonitorApp.liveTrafficUpdates.collect { liveTraffic: Map<String, Pair<Long, Long>> ->
                // Update the live traffic data
                _appTrafficData.value = liveTraffic
            }
        }
    }

    private fun observeTrafficDataForApps(packageNames: List<String>) {
        viewModelScope.launch {
            if (!::repository.isInitialized) return@launch

            // Combine flows for all apps
            val flows = packageNames.map { packageName ->
                combine(
                    repository.getTotalIncomingBytes(packageName),
                    repository.getTotalOutgoingBytes(packageName)
                ) { incoming, outgoing ->
                    packageName to Pair(incoming, outgoing)
                }
            }

            // Merge all flows and collect updates
            flows.merge().collect { (packageName, traffic) ->
                val currentData = _appTrafficData.value.toMutableMap()
                currentData[packageName] = traffic
                _appTrafficData.value = currentData
            }
        }
    }

    fun getTrafficForApp(packageName: String): Flow<Pair<Long, Long>> {
        return if (::repository.isInitialized) {
            combine(
                repository.getTotalIncomingBytes(packageName),
                repository.getTotalOutgoingBytes(packageName)
            ) { incoming, outgoing ->
                Pair(incoming, outgoing)
            }
        } else {
            flowOf(Pair(0L, 0L))
        }
    }
}
