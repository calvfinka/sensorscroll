package com.sensorscroll.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update

@Dao
interface TargetAppDao {
    @Query("SELECT * FROM target_apps ORDER BY display_name")
    suspend fun all(): List<TargetApp>
}

@Dao
interface GestureMappingDao {
    @Query("SELECT * FROM gesture_mappings WHERE gesture_type = :type LIMIT 1")
    suspend fun byType(type: String): GestureMapping?
}

@Dao
interface CalibrationDao {
    @Query("SELECT * FROM calibration_profiles WHERE is_active = 1 LIMIT 1")
    suspend fun active(): CalibrationProfile?
}

@Dao
interface UsageSessionDao {
    @Insert
    suspend fun insert(session: UsageSession): Long

    @Update
    suspend fun update(session: UsageSession)

    @Query("SELECT * FROM usage_sessions ORDER BY started_at DESC LIMIT 1")
    suspend fun latest(): UsageSession?
}

@Dao
interface GestureEventDao {
    @Insert
    suspend fun insert(event: GestureEvent): Long

    @Query("DELETE FROM gesture_events WHERE ts < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long)
}
