package alie.data.dao

import androidx.room.*
import alie.data.model.TrafficRecord
import alie.data.model.TrafficStatistics
import alie.data.model.TopAppTraffic
import alie.data.model.NetworkTypeTraffic
import kotlinx.coroutines.flow.Flow

@Dao
interface TrafficDao {

    @Query("SELECT * FROM traffic_records WHERE packageName = :packageName ORDER BY timestamp DESC LIMIT :limit")
    fun getTrafficForApp(packageName: String, limit: Int = 100): Flow<List<TrafficRecord>>

    @Query("SELECT * FROM traffic_records WHERE packageName = :packageName AND direction = :direction ORDER BY timestamp DESC LIMIT :limit")
    fun getTrafficForAppByDirection(packageName: String, direction: String, limit: Int = 100): Flow<List<TrafficRecord>>

    @Query("SELECT SUM(bytesReceived) as total FROM traffic_records WHERE packageName = :packageName AND direction = 'INCOMING'")
    fun getTotalIncomingBytes(packageName: String): Flow<Long?>

    @Query("SELECT SUM(bytesSent) as total FROM traffic_records WHERE packageName = :packageName AND direction = 'OUTGOING'")
    fun getTotalOutgoingBytes(packageName: String): Flow<Long?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrafficRecord(record: TrafficRecord): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrafficRecords(records: List<TrafficRecord>)

    @Query("DELETE FROM traffic_records WHERE timestamp < :cutoffTime")
    suspend fun deleteOldRecords(cutoffTime: Long)

    @Query("DELETE FROM traffic_records")
    suspend fun deleteAllRecords()

    @Query("SELECT * FROM traffic_records WHERE packageName = :packageName AND timestamp >= :startTime AND timestamp <= :endTime ORDER BY timestamp DESC")
    fun getTrafficInTimeRange(packageName: String, startTime: Long, endTime: Long): Flow<List<TrafficRecord>>

    // Historical queries
    @Query("SELECT * FROM traffic_records WHERE packageName = :packageName AND timestamp >= :startTime ORDER BY timestamp DESC")
    fun getTrafficSince(packageName: String, startTime: Long): Flow<List<TrafficRecord>>

    @Query("SELECT * FROM traffic_records WHERE packageName = :packageName AND timestamp >= :startTime AND timestamp <= :endTime AND direction = :direction ORDER BY timestamp DESC")
    fun getTrafficInTimeRangeByDirection(
        packageName: String,
        startTime: Long,
        endTime: Long,
        direction: String
    ): Flow<List<TrafficRecord>>

    // Get all records for aggregation (we'll aggregate in Kotlin for better control)
    @Query("SELECT * FROM traffic_records WHERE packageName = :packageName AND timestamp >= :startTime AND timestamp <= :endTime ORDER BY timestamp ASC")
    suspend fun getRecordsForAggregation(
        packageName: String,
        startTime: Long,
        endTime: Long
    ): List<TrafficRecord>

    // Get all records for export (without package name filter)
    @Query("SELECT * FROM traffic_records WHERE timestamp >= :startTime AND timestamp <= :endTime ORDER BY timestamp ASC LIMIT :limit")
    suspend fun getAllRecordsForExport(
        startTime: Long,
        endTime: Long,
        limit: Int = 10000
    ): List<TrafficRecord>

    // Get unique package names
    @Query("SELECT DISTINCT packageName FROM traffic_records WHERE timestamp >= :startTime AND timestamp <= :endTime ORDER BY packageName ASC")
    suspend fun getUniquePackageNames(startTime: Long, endTime: Long): List<String>

    // Get traffic statistics for time range
    // Room will map the columns to the data class properties
    @Query("""
        SELECT 
            COALESCE(SUM(CASE WHEN direction = 'INCOMING' THEN bytesReceived ELSE 0 END), 0) as totalIncoming,
            COALESCE(SUM(CASE WHEN direction = 'OUTGOING' THEN bytesSent ELSE 0 END), 0) as totalOutgoing,
            COUNT(CASE WHEN direction = 'INCOMING' THEN 1 END) as incomingCount,
            COUNT(CASE WHEN direction = 'OUTGOING' THEN 1 END) as outgoingCount
        FROM traffic_records
        WHERE packageName = :packageName 
        AND timestamp >= :startTime
        AND timestamp <= :endTime
    """)
    suspend fun getTrafficStatistics(
        packageName: String,
        startTime: Long,
        endTime: Long
    ): TrafficStatistics?

    // Get top apps by traffic
    @Query("""
        SELECT 
            packageName,
            COALESCE(SUM(bytesReceived + bytesSent), 0) as totalBytes
        FROM traffic_records
        WHERE timestamp >= :startTime
        AND timestamp <= :endTime
        GROUP BY packageName
        ORDER BY totalBytes DESC
        LIMIT :limit
    """)
    suspend fun getTopAppsByTraffic(
        startTime: Long,
        endTime: Long,
        limit: Int = 10
    ): List<TopAppTraffic>

    // Get traffic by network type
    @Query("""
        SELECT 
            networkType,
            COALESCE(SUM(CASE WHEN direction = 'INCOMING' THEN bytesReceived ELSE 0 END), 0) as incomingBytes,
            COALESCE(SUM(CASE WHEN direction = 'OUTGOING' THEN bytesSent ELSE 0 END), 0) as outgoingBytes
        FROM traffic_records
        WHERE packageName = :packageName
        AND timestamp >= :startTime
        AND timestamp <= :endTime
        GROUP BY networkType
    """)
    suspend fun getTrafficByNetworkType(
        packageName: String,
        startTime: Long,
        endTime: Long
    ): List<NetworkTypeTraffic>
}
