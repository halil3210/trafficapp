package alie

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import alie.utils.NotificationHelper

class TrafficMonitorApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        // Enable Material You dynamic colors
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        
        // Initialize notification channels
        NotificationHelper.initializeChannels(this)
    }
}
