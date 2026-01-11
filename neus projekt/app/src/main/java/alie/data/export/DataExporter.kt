package alie.data.export

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import alie.data.database.TrafficDatabase
import alie.data.model.TrafficRecord
import alie.data.model.BlockedApp
import alie.data.model.BlockingRule
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

data class ExportData(
    val exportDate: Long,
    val exportVersion: String = "1.0",
    val trafficRecords: List<TrafficRecord>,
    val blockedApps: List<BlockedApp>,
    val blockingRules: List<BlockingRule>
)

class DataExporter(private val context: Context) {

    private val database = TrafficDatabase.getDatabase(context)
    private val gson: Gson = GsonBuilder()
        .setPrettyPrinting()
        .setDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
        .create()

    suspend fun exportAllData(uri: Uri?): Boolean = withContext(Dispatchers.IO) {
        try {
            // Get all traffic records (limited to last 10000 records to avoid memory issues)
            val endTime = System.currentTimeMillis()
            val startTime = 0L
            val trafficRecords = database.trafficDao().getAllRecordsForExport(
                startTime,
                endTime,
                limit = 10000
            )

            // Collect from Flow
            val blockedAppsList = database.blockingDao().getAllBlockingEntries().first()
            val blockingRulesList = database.blockingDao().getAllRules().first()

            val exportData = ExportData(
                exportDate = System.currentTimeMillis(),
                exportVersion = "1.0",
                trafficRecords = trafficRecords,
                blockedApps = blockedAppsList,
                blockingRules = blockingRulesList
            )

            val json = gson.toJson(exportData)

            if (uri != null) {
                // Write to URI (e.g., from file picker)
                context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    outputStream.write(json.toByteArray(Charsets.UTF_8))
                }
            } else {
                // Write to app's external files directory
                val exportDir = File(context.getExternalFilesDir(null), "exports")
                exportDir.mkdirs()

                val dateFormat = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault())
                val fileName = "traffic_monitor_export_${dateFormat.format(Date())}.json"
                val exportFile = File(exportDir, fileName)

                FileOutputStream(exportFile).use { outputStream ->
                    outputStream.write(json.toByteArray(Charsets.UTF_8))
                }
            }

            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun importData(uri: Uri?): Boolean = withContext(Dispatchers.IO) {
        try {
            val json = if (uri != null) {
                // Read from URI
                context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                        reader.readText()
                    }
                } ?: return@withContext false
            } else {
                return@withContext false
            }

            val exportData = gson.fromJson(json, ExportData::class.java)

            // Import traffic records
            if (exportData.trafficRecords.isNotEmpty()) {
                database.trafficDao().insertTrafficRecords(exportData.trafficRecords)
            }

            // Import blocked apps
            if (exportData.blockedApps.isNotEmpty()) {
                exportData.blockedApps.forEach { app ->
                    database.blockingDao().insertBlockedApp(app)
                }
            }

            // Import blocking rules
            if (exportData.blockingRules.isNotEmpty()) {
                database.blockingDao().insertRules(exportData.blockingRules)
            }

            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

}
