package alie.ui.blocking

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import alie.data.database.TrafficDatabase
import alie.data.model.BlockedApp
import alie.data.model.BlockingRule
import alie.data.repository.BlockingRepository
import alie.utils.NotificationHelper
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class BlockingViewModel(application: Application) : AndroidViewModel(application) {

    private val database = TrafficDatabase.getDatabase(application)
    private val repository = BlockingRepository(database.blockingDao())

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun getAllBlockedApps(): Flow<List<BlockedApp>> {
        return repository.getAllBlockedApps()
    }

    fun getAllWhitelistedApps(): Flow<List<BlockedApp>> {
        return repository.getAllWhitelistedApps()
    }

    fun getRulesForApp(packageName: String): Flow<List<BlockingRule>> {
        return repository.getRulesForApp(packageName)
    }

    fun getAllActiveRules(): Flow<List<BlockingRule>> {
        return repository.getAllActiveRules()
    }

    fun blockApp(packageName: String) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                repository.blockApp(packageName)
                
                // Show notification
                val packageManager = getApplication<Application>().packageManager
                val appName = try {
                    val appInfo = packageManager.getApplicationInfo(packageName, 0)
                    packageManager.getApplicationLabel(appInfo).toString()
                } catch (e: Exception) {
                    packageName
                }
                
                NotificationHelper.showBlockedAppNotification(
                    getApplication(),
                    packageName,
                    appName,
                    "App wurde blockiert"
                )
            } catch (e: Exception) {
                _error.value = "Fehler beim Blockieren der App: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun unblockApp(packageName: String) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                repository.unblockApp(packageName)
                
                // Cancel notification if exists
                NotificationHelper.cancelBlockedAppNotification(getApplication(), packageName)
            } catch (e: Exception) {
                _error.value = "Fehler beim Entsperren der App: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun toggleAppBlocking(packageName: String) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                repository.toggleAppBlocking(packageName)
            } catch (e: Exception) {
                _error.value = "Fehler beim Umschalten: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun whitelistApp(packageName: String) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                repository.whitelistApp(packageName)
            } catch (e: Exception) {
                _error.value = "Fehler beim Whitelisten: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun addTimeBasedRule(
        packageName: String,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        daysOfWeek: List<Int>
    ) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                repository.addTimeBasedRule(
                    packageName, startHour, startMinute,
                    endHour, endMinute, daysOfWeek
                )
            } catch (e: Exception) {
                _error.value = "Fehler beim Erstellen der Zeitregel: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun addNetworkBasedRule(
        packageName: String,
        blockOnWifi: Boolean,
        blockOnMobile: Boolean
    ) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                repository.addNetworkBasedRule(packageName, blockOnWifi, blockOnMobile)
            } catch (e: Exception) {
                _error.value = "Fehler beim Erstellen der Netzwerkregel: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun deleteRule(rule: BlockingRule) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                repository.deleteRule(rule)
            } catch (e: Exception) {
                _error.value = "Fehler beim Löschen der Regel: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun setRuleActive(ruleId: Long, isActive: Boolean) {
        viewModelScope.launch {
            try {
                repository.setRuleActive(ruleId, isActive)
            } catch (e: Exception) {
                _error.value = "Fehler beim Aktivieren/Deaktivieren: ${e.message}"
            }
        }
    }
}
