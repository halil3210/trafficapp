package alie.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "app_preferences")

class AppPreferences(private val context: Context) {

    companion object {
        // Monitoring preferences
        private val KEY_AUTO_START_MONITORING = booleanPreferencesKey("auto_start_monitoring")
        private val KEY_AGGREGATION_INTERVAL = intPreferencesKey("aggregation_interval") // in seconds
        private val KEY_TRAFFIC_HISTORY_DAYS = intPreferencesKey("traffic_history_days")
        private val KEY_MONITOR_SYSTEM_APPS = booleanPreferencesKey("monitor_system_apps")
        private val KEY_NOTIFICATION_ENABLED = booleanPreferencesKey("notification_enabled")
        
        // Privacy preferences
        private val KEY_AUTO_DELETE_OLD_DATA = booleanPreferencesKey("auto_delete_old_data")
        private val KEY_DELETE_DATA_AFTER_DAYS = intPreferencesKey("delete_data_after_days")
        private val KEY_ANONYMIZE_DATA = booleanPreferencesKey("anonymize_data")
        private val KEY_SHARE_USAGE_STATS = booleanPreferencesKey("share_usage_stats")
        
        // Export/Import preferences
        private val KEY_LAST_EXPORT_TIME = longPreferencesKey("last_export_time")
        private val KEY_AUTO_EXPORT_ENABLED = booleanPreferencesKey("auto_export_enabled")
        private val KEY_EXPORT_INTERVAL_DAYS = intPreferencesKey("export_interval_days")

        // Onboarding preferences
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }

    // Monitoring preferences
    val autoStartMonitoring: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_AUTO_START_MONITORING] ?: false
    }

    suspend fun setAutoStartMonitoring(value: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_AUTO_START_MONITORING] = value
        }
    }

    val aggregationInterval: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[KEY_AGGREGATION_INTERVAL] ?: 5 // Default: 5 seconds
    }

    suspend fun setAggregationInterval(seconds: Int) {
        context.dataStore.edit { preferences ->
            preferences[KEY_AGGREGATION_INTERVAL] = seconds
        }
    }

    val trafficHistoryDays: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[KEY_TRAFFIC_HISTORY_DAYS] ?: 30 // Default: 30 days
    }

    suspend fun setTrafficHistoryDays(days: Int) {
        context.dataStore.edit { preferences ->
            preferences[KEY_TRAFFIC_HISTORY_DAYS] = days
        }
    }

    val monitorSystemApps: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_MONITOR_SYSTEM_APPS] ?: false
    }

    suspend fun setMonitorSystemApps(value: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_MONITOR_SYSTEM_APPS] = value
        }
    }

    val notificationEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_NOTIFICATION_ENABLED] ?: true
    }

    suspend fun setNotificationEnabled(value: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_NOTIFICATION_ENABLED] = value
        }
    }

    // Custom notification settings
    private val KEY_NOTIFY_BLOCKED_APPS = booleanPreferencesKey("notify_blocked_apps")
    private val KEY_NOTIFY_TRAFFIC_WARNINGS = booleanPreferencesKey("notify_traffic_warnings")
    private val KEY_NOTIFY_VPN_STATUS = booleanPreferencesKey("notify_vpn_status")
    private val KEY_NOTIFY_HIGH_TRAFFIC = booleanPreferencesKey("notify_high_traffic")
    private val KEY_TRAFFIC_WARNING_THRESHOLD = longPreferencesKey("traffic_warning_threshold")

    val notifyBlockedApps: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_NOTIFY_BLOCKED_APPS] ?: true
    }

    val notifyTrafficWarnings: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_NOTIFY_TRAFFIC_WARNINGS] ?: true
    }

    val notifyVpnStatus: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_NOTIFY_VPN_STATUS] ?: false
    }

    val notifyHighTraffic: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_NOTIFY_HIGH_TRAFFIC] ?: true
    }

    val trafficWarningThreshold: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[KEY_TRAFFIC_WARNING_THRESHOLD] ?: (100 * 1024 * 1024L) // 100 MB default
    }

    suspend fun setNotifyBlockedApps(value: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_NOTIFY_BLOCKED_APPS] = value
        }
    }

    suspend fun setNotifyTrafficWarnings(value: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_NOTIFY_TRAFFIC_WARNINGS] = value
        }
    }

    suspend fun setNotifyVpnStatus(value: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_NOTIFY_VPN_STATUS] = value
        }
    }

    suspend fun setNotifyHighTraffic(value: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_NOTIFY_HIGH_TRAFFIC] = value
        }
    }

    suspend fun setTrafficWarningThreshold(bytes: Long) {
        context.dataStore.edit { preferences ->
            preferences[KEY_TRAFFIC_WARNING_THRESHOLD] = bytes
        }
    }

    // Privacy preferences
    val autoDeleteOldData: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_AUTO_DELETE_OLD_DATA] ?: false
    }

    suspend fun setAutoDeleteOldData(value: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_AUTO_DELETE_OLD_DATA] = value
        }
    }

    val deleteDataAfterDays: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[KEY_DELETE_DATA_AFTER_DAYS] ?: 90 // Default: 90 days
    }

    suspend fun setDeleteDataAfterDays(days: Int) {
        context.dataStore.edit { preferences ->
            preferences[KEY_DELETE_DATA_AFTER_DAYS] = days
        }
    }

    val anonymizeData: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_ANONYMIZE_DATA] ?: false
    }

    suspend fun setAnonymizeData(value: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_ANONYMIZE_DATA] = value
        }
    }

    val shareUsageStats: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_SHARE_USAGE_STATS] ?: false
    }

    suspend fun setShareUsageStats(value: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_SHARE_USAGE_STATS] = value
        }
    }

    // Export/Import preferences
    val lastExportTime: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[KEY_LAST_EXPORT_TIME] ?: 0L
    }

    suspend fun setLastExportTime(timestamp: Long) {
        context.dataStore.edit { preferences ->
            preferences[KEY_LAST_EXPORT_TIME] = timestamp
        }
    }

    val autoExportEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_AUTO_EXPORT_ENABLED] ?: false
    }

    suspend fun setAutoExportEnabled(value: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_AUTO_EXPORT_ENABLED] = value
        }
    }

    val exportIntervalDays: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[KEY_EXPORT_INTERVAL_DAYS] ?: 7 // Default: 7 days
    }

    suspend fun setExportIntervalDays(days: Int) {
        context.dataStore.edit { preferences ->
            preferences[KEY_EXPORT_INTERVAL_DAYS] = days
        }
    }

    // Onboarding preferences
    val onboardingCompleted: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_ONBOARDING_COMPLETED] ?: false
    }

    suspend fun setOnboardingCompleted(value: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_ONBOARDING_COMPLETED] = value
        }
    }
}
