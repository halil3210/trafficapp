package alie.data.repository

import alie.data.dao.BlockingDao
import alie.data.model.BlockedApp
import alie.data.model.BlockingRule
import kotlinx.coroutines.flow.Flow

class BlockingRepository(private val blockingDao: BlockingDao) {

    // BlockedApp operations
    suspend fun isAppBlocked(packageName: String): Boolean {
        return blockingDao.isAppBlocked(packageName) != null
    }

    fun getAllBlockedApps(): Flow<List<BlockedApp>> {
        return blockingDao.getAllBlockedApps()
    }

    fun getAllWhitelistedApps(): Flow<List<BlockedApp>> {
        return blockingDao.getAllWhitelistedApps()
    }

    fun getAllBlockingEntries(): Flow<List<BlockedApp>> {
        return blockingDao.getAllBlockingEntries()
    }

    fun getBlockedAppFlow(packageName: String): Flow<BlockedApp?> {
        return blockingDao.getBlockedAppFlow(packageName)
    }

    suspend fun blockApp(packageName: String) {
        val blockedApp = BlockedApp(
            packageName = packageName,
            isBlocked = true,
            updatedAt = System.currentTimeMillis()
        )
        blockingDao.insertBlockedApp(blockedApp)
    }

    suspend fun unblockApp(packageName: String) {
        blockingDao.deleteBlockedAppByPackage(packageName)
    }

    suspend fun whitelistApp(packageName: String) {
        val whitelistedApp = BlockedApp(
            packageName = packageName,
            isBlocked = false,
            updatedAt = System.currentTimeMillis()
        )
        blockingDao.insertBlockedApp(whitelistedApp)
    }

    suspend fun removeFromWhitelist(packageName: String) {
        blockingDao.deleteBlockedAppByPackage(packageName)
    }

    suspend fun toggleAppBlocking(packageName: String): Boolean {
        val existing = blockingDao.getBlockedApp(packageName)
        return if (existing != null) {
            if (existing.isBlocked) {
                unblockApp(packageName)
                false
            } else {
                blockApp(packageName)
                true
            }
        } else {
            blockApp(packageName)
            true
        }
    }

    // BlockingRule operations
    suspend fun getActiveRulesForApp(packageName: String): List<BlockingRule> {
        return blockingDao.getActiveRulesForApp(packageName)
    }

    fun getRulesForApp(packageName: String): Flow<List<BlockingRule>> {
        return blockingDao.getRulesForApp(packageName)
    }

    fun getAllActiveRules(): Flow<List<BlockingRule>> {
        return blockingDao.getAllActiveRules()
    }

    suspend fun addRule(rule: BlockingRule): Long {
        return blockingDao.insertRule(rule)
    }

    suspend fun updateRule(rule: BlockingRule) {
        blockingDao.updateRule(rule)
    }

    suspend fun deleteRule(rule: BlockingRule) {
        blockingDao.deleteRule(rule)
    }

    suspend fun deleteRulesForApp(packageName: String) {
        blockingDao.deleteRulesForApp(packageName)
    }

    suspend fun setRuleActive(ruleId: Long, isActive: Boolean) {
        blockingDao.setRuleActive(ruleId, isActive)
    }

    // Time-based rule helpers
    suspend fun addTimeBasedRule(
        packageName: String,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        daysOfWeek: List<Int> // 1=Monday, 7=Sunday
    ): Long {
        val rule = BlockingRule(
            packageName = packageName,
            ruleType = BlockingRule.RuleType.TIME_BASED,
            isActive = true,
            startHour = startHour,
            startMinute = startMinute,
            endHour = endHour,
            endMinute = endMinute,
            daysOfWeek = daysOfWeek.joinToString(",")
        )
        return blockingDao.insertRule(rule)
    }

    // Network-based rule helpers
    suspend fun addNetworkBasedRule(
        packageName: String,
        blockOnWifi: Boolean,
        blockOnMobile: Boolean
    ): Long {
        val rule = BlockingRule(
            packageName = packageName,
            ruleType = BlockingRule.RuleType.NETWORK_BASED,
            isActive = true,
            blockOnWifi = blockOnWifi,
            blockOnMobile = blockOnMobile
        )
        return blockingDao.insertRule(rule)
    }

    // Check if app should be blocked right now
    suspend fun shouldBlockApp(packageName: String, currentNetworkType: String): Boolean {
        // Check if app is in blacklist
        val blockedApp = blockingDao.isAppBlocked(packageName)
        if (blockedApp == null) {
            return false // Not blocked
        }

        if (!blockedApp.isBlocked) {
            return false // Whitelisted
        }

        // Check active rules
        val activeRules = blockingDao.getActiveRulesForApp(packageName)
        if (activeRules.isEmpty()) {
            return true // Blocked with no rules = always block
        }

        // Check if any rule applies
        for (rule in activeRules) {
            when (rule.ruleType) {
                BlockingRule.RuleType.ALWAYS -> return true
                BlockingRule.RuleType.TIME_BASED -> {
                    if (isTimeRuleActive(rule)) {
                        return true
                    }
                }
                BlockingRule.RuleType.NETWORK_BASED -> {
                    if (isNetworkRuleActive(rule, currentNetworkType)) {
                        return true
                    }
                }
                BlockingRule.RuleType.CUSTOM -> {
                    // Custom rule logic can be added here
                }
            }
        }

        return false // No active rule matches
    }

    private fun isTimeRuleActive(rule: BlockingRule): Boolean {
        val calendar = java.util.Calendar.getInstance()
        val currentHour = calendar.get(java.util.Calendar.HOUR_OF_DAY)
        val currentMinute = calendar.get(java.util.Calendar.MINUTE)
        val currentDayOfWeek = calendar.get(java.util.Calendar.DAY_OF_WEEK)
        // Calendar: Sunday=1, Monday=2, ..., Saturday=7
        // Our format: Monday=1, Sunday=7
        val dayOfWeek = if (currentDayOfWeek == 1) 7 else currentDayOfWeek - 1

        // Check if current day is in rule's days
        val ruleDays = rule.daysOfWeek?.split(",")?.mapNotNull { it.toIntOrNull() } ?: return false
        if (!ruleDays.contains(dayOfWeek)) {
            return false
        }

        // Check if current time is within rule's time range
        val startHour = rule.startHour ?: return false
        val startMinute = rule.startMinute ?: 0
        val endHour = rule.endHour ?: return false
        val endMinute = rule.endMinute ?: 0

        val currentTime = currentHour * 60 + currentMinute
        val startTime = startHour * 60 + startMinute
        val endTime = endHour * 60 + endMinute

        return if (startTime <= endTime) {
            // Same day range
            currentTime >= startTime && currentTime <= endTime
        } else {
            // Overnight range
            currentTime >= startTime || currentTime <= endTime
        }
    }

    private fun isNetworkRuleActive(rule: BlockingRule, networkType: String): Boolean {
        return when (networkType) {
            "WIFI" -> rule.blockOnWifi
            "MOBILE" -> rule.blockOnMobile
            else -> false
        }
    }
}
