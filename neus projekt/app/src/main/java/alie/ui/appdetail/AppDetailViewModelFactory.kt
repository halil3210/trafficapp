package alie.ui.appdetail

import android.app.Application
import androidx.lifecycle.ViewModelProvider
import alie.data.database.TrafficDatabase
import alie.data.repository.TrafficRepository
import alie.utils.NetworkStatsHelper

class AppDetailViewModelFactory(
    private val application: Application,
    private val packageName: String
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AppDetailViewModel::class.java)) {
            val database = TrafficDatabase.getDatabase(application)
            val repository = TrafficRepository(database.trafficDao())
            val networkStatsHelper = NetworkStatsHelper(application)
            
            return AppDetailViewModel(application, packageName, repository, networkStatsHelper) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
