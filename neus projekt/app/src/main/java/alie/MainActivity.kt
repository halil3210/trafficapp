package alie

import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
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
import alie.utils.VpnStatusHelper
import alie.utils.PermissionHelper

class MainActivity : AppCompatActivity() {

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var navView: NavigationView
    private lateinit var appBarConfiguration: AppBarConfiguration
    private lateinit var navController: NavController
    private var isVpnRunning = false

    // VPN permission request launcher
    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            startVpnService()
        } else {
            showSnackbar("VPN-Berechtigung verweigert")
            updateVpnMenuItem(false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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

        // Check VPN status
        checkVpnStatus()

        // Check permissions on startup
        checkPermissionsOnStartup()
    }

    override fun onResume() {
        super.onResume()
        // Re-check VPN status when activity resumes (e.g., returning from settings)
        checkVpnStatus()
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
                    toggleVpn()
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

    private fun toggleVpn() {
        if (isVpnRunning) {
            stopVpnService()
        } else {
            requestVpnPermission()
        }
    }

    private fun requestVpnPermission() {
        val vpnIntent = VpnService.prepare(this)
        if (vpnIntent != null) {
            // Request VPN permission
            vpnPermissionLauncher.launch(vpnIntent)
        } else {
            // Permission already granted, start VPN
            startVpnService()
        }
    }

    private fun startVpnService() {
        try {
            val intent = Intent(this, alie.services.TrafficMonitorVpnService::class.java)
            startService(intent)
            
            // Wait a bit for service to start, then check actual status
            // Use a handler to check status after a short delay
            val rootView = findViewById<View>(android.R.id.content)
            rootView?.postDelayed(Runnable {
                checkVpnStatus()
                if (isVpnRunning) {
                    showSnackbar("VPN-Service gestartet")
                } else {
                    showSnackbar("VPN-Service konnte nicht gestartet werden")
                }
            }, 500) // 500ms delay to allow service to start
        } catch (e: Exception) {
            showSnackbar("Fehler beim Starten des VPN-Services: ${e.message}")
            updateVpnMenuItem(false)
        }
    }

    private fun stopVpnService() {
        try {
            val intent = Intent(this, alie.services.TrafficMonitorVpnService::class.java).apply {
                action = alie.services.TrafficMonitorVpnService.ACTION_STOP_VPN
            }
            startService(intent)
            
            // Wait a bit for service to stop, then check actual status
            val rootView = findViewById<View>(android.R.id.content)
            rootView?.postDelayed(Runnable {
                checkVpnStatus()
                if (!isVpnRunning) {
                    showSnackbar("VPN-Service gestoppt")
                } else {
                    showSnackbar("VPN-Service konnte nicht gestoppt werden")
                }
            }, 500) // 500ms delay to allow service to stop
        } catch (e: Exception) {
            showSnackbar("Fehler beim Stoppen des VPN-Services: ${e.message}")
            checkVpnStatus() // Re-check status on error
        }
    }

    private fun checkVpnStatus() {
        // Check if VPN service is actually running
        isVpnRunning = VpnStatusHelper.isVpnServiceRunning(this)
        updateVpnMenuItem(isVpnRunning)
        
        // Log status for debugging
        android.util.Log.d("MainActivity", "VPN Status: ${VpnStatusHelper.getVpnStatusString(this)}")
    }

    private fun updateVpnMenuItem(isRunning: Boolean) {
        val menuItem = navView.menu.findItem(R.id.nav_vpn_toggle)
        menuItem?.apply {
            title = if (isRunning) {
                getString(R.string.vpn_stop)
            } else {
                getString(R.string.vpn_start)
            }
            // Change icon based on status
            setIcon(
                if (isRunning) {
                    android.R.drawable.ic_menu_close_clear_cancel
                } else {
                    android.R.drawable.ic_menu_upload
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
    }
