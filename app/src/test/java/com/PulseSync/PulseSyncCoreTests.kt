package com.PulseSync

import com.PulseSync.audio.AudioDspAnalyzer
import com.PulseSync.ble.HeartRateMeasurementParser
import com.PulseSync.ble.RealTimeHrvEngine
import com.PulseSync.data.CsvExporter
import com.PulseSync.data.TelemetrySample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.sin

class PulseSyncCoreTests {

    @Test
    fun `parser decodes 8-bit BPM and multiple RR intervals`() {
        val bytes = byteArrayOf(0x16, 0x44, 0x70, 0x03, 0x84.toByte(), 0x03)
        val packet = HeartRateMeasurementParser.parse(bytes, 12345L)
        assertNotNull(packet)
        assertEquals(68, packet!!.bpm)
        assertTrue(packet.sensorContact)
        assertEquals(2, packet.rrIntervalsMs.size)
        assertEquals(859.375f, packet.rrIntervalsMs[0], 0.1f)
        assertEquals(878.906f, packet.rrIntervalsMs[1], 0.1f)
    }

    @Test
    fun `parser detects lost sensor contact`() {
        val bytes = byteArrayOf(0x04, 72)
        val packet = HeartRateMeasurementParser.parse(bytes, 100L)
        assertNotNull(packet)
        assertFalse(packet!!.sensorContact)
        assertEquals(72, packet.bpm)
    }

    @Test
    fun `hrv engine computes RMSSD SDNN pNN50 and filters artifacts`() {
        val engine = RealTimeHrvEngine()
        val normalRr = listOf(800f, 860f, 810f, 870f, 820f)
        normalRr.forEachIndexed { idx, rr ->
            val res = engine.addBeat((idx + 1) * 850L, 72, rr)
            assertFalse("Beat $idx should not be artifact", res.isArtifact)
        }

        val artifactRes = engine.addBeat(5100L, 72, 1500f)
        assertTrue(artifactRes.isArtifact)

        val snapshot = artifactRes.snapshot
        assertEquals(5, snapshot.validBeatCount)
        assertEquals(1, snapshot.artifactCount)
        assertEquals(55.23f, snapshot.rmssdMs, 0.2f)
        assertTrue(snapshot.sdnnMs > 20f)
        assertEquals(50f, snapshot.pnn50Pct, 0.1f)
    }

    @Test
    fun `csv exporter escapes commas and quotes per RFC4180`() {
        val sample = TelemetrySample(
            sessionId = 1L,
            timestampUtcMs = 1_700_000_000_000L,
            elapsedMs = 1500L,
            bpm = 64,
            rrIntervalMs = 937.5f,
            rollingRmssdMs = 42.1f,
            rollingSdnnMs = 55.3f,
            rollingPnn50Pct = 28.0f,
            sd1Ms = 29.77f,
            sd2Ms = 72.3f,
            isArtifact = false,
            sensorContact = true,
            audioRmsDb = -18.5f,
            spectralCentroidHz = 640.0f,
            bassEnergy = 0.45f,
            midEnergy = 0.40f,
            trebleEnergy = 0.15f,
            estimatedAudioBpm = 92.0f,
            audioCaptureSilent = false,
            activeTrackTitle = "Midnight, \"Echo\"",
            activeTrackArtist = "Artist A",
            activeSourceApp = "Pandora",
            activeMoodTag = "Deep Calm",
            eventMarker = "Chorus Drop"
        )
        val baos = ByteArrayOutputStream()
        CsvExporter.writeSessionCsv(listOf(sample), baos)
        val text = baos.toString(Charsets.UTF_8.name())
        val lines = text.trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].startsWith("timestamp_utc_ms,elapsed_ms,hr_bpm"))
        assertTrue(lines[1].contains("\"Midnight, \"\"Echo\"\"\""))
        assertTrue(lines[1].contains("Chorus Drop"))
    }

    @Test
    fun `dsp analyzer detects 1000 Hz tone centroid accurately`() {
        val analyzer = AudioDspAnalyzer(sampleRateHz = 44_100, fftSize = 1024)
        val samples = ShortArray(1024) { i ->
            val t = i / 44_100.0
            (sin(2.0 * PI * 1000.0 * t) * 16_000.0).toInt().toShort()
        }
        val frame = analyzer.analyze(samples, 1024, 1000L)
        assertFalse(frame.isSilentFrame)
        assertTrue("Expected centroid near 1000Hz, got ${frame.spectralCentroidHz}", frame.spectralCentroidHz in 850f..1150f)
        assertTrue(frame.midEnergy > frame.bassEnergy)
        assertTrue(frame.midEnergy > frame.trebleEnergy)
    }
}
