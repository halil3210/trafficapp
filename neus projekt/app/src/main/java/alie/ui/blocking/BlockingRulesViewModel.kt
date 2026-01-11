package alie.ui.blocking

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import alie.data.database.TrafficDatabase
import alie.data.model.BlockingRule
import alie.data.repository.BlockingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class BlockingRulesViewModel(application: Application) : AndroidViewModel(application) {

    private val database = TrafficDatabase.getDatabase(application)
    private val repository = BlockingRepository(database.blockingDao())

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun getRulesForApp(packageName: String): Flow<List<BlockingRule>> {
        return repository.getRulesForApp(packageName)
    }

    suspend fun addRule(rule: BlockingRule) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                _error.value = null
                repository.addRule(rule)
            } catch (e: Exception) {
                _error.value = "Fehler beim Hinzufügen der Regel: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    suspend fun updateRule(rule: BlockingRule) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                _error.value = null
                repository.updateRule(rule)
            } catch (e: Exception) {
                _error.value = "Fehler beim Aktualisieren der Regel: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    suspend fun deleteRule(rule: BlockingRule) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                _error.value = null
                repository.deleteRule(rule)
            } catch (e: Exception) {
                _error.value = "Fehler beim Löschen der Regel: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    suspend fun toggleRuleActive(rule: BlockingRule) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                _error.value = null
                val updatedRule = rule.copy(
                    isActive = !rule.isActive,
                    updatedAt = System.currentTimeMillis()
                )
                repository.updateRule(updatedRule)
            } catch (e: Exception) {
                _error.value = "Fehler beim Ändern des Regel-Status: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    suspend fun addTimeBasedRule(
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
                _error.value = null
                repository.addTimeBasedRule(
                    packageName,
                    startHour,
                    startMinute,
                    endHour,
                    endMinute,
                    daysOfWeek
                )
            } catch (e: Exception) {
                _error.value = "Fehler beim Hinzufügen der Zeit-Regel: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    suspend fun addNetworkBasedRule(
        packageName: String,
        blockOnWifi: Boolean,
        blockOnMobile: Boolean
    ) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                _error.value = null
                repository.addNetworkBasedRule(
                    packageName,
                    blockOnWifi,
                    blockOnMobile
                )
            } catch (e: Exception) {
                _error.value = "Fehler beim Hinzufügen der Netzwerk-Regel: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }
}

