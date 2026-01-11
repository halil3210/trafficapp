package alie.data.dao

import androidx.room.*
import alie.data.model.BlockedApp
import alie.data.model.BlockingRule
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockingDao {

    // BlockedApp operations
    @Query("SELECT * FROM blocked_apps WHERE packageName = :packageName LIMIT 1")
    suspend fun getBlockedApp(packageName: String): BlockedApp?

    @Query("SELECT * FROM blocked_apps WHERE isBlocked = 1")
    fun getAllBlockedApps(): Flow<List<BlockedApp>>

    @Query("SELECT * FROM blocked_apps WHERE isBlocked = 0")
    fun getAllWhitelistedApps(): Flow<List<BlockedApp>>

    @Query("SELECT * FROM blocked_apps")
    fun getAllBlockingEntries(): Flow<List<BlockedApp>>

    @Query("SELECT * FROM blocked_apps WHERE packageName = :packageName")
    fun getBlockedAppFlow(packageName: String): Flow<BlockedApp?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBlockedApp(app: BlockedApp): Long

    @Update
    suspend fun updateBlockedApp(app: BlockedApp)

    @Delete
    suspend fun deleteBlockedApp(app: BlockedApp)

    @Query("DELETE FROM blocked_apps WHERE packageName = :packageName")
    suspend fun deleteBlockedAppByPackage(packageName: String)

    @Query("DELETE FROM blocked_apps")
    suspend fun deleteAllBlockedApps()

    // BlockingRule operations
    @Query("SELECT * FROM blocking_rules WHERE packageName = :packageName AND isActive = 1")
    suspend fun getActiveRulesForApp(packageName: String): List<BlockingRule>

    @Query("SELECT * FROM blocking_rules WHERE packageName = :packageName")
    fun getRulesForApp(packageName: String): Flow<List<BlockingRule>>

    @Query("SELECT * FROM blocking_rules WHERE isActive = 1")
    fun getAllActiveRules(): Flow<List<BlockingRule>>

    @Query("SELECT * FROM blocking_rules")
    fun getAllRules(): Flow<List<BlockingRule>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: BlockingRule): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRules(rules: List<BlockingRule>)

    @Update
    suspend fun updateRule(rule: BlockingRule)

    @Delete
    suspend fun deleteRule(rule: BlockingRule)

    @Query("DELETE FROM blocking_rules WHERE packageName = :packageName")
    suspend fun deleteRulesForApp(packageName: String)

    @Query("DELETE FROM blocking_rules")
    suspend fun deleteAllRules()

    @Query("UPDATE blocking_rules SET isActive = :isActive WHERE id = :ruleId")
    suspend fun setRuleActive(ruleId: Long, isActive: Boolean)

    // Combined queries
    @Query("""
        SELECT * FROM blocked_apps 
        WHERE packageName = :packageName 
        AND isBlocked = 1
    """)
    suspend fun isAppBlocked(packageName: String): BlockedApp?

    @Query("""
        SELECT ba.* FROM blocked_apps ba
        LEFT JOIN blocking_rules br ON ba.packageName = br.packageName
        WHERE ba.isBlocked = 1 
        AND (br.isActive = 1 OR br.id IS NULL)
    """)
    fun getCurrentlyBlockedApps(): Flow<List<BlockedApp>>
}
