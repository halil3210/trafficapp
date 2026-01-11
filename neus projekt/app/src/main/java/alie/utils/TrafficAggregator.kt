package alie.utils

import alie.data.model.TrafficRecord
import alie.data.model.AggregationPeriod
import alie.data.model.TrafficAggregation
import java.util.*

/**
 * Utility class for aggregating traffic data by different time periods
 */
object TrafficAggregator {

    /**
     * Aggregate traffic records by time period
     */
    fun aggregateByPeriod(
        records: List<TrafficRecord>,
        period: AggregationPeriod
    ): List<TrafficAggregation> {
        if (records.isEmpty()) return emptyList()

        val grouped = when (period) {
            AggregationPeriod.HOUR -> groupByHour(records)
            AggregationPeriod.DAY -> groupByDay(records)
            AggregationPeriod.WEEK -> groupByWeek(records)
            AggregationPeriod.MONTH -> groupByMonth(records)
            AggregationPeriod.YEAR -> groupByYear(records)
        }

        return grouped.map { (periodStart, periodRecords) ->
            aggregateRecords(periodRecords, period, periodStart, getPeriodEnd(periodStart, period))
        }.sortedByDescending { it.periodStart }
    }

    private fun groupByHour(records: List<TrafficRecord>): Map<Long, List<TrafficRecord>> {
        return records.groupBy { record ->
            // Round down to nearest hour
            val calendar = Calendar.getInstance().apply { timeInMillis = record.timestamp }
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            calendar.timeInMillis
        }
    }

    private fun groupByDay(records: List<TrafficRecord>): Map<Long, List<TrafficRecord>> {
        return records.groupBy { record ->
            // Round down to start of day
            val calendar = Calendar.getInstance().apply { timeInMillis = record.timestamp }
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            calendar.timeInMillis
        }
    }

    private fun groupByWeek(records: List<TrafficRecord>): Map<Long, List<TrafficRecord>> {
        return records.groupBy { record ->
            // Round down to start of week (Monday)
            val calendar = Calendar.getInstance().apply { timeInMillis = record.timestamp }
            calendar.set(Calendar.DAY_OF_WEEK, calendar.firstDayOfWeek)
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            calendar.timeInMillis
        }
    }

    private fun groupByMonth(records: List<TrafficRecord>): Map<Long, List<TrafficRecord>> {
        return records.groupBy { record ->
            // Round down to start of month
            val calendar = Calendar.getInstance().apply { timeInMillis = record.timestamp }
            calendar.set(Calendar.DAY_OF_MONTH, 1)
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            calendar.timeInMillis
        }
    }

    private fun groupByYear(records: List<TrafficRecord>): Map<Long, List<TrafficRecord>> {
        return records.groupBy { record ->
            // Round down to start of year
            val calendar = Calendar.getInstance().apply { timeInMillis = record.timestamp }
            calendar.set(Calendar.DAY_OF_YEAR, 1)
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            calendar.timeInMillis
        }
    }

    private fun getPeriodEnd(periodStart: Long, period: AggregationPeriod): Long {
        val calendar = Calendar.getInstance().apply { timeInMillis = periodStart }
        
        return when (period) {
            AggregationPeriod.HOUR -> {
                calendar.add(Calendar.HOUR, 1)
                calendar.timeInMillis - 1
            }
            AggregationPeriod.DAY -> {
                calendar.add(Calendar.DAY_OF_YEAR, 1)
                calendar.timeInMillis - 1
            }
            AggregationPeriod.WEEK -> {
                calendar.add(Calendar.WEEK_OF_YEAR, 1)
                calendar.timeInMillis - 1
            }
            AggregationPeriod.MONTH -> {
                calendar.add(Calendar.MONTH, 1)
                calendar.timeInMillis - 1
            }
            AggregationPeriod.YEAR -> {
                calendar.add(Calendar.YEAR, 1)
                calendar.timeInMillis - 1
            }
        }
    }

    private fun aggregateRecords(
        records: List<TrafficRecord>,
        period: AggregationPeriod,
        periodStart: Long,
        periodEnd: Long
    ): TrafficAggregation {
        val packageName = records.firstOrNull()?.packageName ?: ""
        
        var incomingBytes = 0L
        var outgoingBytes = 0L
        var incomingPackets = 0L
        var outgoingPackets = 0L
        var wifiBytes = 0L
        var mobileBytes = 0L

        records.forEach { record ->
            when (record.direction) {
                "INCOMING" -> {
                    incomingBytes += record.bytesReceived
                    incomingPackets++
                }
                "OUTGOING" -> {
                    outgoingBytes += record.bytesSent
                    outgoingPackets++
                }
            }

            when (record.networkType) {
                "WIFI" -> wifiBytes += record.bytesReceived + record.bytesSent
                "MOBILE" -> mobileBytes += record.bytesReceived + record.bytesSent
            }
        }

        return TrafficAggregation(
            packageName = packageName,
            period = period,
            periodStart = periodStart,
            periodEnd = periodEnd,
            incomingBytes = incomingBytes,
            outgoingBytes = outgoingBytes,
            incomingPackets = incomingPackets,
            outgoingPackets = outgoingPackets,
            wifiBytes = wifiBytes,
            mobileBytes = mobileBytes
        )
    }

    /**
     * Get time range for last N days
     */
    fun getLastNDaysRange(days: Int): Pair<Long, Long> {
        val endTime = System.currentTimeMillis()
        val calendar = Calendar.getInstance().apply { timeInMillis = endTime }
        calendar.add(Calendar.DAY_OF_YEAR, -days)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startTime = calendar.timeInMillis
        return Pair(startTime, endTime)
    }

    /**
     * Get time range for current week
     */
    fun getCurrentWeekRange(): Pair<Long, Long> {
        val now = System.currentTimeMillis()
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        calendar.set(Calendar.DAY_OF_WEEK, calendar.firstDayOfWeek)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startTime = calendar.timeInMillis
        return Pair(startTime, now)
    }

    /**
     * Get time range for current month
     */
    fun getCurrentMonthRange(): Pair<Long, Long> {
        val now = System.currentTimeMillis()
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        calendar.set(Calendar.DAY_OF_MONTH, 1)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startTime = calendar.timeInMillis
        return Pair(startTime, now)
    }
}
