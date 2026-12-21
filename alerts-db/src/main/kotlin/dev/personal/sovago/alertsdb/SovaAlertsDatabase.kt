package dev.personal.sovago.alertsdb

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [AlertPointEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class SovaAlertsDatabase : RoomDatabase() {
    abstract fun alertDao(): AlertDao

    companion object {
        @Volatile
        private var instance: SovaAlertsDatabase? = null

        fun getInstance(context: Context): SovaAlertsDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SovaAlertsDatabase::class.java,
                    "sova_alerts.db",
                ).build().also { instance = it }
            }
        }
    }
}
