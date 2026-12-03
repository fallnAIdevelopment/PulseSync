package com.PulseSync.ble

data class BleDeviceUi(
    val name: String,
    val address: String,
    val rssi: Int,
    val advertisesHeartRate: Boolean
)

sealed interface BleConnectionState {
    data object Disconnected : BleConnectionState
    data object Scanning : BleConnectionState
    data class Connecting(val deviceName: String, val address: String) : BleConnectionState
    data class Connected(
        val deviceName: String,
        val address: String,
        val batteryPercent: Int? = null
    ) : BleConnectionState
    data class Error(val message: String) : BleConnectionState
}

data class HeartRatePacket(
    val bpm: Int,
    val rrIntervalsMs: List<Float>,
    val sensorContact: Boolean,
    val timestampMs: Long
)

data class RrPoint(
    val elapsedMs: Long,
    val rrMs: Float,
    val isArtifact: Boolean
)

data class HrvSnapshot(
    val meanBpm: Float = 0f,
    val rmssdMs: Float = 0f,
    val sdnnMs: Float = 0f,
    val pnn50Pct: Float = 0f,
    val sd1Ms: Float = 0f,
    val sd2Ms: Float = 0f,
    val validBeatCount: Int = 0,
    val artifactCount: Int = 0,
    val latestRrMs: Float? = null,
    val lastBeatIsArtifact: Boolean = false,
    val hasRrTelemetry: Boolean = false,
    val recentRrSeries: List<RrPoint> = emptyList()
)
