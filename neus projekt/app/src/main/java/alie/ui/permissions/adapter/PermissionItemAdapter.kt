package alie.ui.permissions.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import alie.R
import alie.ui.permissions.PermissionRequestFragment
import alie.utils.PermissionHelper

class PermissionItemAdapter(
    private val onRequestClick: (PermissionHelper.RequiredPermission) -> Unit
) : ListAdapter<PermissionRequestFragment.PermissionItem, PermissionItemAdapter.PermissionViewHolder>(
    PermissionDiffCallback()
) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PermissionViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_permission_request, parent, false)
        return PermissionViewHolder(view, onRequestClick)
    }

    override fun onBindViewHolder(holder: PermissionViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class PermissionViewHolder(
        itemView: View,
        private val onRequestClick: (PermissionHelper.RequiredPermission) -> Unit
    ) : RecyclerView.ViewHolder(itemView) {

        private val icon: ImageView = itemView.findViewById(R.id.permissionIcon)
        private val title: TextView = itemView.findViewById(R.id.permissionTitle)
        private val description: TextView = itemView.findViewById(R.id.permissionDescription)
        private val status: TextView = itemView.findViewById(R.id.permissionStatus)
        private val requestButton: Button = itemView.findViewById(R.id.requestButton)

        fun bind(item: PermissionRequestFragment.PermissionItem) {
            title.text = item.title
            description.text = item.description

            // Set icon based on permission type
            val iconRes = when (item.permission) {
                PermissionHelper.RequiredPermission.PACKAGE_USAGE_STATS ->
                    android.R.drawable.ic_menu_manage
                PermissionHelper.RequiredPermission.NOTIFICATION ->
                    android.R.drawable.ic_dialog_info
                PermissionHelper.RequiredPermission.LOCATION ->
                    android.R.drawable.ic_menu_mylocation
            }
            icon.setImageResource(iconRes)

            // Set status
            when (item.status) {
                PermissionHelper.PermissionStatus.GRANTED -> {
                    status.text = "Gewährt"
                    status.setTextColor(itemView.context.getColor(android.R.color.holo_green_dark))
                    requestButton.text = "Berechtigt"
                    requestButton.isEnabled = false
                }
                PermissionHelper.PermissionStatus.DENIED -> {
                    status.text = "Verweigert"
                    status.setTextColor(itemView.context.getColor(android.R.color.holo_red_dark))
                    requestButton.text = "Erneut anfordern"
                    requestButton.isEnabled = true
                }
                PermissionHelper.PermissionStatus.NOT_REQUESTED -> {
                    status.text = "Nicht angefordert"
                    status.setTextColor(itemView.context.getColor(android.R.color.darker_gray))
                    requestButton.text = "Anfordern"
                    requestButton.isEnabled = true
                }
            }

            requestButton.setOnClickListener {
                onRequestClick(item.permission)
            }
        }
    }

    class PermissionDiffCallback : DiffUtil.ItemCallback<PermissionRequestFragment.PermissionItem>() {
        override fun areItemsTheSame(
            oldItem: PermissionRequestFragment.PermissionItem,
            newItem: PermissionRequestFragment.PermissionItem
        ): Boolean {
            return oldItem.permission == newItem.permission
        }

        override fun areContentsTheSame(
            oldItem: PermissionRequestFragment.PermissionItem,
            newItem: PermissionRequestFragment.PermissionItem
        ): Boolean {
            return oldItem == newItem
        }
    }
}

