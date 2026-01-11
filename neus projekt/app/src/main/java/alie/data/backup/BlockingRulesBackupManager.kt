package alie.data.backup

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import alie.data.database.TrafficDatabase
import alie.data.model.BlockedApp
import alie.data.model.BlockingRule
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

/**
 * Manages backup and restore operations for blocking rules
 */
data class BlockingRulesBackup(
    val backupDate: Long,
    val backupVersion: String = "1.0",
    val blockedApps: List<BlockedApp>,
    val blockingRules: List<BlockingRule>,
    val appVersion: String = "1.0.0"
)

class BlockingRulesBackupManager(private val context: Context) {

    private val database = TrafficDatabase.getDatabase(context)
    private val gson: Gson = GsonBuilder()
        .setPrettyPrinting()
        .setDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
        .create()

    companion object {
        private const val BACKUP_FILE_PREFIX = "traffic_monitor_blocking_backup_"
        private const val BACKUP_FILE_EXTENSION = ".json"
    }

    /**
     * Create a backup of all blocking rules and blocked apps
     */
    suspend fun createBackup(uri: Uri? = null): Result<String> = withContext(Dispatchers.IO) {
        try {
            // Collect current blocking data
            val blockedApps = database.blockingDao().getAllBlockingEntries().first()
            val blockingRules = database.blockingDao().getAllRules().first()

            val backup = BlockingRulesBackup(
                backupDate = System.currentTimeMillis(),
                blockedApps = blockedApps,
                blockingRules = blockingRules
            )

            val jsonData = gson.toJson(backup)

            if (uri != null) {
                // Save to provided URI
                context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    outputStream.write(jsonData.toByteArray(Charsets.UTF_8))
                } ?: return@withContext Result.failure(Exception("Failed to open output stream"))
            } else {
                // Save to app's backup directory
                val backupDir = File(context.getExternalFilesDir(null), "backups")
                backupDir.mkdirs()

                val dateFormat = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault())
                val fileName = "${BACKUP_FILE_PREFIX}${dateFormat.format(Date())}$BACKUP_FILE_EXTENSION"
                val backupFile = File(backupDir, fileName)

                FileOutputStream(backupFile).use { outputStream ->
                    outputStream.write(jsonData.toByteArray(Charsets.UTF_8))
                }

                return@withContext Result.success(backupFile.absolutePath)
            }

            Result.success("Backup created successfully")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Restore blocking rules from backup file
     */
    suspend fun restoreBackup(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val jsonData = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    reader.readText()
                }
            } ?: return@withContext Result.failure(Exception("Failed to read backup file"))

            val backupType = object : TypeToken<BlockingRulesBackup>() {}.type
            val backup: BlockingRulesBackup = gson.fromJson(jsonData, backupType)

            // Validate backup data
            if (backup.blockedApps.isEmpty() && backup.blockingRules.isEmpty()) {
                return@withContext Result.failure(Exception("Backup contains no data"))
            }

            // Clear existing data
            database.blockingDao().deleteAllBlockedApps()
            database.blockingDao().deleteAllRules()

            // Restore blocked apps
            backup.blockedApps.forEach { blockedApp ->
                database.blockingDao().insertBlockedApp(blockedApp)
            }

            // Restore blocking rules
            if (backup.blockingRules.isNotEmpty()) {
                database.blockingDao().insertRules(backup.blockingRules)
            }

            val restoredCount = backup.blockedApps.size + backup.blockingRules.size
            Result.success("Successfully restored $restoredCount items")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Get list of available backup files
     */
    fun getAvailableBackups(): List<File> {
        val backupDir = File(context.getExternalFilesDir(null), "backups")
        if (!backupDir.exists()) return emptyList()

        return backupDir.listFiles { file ->
            file.name.startsWith(BACKUP_FILE_PREFIX) && file.name.endsWith(BACKUP_FILE_EXTENSION)
        }?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    /**
     * Delete old backup files, keeping only the most recent ones
     */
    fun cleanupOldBackups(keepCount: Int = 5) {
        val backupDir = File(context.getExternalFilesDir(null), "backups")
        if (!backupDir.exists()) return

        val backupFiles = backupDir.listFiles { file ->
            file.name.startsWith(BACKUP_FILE_PREFIX) && file.name.endsWith(BACKUP_FILE_EXTENSION)
        }?.sortedByDescending { it.lastModified() } ?: return

        if (backupFiles.size > keepCount) {
            backupFiles.drop(keepCount).forEach { it.delete() }
        }
    }

    /**
     * Get backup file info for display
     */
    data class BackupInfo(
        val file: File,
        val date: Date,
        val size: String,
        val itemCount: Int = 0
    )

    fun getBackupInfo(): List<BackupInfo> {
        return getAvailableBackups().map { file ->
            try {
                val jsonData = file.readText()
                val backupType = object : TypeToken<BlockingRulesBackup>() {}.type
                val backup: BlockingRulesBackup = gson.fromJson(jsonData, backupType)

                BackupInfo(
                    file = file,
                    date = Date(backup.backupDate),
                    size = formatFileSize(file.length()),
                    itemCount = backup.blockedApps.size + backup.blockingRules.size
                )
            } catch (e: Exception) {
                // If parsing fails, create basic info
                BackupInfo(
                    file = file,
                    date = Date(file.lastModified()),
                    size = formatFileSize(file.length())
                )
            }
        }
    }

    private fun formatFileSize(sizeInBytes: Long): String {
        val units = arrayOf("B", "KB", "MB", "GB")
        var size = sizeInBytes.toDouble()
        var unitIndex = 0

        while (size >= 1024 && unitIndex < units.size - 1) {
            size /= 1024
            unitIndex++
        }

        return String.format("%.1f %s", size, units[unitIndex])
    }
}
