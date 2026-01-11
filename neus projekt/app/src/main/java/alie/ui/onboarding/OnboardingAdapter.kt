package alie.ui.onboarding

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import alie.R

class OnboardingAdapter(
    private val pages: List<OnboardingFragment.OnboardingPage>
) : RecyclerView.Adapter<OnboardingAdapter.OnboardingViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OnboardingViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_onboarding_page, parent, false)
        return OnboardingViewHolder(view)
    }

    override fun onBindViewHolder(holder: OnboardingViewHolder, position: Int) {
        holder.bind(pages[position])
    }

    override fun getItemCount(): Int = pages.size

    class OnboardingViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val iconImageView: ImageView = itemView.findViewById(R.id.iconImageView)
        private val titleTextView: TextView = itemView.findViewById(R.id.titleTextView)
        private val subtitleTextView: TextView = itemView.findViewById(R.id.subtitleTextView)
        private val descriptionTextView: TextView = itemView.findViewById(R.id.descriptionTextView)
        private val actionButton: Button = itemView.findViewById(R.id.actionButton)

        fun bind(page: OnboardingFragment.OnboardingPage) {
            iconImageView.setImageResource(page.iconRes)
            titleTextView.text = page.title
            descriptionTextView.text = page.description

            // Handle subtitle
            if (page.subtitle != null) {
                subtitleTextView.text = page.subtitle
                subtitleTextView.visibility = View.VISIBLE
            } else {
                subtitleTextView.visibility = View.GONE
            }

            // Handle action button
            if (page.showActionButton && page.actionButtonText != null) {
                actionButton.text = page.actionButtonText
                actionButton.visibility = View.VISIBLE
                actionButton.setOnClickListener {
                    // Could add specific action here if needed
                }
            } else {
                actionButton.visibility = View.GONE
            }
        }
    }
}
