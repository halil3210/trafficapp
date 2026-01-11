package alie.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Index

/**
 * Blocking rules for apps (time-based, network-based)
 */
@Entity(
    tableName = "blocking_rules",
    indices = [Index(value = ["packageName", "ruleType"])]
)
data class BlockingRule(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val packageName: String,
    val ruleType: RuleType,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    
    // Time-based rule fields
    val startHour: Int? = null,      // 0-23
    val startMinute: Int? = null,    // 0-59
    val endHour: Int? = null,        // 0-23
    val endMinute: Int? = null,      // 0-59
    val daysOfWeek: String? = null,  // Comma-separated: "1,2,3" (Monday=1, Sunday=7)
    
    // Network-based rule fields
    val blockOnWifi: Boolean = false,
    val blockOnMobile: Boolean = false,
    
    // Additional rule data (JSON string for flexibility)
    val ruleData: String? = null
) {
    enum class RuleType {
        TIME_BASED,      // Block during specific time periods
        NETWORK_BASED,   // Block on specific network types
        ALWAYS,          // Always block
        CUSTOM           // Custom rule with ruleData
    }
}
