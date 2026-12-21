package dev.personal.sovago.alertsdb

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AlertDao {
    @Query("SELECT * FROM alert_points WHERE deleted = 0 AND gridKey IN (:gridKeys)")
    suspend fun queryByGridKeys(gridKeys: List<String>): List<AlertPointEntity>

    @Query("SELECT * FROM alert_points WHERE deleted = 0 ORDER BY updatedAtMs DESC")
    fun observeAllActive(): Flow<List<AlertPointEntity>>

    @Query("SELECT * FROM alert_points WHERE deleted = 0")
    suspend fun getAllActive(): List<AlertPointEntity>

    @Query("SELECT * FROM alert_points")
    suspend fun getAllIncludingDeleted(): List<AlertPointEntity>

    @Query("SELECT * FROM alert_points WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AlertPointEntity?

    @Query("SELECT COUNT(*) FROM alert_points WHERE deleted = 0")
    fun observeActiveCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AlertPointEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<AlertPointEntity>)

    @Query("UPDATE alert_points SET deleted = 1, updatedAtMs = :nowMs WHERE id = :id")
    suspend fun softDelete(id: String, nowMs: Long)

    @Query("DELETE FROM alert_points WHERE id = :id AND source != 'OSM'")
    suspend fun hardDeleteNonOsm(id: String)
}
