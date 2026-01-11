package alie.ui.blocking

import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.TextView
import android.widget.TimePicker
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.FloatingActionButton
import alie.R
import alie.data.model.BlockingRule
import alie.ui.blocking.adapter.BlockingRuleAdapter
import kotlinx.coroutines.launch
import java.util.Calendar

class BlockingRulesFragment : Fragment() {

    private lateinit var viewModel: BlockingRulesViewModel
    private lateinit var adapter: BlockingRuleAdapter
    private lateinit var packageName: String
    private var fragmentView: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        val view = inflater.inflate(R.layout.fragment_blocking_rules, container, false)
        fragmentView = view
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupViewModel()
        setupAppInfo()
        setupRecyclerView()
        setupFab()
        observeData()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        fragmentView = null
    }

    private fun setupViewModel() {
        viewModel = ViewModelProvider(this)[BlockingRulesViewModel::class.java]
    }

    private fun setupAppInfo() {
        try {
            val packageManager = requireContext().packageManager
            val packageInfo = packageManager.getPackageInfo(packageName, 0)
            val appInfo = packageInfo.applicationInfo
            
            if (appInfo != null) {
                val appName = packageManager.getApplicationLabel(appInfo).toString()
                val appIcon = packageManager.getApplicationIcon(appInfo)

                fragmentView?.findViewById<TextView>(R.id.appName)?.text = appName
                fragmentView?.findViewById<TextView>(R.id.appPackage)?.text = packageName
                fragmentView?.findViewById<ImageView>(R.id.appIcon)?.setImageDrawable(appIcon)
            } else {
                fragmentView?.findViewById<TextView>(R.id.appName)?.text = packageName
                fragmentView?.findViewById<TextView>(R.id.appPackage)?.text = packageName
            }
        } catch (e: Exception) {
            fragmentView?.findViewById<TextView>(R.id.appName)?.text = packageName
            fragmentView?.findViewById<TextView>(R.id.appPackage)?.text = packageName
        }
    }

    private fun setupRecyclerView() {
        adapter = BlockingRuleAdapter(
            onToggleActive = { rule ->
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.toggleRuleActive(rule)
                }
            },
            onEdit = { rule ->
                showEditRuleDialog(rule)
            },
            onDelete = { rule ->
                showDeleteRuleDialog(rule)
            }
        )

        val recyclerView = fragmentView?.findViewById<RecyclerView>(R.id.rulesRecyclerView)
        recyclerView?.apply {
            layoutManager = LinearLayoutManager(requireContext())
            this.adapter = this@BlockingRulesFragment.adapter
        }
    }

    private fun setupFab() {
        fragmentView?.findViewById<FloatingActionButton>(R.id.addRuleButton)?.setOnClickListener {
            showAddRuleDialog()
        }
    }

    private fun observeData() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.getRulesForApp(packageName).collect { rules ->
                adapter.submitList(rules)
                updateEmptyState(rules.isEmpty())
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.error.collect { error ->
                if (error != null) {
                    Toast.makeText(requireContext(), error, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun updateEmptyState(isEmpty: Boolean) {
        fragmentView?.findViewById<TextView>(R.id.emptyState)?.visibility =
            if (isEmpty) View.VISIBLE else View.GONE
    }

    private fun showAddRuleDialog() {
        val ruleTypes = arrayOf("Zeit-basiert", "Netzwerk-basiert", "Immer blockieren")
        
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Regel hinzufügen")
            .setItems(ruleTypes) { _, which ->
                when (which) {
                    0 -> showTimeBasedRuleDialog(null)
                    1 -> showNetworkBasedRuleDialog(null)
                    2 -> addAlwaysRule()
                }
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun showEditRuleDialog(rule: BlockingRule) {
        when (rule.ruleType) {
            BlockingRule.RuleType.TIME_BASED -> showTimeBasedRuleDialog(rule)
            BlockingRule.RuleType.NETWORK_BASED -> showNetworkBasedRuleDialog(rule)
            BlockingRule.RuleType.ALWAYS -> {
                // Always rule can't be edited, only deleted or toggled
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Regel bearbeiten")
                    .setMessage("Diese Regel blockiert die App immer. Sie können sie nur aktivieren/deaktivieren oder löschen.")
                    .setPositiveButton("OK", null)
                    .show()
            }
            BlockingRule.RuleType.CUSTOM -> {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Regel bearbeiten")
                    .setMessage("Benutzerdefinierte Regeln können derzeit nicht bearbeitet werden.")
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
    }

    private fun showTimeBasedRuleDialog(existingRule: BlockingRule?) {
        val dialogView = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_time_based_rule, null)

        val startTimePicker = dialogView.findViewById<TimePicker>(R.id.startTimePicker)
        val endTimePicker = dialogView.findViewById<TimePicker>(R.id.endTimePicker)
        
        val checkMonday = dialogView.findViewById<CheckBox>(R.id.checkMonday)
        val checkTuesday = dialogView.findViewById<CheckBox>(R.id.checkTuesday)
        val checkWednesday = dialogView.findViewById<CheckBox>(R.id.checkWednesday)
        val checkThursday = dialogView.findViewById<CheckBox>(R.id.checkThursday)
        val checkFriday = dialogView.findViewById<CheckBox>(R.id.checkFriday)
        val checkSaturday = dialogView.findViewById<CheckBox>(R.id.checkSaturday)
        val checkSunday = dialogView.findViewById<CheckBox>(R.id.checkSunday)

        // Set existing values if editing
        if (existingRule != null) {
            startTimePicker.hour = existingRule.startHour ?: 0
            startTimePicker.minute = existingRule.startMinute ?: 0
            endTimePicker.hour = existingRule.endHour ?: 0
            endTimePicker.minute = existingRule.endMinute ?: 0

            val days = existingRule.daysOfWeek?.split(",")?.mapNotNull { it.toIntOrNull() } ?: emptyList()
            checkMonday.isChecked = days.contains(1)
            checkTuesday.isChecked = days.contains(2)
            checkWednesday.isChecked = days.contains(3)
            checkThursday.isChecked = days.contains(4)
            checkFriday.isChecked = days.contains(5)
            checkSaturday.isChecked = days.contains(6)
            checkSunday.isChecked = days.contains(7)
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (existingRule != null) "Regel bearbeiten" else "Zeit-basierte Regel hinzufügen")
            .setView(dialogView)
            .setPositiveButton("Speichern") { _, _ ->
                val selectedDays = mutableListOf<Int>()
                if (checkMonday.isChecked) selectedDays.add(1)
                if (checkTuesday.isChecked) selectedDays.add(2)
                if (checkWednesday.isChecked) selectedDays.add(3)
                if (checkThursday.isChecked) selectedDays.add(4)
                if (checkFriday.isChecked) selectedDays.add(5)
                if (checkSaturday.isChecked) selectedDays.add(6)
                if (checkSunday.isChecked) selectedDays.add(7)

                if (selectedDays.isEmpty()) {
                    Toast.makeText(requireContext(), "Bitte mindestens einen Wochentag auswählen", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                viewLifecycleOwner.lifecycleScope.launch {
                    if (existingRule != null) {
                        // Update existing rule
                        val updatedRule = existingRule.copy(
                            startHour = startTimePicker.hour,
                            startMinute = startTimePicker.minute,
                            endHour = endTimePicker.hour,
                            endMinute = endTimePicker.minute,
                            daysOfWeek = selectedDays.joinToString(","),
                            updatedAt = System.currentTimeMillis()
                        )
                        viewModel.updateRule(updatedRule)
                        Toast.makeText(requireContext(), "Regel aktualisiert", Toast.LENGTH_SHORT).show()
                    } else {
                        // Add new rule
                        viewModel.addTimeBasedRule(
                            packageName,
                            startTimePicker.hour,
                            startTimePicker.minute,
                            endTimePicker.hour,
                            endTimePicker.minute,
                            selectedDays
                        )
                        Toast.makeText(requireContext(), "Regel hinzugefügt", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun showNetworkBasedRuleDialog(existingRule: BlockingRule?) {
        val dialogView = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_network_based_rule, null)

        val switchBlockWifi = dialogView.findViewById<android.widget.Switch>(R.id.switchBlockWifi)
        val switchBlockMobile = dialogView.findViewById<android.widget.Switch>(R.id.switchBlockMobile)

        // Set existing values if editing
        if (existingRule != null) {
            switchBlockWifi?.isChecked = existingRule.blockOnWifi
            switchBlockMobile?.isChecked = existingRule.blockOnMobile
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (existingRule != null) "Regel bearbeiten" else "Netzwerk-basierte Regel hinzufügen")
            .setView(dialogView)
            .setPositiveButton("Speichern") { _, _ ->
                val blockWifi = switchBlockWifi?.isChecked ?: false
                val blockMobile = switchBlockMobile?.isChecked ?: false

                if (!blockWifi && !blockMobile) {
                    Toast.makeText(requireContext(), "Bitte mindestens einen Netzwerktyp auswählen", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                viewLifecycleOwner.lifecycleScope.launch {
                    if (existingRule != null) {
                        // Update existing rule
                        val updatedRule = existingRule.copy(
                            blockOnWifi = blockWifi,
                            blockOnMobile = blockMobile,
                            updatedAt = System.currentTimeMillis()
                        )
                        viewModel.updateRule(updatedRule)
                        Toast.makeText(requireContext(), "Regel aktualisiert", Toast.LENGTH_SHORT).show()
                    } else {
                        // Add new rule
                        viewModel.addNetworkBasedRule(
                            packageName,
                            blockWifi,
                            blockMobile
                        )
                        Toast.makeText(requireContext(), "Regel hinzugefügt", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun addAlwaysRule() {
        viewLifecycleOwner.lifecycleScope.launch {
            val rule = BlockingRule(
                packageName = packageName,
                ruleType = BlockingRule.RuleType.ALWAYS,
                isActive = true
            )
            viewModel.addRule(rule)
            Toast.makeText(requireContext(), "Regel hinzugefügt", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showDeleteRuleDialog(rule: BlockingRule) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Regel löschen")
            .setMessage("Möchten Sie diese Regel wirklich löschen?")
            .setPositiveButton("Löschen") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.deleteRule(rule)
                    Toast.makeText(requireContext(), "Regel gelöscht", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }
}

