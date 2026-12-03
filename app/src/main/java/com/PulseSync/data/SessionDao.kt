package com.PulseSync.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Query("SELECT * FROM recording_sessions ORDER BY startedAtUtcMs DESC")
    fun observeAllSessions(): Flow<List<RecordingSession>>

    @Query("SELECT * FROM recording_sessions WHERE id = :sessionId")
    fun observeSessionById(sessionId: Long): Flow<RecordingSession?>

    @Query("SELECT * FROM recording_sessions WHERE id = :sessionId")
    suspend fun getSessionById(sessionId: Long): RecordingSession?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: RecordingSession): Long

    @Update
    suspend fun updateSession(session: RecordingSession)

    @Query("DELETE FROM recording_sessions WHERE id = :sessionId")
    suspend fun deleteSessionById(sessionId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSamples(samples: List<TelemetrySample>)

    @Query("SELECT * FROM telemetry_samples WHERE sessionId = :sessionId ORDER BY elapsedMs ASC, id ASC")
    fun observeSamplesForSession(sessionId: Long): Flow<List<TelemetrySample>>

    @Query("SELECT * FROM telemetry_samples WHERE sessionId = :sessionId ORDER BY elapsedMs ASC, id ASC")
    suspend fun getSamplesForSession(sessionId: Long): List<TelemetrySample>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMarker(marker: TrackMarker): Long

    @Query("SELECT * FROM track_markers WHERE sessionId = :sessionId ORDER BY elapsedMs ASC, id ASC")
    fun observeMarkersForSession(sessionId: Long): Flow<List<TrackMarker>>

    @Query("SELECT * FROM track_markers WHERE sessionId = :sessionId ORDER BY elapsedMs ASC, id ASC")
    suspend fun getMarkersForSession(sessionId: Long): List<TrackMarker>
}
