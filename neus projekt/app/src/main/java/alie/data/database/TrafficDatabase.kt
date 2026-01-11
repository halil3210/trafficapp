package alie.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import alie.data.dao.BlockingDao
import alie.data.dao.TrafficDao
import alie.data.model.BlockedApp
import alie.data.model.BlockingRule
import alie.data.model.TrafficRecord

@Database(
    entities = [
        TrafficRecord::class,
        BlockedApp::class,
        BlockingRule::class
    ],
    version = 5,
    exportSchema = false
)
abstract class TrafficDatabase : RoomDatabase() {

    abstract fun trafficDao(): TrafficDao
    abstract fun blockingDao(): BlockingDao

    companion object {
        @Volatile
        private var INSTANCE: TrafficDatabase? = null

        fun getDatabase(context: Context): TrafficDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    TrafficDatabase::class.java,
                    "traffic_database"
                )
                    .fallbackToDestructiveMigration()
                    .enableMultiInstanceInvalidation()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
