package alie.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import alie.data.preferences.AppPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = AppPreferences(application)

    // Monitoring preferences
    val autoStartMonitoring: Flow<Boolean> = preferences.autoStartMonitoring
    val aggregationInterval: Flow<Int> = preferences.aggregationInterval
    val trafficHistoryDays: Flow<Int> = preferences.trafficHistoryDays
    val monitorSystemApps: Flow<Boolean> = preferences.monitorSystemApps
    val notificationEnabled: Flow<Boolean> = preferences.notificationEnabled

    // Privacy preferences
    val autoDeleteOldData: Flow<Boolean> = preferences.autoDeleteOldData
    val deleteDataAfterDays: Flow<Int> = preferences.deleteDataAfterDays
    val anonymizeData: Flow<Boolean> = preferences.anonymizeData
    val shareUsageStats: Flow<Boolean> = preferences.shareUsageStats

    // Export/Import preferences
    val lastExportTime: Flow<Long> = preferences.lastExportTime
    val autoExportEnabled: Flow<Boolean> = preferences.autoExportEnabled
    val exportIntervalDays: Flow<Int> = preferences.exportIntervalDays

    fun setAutoStartMonitoring(value: Boolean) {
        viewModelScope.launch {
            preferences.setAutoStartMonitoring(value)
        }
    }

    fun setAggregationInterval(seconds: Int) {
        viewModelScope.launch {
            preferences.setAggregationInterval(seconds)
        }
    }

    fun setTrafficHistoryDays(days: Int) {
        viewModelScope.launch {
            preferences.setTrafficHistoryDays(days)
        }
    }

    fun setMonitorSystemApps(value: Boolean) {
        viewModelScope.launch {
            preferences.setMonitorSystemApps(value)
        }
    }

    fun setNotificationEnabled(value: Boolean) {
        viewModelScope.launch {
            preferences.setNotificationEnabled(value)
        }
    }

    fun setAutoDeleteOldData(value: Boolean) {
        viewModelScope.launch {
            preferences.setAutoDeleteOldData(value)
        }
    }

    fun setDeleteDataAfterDays(days: Int) {
        viewModelScope.launch {
            preferences.setDeleteDataAfterDays(days)
        }
    }

    fun setAnonymizeData(value: Boolean) {
        viewModelScope.launch {
            preferences.setAnonymizeData(value)
        }
    }

    fun setShareUsageStats(value: Boolean) {
        viewModelScope.launch {
            preferences.setShareUsageStats(value)
        }
    }

    fun setAutoExportEnabled(value: Boolean) {
        viewModelScope.launch {
            preferences.setAutoExportEnabled(value)
        }
    }

    fun setExportIntervalDays(days: Int) {
        viewModelScope.launch {
            preferences.setExportIntervalDays(days)
        }
    }

    fun setLastExportTime(timestamp: Long) {
        viewModelScope.launch {
            preferences.setLastExportTime(timestamp)
        }
    }
}
