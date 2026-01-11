package alie.ui.settings

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import alie.data.backup.BlockingRulesBackupManager
import alie.data.preferences.AppPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = AppPreferences(application)
    private val backupManager = BlockingRulesBackupManager(application)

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

    // Custom notification settings
    val notifyBlockedApps: Flow<Boolean> = preferences.notifyBlockedApps
    val notifyTrafficWarnings: Flow<Boolean> = preferences.notifyTrafficWarnings
    val notifyVpnStatus: Flow<Boolean> = preferences.notifyVpnStatus
    val notifyHighTraffic: Flow<Boolean> = preferences.notifyHighTraffic
    val trafficWarningThreshold: Flow<Long> = preferences.trafficWarningThreshold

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

    // Custom notification setters
    fun setNotifyBlockedApps(value: Boolean) {
        viewModelScope.launch {
            preferences.setNotifyBlockedApps(value)
        }
    }

    fun setNotifyTrafficWarnings(value: Boolean) {
        viewModelScope.launch {
            preferences.setNotifyTrafficWarnings(value)
        }
    }

    fun setNotifyVpnStatus(value: Boolean) {
        viewModelScope.launch {
            preferences.setNotifyVpnStatus(value)
        }
    }

    fun setNotifyHighTraffic(value: Boolean) {
        viewModelScope.launch {
            preferences.setNotifyHighTraffic(value)
        }
    }

    fun setTrafficWarningThreshold(bytes: Long) {
        viewModelScope.launch {
            preferences.setTrafficWarningThreshold(bytes)
        }
    }

    fun setLastExportTime(timestamp: Long) {
        viewModelScope.launch {
            preferences.setLastExportTime(timestamp)
        }
    }

    // Backup/Restore methods
    suspend fun createBlockingRulesBackup(uri: Uri? = null): Result<String> {
        return backupManager.createBackup(uri)
    }

    suspend fun restoreBlockingRulesBackup(uri: Uri): Result<String> {
        return backupManager.restoreBackup(uri)
    }

    fun getAvailableBackups(): List<BlockingRulesBackupManager.BackupInfo> {
        return backupManager.getBackupInfo()
    }

    fun cleanupOldBackups(keepCount: Int = 5) {
        backupManager.cleanupOldBackups(keepCount)
    }
}
