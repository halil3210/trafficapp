package alie

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.navigation.NavController
import androidx.navigation.findNavController
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.navigateUp
import androidx.navigation.ui.setupActionBarWithNavController
import androidx.navigation.ui.setupWithNavController
import com.google.android.material.navigation.NavigationView
import com.google.android.material.snackbar.Snackbar
import alie.R
import alie.data.preferences.AppPreferences
import alie.utils.AccessibilityUtils
import alie.utils.PermissionHelper
import alie.services.TrafficMonitorService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class MainActivity : AppCompatActivity() {

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var navView: NavigationView
    private lateinit var appBarConfiguration: AppBarConfiguration
    private lateinit var navController: NavController
    private var isMonitoringActive = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Apply high contrast theme if enabled
        applyHighContrastThemeIfNeeded()

        setContentView(R.layout.activity_main)

        // Initialize views
        drawerLayout = findViewById(R.id.drawer_layout)
        navView = findViewById(R.id.nav_view)

        // Setup Toolbar
        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)

        // Setup Navigation
        setupNavigation()

        // Setup Drawer Menu
        setupDrawerMenu()

        // Check monitoring status
        checkMonitoringStatus()

        // Handle widget intents
        handleIntent(intent)

        // Check if onboarding is needed
        checkOnboardingStatus()

        // Check permissions on startup
        checkPermissionsOnStartup()

        // Setup accessibility features
        setupAccessibility()
    }

    override fun onResume() {
        super.onResume()
        // Re-check monitoring status when activity resumes
        checkMonitoringStatus()
    }

    private fun setupNavigation() {
        // Get NavController from NavHostFragment
        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment_content_main) as androidx.navigation.fragment.NavHostFragment
        navController = navHostFragment.navController

        // Configure AppBarConfiguration with top-level destinations
        appBarConfiguration = AppBarConfiguration(
            setOf(R.id.homeFragment, R.id.blockingFragment, R.id.visualizationFragment, R.id.settingsFragment),
            drawerLayout
        )

        // Setup ActionBar with NavController
        setupActionBarWithNavController(navController, appBarConfiguration)

        // Note: Manual navigation handling in setupDrawerMenu() instead of setupWithNavController
        // because we have custom menu items (VPN toggle) that don't navigate to fragments
    }

    private fun setupDrawerMenu() {
        navView.setNavigationItemSelectedListener { menuItem ->
            when (menuItem.itemId) {
                R.id.nav_home -> {
                    // Navigate to home if not already there
                    if (navController.currentDestination?.id != R.id.homeFragment) {
                        navController.navigate(R.id.homeFragment)
                    }
                    drawerLayout.closeDrawer(GravityCompat.START)
                    true
                }
                R.id.nav_blocking -> {
                    // Navigate to blocking fragment
                    if (navController.currentDestination?.id != R.id.blockingFragment) {
                        navController.navigate(R.id.blockingFragment)
                    }
                    drawerLayout.closeDrawer(GravityCompat.START)
                    true
                }
                R.id.nav_visualization -> {
                    // Navigate to visualization fragment
                    if (navController.currentDestination?.id != R.id.visualizationFragment) {
                        navController.navigate(R.id.visualizationFragment)
                    }
                    drawerLayout.closeDrawer(GravityCompat.START)
                    true
                }
                R.id.nav_settings -> {
                    // Navigate to settings fragment
                    if (navController.currentDestination?.id != R.id.settingsFragment) {
                        navController.navigate(R.id.settingsFragment)
                    }
                    drawerLayout.closeDrawer(GravityCompat.START)
                    true
                }
                R.id.nav_vpn_toggle -> {
                    toggleMonitoring()
                    drawerLayout.closeDrawer(GravityCompat.START)
                    true
                }
                else -> {
                    drawerLayout.closeDrawer(GravityCompat.START)
                    false
                }
            }
        }
    }

    /**
     * Toggle traffic monitoring service
     */
    private fun toggleMonitoring() {
        if (isMonitoringActive) {
            stopMonitoringService()
        } else {
            startMonitoringService()
        }
    }

    private fun startMonitoringService() {
        try {
            val intent = Intent(this, TrafficMonitorService::class.java).apply {
                action = TrafficMonitorService.ACTION_START_MONITORING
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            
            val rootView = findViewById<View>(android.R.id.content)
            rootView?.postDelayed(Runnable {
                checkMonitoringStatus()
                if (isMonitoringActive) {
                    showSnackbar("Traffic-Monitoring gestartet")
                } else {
                    showSnackbar("Traffic-Monitoring konnte nicht gestartet werden")
                }
            }, 500)
        } catch (e: Exception) {
            showSnackbar("Fehler beim Starten des Monitoring-Services: ${e.message}")
            updateMonitoringMenuItem(false)
        }
    }

    private fun stopMonitoringService() {
        try {
            val intent = Intent(this, TrafficMonitorService::class.java).apply {
                action = TrafficMonitorService.ACTION_STOP_MONITORING
            }
            startService(intent)
            
            val rootView = findViewById<View>(android.R.id.content)
            rootView?.postDelayed(Runnable {
                checkMonitoringStatus()
                if (!isMonitoringActive) {
                    showSnackbar("Traffic-Monitoring gestoppt")
                } else {
                    showSnackbar("Traffic-Monitoring konnte nicht gestoppt werden")
                }
            }, 500)
        } catch (e: Exception) {
            showSnackbar("Fehler beim Stoppen des Monitoring-Services: ${e.message}")
            checkMonitoringStatus()
        }
    }

    private fun checkMonitoringStatus() {
        // Check if monitoring service is running
        val activityManager = getSystemService(android.app.ActivityManager::class.java)
        val runningServices = activityManager.getRunningServices(Integer.MAX_VALUE)
        
        isMonitoringActive = runningServices.any { service ->
            service.service.className == TrafficMonitorService::class.java.name
        }
        
        updateMonitoringMenuItem(isMonitoringActive)
        android.util.Log.d("MainActivity", "Monitoring Status: $isMonitoringActive")
    }

    private fun updateMonitoringMenuItem(isActive: Boolean) {
        val menuItem = navView.menu.findItem(R.id.nav_vpn_toggle)
        menuItem?.apply {
            title = if (isActive) {
                getString(R.string.monitoring_stop)
            } else {
                getString(R.string.monitoring_start)
            }
            setIcon(
                if (isActive) {
                    R.drawable.ic_vpn_active
                } else {
                    R.drawable.ic_nav_vpn
                }
            )
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        // Handle navigation up button (hamburger icon)
        return navController.navigateUp(appBarConfiguration) || super.onSupportNavigateUp()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Close drawer if open, otherwise handle back navigation
        if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.closeDrawer(GravityCompat.START)
        } else {
            super.onBackPressed()
        }
    }

        private fun showSnackbar(message: String) {
            // Find the root view for Snackbar
            val rootView = findViewById<View>(android.R.id.content)
            Snackbar.make(rootView ?: drawerLayout, message, Snackbar.LENGTH_SHORT).show()
        }

        /**
         * Check permissions on startup and navigate to permission request if needed
         */
        private fun handleIntent(intent: Intent?) {
            intent?.let {
                // No widget actions to handle - widget removed
            }
        }

        override fun onNewIntent(intent: Intent) {
            super.onNewIntent(intent)
            handleIntent(intent)
        }

        private fun checkOnboardingStatus() {
            // Check if user has completed onboarding
            val onboardingCompleted = runBlocking {
                AppPreferences(this@MainActivity).onboardingCompleted.first()
            }

            if (onboardingCompleted.not()) {
                // Show onboarding instead of home
                navController.navigate(R.id.onboardingFragment)
            }
        }

        private fun checkPermissionsOnStartup() {
            // Check if critical permissions are missing
            val missingPermissions = PermissionHelper.getMissingPermissions(this)

            // Only show permission request if critical permissions are missing
            // and we're not already on the permission request fragment
            if (missingPermissions.contains(PermissionHelper.RequiredPermission.PACKAGE_USAGE_STATS)) {
                val currentDestination = navController.currentDestination?.id
                if (currentDestination != R.id.permissionRequestFragment) {
                    navController.navigate(R.id.permissionRequestFragment)
                }
            }
        }

        /**
         * Setup accessibility features for the app
         */
        private fun setupAccessibility() {
            // Enable important for accessibility for key navigation elements
            navView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES

            // Setup accessibility info for navigation drawer
            drawerLayout.contentDescription = getString(R.string.navigation_drawer_description)

            // Setup accessibility for toolbar
            val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
            toolbar.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            toolbar.contentDescription = getString(R.string.app_bar_description)

            // Log accessibility status for debugging
            val highContrastEnabled = AccessibilityUtils.isHighContrastEnabled(this)
            val largeTextEnabled = AccessibilityUtils.isLargeTextEnabled(this)
            val talkBackEnabled = AccessibilityUtils.isTalkBackEnabled(this)
            val fontScale = AccessibilityUtils.getFontScale(this)

            android.util.Log.d("Accessibility", "High Contrast: $highContrastEnabled, Large Text: $largeTextEnabled, TalkBack: $talkBackEnabled, Font Scale: $fontScale")
        }

        /**
         * Apply high contrast theme if the user has enabled high contrast in system settings
         */
        private fun applyHighContrastThemeIfNeeded() {
            if (AccessibilityUtils.isHighContrastEnabled(this)) {
                setTheme(R.style.Theme_TrafficMonitor_HighContrast)
            }
        }
    }
