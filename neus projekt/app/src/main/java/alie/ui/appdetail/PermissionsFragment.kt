package alie.ui.appdetail

import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import alie.R
import alie.ui.appdetail.adapter.PermissionAdapter

class PermissionsFragment : Fragment() {

    private lateinit var adapter: PermissionAdapter
    private lateinit var packageName: String
    private var fragmentView: View? = null

    companion object {
        fun newInstance(packageName: String): PermissionsFragment {
            return PermissionsFragment().apply {
                arguments = Bundle().apply {
                    putString("packageName", packageName)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        packageName = arguments?.getString("packageName") ?: ""
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_permissions, container, false)
        fragmentView = view
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        loadPermissions()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        fragmentView = null
    }

    private fun setupRecyclerView() {
        adapter = PermissionAdapter { permission ->
            openPermissionSettings(permission)
        }
        val recyclerView = fragmentView?.findViewById<RecyclerView>(R.id.recyclerView)
        recyclerView?.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@PermissionsFragment.adapter
        }
    }
    
    /**
     * Open app settings to manage permissions
     */
    private fun openPermissionSettings(permission: PermissionItem) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // Android 8.0+: Try to open app-specific permission settings
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            } else {
                // Android < 8.0: Open general app settings
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            }
        } catch (e: Exception) {
            // Fallback: Try to open general app settings
            try {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            } catch (e2: Exception) {
                Toast.makeText(
                    requireContext(),
                    "Einstellungen konnten nicht geöffnet werden",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun loadPermissions() {
        try {
            val packageManager = requireContext().packageManager
            val packageInfo = packageManager.getPackageInfo(
                packageName,
                PackageManager.GET_PERMISSIONS
            )

            val requestedPermissions = packageInfo.requestedPermissions

            val permissions = requestedPermissions?.mapIndexedNotNull { index, permission ->
                try {
                    val permissionInfo = packageManager.getPermissionInfo(permission, 0)
                    
                    // If permission is in requestedPermissions list, it's requested
                    val isRequested = true
                    
                    // Check if permission is actually granted using PackageManager.checkPermission
                    val isGranted = checkPermissionStatus(packageManager, permission, permissionInfo)
                    
                    // Determine permission type
                    val permissionType = determinePermissionType(permissionInfo)

                    PermissionItem(
                        name = permission,
                        label = permissionInfo.loadLabel(packageManager).toString(),
                        description = permissionInfo.loadDescription(packageManager)?.toString() ?: "",
                        isGranted = isGranted,
                        isRequested = isRequested,
                        permissionType = permissionType
                    )
                } catch (e: Exception) {
                    // Skip permissions that can't be loaded
                    null
                }
            } ?: emptyList()

            adapter.submitList(permissions)

            val emptyState = fragmentView?.findViewById<TextView>(R.id.emptyState)
            emptyState?.visibility = if (permissions.isEmpty()) View.VISIBLE else View.GONE

        } catch (e: Exception) {
            val emptyState = fragmentView?.findViewById<TextView>(R.id.emptyState)
            emptyState?.visibility = View.VISIBLE
            emptyState?.text = getString(R.string.no_permissions)
        }
    }

    /**
     * Check if a permission is granted for the target app
     */
    private fun checkPermissionStatus(
        packageManager: PackageManager,
        permission: String,
        permissionInfo: PermissionInfo
    ): Boolean {
        // For install-time permissions (pre-Android 6.0 or normal permissions)
        // We can check directly with PackageManager
        val checkResult = packageManager.checkPermission(permission, packageName)
        
        return when (checkResult) {
            PackageManager.PERMISSION_GRANTED -> true
            PackageManager.PERMISSION_DENIED -> false
            else -> {
                // For runtime permissions (dangerous permissions on Android 6.0+)
                // We can only check if the permission is declared, not if it's granted at runtime
                // This is a security limitation - apps can't query other apps' runtime permission status
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    // Check if it's a dangerous permission (runtime permission)
                    val protectionLevel = permissionInfo.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE
                    val isDangerous = protectionLevel == PermissionInfo.PROTECTION_DANGEROUS
                    
                    if (isDangerous) {
                        // For runtime permissions, we can't reliably check the status of other apps
                        // This is a security limitation - apps can't query other apps' runtime permission status
                        // We can only check if the permission was requested, not if it's granted
                        // Use requestedPermissionsFlags to check if permission was requested
                        false // Default to false (unknown status)
                    } else {
                        // For normal/signature permissions, checkPermission works
                        checkResult == PackageManager.PERMISSION_GRANTED
                    }
                } else {
                    // Pre-Android 6.0: all permissions are install-time
                    checkResult == PackageManager.PERMISSION_GRANTED
                }
            }
        }
    }

    /**
     * Determine if permission is runtime or install-time
     */
    private fun determinePermissionType(permissionInfo: PermissionInfo): PermissionType {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val protectionLevel = permissionInfo.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE
            return when (protectionLevel) {
                PermissionInfo.PROTECTION_DANGEROUS -> PermissionType.RUNTIME
                PermissionInfo.PROTECTION_NORMAL,
                PermissionInfo.PROTECTION_SIGNATURE,
                PermissionInfo.PROTECTION_SIGNATURE_OR_SYSTEM -> PermissionType.INSTALL_TIME
                else -> PermissionType.UNKNOWN
            }
        } else {
            // Pre-Android 6.0: all permissions are install-time
            return PermissionType.INSTALL_TIME
        }
    }

    data class PermissionItem(
        val name: String,
        val label: String,
        val description: String,
        val isGranted: Boolean,
        val isRequested: Boolean = true,
        val permissionType: PermissionType = PermissionType.UNKNOWN
    )

    enum class PermissionType {
        RUNTIME,      // Dangerous permissions (require runtime grant on Android 6.0+)
        INSTALL_TIME, // Normal/signature permissions (granted at install)
        UNKNOWN       // Unknown type
    }
}
