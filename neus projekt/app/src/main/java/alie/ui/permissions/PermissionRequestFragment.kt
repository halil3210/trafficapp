package alie.ui.permissions

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.launch
import alie.R
import alie.utils.PermissionHelper
import alie.ui.permissions.adapter.PermissionItemAdapter
import android.app.AppOpsManager
import android.content.Context

class PermissionRequestFragment : Fragment() {

    private var fragmentView: View? = null
    private lateinit var adapter: PermissionItemAdapter

    // Activity result launchers
    private val usageStatsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        checkPermissionsAndUpdateUI()
    }

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        checkPermissionsAndUpdateUI()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        checkPermissionsAndUpdateUI()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_permission_request, container, false)
        fragmentView = view
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupButtons()
        checkPermissionsAndUpdateUI()
    }

    override fun onResume() {
        super.onResume()
        // Re-check permissions when fragment resumes (user might have granted them)
        checkPermissionsAndUpdateUI()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        fragmentView = null
    }

    private fun setupRecyclerView() {
        adapter = PermissionItemAdapter(
            onRequestClick = { permission: PermissionHelper.RequiredPermission ->
                requestPermission(permission)
            }
        )

        val recyclerView = fragmentView?.findViewById<RecyclerView>(R.id.permissionsRecyclerView)
        recyclerView?.apply {
            layoutManager = LinearLayoutManager(requireContext())
            this.adapter = this@PermissionRequestFragment.adapter
        }
        adapter?.let { recyclerView?.adapter = it }
    }

    private fun setupButtons() {
        val skipButton = fragmentView?.findViewById<Button>(R.id.skipButton)
        skipButton?.setOnClickListener {
            // Navigate to home or close
            requireActivity().onBackPressed()
        }

        val continueButton = fragmentView?.findViewById<Button>(R.id.continueButton)
        continueButton?.setOnClickListener {
            // Check if critical permissions are granted
            if (PermissionHelper.hasAllCriticalPermissions(requireContext())) {
                requireActivity().onBackPressed()
            } else {
                // Show message that critical permissions are still missing
                android.widget.Toast.makeText(
                    requireContext(),
                    "Bitte gewähren Sie mindestens die Nutzungsstatistiken-Berechtigung",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun checkPermissionsAndUpdateUI() {
        val permissions = PermissionHelper.checkAllPermissions(requireContext())
        val permissionItems = permissions.map { (permission, status) ->
            PermissionItem(
                permission = permission,
                status = status,
                title = PermissionHelper.getPermissionTitle(permission),
                description = PermissionHelper.getPermissionDescription(permission)
            )
        }

        adapter?.submitList(permissionItems)

        // Update continue button state
        val continueButton = fragmentView?.findViewById<Button>(R.id.continueButton)
        val allGranted = permissions.all { it.value == PermissionHelper.PermissionStatus.GRANTED }
        continueButton?.isEnabled = allGranted || PermissionHelper.hasAllCriticalPermissions(requireContext())
    }

    private fun requestPermission(permission: PermissionHelper.RequiredPermission) {
        when (permission) {
            PermissionHelper.RequiredPermission.PACKAGE_USAGE_STATS -> {
                val intent = PermissionHelper.getUsageStatsSettingsIntent()
                usageStatsLauncher.launch(intent)
            }
            PermissionHelper.RequiredPermission.VPN -> {
                val intent = PermissionHelper.getVpnSettingsIntent(requireContext())
                if (intent != null) {
                    vpnPermissionLauncher.launch(intent)
                }
            }
            PermissionHelper.RequiredPermission.NOTIFICATION -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    data class PermissionItem(
        val permission: PermissionHelper.RequiredPermission,
        val status: PermissionHelper.PermissionStatus,
        val title: String,
        val description: String
    )
}

