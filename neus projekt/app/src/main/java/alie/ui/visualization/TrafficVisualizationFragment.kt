package alie.ui.visualization

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.github.mikephil.charting.charts.*
import com.github.mikephil.charting.components.Legend
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.*
import com.github.mikephil.charting.formatter.ValueFormatter
import com.github.mikephil.charting.charts.HorizontalBarChart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import alie.R
import alie.data.database.TrafficDatabase
import alie.data.model.TrafficRecord
import alie.data.repository.TrafficRepository
import java.text.SimpleDateFormat
import java.util.*

class TrafficVisualizationFragment : Fragment() {

    private lateinit var viewModel: TrafficVisualizationViewModel
    private var fragmentView: View? = null

    // Charts
    private var lineChart: LineChart? = null
    private var barChart: BarChart? = null
    private var pieChart: PieChart? = null

    // UI Elements
    private var appSpinner: Spinner? = null
    private var timeRangeSpinner: Spinner? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_traffic_visualization, container, false)
        fragmentView = view
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupViewModel()
        setupCharts()
        setupUI()
        observeData()
        loadInitialData()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // Stop live updates when view is destroyed
        viewModel.stopLiveUpdates()
        fragmentView = null
    }

    override fun onPause() {
        super.onPause()
        // Optionally pause updates when fragment is not visible
        // viewModel.stopLiveUpdates()
    }

    override fun onResume() {
        super.onResume()
        // Restart updates when fragment becomes visible
        startLiveUpdates()
    }

    private fun setupViewModel() {
        val database = TrafficDatabase.getDatabase(requireContext())
        val repository = TrafficRepository(database.trafficDao())
        viewModel = ViewModelProvider(
            this,
            TrafficVisualizationViewModelFactory(requireActivity().application, repository)
        )[TrafficVisualizationViewModel::class.java]
    }

    private fun setupCharts() {
        // Line Chart for traffic over time
        lineChart = fragmentView?.findViewById(R.id.lineChart)
        lineChart?.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            setDragEnabled(true)
            setScaleEnabled(true)
            setPinchZoom(true)
            setBackgroundColor(Color.WHITE)
            
            legend.apply {
                form = Legend.LegendForm.LINE
                textSize = 12f
                verticalAlignment = Legend.LegendVerticalAlignment.BOTTOM
                horizontalAlignment = Legend.LegendHorizontalAlignment.LEFT
                orientation = Legend.LegendOrientation.HORIZONTAL
                setDrawInside(false)
            }

            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                textSize = 12f
                setDrawGridLines(false)
                granularity = 1f
                isGranularityEnabled = true
            }

            axisLeft.apply {
                textSize = 12f
                setDrawGridLines(true)
                axisMinimum = 0f
            }

            axisRight.isEnabled = false
        }

        // Bar Chart for network type comparison
        barChart = fragmentView?.findViewById(R.id.barChart)
        barChart?.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            setDragEnabled(true)
            setScaleEnabled(true)
            setPinchZoom(true)
            setBackgroundColor(Color.WHITE)
            
            legend.apply {
                form = Legend.LegendForm.SQUARE
                textSize = 12f
                verticalAlignment = Legend.LegendVerticalAlignment.BOTTOM
                horizontalAlignment = Legend.LegendHorizontalAlignment.LEFT
                orientation = Legend.LegendOrientation.HORIZONTAL
                setDrawInside(false)
            }

            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                textSize = 12f
                setDrawGridLines(false)
                granularity = 1f
                isGranularityEnabled = true
            }

            axisLeft.apply {
                textSize = 12f
                setDrawGridLines(true)
                axisMinimum = 0f
            }

            axisRight.isEnabled = false
        }

        // Pie Chart for network type overview
        pieChart = fragmentView?.findViewById(R.id.pieChart)
        pieChart?.apply {
            description.isEnabled = false
            setHoleColor(Color.WHITE)
            setTransparentCircleColor(Color.WHITE)
            transparentCircleRadius = 61f
            setHoleRadius(58f)
            rotationAngle = 0f
            isRotationEnabled = true
            isHighlightPerTapEnabled = true
            setEntryLabelColor(Color.BLACK)
            setEntryLabelTextSize(12f)
            setCenterText("Netzwerktyp")
            setCenterTextSize(14f)

            legend.apply {
                verticalAlignment = Legend.LegendVerticalAlignment.BOTTOM
                horizontalAlignment = Legend.LegendHorizontalAlignment.CENTER
                orientation = Legend.LegendOrientation.HORIZONTAL
                setDrawInside(false)
                textSize = 12f
            }
        }

        // Hourly Usage Chart
        val hourlyUsageChart = fragmentView?.findViewById<BarChart>(R.id.hourlyUsageChart)
        hourlyUsageChart?.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            setDragEnabled(true)
            setScaleEnabled(true)
            setPinchZoom(false)
            setBackgroundColor(Color.WHITE)

            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                setDrawGridLines(false)
                textSize = 12f
                valueFormatter = object : ValueFormatter() {
                    private val hours = (0..23).map { String.format("%02d:00", it) }
                    override fun getFormattedValue(value: Float): String {
                        val index = value.toInt()
                        return if (index >= 0 && index < hours.size) hours[index] else ""
                    }
                }
            }

            axisLeft.apply {
                setDrawGridLines(true)
                textSize = 12f
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        return formatBytes(value.toLong())
                    }
                }
            }

            axisRight.isEnabled = false

            legend.apply {
                isEnabled = false
            }
        }

        // Daily Usage Chart
        val dailyUsageChart = fragmentView?.findViewById<BarChart>(R.id.dailyUsageChart)
        dailyUsageChart?.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            setDragEnabled(true)
            setScaleEnabled(true)
            setPinchZoom(false)
            setBackgroundColor(Color.WHITE)

            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                setDrawGridLines(false)
                textSize = 12f
                valueFormatter = object : ValueFormatter() {
                    private val days = arrayOf("So", "Mo", "Di", "Mi", "Do", "Fr", "Sa")
                    override fun getFormattedValue(value: Float): String {
                        val index = value.toInt()
                        return if (index >= 0 && index < days.size) days[index] else ""
                    }
                }
            }

            axisLeft.apply {
                setDrawGridLines(true)
                textSize = 12f
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        return formatBytes(value.toLong())
                    }
                }
            }

            axisRight.isEnabled = false

            legend.apply {
                isEnabled = false
            }
        }

        // Top Apps Chart
        val topAppsChart = fragmentView?.findViewById<HorizontalBarChart>(R.id.topAppsChart)
        topAppsChart?.apply {
            description.isEnabled = false
            setTouchEnabled(true)
            setDragEnabled(true)
            setScaleEnabled(true)
            setPinchZoom(false)
            setBackgroundColor(Color.WHITE)

            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                setDrawGridLines(false)
                textSize = 12f
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        return formatBytes(value.toLong())
                    }
                }
            }

            axisLeft.apply {
                setDrawLabels(false)
                setDrawGridLines(false)
            }

            axisRight.isEnabled = false

            legend.apply {
                isEnabled = false
            }
        }
    }

    private fun setupUI() {
        // App Spinner
        appSpinner = fragmentView?.findViewById(R.id.appSpinner)
        
        // Time Range Spinner
        timeRangeSpinner = fragmentView?.findViewById(R.id.timeRangeSpinner)
        timeRangeSpinner?.adapter = ArrayAdapter.createFromResource(
            requireContext(),
            R.array.time_range_options,
            android.R.layout.simple_spinner_item
        ).also { adapter ->
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }

        timeRangeSpinner?.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                loadTrafficData()
                // Restart live updates with new time range
                startLiveUpdates()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // Refresh Button
        val refreshButton = fragmentView?.findViewById<Button>(R.id.refreshButton)
        refreshButton?.setOnClickListener {
            loadTrafficData()
        }
    }

    private fun observeData() {
        // Observe apps list
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.apps.collect { apps ->
                updateAppSpinner(apps)
            }
        }

        // Observe traffic data
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.trafficData.collect { data ->
                if (data.isNotEmpty()) {
                    updateCharts(data)
                }
            }
        }

        // Observe network type data
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.networkTypeData.collect { data ->
                if (data.isNotEmpty()) {
                    updateNetworkTypeChart(data)
                }
            }
        }

        // Observe advanced analytics data
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.hourlyUsagePattern.collect { data ->
                if (data.isNotEmpty()) {
                    updateHourlyUsageChart(data)
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.dailyUsagePattern.collect { data ->
                if (data.isNotEmpty()) {
                    updateDailyUsageChart(data)
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.topAppsByTraffic.collect { data ->
                if (data.isNotEmpty()) {
                    updateTopAppsChart(data)
                }
            }
        }
    }

    private fun loadInitialData() {
        viewModel.loadApps()
        loadTrafficData()
        loadAdvancedAnalytics()
        startLiveUpdates()
    }

    private fun loadAdvancedAnalytics() {
        val timeRange = when (timeRangeSpinner?.selectedItemPosition ?: 0) {
            0 -> TrafficVisualizationViewModel.TimeRange.TODAY
            1 -> TrafficVisualizationViewModel.TimeRange.WEEK
            2 -> TrafficVisualizationViewModel.TimeRange.MONTH
            else -> TrafficVisualizationViewModel.TimeRange.MONTH
        }
        viewModel.loadAdvancedAnalytics(timeRange)
    }

    private fun startLiveUpdates() {
        viewLifecycleOwner.lifecycleScope.launch {
            val timeRange = when (timeRangeSpinner?.selectedItemPosition ?: 0) {
                0 -> TrafficVisualizationViewModel.TimeRange.TODAY
                1 -> TrafficVisualizationViewModel.TimeRange.WEEK
                2 -> TrafficVisualizationViewModel.TimeRange.MONTH
                else -> TrafficVisualizationViewModel.TimeRange.TODAY
            }
            val selectedApp = appSpinner?.selectedItem?.toString()
            viewModel.startLiveUpdates(timeRange, selectedApp)
        }
    }

    private fun loadTrafficData() {
        val selectedApp = appSpinner?.selectedItem?.toString() ?: "Alle Apps"
        val timeRange = when (timeRangeSpinner?.selectedItemPosition ?: 0) {
            0 -> TrafficVisualizationViewModel.TimeRange.TODAY
            1 -> TrafficVisualizationViewModel.TimeRange.WEEK
            2 -> TrafficVisualizationViewModel.TimeRange.MONTH
            else -> TrafficVisualizationViewModel.TimeRange.TODAY
        }

        if (selectedApp == "Alle Apps") {
            viewModel.loadAllTrafficData(timeRange)
        } else {
            viewModel.loadTrafficDataForApp(selectedApp, timeRange)
        }
        
        viewModel.loadNetworkTypeData(timeRange)
    }

    private fun updateAppSpinner(apps: List<String>) {
        val allApps = listOf("Alle Apps") + apps
        appSpinner?.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            allApps
        ).also { adapter ->
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }

        appSpinner?.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                loadTrafficData()
                // Restart live updates with new app selection
                startLiveUpdates()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun updateCharts(records: List<TrafficRecord>) {
        updateLineChart(records)
        updateBarChart(records)
    }

    private fun updateLineChart(records: List<TrafficRecord>) {
        val entriesIncoming = mutableListOf<Entry>()
        val entriesOutgoing = mutableListOf<Entry>()

        // Group by day
        val groupedByDay = records.groupBy { record ->
            val calendar = Calendar.getInstance()
            calendar.timeInMillis = record.timestamp
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            calendar.timeInMillis
        }.toSortedMap()

        var index = 0f
        groupedByDay.forEach { (day, dayRecords) ->
            val incoming = dayRecords.filter { it.direction == "INCOMING" }
                .sumOf { it.bytesReceived }
            val outgoing = dayRecords.filter { it.direction == "OUTGOING" }
                .sumOf { it.bytesSent }

            entriesIncoming.add(Entry(index, incoming.toFloat()))
            entriesOutgoing.add(Entry(index, outgoing.toFloat()))
            index++
        }

        val dataSetIncoming = LineDataSet(entriesIncoming, "Eingehend").apply {
            color = Color.BLUE
            setCircleColor(Color.BLUE)
            lineWidth = 2f
            circleRadius = 4f
            setDrawCircleHole(false)
            valueTextSize = 10f
            setDrawFilled(true)
            fillColor = Color.BLUE
            fillAlpha = 100
        }

        val dataSetOutgoing = LineDataSet(entriesOutgoing, "Ausgehend").apply {
            color = Color.RED
            setCircleColor(Color.RED)
            lineWidth = 2f
            circleRadius = 4f
            setDrawCircleHole(false)
            valueTextSize = 10f
            setDrawFilled(true)
            fillColor = Color.RED
            fillAlpha = 100
        }

        val lineData = LineData(dataSetIncoming, dataSetOutgoing)
        lineChart?.data = lineData

        // Format X axis with dates
        val dateFormat = SimpleDateFormat("dd.MM", Locale.getDefault())
        lineChart?.xAxis?.valueFormatter = object : ValueFormatter() {
            override fun getFormattedValue(value: Float): String {
                val index = value.toInt()
                if (index >= 0 && index < groupedByDay.keys.size) {
                    val day = groupedByDay.keys.elementAt(index)
                    return dateFormat.format(Date(day))
                }
                return ""
            }
        }

        lineChart?.invalidate()
    }

    private fun updateBarChart(records: List<TrafficRecord>) {
        val wifiData = records.filter { it.networkType == "WIFI" }
        val mobileData = records.filter { it.networkType == "MOBILE" }

        val wifiIncoming = wifiData.filter { it.direction == "INCOMING" }.sumOf { it.bytesReceived }
        val wifiOutgoing = wifiData.filter { it.direction == "OUTGOING" }.sumOf { it.bytesSent }
        val mobileIncoming = mobileData.filter { it.direction == "INCOMING" }.sumOf { it.bytesReceived }
        val mobileOutgoing = mobileData.filter { it.direction == "OUTGOING" }.sumOf { it.bytesSent }

        val entriesIncoming = listOf(
            BarEntry(0f, wifiIncoming.toFloat()),
            BarEntry(1f, mobileIncoming.toFloat())
        )
        val entriesOutgoing = listOf(
            BarEntry(0f, wifiOutgoing.toFloat()),
            BarEntry(1f, mobileOutgoing.toFloat())
        )

        val dataSetIncoming = BarDataSet(entriesIncoming, "Eingehend").apply {
            color = Color.BLUE
            valueTextSize = 10f
            setDrawValues(true)
        }

        val dataSetOutgoing = BarDataSet(entriesOutgoing, "Ausgehend").apply {
            color = Color.RED
            valueTextSize = 10f
            setDrawValues(true)
        }

        val barData = BarData(dataSetIncoming, dataSetOutgoing).apply {
            barWidth = 0.35f
        }

        barChart?.data = barData
        barChart?.xAxis?.valueFormatter = object : ValueFormatter() {
            override fun getFormattedValue(value: Float): String {
                return when (value.toInt()) {
                    0 -> "WiFi"
                    1 -> "Mobile"
                    else -> ""
                }
            }
        }
        barChart?.invalidate()
    }

    private fun updateNetworkTypeChart(data: Map<String, Long>) {
        val entries = mutableListOf<PieEntry>()
        
        data.forEach { (networkType, bytes) ->
            val label = when (networkType) {
                "WIFI" -> "WiFi"
                "MOBILE" -> "Mobile"
                else -> networkType
            }
            entries.add(PieEntry(bytes.toFloat(), label))
        }

        val dataSet = PieDataSet(entries, "").apply {
            colors = listOf(Color.BLUE, Color.RED, Color.GREEN, Color.YELLOW)
            valueTextSize = 12f
            valueTextColor = Color.WHITE
            setDrawIcons(false)
        }

        val pieData = PieData(dataSet).apply {
            setValueFormatter(object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String {
                    return formatBytes(value.toLong())
                }
            })
        }

        pieChart?.data = pieData
        pieChart?.invalidate()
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

    private fun updateHourlyUsageChart(hourlyData: Map<Int, Long>) {
        val hourlyUsageChart = fragmentView?.findViewById<BarChart>(R.id.hourlyUsageChart) ?: return

        val entries = hourlyData.entries
            .sortedBy { it.key }
            .map { BarEntry(it.key.toFloat(), it.value.toFloat()) }

        val dataSet = BarDataSet(entries, "Traffic").apply {
            color = Color.BLUE
            valueTextSize = 10f
            setDrawValues(false)
        }

        val barData = BarData(dataSet)
        barData.barWidth = 0.8f

        hourlyUsageChart.apply {
            data = barData
            invalidate()
        }
    }

    private fun updateDailyUsageChart(dailyData: Map<String, Long>) {
        val dailyUsageChart = fragmentView?.findViewById<BarChart>(R.id.dailyUsageChart) ?: return

        // Map day names to indices for consistent ordering
        val dayOrder = arrayOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
        val dayIndices = dayOrder.withIndex().associate { it.value to it.index }

        val entries = dailyData.entries
            .sortedBy { dayIndices[it.key] ?: 7 }
            .mapIndexed { index, entry ->
                BarEntry(index.toFloat(), entry.value.toFloat())
            }

        val dataSet = BarDataSet(entries, "Traffic").apply {
            color = Color.GREEN
            valueTextSize = 10f
            setDrawValues(false)
        }

        val barData = BarData(dataSet)
        barData.barWidth = 0.8f

        dailyUsageChart.apply {
            data = barData
            invalidate()
        }
    }

    private fun updateTopAppsChart(topApps: List<Pair<String, Long>>) {
        val topAppsChart = fragmentView?.findViewById<HorizontalBarChart>(R.id.topAppsChart) ?: return

        val entries = topApps.mapIndexed { index, (appName, traffic) ->
            BarEntry(index.toFloat(), traffic.toFloat())
        }

        val dataSet = BarDataSet(entries, "Traffic").apply {
            colors = listOf(Color.MAGENTA, Color.CYAN, Color.YELLOW, Color.LTGRAY, Color.rgb(255, 165, 0))
            valueTextSize = 10f
            setDrawValues(true)
            valueFormatter = object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String {
                    return formatBytes(value.toLong())
                }
            }
        }

        val barData = BarData(dataSet)
        barData.barWidth = 0.8f

        topAppsChart.apply {
            data = barData
            axisLeft.valueFormatter = object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String {
                    val appIndex = value.toInt()
                    return if (appIndex >= 0 && appIndex < topApps.size) {
                        topApps[appIndex].first.take(15) + if (topApps[appIndex].first.length > 15) "..." else ""
                    } else ""
                }
            }
            invalidate()
        }
    }

}
