package alie.data.repository

import alie.data.dao.TrafficDao
import alie.data.model.TrafficRecord
import alie.data.model.AggregationPeriod
import alie.data.model.TrafficAggregation
import alie.data.model.TrafficStatistics
import alie.data.model.TopAppTraffic
import alie.data.model.NetworkTypeTraffic
import alie.utils.TrafficAggregator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class TrafficRepository(private val trafficDao: TrafficDao) {

    fun getTrafficForApp(packageName: String, limit: Int = 100): Flow<List<TrafficRecord>> {
        return trafficDao.getTrafficForApp(packageName, limit)
    }

    fun getIncomingTraffic(packageName: String, limit: Int = 100): Flow<List<TrafficRecord>> {
        return trafficDao.getTrafficForAppByDirection(packageName, "INCOMING", limit)
    }

    fun getOutgoingTraffic(packageName: String, limit: Int = 100): Flow<List<TrafficRecord>> {
        return trafficDao.getTrafficForAppByDirection(packageName, "OUTGOING", limit)
    }

    suspend fun insertTrafficRecord(record: TrafficRecord) {
        trafficDao.insertTrafficRecord(record)
    }

    suspend fun insertTrafficRecords(records: List<TrafficRecord>) {
        trafficDao.insertTrafficRecords(records)
    }

    fun getTotalIncomingBytes(packageName: String): Flow<Long> {
        return trafficDao.getTotalIncomingBytes(packageName).map { it ?: 0L }
    }

    fun getTotalOutgoingBytes(packageName: String): Flow<Long> {
        return trafficDao.getTotalOutgoingBytes(packageName).map { it ?: 0L }
    }

    // Historical queries
    fun getTrafficSince(packageName: String, startTime: Long): Flow<List<TrafficRecord>> {
        return trafficDao.getTrafficSince(packageName, startTime)
    }

    fun getTrafficInTimeRange(
        packageName: String,
        startTime: Long,
        endTime: Long
    ): Flow<List<TrafficRecord>> {
        return trafficDao.getTrafficInTimeRange(packageName, startTime, endTime)
    }

    fun getTrafficInTimeRangeByDirection(
        packageName: String,
        startTime: Long,
        endTime: Long,
        direction: String
    ): Flow<List<TrafficRecord>> {
        return trafficDao.getTrafficInTimeRangeByDirection(packageName, startTime, endTime, direction)
    }

    // Aggregation methods
    suspend fun getDailyAggregation(
        packageName: String,
        startTime: Long,
        endTime: Long
    ): List<TrafficAggregation> = withContext(Dispatchers.IO) {
        val records = trafficDao.getRecordsForAggregation(packageName, startTime, endTime)
        TrafficAggregator.aggregateByPeriod(records, AggregationPeriod.DAY)
    }

    suspend fun getWeeklyAggregation(
        packageName: String,
        startTime: Long,
        endTime: Long
    ): List<TrafficAggregation> = withContext(Dispatchers.IO) {
        val records = trafficDao.getRecordsForAggregation(packageName, startTime, endTime)
        TrafficAggregator.aggregateByPeriod(records, AggregationPeriod.WEEK)
    }

    suspend fun getMonthlyAggregation(
        packageName: String,
        startTime: Long,
        endTime: Long
    ): List<TrafficAggregation> = withContext(Dispatchers.IO) {
        val records = trafficDao.getRecordsForAggregation(packageName, startTime, endTime)
        TrafficAggregator.aggregateByPeriod(records, AggregationPeriod.MONTH)
    }

    suspend fun getHourlyAggregation(
        packageName: String,
        startTime: Long,
        endTime: Long
    ): List<TrafficAggregation> = withContext(Dispatchers.IO) {
        val records = trafficDao.getRecordsForAggregation(packageName, startTime, endTime)
        TrafficAggregator.aggregateByPeriod(records, AggregationPeriod.HOUR)
    }

    suspend fun getAggregationByPeriod(
        packageName: String,
        startTime: Long,
        endTime: Long,
        period: AggregationPeriod
    ): List<TrafficAggregation> = withContext(Dispatchers.IO) {
        val records = trafficDao.getRecordsForAggregation(packageName, startTime, endTime)
        TrafficAggregator.aggregateByPeriod(records, period)
    }

    // Statistics
    suspend fun getTrafficStatistics(
        packageName: String,
        startTime: Long,
        endTime: Long
    ): TrafficStatistics? {
        return trafficDao.getTrafficStatistics(packageName, startTime, endTime)
    }

    suspend fun getTopAppsByTraffic(
        startTime: Long,
        endTime: Long,
        limit: Int = 10
    ): List<TopAppTraffic> {
        return trafficDao.getTopAppsByTraffic(startTime, endTime, limit)
    }

    suspend fun getTrafficByNetworkType(
        packageName: String,
        startTime: Long,
        endTime: Long
    ): List<NetworkTypeTraffic> {
        return trafficDao.getTrafficByNetworkType(packageName, startTime, endTime)
    }

    // Convenience methods for common time ranges
    suspend fun getTrafficForLastNDays(packageName: String, days: Int): List<TrafficRecord> {
        val endTime = System.currentTimeMillis()
        val startTime = endTime - (days * 24 * 60 * 60 * 1000L)
        return trafficDao.getRecordsForAggregation(packageName, startTime, endTime)
    }

    suspend fun getTrafficForCurrentWeek(packageName: String): List<TrafficRecord> {
        val calendar = java.util.Calendar.getInstance()
        calendar.set(java.util.Calendar.DAY_OF_WEEK, calendar.firstDayOfWeek)
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
        calendar.set(java.util.Calendar.MINUTE, 0)
        calendar.set(java.util.Calendar.SECOND, 0)
        calendar.set(java.util.Calendar.MILLISECOND, 0)
        val startTime = calendar.timeInMillis
        val endTime = System.currentTimeMillis()
        return trafficDao.getRecordsForAggregation(packageName, startTime, endTime)
    }

    suspend fun getTrafficForCurrentMonth(packageName: String): List<TrafficRecord> {
        val calendar = java.util.Calendar.getInstance()
        calendar.set(java.util.Calendar.DAY_OF_MONTH, 1)
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
        calendar.set(java.util.Calendar.MINUTE, 0)
        calendar.set(java.util.Calendar.SECOND, 0)
        calendar.set(java.util.Calendar.MILLISECOND, 0)
        val startTime = calendar.timeInMillis
        val endTime = System.currentTimeMillis()
        return trafficDao.getRecordsForAggregation(packageName, startTime, endTime)
    }

    suspend fun cleanupOldRecords(daysToKeep: Int = 30) {
        val cutoffTime = System.currentTimeMillis() - (daysToKeep * 24 * 60 * 60 * 1000L)
        trafficDao.deleteOldRecords(cutoffTime)
    }

    suspend fun getUniquePackageNames(startTime: Long, endTime: Long): List<String> {
        return withContext(Dispatchers.IO) {
            trafficDao.getUniquePackageNames(startTime, endTime)
        }
    }

    suspend fun getAllRecordsForExport(startTime: Long, endTime: Long, limit: Int = 10000): List<TrafficRecord> {
        return withContext(Dispatchers.IO) {
            trafficDao.getAllRecordsForExport(startTime, endTime, limit)
        }
    }

    suspend fun getRecordsForApp(packageName: String, startTime: Long, endTime: Long): List<TrafficRecord> {
        return withContext(Dispatchers.IO) {
            trafficDao.getRecordsForAggregation(packageName, startTime, endTime)
        }
    }
}
