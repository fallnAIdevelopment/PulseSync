package com.PulseSync.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "recording_sessions")
data class RecordingSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val startedAtUtcMs: Long,
    val endedAtUtcMs: Long? = null,
    val bleDeviceName: String,
    val bleDeviceAddress: String,
    val meanBpm: Float = 0f,
    val rmssdMs: Float = 0f,
    val sdnnMs: Float = 0f,
    val pnn50Pct: Float = 0f,
    val sampleCount: Int = 0,
    val primarySourceApp: String = "",
    val notes: String = ""
)
