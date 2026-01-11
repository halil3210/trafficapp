package alie.ui.appdetail

import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import alie.R
import alie.data.model.AppInfo
import android.util.Log
import kotlinx.coroutines.launch

class AppDetailFragment : Fragment() {

    private lateinit var viewModel: AppDetailViewModel
    private lateinit var packageName: String
    private var fragmentView: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Get package name from arguments
        packageName = arguments?.getString("packageName") ?: ""
        if (packageName.isEmpty()) {
            throw IllegalArgumentException("packageName argument is required")
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_app_detail, container, false)
        fragmentView = view
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupViewModel()
        setupUI()
        setupViewPager()
        observeData()
    }

    private fun setupViewModel() {
        viewModel = ViewModelProvider(
            this,
            AppDetailViewModelFactory(requireActivity().application, packageName)
        )[AppDetailViewModel::class.java]
    }

    private fun observeData() {
        // Observe app info
        viewModel.appInfo.observe(viewLifecycleOwner) { appInfo ->
            appInfo?.let {
                updateUI(it)
            }
        }

        // Observe loading state
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.isLoading.collect { isLoading ->
                    // Show/hide loading indicator if needed
                }
            }
        }

        // Observe errors
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.error.collect { error ->
                    if (error != null) {
                        // Show error message if needed
                        Log.w("AppDetailFragment", "Error: $error")
                    }
                }
            }
        }

        // Observe traffic statistics (from database)
        viewModel.trafficStatistics.observe(viewLifecycleOwner) { statistics ->
            // This is for historical data, not for live updates in header
            // updateTrafficStatistics(statistics)
        }

        // Observe live traffic statistics (from database, updated periodically)
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.liveTrafficStatistics.collect { statistics ->
                    // This is for historical data, not for live updates in header
                    // updateTrafficStatistics(statistics)
                }
            }
        }

        // Observe live traffic data (real-time from monitoring service)
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.liveTrafficData.collect { (incoming, outgoing) ->
                    Log.d("AppDetailFragment", "Live traffic update: incoming=$incoming, outgoing=$outgoing")
                    updateLiveTraffic(incoming, outgoing)
                }
            }
        }
    }

    private fun updateUI(appInfo: AppInfo) {
        val appIcon = fragmentView?.findViewById<ImageView>(R.id.appIcon)
        val appName = fragmentView?.findViewById<TextView>(R.id.appName)
        val appPackage = fragmentView?.findViewById<TextView>(R.id.appPackage)
        val appVersion = fragmentView?.findViewById<TextView>(R.id.appVersion)

        appIcon?.setImageDrawable(appInfo.icon)
        appName?.text = appInfo.appName
        appPackage?.text = appInfo.packageName
        appVersion?.text = "Version ${appInfo.versionName}"
    }

    private fun updateTrafficStatistics(statistics: alie.data.model.TrafficStatistics?) {
        // Update traffic statistics UI if available
        // This can be used to show summary statistics in the app detail header
        statistics?.let {
            // You can add UI elements to display total incoming/outgoing bytes here
            // For example, in a summary card or text view
        }
    }

    private fun updateLiveTraffic(incomingBytes: Long, outgoingBytes: Long) {
        val incomingText = fragmentView?.findViewById<TextView>(R.id.incomingTrafficText)
        val outgoingText = fragmentView?.findViewById<TextView>(R.id.outgoingTrafficText)

        incomingText?.text = formatBytes(incomingBytes)
        outgoingText?.text = formatBytes(outgoingBytes)
        
        // Log for debugging - always log to see updates
        Log.d("AppDetailFragment", "Updated live traffic for $packageName: incoming=${formatBytes(incomingBytes)} / outgoing=${formatBytes(outgoingBytes)}")
    }

    private fun formatBytes(bytes: Long): String {
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unitIndex = 0

        while (value >= 1024 && unitIndex < units.size - 1) {
            value /= 1024
            unitIndex++
        }

        return if (unitIndex == 0) {
            String.format("%d %s", bytes.toInt(), units[unitIndex])
        } else {
            String.format("%.2f %s", value, units[unitIndex])
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        fragmentView = null
    }

    private fun setupUI() {
        val toolbar = fragmentView?.findViewById<Toolbar>(R.id.toolbar)

        toolbar?.setNavigationOnClickListener {
            findNavController().navigateUp()
        }

        // UI will be updated via observeData() when appInfo is loaded
    }

    private fun setupViewPager() {
        val viewPager = fragmentView?.findViewById<ViewPager2>(R.id.viewPager)
        val tabLayout = fragmentView?.findViewById<TabLayout>(R.id.tabLayout)

        if (viewPager != null && tabLayout != null) {
            val pagerAdapter = AppDetailPagerAdapter(this, packageName)
            viewPager.adapter = pagerAdapter

            TabLayoutMediator(tabLayout, viewPager) { tab, position ->
                tab.text = when (position) {
                    0 -> "Dashboard"
                    1 -> getString(R.string.tab_permissions)
                    2 -> getString(R.string.tab_incoming_traffic)
                    3 -> getString(R.string.tab_outgoing_traffic)
                    else -> ""
                }
            }.attach()
        }
    }

    private class AppDetailPagerAdapter(
        fragment: Fragment,
        private val packageName: String
    ) : FragmentStateAdapter(fragment) {

        override fun getItemCount(): Int = 4

        override fun createFragment(position: Int): Fragment {
            return when (position) {
                0 -> AppDashboardFragment.newInstance(packageName)
                1 -> PermissionsFragment.newInstance(packageName)
                2 -> IncomingTrafficFragment.newInstance(packageName)
                3 -> OutgoingTrafficFragment.newInstance(packageName)
                else -> throw IllegalArgumentException("Invalid position")
            }
        }
    }
}
