package alie

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import alie.utils.AccessibilityUtils
import alie.utils.NetworkDetectionUtils
import alie.utils.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class TrafficMonitorApplication : Application() {

    // Application scope for background operations
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // Global live traffic updates for UI components
    private val _liveTrafficUpdates = MutableSharedFlow<Map<String, Pair<Long, Long>>>(
        replay = 1,
        extraBufferCapacity = 1
    )
    val liveTrafficUpdates: SharedFlow<Map<String, Pair<Long, Long>>> = _liveTrafficUpdates.asSharedFlow()

    // Method for monitoring service to send live traffic updates
    fun sendLiveTrafficUpdate(trafficMap: Map<String, Pair<Long, Long>>) {
        _liveTrafficUpdates.tryEmit(trafficMap)
    }

    override fun onCreate() {
        super.onCreate()


        // Enable Material You dynamic colors
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

        // Initialize notification channels
        NotificationHelper.initializeChannels(this)

        // Initialize network detection monitoring
        NetworkDetectionUtils.initialize(this, applicationScope)
    }

    override fun onTerminate() {
        super.onTerminate()
        // Cleanup network monitoring
        NetworkDetectionUtils.cleanup(this)
        applicationScope.cancel()
    }
}
