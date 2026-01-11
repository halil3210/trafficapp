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
    }

    override fun onDestroyView() {
        super.onDestroyView()
        fragmentView = null
    }

    private fun setupViewModel() {
        viewModel = ViewModelProvider(this)[HomeViewModel::class.java]

        viewModel.apps.observe(viewLifecycleOwner) { apps ->
            adapter.submitList(apps)
            val emptyState = fragmentView?.findViewById<View>(R.id.emptyState)
            emptyState?.visibility = if (apps.isEmpty()) View.VISIBLE else View.GONE
        }

        viewModel.isLoading.observe(viewLifecycleOwner) { isLoading ->
            val swipeRefresh = fragmentView?.findViewById<SwipeRefreshLayout>(R.id.swipeRefresh)
            swipeRefresh?.isRefreshing = isLoading
        }

        // Observe live traffic data updates
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.appTrafficData.collect { trafficData ->
                // Update adapter with traffic data
                adapter.updateTrafficData(trafficData)
            }
        }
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
