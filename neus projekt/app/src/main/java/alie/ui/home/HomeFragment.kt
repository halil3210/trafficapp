package alie.ui.home

import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.text.Editable
import android.text.TextWatcher
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.textfield.TextInputEditText
import alie.R
import alie.ui.home.adapter.AppListAdapter
import alie.services.TrafficMonitorService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class HomeFragment : Fragment() {

    private lateinit var viewModel: HomeViewModel
    private lateinit var adapter: AppListAdapter
    private var fragmentView: View? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_home, container, false)
        fragmentView = view
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView() // Must be called before setupViewModel() because adapter is used there
        setupViewModel()
        setupSwipeRefresh()
        setupSearchView()
        loadApps()

        // Set initial monitoring status
        updateMonitoringStatus()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // Remove ViewModel observers to prevent memory leaks
        viewModel.apps.removeObservers(viewLifecycleOwner)
        viewModel.isLoading.removeObservers(viewLifecycleOwner)
        fragmentView = null
    }

    private fun setupViewModel() {
        viewModel = ViewModelProvider(this)[HomeViewModel::class.java]

        viewModel.apps.observe(viewLifecycleOwner) { apps ->
            adapter.submitList(apps)
            updateEmptyState(apps.isEmpty())
        }

        viewModel.isLoading.observe(viewLifecycleOwner) { isLoading ->
            updateSwipeRefreshState(isLoading)
        }

        // Observe live traffic data updates
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.appTrafficData.collect { trafficData ->
                // Update adapter with traffic data
                adapter.updateTrafficData(trafficData)
            }
        }

        // Start monitoring status monitoring
        startMonitoringStatusMonitoring()
    }

    private fun setupRecyclerView() {
        adapter = AppListAdapter { appInfo ->
            // Navigate to app detail fragment
            val action = HomeFragmentDirections.actionHomeToAppDetail(appInfo.packageName)
            findNavController().navigate(action)
        }

        val recyclerView = fragmentView?.findViewById<RecyclerView>(R.id.recyclerView)
        recyclerView?.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@HomeFragment.adapter
        }
    }

    private fun updateEmptyState(isEmpty: Boolean) {
        fragmentView?.let { view ->
            val emptyState = view.findViewById<View>(R.id.emptyState)
            emptyState?.visibility = if (isEmpty) View.VISIBLE else View.GONE
        }
    }

    private fun updateSwipeRefreshState(isLoading: Boolean) {
        fragmentView?.let { view ->
            val swipeRefresh = view.findViewById<SwipeRefreshLayout>(R.id.swipeRefresh)
            swipeRefresh?.isRefreshing = isLoading
        }
    }

    private fun updateTrafficStatus(status: String) {
        fragmentView?.let { view ->
            val trafficText = view.findViewById<TextView>(R.id.liveTrafficText)
            trafficText?.text = status
        }
    }

    private fun startMonitoringStatusMonitoring() {
        viewLifecycleOwner.lifecycleScope.launch {
            var lastMonitoringStatus = false

            while (view != null) {
                try {
                    val context = requireContext()
                    val isMonitoringActive = isMonitoringServiceRunning(context)

                    // Only update if status changed or first check
                    if (isMonitoringActive != lastMonitoringStatus) {
                        lastMonitoringStatus = isMonitoringActive

                        val statusText = if (isMonitoringActive) {
                            "Monitoring aktiv - Live Traffic"
                        } else {
                            "Monitoring nicht aktiv"
                        }

                        updateTrafficStatus(statusText)

                        // Update adapter to show/hide live traffic data
                        adapter.setLiveTrafficEnabled(isMonitoringActive)
                    }
                } catch (e: Exception) {
                    android.util.Log.e("HomeFragment", "Error checking monitoring status", e)
                    updateTrafficStatus("Monitoring-Status unbekannt")
                }

                // Check every 2 seconds
                delay(2000)
            }
        }
    }

    private fun isMonitoringServiceRunning(context: android.content.Context): Boolean {
        val activityManager = context.getSystemService(android.app.ActivityManager::class.java)
        val runningServices = activityManager.getRunningServices(Integer.MAX_VALUE)
        return runningServices.any { service ->
            service.service.className == TrafficMonitorService::class.java.name
        }
    }

    private fun updateMonitoringStatus() {
        try {
            val context = requireContext()
            val isMonitoringActive = isMonitoringServiceRunning(context)

            val statusText = if (isMonitoringActive) {
                "Monitoring aktiv - Live Traffic"
            } else {
                "Monitoring nicht aktiv"
            }

            updateTrafficStatus(statusText)
            adapter.setLiveTrafficEnabled(isMonitoringActive)
        } catch (e: Exception) {
            android.util.Log.e("HomeFragment", "Error checking monitoring status", e)
            updateTrafficStatus("Monitoring-Status unbekannt")
            adapter.setLiveTrafficEnabled(false)
        }
    }

    private fun setupSwipeRefresh() {
        val swipeRefresh = fragmentView?.findViewById<SwipeRefreshLayout>(R.id.swipeRefresh)
        swipeRefresh?.setOnRefreshListener {
            loadApps()
        }
    }

    private fun setupSearchView() {
        val searchEditText = fragmentView?.findViewById<TextInputEditText>(R.id.searchEditText)
        searchEditText?.apply {
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    // Hide keyboard
                    clearFocus()
                    return@setOnEditorActionListener true
                }
                false
            }
            
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    viewModel.setSearchQuery(s?.toString() ?: "")
                }
                
                override fun afterTextChanged(s: Editable?) {}
            })
        }
    }

    private fun loadApps() {
        try {
            viewModel.loadInstalledApps(requireContext().packageManager)
        } catch (e: Exception) {
            // Handle permission issues
            val emptyState = fragmentView?.findViewById<View>(R.id.emptyState)
            emptyState?.visibility = View.VISIBLE
        }
    }
}
