package alie.ui.home.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import alie.R
import alie.data.model.AppInfo

class AppListAdapter(
    private val onAppClick: (AppInfo) -> Unit
) : ListAdapter<AppInfo, AppListAdapter.AppViewHolder>(AppDiffCallback()) {

    // Traffic data map: packageName -> (incoming, outgoing)
    private var trafficData: Map<String, Pair<Long, Long>> = emptyMap()
    private var liveTrafficEnabled: Boolean = false

    /**
     * Update traffic data for apps
     */
    fun updateTrafficData(data: Map<String, Pair<Long, Long>>) {
        trafficData = data
        // Notify all visible items to update
        notifyItemRangeChanged(0, itemCount)
    }

    /**
     * Enable or disable live traffic display
     */
    fun setLiveTrafficEnabled(enabled: Boolean) {
        if (liveTrafficEnabled != enabled) {
            liveTrafficEnabled = enabled
            // Notify all visible items to update
            notifyItemRangeChanged(0, itemCount)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_app, parent, false)
        return AppViewHolder(view, onAppClick)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        val appInfo = getItem(position)
        val traffic = trafficData[appInfo.packageName]
        holder.bind(appInfo, traffic, liveTrafficEnabled)
    }

    class AppViewHolder(
        itemView: View,
        private val onAppClick: (AppInfo) -> Unit
    ) : RecyclerView.ViewHolder(itemView) {

        private val appIcon: ImageView = itemView.findViewById(R.id.appIcon) as ImageView
        private val appName: TextView = itemView.findViewById(R.id.appName) as TextView
        private val appPackage: TextView = itemView.findViewById(R.id.appPackage) as TextView
        private val appVersion: TextView = itemView.findViewById(R.id.appVersion) as TextView
        private val systemAppIndicator: TextView = itemView.findViewById(R.id.systemAppIndicator) as TextView
        private val trafficInfo: TextView? = itemView.findViewById(R.id.trafficInfo) as? TextView

        fun bind(appInfo: AppInfo, traffic: Pair<Long, Long>?, liveTrafficEnabled: Boolean) {
            appIcon.setImageDrawable(appInfo.icon)
            appName.text = appInfo.appName
            appPackage.text = appInfo.packageName
            appVersion.text = "v${appInfo.versionName}"

            // Show system app indicator
            systemAppIndicator.visibility = if (appInfo.isSystemApp) {
                View.VISIBLE
            } else {
                View.GONE
            }

            // Update traffic info if available and live traffic is enabled
            trafficInfo?.let { textView ->
                if (liveTrafficEnabled && traffic != null && (traffic.first > 0 || traffic.second > 0)) {
                    val incoming = formatBytes(traffic.first)
                    val outgoing = formatBytes(traffic.second)
                    textView.text = "↓ $incoming ↑ $outgoing"
                    textView.visibility = View.VISIBLE
                } else {
                    textView.visibility = View.GONE
                }
            }

            // Set accessibility information
            setupAccessibility(appInfo, traffic)

            itemView.setOnClickListener {
                onAppClick(appInfo)
            }
        }

        private fun setupAccessibility(appInfo: AppInfo, traffic: Pair<Long, Long>?) {
            val context = itemView.context

            // Set content description for the app icon
            val appType = if (appInfo.isSystemApp) context.getString(R.string.system_app) else context.getString(R.string.user_app)
            appIcon.contentDescription = "${appInfo.appName} $appType"

            // Set content description for the entire item
            val trafficDesc = if (traffic != null && (traffic.first > 0 || traffic.second > 0)) {
                val incoming = formatBytes(traffic.first)
                val outgoing = formatBytes(traffic.second)
                ", ${context.getString(R.string.traffic_data)} ↓ $incoming ↑ $outgoing"
            } else {
                ", ${context.getString(R.string.no_traffic_data)}"
            }

            val versionDesc = ", ${context.getString(R.string.version)} ${appInfo.versionName}"

            itemView.contentDescription = "${appInfo.appName}$trafficDesc$versionDesc. ${context.getString(R.string.tap_to_manage_blocking)}"
        }

        private fun formatBytes(bytes: Long): String {
            val units = arrayOf("B", "KB", "MB", "GB", "TB")
            var value = bytes.toDouble()
            var unitIndex = 0

            while (value >= 1024 && unitIndex < units.size - 1) {
                value /= 1024
                unitIndex++
            }

            return String.format("%.1f%s", value, units[unitIndex])
        }
    }

    private class AppDiffCallback : DiffUtil.ItemCallback<AppInfo>() {
        override fun areItemsTheSame(oldItem: AppInfo, newItem: AppInfo): Boolean {
            return oldItem.packageName == newItem.packageName
        }

        override fun areContentsTheSame(oldItem: AppInfo, newItem: AppInfo): Boolean {
            return oldItem == newItem
        }
    }
}
