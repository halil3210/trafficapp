package alie.ui.visualization

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import alie.data.repository.TrafficRepository

class TrafficVisualizationViewModelFactory(
    private val application: Application,
    private val repository: TrafficRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TrafficVisualizationViewModel::class.java)) {
            return TrafficVisualizationViewModel(application, repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
