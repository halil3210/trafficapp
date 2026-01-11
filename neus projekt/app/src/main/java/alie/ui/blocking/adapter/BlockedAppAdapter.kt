package alie.ui.blocking.adapter

import android.content.pm.PackageManager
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
import alie.data.model.BlockedApp

class BlockedAppAdapter(
    private val onToggleBlock: (String) -> Unit,
    private val onViewRules: (String) -> Unit
) : ListAdapter<BlockedApp, BlockedAppAdapter.BlockedAppViewHolder>(BlockedAppDiffCallback()) {

    private var packageManager: PackageManager? = null

    fun setPackageManager(pm: PackageManager) {
        packageManager = pm
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BlockedAppViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_blocked_app, parent, false)
        return BlockedAppViewHolder(view, onToggleBlock, onViewRules)
    }

    override fun onBindViewHolder(holder: BlockedAppViewHolder, position: Int) {
        holder.bind(getItem(position), packageManager)
    }

    class BlockedAppViewHolder(
        itemView: View,
        private val onToggleBlock: (String) -> Unit,
        private val onViewRules: (String) -> Unit
    ) : RecyclerView.ViewHolder(itemView) {

        private val appIcon: ImageView = itemView.findViewById(R.id.appIcon)
        private val appName: TextView = itemView.findViewById(R.id.appName)
        private val appPackage: TextView = itemView.findViewById(R.id.appPackage)
        private val blockSwitch: Switch = itemView.findViewById(R.id.blockSwitch)
        private val rulesButton: TextView = itemView.findViewById(R.id.rulesButton)

        fun bind(blockedApp: BlockedApp, packageManager: PackageManager?) {
            appPackage.text = blockedApp.packageName

            // Load app info
            packageManager?.let { pm ->
                try {
                    val packageInfo = pm.getPackageInfo(blockedApp.packageName, 0)
                    val appInfo = packageInfo.applicationInfo
                    appName.text = appInfo?.loadLabel(pm) ?: blockedApp.packageName
                    appIcon.setImageDrawable(appInfo?.loadIcon(pm))
                } catch (e: Exception) {
                    appName.text = blockedApp.packageName
                }
            } ?: run {
                appName.text = blockedApp.packageName
            }

            blockSwitch.isChecked = blockedApp.isBlocked
            blockSwitch.setOnCheckedChangeListener { _, isChecked ->
                if (isChecked != blockedApp.isBlocked) {
                    onToggleBlock(blockedApp.packageName)
                }
            }

            rulesButton.setOnClickListener {
                onViewRules(blockedApp.packageName)
            }
        }
    }

    private class BlockedAppDiffCallback : DiffUtil.ItemCallback<BlockedApp>() {
        override fun areItemsTheSame(oldItem: BlockedApp, newItem: BlockedApp): Boolean {
            return oldItem.packageName == newItem.packageName
        }

        override fun areContentsTheSame(oldItem: BlockedApp, newItem: BlockedApp): Boolean {
            return oldItem == newItem
        }
    }
}
