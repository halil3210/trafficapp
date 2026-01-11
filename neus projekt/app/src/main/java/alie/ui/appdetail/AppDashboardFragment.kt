package alie.ui.appdetail

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import alie.R
import alie.data.database.TrafficDatabase
import alie.data.repository.TrafficRepository
import alie.ui.appdetail.adapter.ConnectionAdapter
import alie.ui.appdetail.adapter.ProtocolAdapter
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.max

class AppDashboardFragment : Fragment() {

    private lateinit var packageName: String
    private lateinit var viewModel: AppDetailViewModel
    private var fragmentView: View? = null

    companion object {
        fun newInstance(packageName: String): AppDashboardFragment {
            return AppDashboardFragment().apply {
                arguments = Bundle().apply {
                    putString("packageName", packageName)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        packageName = arguments?.getString("packageName") ?: ""
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_app_dashboard, container, false)
        fragmentView = view
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupViewModel()
        setupRecyclerViews()
        setupButtons()
        observeData()
        loadStatistics()
    }

    private fun setupViewModel() {
        viewModel = ViewModelProvider(
            requireParentFragment(),
            AppDetailViewModelFactory(requireActivity().application, packageName)
        )[AppDetailViewModel::class.java]
    }

    private fun setupRecyclerViews() {
        // Top Connections RecyclerView
        val connectionsRecyclerView = fragmentView?.findViewById<RecyclerView>(R.id.topConnectionsRecyclerView)
        connectionsRecyclerView?.layoutManager = LinearLayoutManager(requireContext())

        // Top Protocols RecyclerView
        val protocolsRecyclerView = fragmentView?.findViewById<RecyclerView>(R.id.topProtocolsRecyclerView)
        protocolsRecyclerView?.layoutManager = LinearLayoutManager(requireContext())
    }

    private fun setupButtons() {
        // App Info Button
        fragmentView?.findViewById<MaterialButton>(R.id.buttonAppInfo)?.setOnClickListener {
            try {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } catch (e: Exception) {
                // Handle error
            }
        }

        // Block App Button (if blocking is enabled)
        fragmentView?.findViewById<MaterialButton>(R.id.buttonBlockApp)?.setOnClickListener {
            // Navigate to blocking screen or show dialog
            // This would need to be implemented based on your blocking system
        }
    }

    private fun observeData() {
        // Observe live traffic
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.liveTrafficData.collect { (incoming, outgoing) ->
                updateLiveTrafficCard(incoming, outgoing)
            }
        }

        // Observe traffic statistics
        viewModel.trafficStatistics.observe(viewLifecycleOwner) { statistics ->
            statistics?.let {
                updateStatisticsCards(it)
            }
        }
    }

    private fun loadStatistics() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                // Load today's statistics
                val todayStart = getTodayStart()
                val todayEnd = System.currentTimeMillis()
                
                // Load this week's statistics
                val weekStart = getWeekStart()
                
                // Load all-time statistics
                val allTimeStart = 0L
                
                val repository = TrafficRepository(TrafficDatabase.getDatabase(requireContext()).trafficDao())
                
                // Get statistics for different periods
                val todayStats = withContext(Dispatchers.IO) {
                    repository.getTrafficStatistics(packageName, todayStart, todayEnd)
                }
                
                val weekStats = withContext(Dispatchers.IO) {
                    repository.getTrafficStatistics(packageName, weekStart, todayEnd)
                }
                
                val allTimeStats = withContext(Dispatchers.IO) {
                    repository.getTrafficStatistics(packageName, allTimeStart, todayEnd)
                }
                
                // Update UI
                updatePeriodCards(todayStats, weekStats, allTimeStats)
                
                // Load chart data
                loadChartData(repository)
                
                // Load top connections and protocols
                loadTopData(repository)
                
            } catch (e: Exception) {
                // Handle error
            }
        }
    }

    private fun updateLiveTrafficCard(incoming: Long, outgoing: Long) {
        fragmentView?.findViewById<TextView>(R.id.liveIncomingValue)?.text = formatBytes(incoming)
        fragmentView?.findViewById<TextView>(R.id.liveOutgoingValue)?.text = formatBytes(outgoing)
        fragmentView?.findViewById<TextView>(R.id.liveTotalValue)?.text = formatBytes(incoming + outgoing)
    }

    private fun updatePeriodCards(today: alie.data.model.TrafficStatistics?, week: alie.data.model.TrafficStatistics?, allTime: alie.data.model.TrafficStatistics?) {
        // Today card
        today?.let {
            fragmentView?.findViewById<TextView>(R.id.todayIncomingValue)?.text = formatBytes(it.totalIncoming)
            fragmentView?.findViewById<TextView>(R.id.todayOutgoingValue)?.text = formatBytes(it.totalOutgoing)
            fragmentView?.findViewById<TextView>(R.id.todayTotalValue)?.text = formatBytes(it.totalBytes)
        }

        // Week card
        week?.let {
            fragmentView?.findViewById<TextView>(R.id.weekIncomingValue)?.text = formatBytes(it.totalIncoming)
            fragmentView?.findViewById<TextView>(R.id.weekOutgoingValue)?.text = formatBytes(it.totalOutgoing)
            fragmentView?.findViewById<TextView>(R.id.weekTotalValue)?.text = formatBytes(it.totalBytes)
        }

        // All-time card
        allTime?.let {
            fragmentView?.findViewById<TextView>(R.id.allTimeIncomingValue)?.text = formatBytes(it.totalIncoming)
            fragmentView?.findViewById<TextView>(R.id.allTimeOutgoingValue)?.text = formatBytes(it.totalOutgoing)
            fragmentView?.findViewById<TextView>(R.id.allTimeTotalValue)?.text = formatBytes(it.totalBytes)
        }
    }

    private fun updateStatisticsCards(statistics: alie.data.model.TrafficStatistics) {
        // Statistics are already shown in period cards, this is just for future use
    }

    private fun loadChartData(repository: TrafficRepository) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                // Get last 7 days hourly aggregation
                val endTime = System.currentTimeMillis()
                val startTime = endTime - (7 * 24 * 60 * 60 * 1000L)
                
                val aggregations = withContext(Dispatchers.IO) {
                    repository.getHourlyAggregation(packageName, startTime, endTime)
                }
                
                updateChart(aggregations)
            } catch (e: Exception) {
                // Handle error
            }
        }
    }

    private fun updateChart(aggregations: List<alie.data.model.TrafficAggregation>) {
        val chart = fragmentView?.findViewById<LineChart>(R.id.trafficChart)
        chart?.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            setDragEnabled(true)
            setScaleEnabled(true)
            setPinchZoom(true)
            
                val entries = aggregations.mapIndexed { index, agg ->
                    Entry(index.toFloat(), (agg.incomingBytes + agg.outgoingBytes).toFloat())
                }
            
            val dataSet = LineDataSet(entries, "Traffic").apply {
                color = requireContext().getColor(R.color.primary)
                valueTextColor = requireContext().getColor(R.color.on_surface)
                lineWidth = 2f
                setCircleColor(requireContext().getColor(R.color.primary))
                circleRadius = 4f
                setDrawCircleHole(false)
                valueTextSize = 10f
                setDrawFilled(true)
                fillColor = requireContext().getColor(R.color.primary)
                fillAlpha = 100
            }
            
            val lineData = LineData(dataSet)
            data = lineData
            invalidate()
            
            // Configure X-axis
            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                setDrawGridLines(false)
                textSize = 10f
                textColor = requireContext().getColor(R.color.on_surface_variant)
            }
            
            axisLeft.apply {
                setDrawGridLines(true)
                textColor = requireContext().getColor(R.color.on_surface_variant)
                axisMinimum = 0f
            }
            
            axisRight.isEnabled = false
            legend.isEnabled = false
        }
    }

    private fun loadTopData(repository: TrafficRepository) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val endTime = System.currentTimeMillis()
                val startTime = endTime - (7 * 24 * 60 * 60 * 1000L)
                
                val records = withContext(Dispatchers.IO) {
                    repository.getTrafficForLastNDays(packageName, 7)
                }
                
                // Process top connections (by IP)
                val connectionMap = mutableMapOf<String, Long>()
                records.forEach { record ->
                    val key = record.destinationIp ?: "Unknown"
                    connectionMap[key] = (connectionMap[key] ?: 0L) + record.bytesReceived + record.bytesSent
                }
                
                val topConnections = connectionMap.entries
                    .sortedByDescending { it.value }
                    .take(5)
                    .map { ConnectionItem(it.key, it.value) }
                
                // Process top protocols
                val protocolMap = mutableMapOf<String, Long>()
                records.forEach { record ->
                    val key = record.protocolType ?: "UNKNOWN"
                    protocolMap[key] = (protocolMap[key] ?: 0L) + record.bytesReceived + record.bytesSent
                }
                
                val topProtocols = protocolMap.entries
                    .sortedByDescending { it.value }
                    .take(5)
                    .map { ProtocolItem(it.key, it.value) }
                
                updateTopLists(topConnections, topProtocols)
                
            } catch (e: Exception) {
                // Handle error
            }
        }
    }

    private fun updateTopLists(connections: List<ConnectionItem>, protocols: List<ProtocolItem>) {
        val connectionsRecyclerView = fragmentView?.findViewById<RecyclerView>(R.id.topConnectionsRecyclerView)
        connectionsRecyclerView?.adapter = ConnectionAdapter(connections)
        
        val protocolsRecyclerView = fragmentView?.findViewById<RecyclerView>(R.id.topProtocolsRecyclerView)
        protocolsRecyclerView?.adapter = ProtocolAdapter(protocols)
    }

    private fun getTodayStart(): Long {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    private fun getWeekStart(): Long {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.DAY_OF_WEEK, calendar.firstDayOfWeek)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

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

    override fun onDestroyView() {
        super.onDestroyView()
        fragmentView = null
    }

    data class ConnectionItem(val ip: String, val bytes: Long)
    data class ProtocolItem(val protocol: String, val bytes: Long)
}

