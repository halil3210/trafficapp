package alie.ui.appdetail

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import alie.R
import alie.data.database.TrafficDatabase
import alie.data.repository.TrafficRepository
import alie.ui.appdetail.adapter.TrafficAdapter
import alie.ui.appdetail.adapter.TerminalTrafficAdapter
import alie.utils.NetworkStatsHelper
import kotlinx.coroutines.launch

class OutgoingTrafficFragment : Fragment() {

    private lateinit var adapter: TerminalTrafficAdapter
    private lateinit var packageName: String
    private lateinit var viewModel: TrafficViewModel
    private var fragmentView: View? = null

    companion object {
        fun newInstance(packageName: String): OutgoingTrafficFragment {
            return OutgoingTrafficFragment().apply {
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
        val view = inflater.inflate(R.layout.fragment_traffic_terminal, container, false)
        fragmentView = view
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupViewModel()
        setupRecyclerView()
        observeTrafficData()
        loadTrafficData()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        fragmentView = null
    }

    private fun setupViewModel() {
        val database = TrafficDatabase.getDatabase(requireContext())
        val repository = TrafficRepository(database.trafficDao())
        val networkStatsHelper = NetworkStatsHelper(requireContext())
        
        viewModel = ViewModelProvider(
            this,
            TrafficViewModelFactory(requireActivity().application, repository, networkStatsHelper)
        )[TrafficViewModel::class.java]

        // Observe loading state
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.isLoading.collect { isLoading ->
                // Show/hide loading indicator if needed
            }
        }

        // Observe errors
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.error.collect { errorMessage ->
                if (errorMessage != null) {
                    val emptyState = fragmentView?.findViewById<TextView>(R.id.emptyState)
                    emptyState?.text = errorMessage
                    emptyState?.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun setupRecyclerView() {
        adapter = TerminalTrafficAdapter()
        val recyclerView = fragmentView?.findViewById<RecyclerView>(R.id.recyclerView)
        recyclerView?.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@OutgoingTrafficFragment.adapter
        }
    }
    
    @Suppress("UNUSED_PARAMETER")
    private fun showTrafficDetails(trafficItem: TrafficItem) {
        // Terminal view doesn't show details dialog
        val bytes = trafficItem.bytes
        val formattedBytes = formatBytes(bytes)
        val dateFormat = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm:ss", java.util.Locale.getDefault())
        val formattedDate = dateFormat.format(java.util.Date(trafficItem.timestamp))
        
        val networkInfo = if (trafficItem.networkName != null) {
            "${trafficItem.networkType} (${trafficItem.networkName})"
        } else {
            trafficItem.networkType
        }
        
        val protocolInfo = if (trafficItem.protocolType != null) {
            if (trafficItem.port != null) {
                "${trafficItem.protocolType} (Port ${trafficItem.port})"
            } else {
                trafficItem.protocolType
            }
        } else {
            "Unbekannt"
        }
        
        val message = buildString {
            appendLine("Netzwerktyp: $networkInfo")
            appendLine("Datentyp: $protocolInfo")
            appendLine("Datenmenge: $formattedBytes")
            appendLine("Zeitstempel: $formattedDate")
            appendLine("Richtung: ${if (trafficItem.direction == TrafficDirection.INCOMING) "Eingehend" else "Ausgehend"}")
            if (trafficItem.destinationIp != null) {
                appendLine("Ziel-IP: ${trafficItem.destinationIp}")
            }
            if (trafficItem.destinationCountry != null && trafficItem.destinationCountry != "LOCAL" && trafficItem.destinationCountry != "UNKNOWN") {
                val countryName = alie.utils.GeoIPHelper.getCountryName(trafficItem.destinationCountry)
                appendLine("Ziel-Land: $countryName (${trafficItem.destinationCountry})")
            }
            if (trafficItem.explanation != null) {
                appendLine()
                appendLine("Erklärung:")
                appendLine(trafficItem.explanation)
            }
            if (trafficItem.relatedPermissions != null && trafficItem.relatedPermissions.isNotEmpty()) {
                appendLine()
                appendLine("Zugehörige Berechtigungen:")
                appendLine(trafficItem.relatedPermissions)
            }
        }
        
        com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
            .setTitle("Traffic-Details")
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }
    
    private fun formatBytes(bytes: Long): String {
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unitIndex = 0

        while (value >= 1024 && unitIndex < units.size - 1) {
            value /= 1024
            unitIndex++
        }

        return String.format("%.2f %s", value, units[unitIndex])
    }

    private fun observeTrafficData() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.getOutgoingTraffic(packageName).collect { records ->
                if (records.isEmpty()) {
                    val emptyState = fragmentView?.findViewById<TextView>(R.id.emptyState)
                    emptyState?.visibility = View.VISIBLE
                } else {
                    val emptyState = fragmentView?.findViewById<TextView>(R.id.emptyState)
                    emptyState?.visibility = View.GONE
                    
                    // Convert TrafficRecord to TrafficItem for terminal adapter
                    // Sort by timestamp (newest first) for terminal-like display
                    val trafficItems = records
                        .sortedByDescending { it.timestamp }
                        .map { record ->
                            alie.ui.appdetail.TrafficItem(
                                networkType = record.networkType,
                                networkName = record.networkName,
                                protocolType = record.protocolType,
                                port = record.port,
                                destinationIp = record.destinationIp,
                                destinationCountry = record.destinationCountry,
                                explanation = record.explanation,
                                relatedPermissions = record.relatedPermissions,
                                bytes = record.bytesSent,
                                timestamp = record.timestamp,
                                direction = alie.ui.appdetail.TrafficDirection.OUTGOING
                            )
                        }
                    adapter.submitList(trafficItems)
                }
            }
        }
    }

    private fun loadTrafficData() {
        viewModel.loadTrafficData(packageName)
    }
}
