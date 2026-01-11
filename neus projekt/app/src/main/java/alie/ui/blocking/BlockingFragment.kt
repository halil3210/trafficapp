package alie.ui.blocking

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayout.Tab
import alie.R
import alie.data.model.BlockedApp
import alie.ui.blocking.adapter.BlockedAppAdapter
import kotlinx.coroutines.launch

class BlockingFragment : Fragment() {

    private lateinit var viewModel: BlockingViewModel
    private lateinit var blockedAppAdapter: BlockedAppAdapter
    private lateinit var whitelistedAppAdapter: BlockedAppAdapter
    private var fragmentView: View? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_blocking, container, false)
        fragmentView = view
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupViewModel()
        setupTabs()
        setupRecyclerViews()
        observeData()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        fragmentView = null
    }

    private fun setupViewModel() {
        viewModel = ViewModelProvider(this)[BlockingViewModel::class.java]

        // Observe errors
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.error.collect { error ->
                if (error != null) {
                    // Show error message
                    val emptyState = fragmentView?.findViewById<TextView>(R.id.emptyState)
                    emptyState?.text = error
                    emptyState?.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun setupTabs() {
        val tabLayout = fragmentView?.findViewById<TabLayout>(R.id.tabLayout)
        tabLayout?.apply {
            addTab(newTab().setText(getString(R.string.tab_blocked)))
            addTab(newTab().setText(getString(R.string.tab_whitelist)))
            
            addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab?) {
                    when (tab?.position) {
                        0 -> showBlockedApps()
                        1 -> showWhitelistedApps()
                    }
                }

                override fun onTabUnselected(tab: TabLayout.Tab?) {}
                override fun onTabReselected(tab: TabLayout.Tab?) {}
            })
        }
    }

    private fun setupRecyclerViews() {
        blockedAppAdapter = BlockedAppAdapter(
            onToggleBlock = { packageName ->
                viewModel.toggleAppBlocking(packageName)
            },
            onViewRules = { packageName ->
                navigateToRules(packageName)
            }
        )
        blockedAppAdapter.setPackageManager(requireContext().packageManager)

        whitelistedAppAdapter = BlockedAppAdapter(
            onToggleBlock = { packageName ->
                viewModel.unblockApp(packageName)
            },
            onViewRules = { packageName ->
                navigateToRules(packageName)
            }
        )
        whitelistedAppAdapter.setPackageManager(requireContext().packageManager)

        val recyclerView = fragmentView?.findViewById<RecyclerView>(R.id.recyclerView)
        recyclerView?.layoutManager = LinearLayoutManager(requireContext())
        recyclerView?.adapter = blockedAppAdapter
    }

    private fun observeData() {
        // Observe blocked apps
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.getAllBlockedApps().collect { apps ->
                if (getCurrentTab() == 0) {
                    blockedAppAdapter.submitList(apps)
                    updateEmptyState(apps.isEmpty())
                }
            }
        }

        // Observe whitelisted apps
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.getAllWhitelistedApps().collect { apps ->
                if (getCurrentTab() == 1) {
                    whitelistedAppAdapter.submitList(apps)
                    updateEmptyState(apps.isEmpty())
                }
            }
        }
    }

    private fun showBlockedApps() {
        val recyclerView = fragmentView?.findViewById<RecyclerView>(R.id.recyclerView)
        recyclerView?.adapter = blockedAppAdapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.getAllBlockedApps().collect { apps ->
                blockedAppAdapter.submitList(apps)
                updateEmptyState(apps.isEmpty())
            }
        }
    }

    private fun showWhitelistedApps() {
        val recyclerView = fragmentView?.findViewById<RecyclerView>(R.id.recyclerView)
        recyclerView?.adapter = whitelistedAppAdapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.getAllWhitelistedApps().collect { apps ->
                whitelistedAppAdapter.submitList(apps)
                updateEmptyState(apps.isEmpty())
            }
        }
    }

    private fun getCurrentTab(): Int {
        val tabLayout = fragmentView?.findViewById<TabLayout>(R.id.tabLayout)
        return tabLayout?.selectedTabPosition ?: 0
    }

    private fun updateEmptyState(isEmpty: Boolean) {
        val emptyState = fragmentView?.findViewById<TextView>(R.id.emptyState)
        emptyState?.visibility = if (isEmpty) View.VISIBLE else View.GONE
    }

    private fun navigateToRules(packageName: String) {
        // Navigate using bundle until Safe Args generates the Directions class
        val bundle = Bundle().apply {
            putString("packageName", packageName)
        }
        findNavController().navigate(R.id.action_blocking_to_rules, bundle)
    }
}
