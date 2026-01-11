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
import alie.ui.appdetail.PermissionsFragment.PermissionItem
import alie.ui.appdetail.PermissionsFragment.PermissionType

class PermissionAdapter(
    private val onPermissionClick: ((PermissionItem) -> Unit)? = null
) : ListAdapter<PermissionItem, PermissionAdapter.PermissionViewHolder>(PermissionDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PermissionViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_permission, parent, false)
        return PermissionViewHolder(view)
    }

    override fun onBindViewHolder(holder: PermissionViewHolder, position: Int) {
        val permission = getItem(position)
        holder.bind(permission)
        holder.itemView.setOnClickListener {
            onPermissionClick?.invoke(permission)
        }
    }

    class PermissionViewHolder(
        itemView: View
    ) : RecyclerView.ViewHolder(itemView) {

        private val statusIcon: ImageView = itemView.findViewById(R.id.statusIcon) as ImageView
        private val permissionName: TextView = itemView.findViewById(R.id.permissionName) as TextView
        private val permissionDescription: TextView = itemView.findViewById(R.id.permissionDescription) as TextView
        private val statusText: TextView = itemView.findViewById(R.id.statusText) as TextView

        fun bind(permission: PermissionItem) {
            permissionName.text = permission.label
            permissionDescription.text = permission.description.takeIf { it.isNotEmpty() }
                ?: permission.name

            // Show granted/denied status with appropriate icon
            val iconRes = when {
                permission.isGranted -> android.R.drawable.ic_menu_info_details
                else -> android.R.drawable.ic_menu_close_clear_cancel
            }

            statusIcon.setImageResource(iconRes)
            
            // Build status text with permission type info
            val statusTextString = when {
                permission.isGranted -> {
                    val typeInfo = when (permission.permissionType) {
                        PermissionType.RUNTIME -> " (Runtime)"
                        PermissionType.INSTALL_TIME -> " (Install-Time)"
                        else -> ""
                    }
                    itemView.context.getString(R.string.permission_granted) + typeInfo
                }
                permission.permissionType == PermissionType.RUNTIME -> {
                    itemView.context.getString(R.string.permission_denied) + " (Runtime - Status unbekannt)"
                }
                else -> {
                    itemView.context.getString(R.string.permission_denied)
                }
            }
            
            statusText.text = statusTextString
        }
    }

    private class PermissionDiffCallback : DiffUtil.ItemCallback<PermissionItem>() {
        override fun areItemsTheSame(oldItem: PermissionItem, newItem: PermissionItem): Boolean {
            return oldItem.name == newItem.name
        }

        override fun areContentsTheSame(oldItem: PermissionItem, newItem: PermissionItem): Boolean {
            return oldItem == newItem
        }
    }
}
