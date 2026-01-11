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
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import alie.R
import alie.data.model.AppInfo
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
            viewModel.isLoading.collect { isLoading ->
                // Show/hide loading indicator if needed
            }
        }

        // Observe errors
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.error.collect { error ->
                if (error != null) {
                    // Show error message if needed
                }
            }
        }

        // Observe traffic statistics
        viewModel.trafficStatistics.observe(viewLifecycleOwner) { statistics ->
            updateTrafficStatistics(statistics)
        }

        // Observe live traffic statistics
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.liveTrafficStatistics.collect { statistics ->
                updateTrafficStatistics(statistics)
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
                    0 -> getString(R.string.tab_permissions)
                    1 -> getString(R.string.tab_incoming_traffic)
                    2 -> getString(R.string.tab_outgoing_traffic)
                    else -> ""
                }
            }.attach()
        }
    }

    private class AppDetailPagerAdapter(
        fragment: Fragment,
        private val packageName: String
    ) : FragmentStateAdapter(fragment) {

        override fun getItemCount(): Int = 3

        override fun createFragment(position: Int): Fragment {
            return when (position) {
                0 -> PermissionsFragment.newInstance(packageName)
                1 -> IncomingTrafficFragment.newInstance(packageName)
                2 -> OutgoingTrafficFragment.newInstance(packageName)
                else -> throw IllegalArgumentException("Invalid position")
            }
        }
    }
}
