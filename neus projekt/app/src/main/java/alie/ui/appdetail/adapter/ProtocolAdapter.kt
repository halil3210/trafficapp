package alie.ui.appdetail.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import alie.R
import alie.ui.appdetail.AppDashboardFragment

class ProtocolAdapter(
    private val protocols: List<AppDashboardFragment.ProtocolItem>
) : RecyclerView.Adapter<ProtocolAdapter.ViewHolder>() {

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val protocolText: TextView = itemView.findViewById(R.id.protocolText)
        val bytesText: TextView = itemView.findViewById(R.id.bytesText)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_protocol, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = protocols[position]
        holder.protocolText.text = item.protocol
        holder.bytesText.text = formatBytes(item.bytes)
    }

    override fun getItemCount(): Int = protocols.size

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
}

