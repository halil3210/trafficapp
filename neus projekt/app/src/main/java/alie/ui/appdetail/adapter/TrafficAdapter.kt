package alie.ui.appdetail.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import alie.R
import alie.ui.appdetail.TrafficDirection
import alie.ui.appdetail.TrafficItem
import java.text.SimpleDateFormat
import java.util.*

class TrafficAdapter(
    private val onItemClick: ((TrafficItem) -> Unit)? = null
) : ListAdapter<TrafficItem, TrafficAdapter.TrafficViewHolder>(TrafficDiffCallback()) {

    private val dateFormat = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TrafficViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_traffic, parent, false)
        return TrafficViewHolder(view)
    }

    override fun onBindViewHolder(holder: TrafficViewHolder, position: Int) {
        val item = getItem(position)
        holder.bind(item)
        holder.itemView.setOnClickListener {
            onItemClick?.invoke(item)
        }
    }

    inner class TrafficViewHolder(
        itemView: View
    ) : RecyclerView.ViewHolder(itemView) {

        private val directionIcon: ImageView = itemView.findViewById(R.id.directionIcon) as ImageView
        private val networkType: TextView = itemView.findViewById(R.id.networkType) as TextView
        private val trafficAmount: TextView = itemView.findViewById(R.id.trafficAmount) as TextView
        private val timestamp: TextView = itemView.findViewById(R.id.timestamp) as TextView
        private val protocolType: TextView = itemView.findViewById(R.id.protocolType) as TextView
        private val explanation: TextView = itemView.findViewById(R.id.explanation) as TextView
        private val destinationCountry: TextView = itemView.findViewById(R.id.destinationCountry) as TextView

        fun bind(traffic: TrafficItem) {
            // Display network type with name if available
            val networkDisplayText = if (traffic.networkName != null && traffic.networkType == "WIFI") {
                "${traffic.networkType} (${traffic.networkName})"
            } else if (traffic.networkName != null && traffic.networkType == "MOBILE") {
                "${traffic.networkType} (${traffic.networkName})"
            } else {
                traffic.networkType
            }
            networkType.text = networkDisplayText
            trafficAmount.text = formatBytes(traffic.bytes)
            timestamp.text = dateFormat.format(Date(traffic.timestamp))
            
            // Display protocol type and port
            if (traffic.protocolType != null) {
                val protocolText = if (traffic.port != null) {
                    "${traffic.protocolType} (Port ${traffic.port})"
                } else {
                    traffic.protocolType
                }
                protocolType.text = protocolText
                protocolType.visibility = View.VISIBLE
            } else {
                protocolType.visibility = View.GONE
            }
            
            // Display explanation
            if (traffic.explanation != null) {
                explanation.text = traffic.explanation
                explanation.visibility = View.VISIBLE
            } else {
                explanation.visibility = View.GONE
            }
            
            // Display destination country
            if (traffic.destinationCountry != null && traffic.destinationCountry != "LOCAL" && traffic.destinationCountry != "UNKNOWN") {
                val countryName = alie.utils.GeoIPHelper.getCountryName(traffic.destinationCountry)
                destinationCountry.text = "${getCountryFlag(traffic.destinationCountry)} $countryName (${traffic.destinationCountry})"
                destinationCountry.visibility = View.VISIBLE
            } else if (traffic.destinationIp != null) {
                destinationCountry.text = "IP: ${traffic.destinationIp}"
                destinationCountry.visibility = View.VISIBLE
            } else {
                destinationCountry.visibility = View.GONE
            }

            // Set direction icon
            directionIcon.setImageResource(
                if (traffic.direction == TrafficDirection.OUTGOING) {
                    android.R.drawable.ic_menu_upload
                } else {
                    R.drawable.ic_download
                }
            )
        }
        
        private fun getCountryFlag(countryCode: String): String {
            // Convert country code to flag emoji
            if (countryCode.length != 2) return "🌍"
            val codePoints = countryCode.uppercase().map { char ->
                0x1F1E6 + (char - 'A')
            }
            return String(codePoints.toIntArray(), 0, codePoints.size)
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
    }

    private class TrafficDiffCallback : DiffUtil.ItemCallback<TrafficItem>() {
        override fun areItemsTheSame(oldItem: TrafficItem, newItem: TrafficItem): Boolean {
            return oldItem.timestamp == newItem.timestamp && oldItem.networkType == newItem.networkType
        }

        override fun areContentsTheSame(oldItem: TrafficItem, newItem: TrafficItem): Boolean {
            return oldItem == newItem
        }
    }
}
