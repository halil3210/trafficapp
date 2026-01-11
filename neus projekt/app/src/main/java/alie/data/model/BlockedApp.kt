package alie.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Index

/**
 * Represents a blocked or whitelisted app
 */
@Entity(
    tableName = "blocked_apps",
    indices = [Index(value = ["packageName"], unique = true)]
)
data class BlockedApp(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val packageName: String,
    val isBlocked: Boolean = true, // true = blocked, false = whitelisted
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
