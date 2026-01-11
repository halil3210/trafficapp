package alie.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.ActivityResultLauncher
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import android.widget.Toast
import alie.R
import alie.data.export.DataExporter
import alie.data.database.TrafficDatabase
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class SettingsFragment : Fragment() {

    private lateinit var viewModel: SettingsViewModel
    private var fragmentView: View? = null

    // Activity Result Launchers - must be initialized before onCreate
    private lateinit var exportFileLauncher: ActivityResultLauncher<String>
    private lateinit var importFileLauncher: ActivityResultLauncher<String?>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize Activity Result Launchers
        exportFileLauncher = registerForActivityResult(
            ActivityResultContracts.CreateDocument("application/json")
        ) { uri: Uri? ->
            if (uri != null && ::viewModel.isInitialized) {
                lifecycleScope.launch {
                    try {
                        val exporter = DataExporter(requireContext())
                        val success = exporter.exportAllData(uri)
                        if (success) {
                            viewModel.setLastExportTime(System.currentTimeMillis())
                            Toast.makeText(
                                requireContext(),
                                "Daten erfolgreich exportiert",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(
                                requireContext(),
                                "Fehler beim Exportieren der Daten",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } catch (e: Exception) {
                        Toast.makeText(
                            requireContext(),
                            "Fehler beim Exportieren: ${e.message}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }

        importFileLauncher = registerForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri: Uri? ->
            if (uri != null && ::viewModel.isInitialized) {
                lifecycleScope.launch {
                    try {
                        val exporter = DataExporter(requireContext())
                        val success = exporter.importData(uri)
                        if (success) {
                            Toast.makeText(
                                requireContext(),
                                "Daten erfolgreich importiert",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(
                                requireContext(),
                                "Fehler beim Importieren der Daten",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } catch (e: Exception) {
                        Toast.makeText(
                            requireContext(),
                            "Fehler beim Importieren: ${e.message}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_settings, container, false)
        fragmentView = view
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupViewModel()
        setupUI()
        observePreferences()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        fragmentView = null
    }

    private fun setupViewModel() {
        viewModel = ViewModelProvider(
            this,
            SettingsViewModelFactory(requireActivity().application)
        )[SettingsViewModel::class.java]
    }

    private fun setupUI() {
        // Monitoring section
        setupSwitch(R.id.switchAutoStartMonitoring) { isChecked ->
            viewModel.setAutoStartMonitoring(isChecked)
        }

        setupSeekBar(R.id.seekBarAggregationInterval, 1, 60) { progress ->
            viewModel.setAggregationInterval(progress)
        }

        setupSeekBar(R.id.seekBarTrafficHistoryDays, 7, 365) { progress ->
            viewModel.setTrafficHistoryDays(progress)
        }

        setupSwitch(R.id.switchMonitorSystemApps) { isChecked ->
            viewModel.setMonitorSystemApps(isChecked)
        }

        setupSwitch(R.id.switchNotificationEnabled) { isChecked ->
            viewModel.setNotificationEnabled(isChecked)
        }

        // Privacy section
        setupSwitch(R.id.switchAutoDeleteOldData) { isChecked ->
            viewModel.setAutoDeleteOldData(isChecked)
        }

        setupSeekBar(R.id.seekBarDeleteDataAfterDays, 7, 365) { progress ->
            viewModel.setDeleteDataAfterDays(progress)
        }

        setupSwitch(R.id.switchAnonymizeData) { isChecked ->
            viewModel.setAnonymizeData(isChecked)
        }

        setupSwitch(R.id.switchShareUsageStats) { isChecked ->
            viewModel.setShareUsageStats(isChecked)
        }

        // Export/Import section
        setupSwitch(R.id.switchAutoExportEnabled) { isChecked ->
            viewModel.setAutoExportEnabled(isChecked)
        }

        setupSeekBar(R.id.seekBarExportIntervalDays, 1, 30) { progress ->
            viewModel.setExportIntervalDays(progress)
        }

        // Export button
        val exportButton = fragmentView?.findViewById<Button>(R.id.buttonExportData)
        exportButton?.setOnClickListener {
            exportData()
        }

        // Import button
        val importButton = fragmentView?.findViewById<Button>(R.id.buttonImportData)
        importButton?.setOnClickListener {
            importData()
        }

        // Clear all data button
        val clearDataButton = fragmentView?.findViewById<Button>(R.id.buttonClearAllData)
        clearDataButton?.setOnClickListener {
            clearAllData()
        }
    }

    private fun setupSwitch(switchId: Int, onCheckedChange: (Boolean) -> Unit) {
        val switch = fragmentView?.findViewById<Switch>(switchId)
        switch?.setOnCheckedChangeListener { _, isChecked ->
            onCheckedChange(isChecked)
        }
    }

    private fun setupSeekBar(seekBarId: Int, min: Int, max: Int, onProgressChanged: (Int) -> Unit) {
        val seekBar = fragmentView?.findViewById<SeekBar>(seekBarId)
        seekBar?.apply {
            this.max = max - min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val value = progress + min
                        onProgressChanged(value)
                        updateSeekBarLabel(seekBarId, value)
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
    }

    private fun updateSeekBarLabel(seekBarId: Int, value: Int) {
        val textViewId = when (seekBarId) {
            R.id.seekBarAggregationInterval -> R.id.textAggregationIntervalValue
            R.id.seekBarTrafficHistoryDays -> R.id.textTrafficHistoryDaysValue
            R.id.seekBarDeleteDataAfterDays -> R.id.textDeleteDataAfterDaysValue
            R.id.seekBarExportIntervalDays -> R.id.textExportIntervalDaysValue
            else -> null
        }

        textViewId?.let { id ->
            val textView = fragmentView?.findViewById<TextView>(id)
            textView?.text = value.toString()
        }
    }

    private fun observePreferences() {
        // Monitoring preferences
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.autoStartMonitoring.collect { value ->
                fragmentView?.findViewById<Switch>(R.id.switchAutoStartMonitoring)?.isChecked = value
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.aggregationInterval.collect { value ->
                val seekBar = fragmentView?.findViewById<SeekBar>(R.id.seekBarAggregationInterval)
                seekBar?.progress = value - 1
                fragmentView?.findViewById<TextView>(R.id.textAggregationIntervalValue)?.text = value.toString()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.trafficHistoryDays.collect { value ->
                val seekBar = fragmentView?.findViewById<SeekBar>(R.id.seekBarTrafficHistoryDays)
                seekBar?.progress = value - 7
                fragmentView?.findViewById<TextView>(R.id.textTrafficHistoryDaysValue)?.text = value.toString()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.monitorSystemApps.collect { value ->
                fragmentView?.findViewById<Switch>(R.id.switchMonitorSystemApps)?.isChecked = value
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.notificationEnabled.collect { value ->
                fragmentView?.findViewById<Switch>(R.id.switchNotificationEnabled)?.isChecked = value
            }
        }

        // Privacy preferences
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.autoDeleteOldData.collect { value ->
                fragmentView?.findViewById<Switch>(R.id.switchAutoDeleteOldData)?.isChecked = value
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.deleteDataAfterDays.collect { value ->
                val seekBar = fragmentView?.findViewById<SeekBar>(R.id.seekBarDeleteDataAfterDays)
                seekBar?.progress = value - 7
                fragmentView?.findViewById<TextView>(R.id.textDeleteDataAfterDaysValue)?.text = value.toString()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.anonymizeData.collect { value ->
                fragmentView?.findViewById<Switch>(R.id.switchAnonymizeData)?.isChecked = value
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.shareUsageStats.collect { value ->
                fragmentView?.findViewById<Switch>(R.id.switchShareUsageStats)?.isChecked = value
            }
        }

        // Export/Import preferences
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.autoExportEnabled.collect { value ->
                fragmentView?.findViewById<Switch>(R.id.switchAutoExportEnabled)?.isChecked = value
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.exportIntervalDays.collect { value ->
                val seekBar = fragmentView?.findViewById<SeekBar>(R.id.seekBarExportIntervalDays)
                seekBar?.progress = value - 1
                fragmentView?.findViewById<TextView>(R.id.textExportIntervalDaysValue)?.text = value.toString()
            }
        }
    }


    private fun exportData() {
        val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
        val fileName = "traffic_monitor_export_${dateFormat.format(java.util.Date())}.json"
        try {
            exportFileLauncher.launch(fileName)
        } catch (e: Exception) {
            Toast.makeText(
                requireContext(),
                "Fehler beim Öffnen des Datei-Dialogs: ${e.message}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun importData() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Daten importieren")
            .setMessage("Möchten Sie wirklich Daten importieren? Bestehende Daten werden nicht überschrieben.")
            .setPositiveButton("Importieren") { _, _ ->
                try {
                    importFileLauncher.launch("application/json")
                } catch (e: Exception) {
                    Toast.makeText(
                        requireContext(),
                        "Fehler beim Öffnen des Datei-Dialogs: ${e.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun clearAllData() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Alle Daten löschen")
            .setMessage("Möchten Sie wirklich alle Daten löschen? Diese Aktion kann nicht rückgängig gemacht werden.")
            .setPositiveButton("Löschen") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        val database = TrafficDatabase.getDatabase(requireContext())
                        
                        // Delete all traffic records
                        database.trafficDao().deleteAllRecords()
                        
                        // Delete all blocked apps
                        database.blockingDao().deleteAllBlockedApps()
                        
                        // Delete all blocking rules
                        database.blockingDao().deleteAllRules()
                        
                        Toast.makeText(
                            requireContext(),
                            "Alle Daten wurden gelöscht",
                            Toast.LENGTH_SHORT
                        ).show()
                    } catch (e: Exception) {
                        Toast.makeText(
                            requireContext(),
                            "Fehler beim Löschen der Daten: ${e.message}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }
}
