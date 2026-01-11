package alie.ui.appdetail.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import alie.R
import alie.ui.appdetail.TrafficItem
import java.text.SimpleDateFormat
import java.util.*

/**
 * Terminal-style adapter for displaying traffic in a terminal-like format
 * Similar to Linux 'top' or 'netstat' command
 */
class TerminalTrafficAdapter : ListAdapter<TrafficItem, TerminalTrafficAdapter.TerminalViewHolder>(TerminalDiffCallback()) {

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TerminalViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_traffic_terminal, parent, false)
        return TerminalViewHolder(view)
    }

    override fun onBindViewHolder(holder: TerminalViewHolder, position: Int) {
        val item = getItem(position)
        holder.bind(item)
    }

    inner class TerminalViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val terminalLine: TextView = itemView.findViewById(R.id.terminalLine)

        fun bind(traffic: TrafficItem) {
            // Format: TIME       PROTOCOL  PORT   IP ADDRESS        BYTES      STATUS
            // Fixed width columns for terminal-like appearance (matching header)
            val time = timeFormat.format(Date(traffic.timestamp)).padEnd(9)
            val protocol = (traffic.protocolType ?: "UNKNOWN").take(8).padEnd(8)
            val port = (traffic.port?.toString() ?: "---").padStart(5)
            val ip = (traffic.destinationIp ?: "0.0.0.0").take(16).padEnd(16)
            val bytes = formatBytesCompact(traffic.bytes).padStart(10)
            val status = "ACTIVE"

            // Use fixed-width formatting similar to terminal output
            // Match header spacing: "TIME       PROTOCOL  PORT   IP ADDRESS        BYTES      STATUS"
            val line = "$time $protocol $port  $ip $bytes $status"
            
            terminalLine.text = line
        }

        private fun formatBytesCompact(bytes: Long): String {
            return when {
                bytes >= 1_000_000_000 -> String.format("%.1fGB", bytes / 1_000_000_000.0)
                bytes >= 1_000_000 -> String.format("%.1fMB", bytes / 1_000_000.0)
                bytes >= 1_000 -> String.format("%.1fKB", bytes / 1_000.0)
                else -> "${bytes}B"
            }
        }
    }

    private class TerminalDiffCallback : DiffUtil.ItemCallback<TrafficItem>() {
        override fun areItemsTheSame(oldItem: TrafficItem, newItem: TrafficItem): Boolean {
            return oldItem.timestamp == newItem.timestamp && 
                   oldItem.destinationIp == newItem.destinationIp &&
                   oldItem.port == newItem.port
        }

        override fun areContentsTheSame(oldItem: TrafficItem, newItem: TrafficItem): Boolean {
            return oldItem == newItem
        }
    }
}

