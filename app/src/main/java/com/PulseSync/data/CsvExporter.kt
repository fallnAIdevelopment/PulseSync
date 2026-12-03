package com.PulseSync.data

import java.io.BufferedWriter
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExporter {

    private val CSV_HEADER = listOf(
        "timestamp_utc_ms",
        "elapsed_ms",
        "hr_bpm",
        "rr_interval_ms",
        "rmssd_ms",
        "sdnn_ms",
        "pnn50_pct",
        "poincare_sd1_ms",
        "poincare_sd2_ms",
        "artifact_flag",
        "sensor_contact",
        "source_app",
        "track_title",
        "track_artist",
        "mood_genre_tag",
        "event_marker",
        "audio_rms_db",
        "spectral_centroid_hz",
        "bass_energy",
        "mid_energy",
        "treble_energy",
        "estimated_audio_bpm",
        "audio_capture_silent"
    ).joinToString(",")

    fun buildSuggestedFileName(session: RecordingSession): String {
        val formatter = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        val stamp = formatter.format(Date(session.startedAtUtcMs))
        val safeTitle = session.title
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "session" }
        return "pulsesync_${safeTitle}_${stamp}.csv"
    }

    fun writeSessionCsv(
        samples: List<TelemetrySample>,
        outputStream: OutputStream
    ) {
        BufferedWriter(OutputStreamWriter(outputStream, Charsets.UTF_8)).use { writer ->
            writer.write(CSV_HEADER)
            writer.newLine()
            for (s in samples) {
                writer.write(formatRow(s))
                writer.newLine()
            }
            writer.flush()
        }
    }

    fun formatRow(s: TelemetrySample): String {
        return buildString {
            append(s.timestampUtcMs).append(',')
            append(s.elapsedMs).append(',')
            append(s.bpm).append(',')
            append(formatFloat(s.rrIntervalMs)).append(',')
            append(formatFloat(s.rollingRmssdMs)).append(',')
            append(formatFloat(s.rollingSdnnMs)).append(',')
            append(formatFloat(s.rollingPnn50Pct)).append(',')
            append(formatFloat(s.sd1Ms)).append(',')
            append(formatFloat(s.sd2Ms)).append(',')
            append(if (s.isArtifact) "1" else "0").append(',')
            append(if (s.sensorContact) "1" else "0").append(',')
            append(csvEscape(s.activeSourceApp)).append(',')
            append(csvEscape(s.activeTrackTitle)).append(',')
            append(csvEscape(s.activeTrackArtist)).append(',')
            append(csvEscape(s.activeMoodTag)).append(',')
            append(csvEscape(s.eventMarker)).append(',')
            append(formatFloat(s.audioRmsDb)).append(',')
            append(formatFloat(s.spectralCentroidHz)).append(',')
            append(formatFloat(s.bassEnergy, 4)).append(',')
            append(formatFloat(s.midEnergy, 4)).append(',')
            append(formatFloat(s.trebleEnergy, 4)).append(',')
            append(formatFloat(s.estimatedAudioBpm, 1)).append(',')
            append(if (s.audioCaptureSilent) "1" else "0")
        }
    }

    private fun formatFloat(value: Float, decimals: Int = 2): String {
        if (!value.isFinite()) return "0.0"
        return String.format(Locale.US, "%.${decimals}f", value)
    }

    fun csvEscape(raw: String): String {
        val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
        if (!needsQuotes) return raw
        return buildString {
            append('"')
            for (ch in raw) {
                if (ch == '"') append("\"\"") else append(ch)
            }
            append('"')
        }
    }
}
