package com.PulseSync.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "telemetry_samples",
    foreignKeys = [
        ForeignKey(
            entity = RecordingSession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sessionId"])]
)
data class TelemetrySample(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val timestampUtcMs: Long,
    val elapsedMs: Long,
    val bpm: Int,
    val rrIntervalMs: Float,
    val rollingRmssdMs: Float,
    val rollingSdnnMs: Float,
    val rollingPnn50Pct: Float,
    val sd1Ms: Float,
    val sd2Ms: Float,
    val isArtifact: Boolean,
    val sensorContact: Boolean,
    val audioRmsDb: Float,
    val spectralCentroidHz: Float,
    val bassEnergy: Float,
    val midEnergy: Float,
    val trebleEnergy: Float,
    val estimatedAudioBpm: Float,
    val audioCaptureSilent: Boolean,
    val activeTrackTitle: String,
    val activeTrackArtist: String,
    val activeSourceApp: String,
    val activeMoodTag: String,
    val eventMarker: String = ""
)
