package alie.ui.blocking.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Switch
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import alie.R
import alie.data.model.BlockingRule
import java.text.SimpleDateFormat
import java.util.*

class BlockingRuleAdapter(
    private val onToggleActive: (BlockingRule) -> Unit,
    private val onEdit: (BlockingRule) -> Unit,
    private val onDelete: (BlockingRule) -> Unit
) : ListAdapter<BlockingRule, BlockingRuleAdapter.RuleViewHolder>(RuleDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RuleViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_blocking_rule, parent, false)
        return RuleViewHolder(view)
    }

    override fun onBindViewHolder(holder: RuleViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class RuleViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val ruleTypeIcon: ImageView = itemView.findViewById(R.id.ruleTypeIcon)
        private val ruleTypeText: TextView = itemView.findViewById(R.id.ruleTypeText)
        private val ruleDescription: TextView = itemView.findViewById(R.id.ruleDescription)
        private val ruleActiveSwitch: Switch = itemView.findViewById(R.id.ruleActiveSwitch)
        private val editButton: ImageView = itemView.findViewById(R.id.editButton)
        private val deleteButton: ImageView = itemView.findViewById(R.id.deleteButton)

        fun bind(rule: BlockingRule) {
            // Set rule type icon and text
            when (rule.ruleType) {
                BlockingRule.RuleType.TIME_BASED -> {
                    ruleTypeIcon.setImageResource(android.R.drawable.ic_menu_recent_history)
                    ruleTypeText.text = "Zeit-basiert"
                    ruleDescription.text = formatTimeRule(rule)
                }
                BlockingRule.RuleType.NETWORK_BASED -> {
                    ruleTypeIcon.setImageResource(android.R.drawable.ic_menu_compass)
                    ruleTypeText.text = "Netzwerk-basiert"
                    ruleDescription.text = formatNetworkRule(rule)
                }
                BlockingRule.RuleType.ALWAYS -> {
                    ruleTypeIcon.setImageResource(android.R.drawable.ic_lock_lock)
                    ruleTypeText.text = "Immer blockieren"
                    ruleDescription.text = "App wird immer blockiert"
                }
                BlockingRule.RuleType.CUSTOM -> {
                    ruleTypeIcon.setImageResource(android.R.drawable.ic_menu_edit)
                    ruleTypeText.text = "Benutzerdefiniert"
                    ruleDescription.text = rule.ruleData ?: "Benutzerdefinierte Regel"
                }
            }

            // Set active state
            ruleActiveSwitch.isChecked = rule.isActive
            ruleActiveSwitch.setOnCheckedChangeListener { _, isChecked ->
                if (isChecked != rule.isActive) {
                    onToggleActive(rule)
                }
            }

            // Set click listeners
            editButton.setOnClickListener {
                onEdit(rule)
            }

            deleteButton.setOnClickListener {
                onDelete(rule)
            }
        }

        private fun formatTimeRule(rule: BlockingRule): String {
            val startTime = formatTime(rule.startHour ?: 0, rule.startMinute ?: 0)
            val endTime = formatTime(rule.endHour ?: 0, rule.endMinute ?: 0)
            val days = formatDaysOfWeek(rule.daysOfWeek)
            return "$startTime - $endTime ($days)"
        }

        private fun formatNetworkRule(rule: BlockingRule): String {
            val networks = mutableListOf<String>()
            if (rule.blockOnWifi) networks.add("WiFi")
            if (rule.blockOnMobile) networks.add("Mobil")
            return if (networks.isEmpty()) {
                "Keine Netzwerke"
            } else {
                networks.joinToString(", ")
            }
        }

        private fun formatTime(hour: Int, minute: Int): String {
            return String.format("%02d:%02d", hour, minute)
        }

        private fun formatDaysOfWeek(daysString: String?): String {
            if (daysString.isNullOrEmpty()) return "Keine Tage"
            
            val days = daysString.split(",").mapNotNull { it.toIntOrNull() }
            if (days.isEmpty()) return "Keine Tage"
            
            val dayNames = arrayOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
            return days.map { dayNames.getOrNull(it - 1) ?: "?" }.joinToString(", ")
        }
    }

    class RuleDiffCallback : DiffUtil.ItemCallback<BlockingRule>() {
        override fun areItemsTheSame(oldItem: BlockingRule, newItem: BlockingRule): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: BlockingRule, newItem: BlockingRule): Boolean {
            return oldItem == newItem
        }
    }
}

