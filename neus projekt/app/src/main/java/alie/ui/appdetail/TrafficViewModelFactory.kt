package alie.ui.appdetail

import android.app.Application
import androidx.lifecycle.ViewModelProvider
import alie.data.repository.TrafficRepository
import alie.utils.NetworkStatsHelper

class TrafficViewModelFactory(
    private val application: Application,
    private val repository: TrafficRepository,
    private val networkStatsHelper: NetworkStatsHelper
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TrafficViewModel::class.java)) {
            return TrafficViewModel(application, repository, networkStatsHelper) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
