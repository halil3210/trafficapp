package alie.ui.appdetail

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.FloatingActionButton
import alie.R
import alie.data.database.TrafficDatabase
import alie.data.export.DataExporter
import alie.data.repository.TrafficRepository
import alie.ui.appdetail.adapter.TrafficAdapter
import alie.ui.appdetail.adapter.TerminalTrafficAdapter
import alie.utils.NetworkStatsHelper
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

class IncomingTrafficFragment : Fragment() {

    private lateinit var adapter: TerminalTrafficAdapter
    private lateinit var packageName: String
    private lateinit var viewModel: TrafficViewModel
    private var fragmentView: View? = null
    
    // Export launcher
    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            exportTrafficData(uri)
        }
    }

    companion object {
        fun newInstance(packageName: String): IncomingTrafficFragment {
            return IncomingTrafficFragment().apply {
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
        setupExportButton()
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
            adapter = this@IncomingTrafficFragment.adapter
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
            viewModel.getIncomingTraffic(packageName).collect { records ->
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
                                bytes = record.bytesReceived,
                                timestamp = record.timestamp,
                                direction = alie.ui.appdetail.TrafficDirection.INCOMING
                            )
                        }
                    adapter.submitList(trafficItems)
                }
            }
        }
    }

    private fun setupExportButton() {
        val exportButton = fragmentView?.findViewById<FloatingActionButton>(R.id.exportButton)
        exportButton?.setOnClickListener {
            exportTrafficData()
        }
    }

    private fun exportTrafficData(uri: Uri? = null) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val database = TrafficDatabase.getDatabase(requireContext())
                
                // Get all incoming traffic records for this package
                val endTime = System.currentTimeMillis()
                val startTime = 0L
                val records = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    database.trafficDao().getTrafficForAppByDirection(
                        packageName,
                        "INCOMING",
                        10000
                    ).first()
                }
                
                if (records.isEmpty()) {
                    Toast.makeText(
                        requireContext(),
                        "Keine Traffic-Daten zum Exportieren",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }
                
                // Create export data with only incoming traffic for this package
                val exportData = alie.data.export.ExportData(
                    exportDate = System.currentTimeMillis(),
                    exportVersion = "1.0",
                    trafficRecords = records,
                    blockedApps = emptyList(),
                    blockingRules = emptyList()
                )
                
                val gson = com.google.gson.GsonBuilder()
                    .setPrettyPrinting()
                    .setDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
                    .create()
                
                val json = gson.toJson(exportData)
                
                if (uri != null) {
                    // Write to selected URI
                    requireContext().contentResolver.openOutputStream(uri)?.use { outputStream ->
                        outputStream.write(json.toByteArray(Charsets.UTF_8))
                    }
                    Toast.makeText(
                        requireContext(),
                        "Traffic-Daten exportiert",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    // Request file creation
                    val fileName = "incoming_traffic_${packageName}_${System.currentTimeMillis()}.json"
                    exportLauncher.launch(fileName)
                }
            } catch (e: Exception) {
                Toast.makeText(
                    requireContext(),
                    "Fehler beim Exportieren: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun loadTrafficData() {
        viewModel.loadTrafficData(packageName)
    }
}
