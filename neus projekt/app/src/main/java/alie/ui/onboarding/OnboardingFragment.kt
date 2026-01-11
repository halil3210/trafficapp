package alie.ui.onboarding

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import alie.R
import alie.data.preferences.AppPreferences
import kotlinx.coroutines.runBlocking

class OnboardingFragment : Fragment() {

    private lateinit var viewPager: ViewPager2
    private lateinit var progressIndicator: com.google.android.material.progressindicator.LinearProgressIndicator
    private lateinit var pageIndicator: TextView
    private lateinit var nextButton: Button
    private lateinit var skipButton: Button

    private val onboardingPages = listOf(
        OnboardingPage(
            title = "Willkommen bei Traffic Monitor",
            subtitle = "Ihre Privatsphäre im Blick",
            description = "Überwachen Sie den Netzwerkverkehr aller Apps in Echtzeit. Schützen Sie Ihre Daten und Privatsphäre mit intelligenter Traffic-Kontrolle.",
            iconRes = R.drawable.ic_onboarding_welcome,
            showActionButton = false
        ),
        OnboardingPage(
            title = "Sichere Berechtigungen",
            subtitle = "Datenschutz geht vor",
            description = "Um Ihren Traffic zu analysieren, benötigt die App spezielle Berechtigungen. Diese werden automatisch und sicher eingerichtet.",
            iconRes = R.drawable.ic_onboarding_permissions,
            showActionButton = false
        ),
        OnboardingPage(
            title = "Lokaler VPN-Service",
            subtitle = "Sichere Analyse",
            description = "Unser lokaler VPN analysiert jeden Netzwerk-Paket in Echtzeit, ohne Ihre Daten an Dritte weiterzuleiten. Volle Kontrolle über Ihren Traffic.",
            iconRes = R.drawable.ic_onboarding_vpn,
            showActionButton = false
        ),
        OnboardingPage(
            title = "Live-Monitoring",
            subtitle = "Echtzeit-Überwachung",
            description = "Sehen Sie sofort, welche Apps Daten senden oder empfangen. Detaillierte Statistiken und Traffic-Patterns in Echtzeit.",
            iconRes = R.drawable.ic_onboarding_monitoring,
            showActionButton = false
        ),
        OnboardingPage(
            title = "Intelligentes Blocking",
            subtitle = "Smarter Schutz",
            description = "Blockieren Sie Apps nach Zeitplan, Netzwerktyp oder manuell. Perfekt für Familien-Sicherheit und Datenkontrolle.",
            iconRes = R.drawable.ic_onboarding_blocking,
            showActionButton = false
        ),
        OnboardingPage(
            title = "Bereit zum Starten!",
            subtitle = "Los geht's",
            description = "Ihre Traffic-Überwachung ist einsatzbereit. Entdecken Sie neue Einblicke in Ihren Datenverbrauch und schützen Sie Ihre Privatsphäre.",
            iconRes = R.drawable.ic_onboarding_finish,
            showActionButton = true,
            actionButtonText = "Jetzt starten"
        )
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_onboarding, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupViews(view)
        setupViewPager()
        setupButtons()
    }

    private fun setupViews(view: View) {
        viewPager = view.findViewById(R.id.viewPager)
        progressIndicator = view.findViewById(R.id.progressIndicator)
        pageIndicator = view.findViewById(R.id.pageIndicator)
        nextButton = view.findViewById(R.id.nextButton)
        skipButton = view.findViewById(R.id.skipButton)
    }

    private fun setupViewPager() {
        val adapter = OnboardingAdapter(onboardingPages)
        viewPager.adapter = adapter

        viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateUI(position)
            }
        })

        // Initialize with first page
        updateUI(0)
    }

    private fun setupButtons() {
        nextButton.setOnClickListener {
            val currentItem = viewPager.currentItem
            if (currentItem < onboardingPages.size - 1) {
                viewPager.currentItem = currentItem + 1
            } else {
                completeOnboarding()
            }
        }

        skipButton.setOnClickListener {
            completeOnboarding()
        }
    }

    private fun updateUI(position: Int) {
        val isLastPage = position == onboardingPages.size - 1
        val progress = ((position + 1).toFloat() / onboardingPages.size.toFloat() * 100).toInt()

        // Update page indicator
        pageIndicator.text = "${position + 1} / ${onboardingPages.size}"

        // Update progress indicator
        progressIndicator.setProgress(progress, true)

        // Update buttons
        if (isLastPage) {
            // Hide buttons on last page and auto-complete onboarding
            nextButton.visibility = View.GONE
            skipButton.visibility = View.GONE
            // Auto-complete onboarding after a short delay
            view?.postDelayed({
                completeOnboarding()
            }, 1500) // Show last page for 1.5 seconds before auto-completing
        } else {
            nextButton.visibility = View.VISIBLE
            nextButton.text = getString(R.string.next)
            skipButton.visibility = View.VISIBLE
        }
    }

    private fun completeOnboarding() {
        // Mark onboarding as completed
        runBlocking {
            AppPreferences(requireContext()).setOnboardingCompleted(true)
        }

        // Navigate directly to home (skip permission request)
        findNavController().navigate(R.id.homeFragment)
    }

    data class OnboardingPage(
        val title: String,
        val subtitle: String? = null,
        val description: String,
        val iconRes: Int,
        val showActionButton: Boolean = false,
        val actionButtonText: String? = null
    )
}
