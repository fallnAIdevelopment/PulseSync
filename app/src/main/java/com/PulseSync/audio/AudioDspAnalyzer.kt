package com.PulseSync.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class AudioFeatureFrame(
    val timestampMs: Long = 0L,
    val waveformSamples: List<Float> = List(64) { 0f },
    val spectrumBands32: List<Float> = List(32) { 0f },
    val rmsDb: Float = -90f,
    val spectralCentroidHz: Float = 0f,
    val bassEnergy: Float = 0f,
    val midEnergy: Float = 0f,
    val trebleEnergy: Float = 0f,
    val estimatedAudioBpm: Float = 0f,
    val isSilentFrame: Boolean = true
)

class AudioDspAnalyzer(
    private val sampleRateHz: Int = 44_100,
    private val fftSize: Int = 1024
) {
    private val hannWindow = FloatArray(fftSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))).toFloat()
    }
    private val real = FloatArray(fftSize)
    private val imag = FloatArray(fftSize)
    private val prevMagnitudes = FloatArray(fftSize / 2)
    private val onsetTimestampsMs = ArrayDeque<Long>()
    private var rollingFluxAvg = 0f
    private var lastOnsetMs = 0L

    private val bandBinRanges: List<IntRange> by lazy {
        val half = fftSize / 2
        val minFreq = 45.0
        val maxFreq = 16_000.0
        val binHz = sampleRateHz.toDouble() / fftSize
        List(32) { band ->
            val fLow = minFreq * Math.pow(maxFreq / minFreq, band / 32.0)
            val fHigh = minFreq * Math.pow(maxFreq / minFreq, (band + 1) / 32.0)
            val startBin = max(1, (fLow / binHz).toInt())
            val endBin = min(half - 1, max(startBin, (fHigh / binHz).toInt()))
            startBin..endBin
        }
    }

    fun analyze(pcmSamples: ShortArray, sampleCount: Int, timestampMs: Long): AudioFeatureFrame {
        val n = min(fftSize, sampleCount)
        if (n <= 0) return AudioFeatureFrame(timestampMs = timestampMs)

        var sumSquares = 0.0
        for (i in 0 until fftSize) {
            val normalized = if (i < n) pcmSamples[i] / 32768.0f else 0f
            sumSquares += normalized * normalized
            real[i] = normalized * hannWindow[i]
            imag[i] = 0f
        }

        val rms = sqrt(sumSquares / max(1, n)).toFloat()
        val rmsDb = if (rms > 1e-6f) (20f * log10(rms)).coerceIn(-90f, 0f) else -90f
        val isSilent = rmsDb < -72f

        val waveform = List(64) { idx ->
            val srcIdx = ((idx.toFloat() / 64f) * n).toInt().coerceIn(0, n - 1)
            (pcmSamples[srcIdx] / 32768.0f).coerceIn(-1f, 1f)
        }

        if (isSilent) {
            return AudioFeatureFrame(
                timestampMs = timestampMs,
                waveformSamples = waveform,
                spectrumBands32 = List(32) { 0f },
                rmsDb = rmsDb,
                spectralCentroidHz = 0f,
                bassEnergy = 0f,
                midEnergy = 0f,
                trebleEnergy = 0f,
                estimatedAudioBpm = estimateBpm(timestampMs),
                isSilentFrame = true
            )
        }

        fftInPlace(real, imag)

        val half = fftSize / 2
        val binHz = sampleRateHz.toFloat() / fftSize
        var totalMag = 0f
        var weightedFreqSum = 0f
        var bassSum = 0f
        var midSum = 0f
        var trebleSum = 0f
        var spectralFlux = 0f

        val magnitudes = FloatArray(half)
        for (bin in 1 until half) {
            val mag = sqrt(real[bin] * real[bin] + imag[bin] * imag[bin]) / half
            magnitudes[bin] = mag
            val freq = bin * binHz

            totalMag += mag
            weightedFreqSum += freq * mag

            when {
                freq < 250f -> bassSum += mag
                freq < 4000f -> midSum += mag
                else -> trebleSum += mag
            }

            if (freq in 45f..2500f) {
                val diff = mag - prevMagnitudes[bin]
                if (diff > 0f) spectralFlux += diff
            }
            prevMagnitudes[bin] = mag
        }

        val centroidHz = if (totalMag > 1e-6f) weightedFreqSum / totalMag else 0f
        val bandTotal = (bassSum + midSum + trebleSum).coerceAtLeast(1e-6f)
        val bassRatio = bassSum / bandTotal
        val midRatio = midSum / bandTotal
        val trebleRatio = trebleSum / bandTotal

        val bands = bandBinRanges.map { range ->
            var peak = 0f
            for (b in range) {
                if (magnitudes[b] > peak) peak = magnitudes[b]
            }
            val db = if (peak > 1e-6f) 20f * log10(peak) else -80f
            ((db + 68f) / 62f).coerceIn(0f, 1f)
        }

        rollingFluxAvg = rollingFluxAvg * 0.9f + spectralFlux * 0.1f
        if (spectralFlux > rollingFluxAvg * 1.45f && spectralFlux > 0.015f) {
            if (timestampMs - lastOnsetMs > 260L) {
                lastOnsetMs = timestampMs
                onsetTimestampsMs.addLast(timestampMs)
            }
        }

        val bpm = estimateBpm(timestampMs)

        return AudioFeatureFrame(
            timestampMs = timestampMs,
            waveformSamples = waveform,
            spectrumBands32 = bands,
            rmsDb = rmsDb,
            spectralCentroidHz = centroidHz,
            bassEnergy = bassRatio,
            midEnergy = midRatio,
            trebleEnergy = trebleRatio,
            estimatedAudioBpm = bpm,
            isSilentFrame = false
        )
    }

    private fun estimateBpm(nowMs: Long): Float {
        while (onsetTimestampsMs.isNotEmpty() && nowMs - onsetTimestampsMs.first() > 10_000L) {
            onsetTimestampsMs.removeFirst()
        }
        if (onsetTimestampsMs.size < 4) return 0f
        val intervals = mutableListOf<Long>()
        val list = onsetTimestampsMs.toList()
        for (i in 1 until list.size) {
            val delta = list[i] - list[i - 1]
            if (delta in 260L..1600L) {
                intervals.add(delta)
            }
        }
        if (intervals.isEmpty()) return 0f
        intervals.sort()
        val medianDelta = intervals[intervals.size / 2]
        var bpm = 60_000f / medianDelta.toFloat()
        while (bpm < 65f) bpm *= 2f
        while (bpm > 180f) bpm /= 2f
        return bpm
    }

    private fun fftInPlace(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]
                re[i] = re[j]
                re[j] = tr
                val ti = im[i]
                im[i] = im[j]
                im[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val halfLen = len shr 1
            val angleStep = -2.0 * PI / len
            val wStepRe = cos(angleStep).toFloat()
            val wStepIm = sin(angleStep).toFloat()
            var i = 0
            while (i < n) {
                var wRe = 1f
                var wIm = 0f
                for (k in 0 until halfLen) {
                    val evenIdx = i + k
                    val oddIdx = evenIdx + halfLen
                    val tRe = wRe * re[oddIdx] - wIm * im[oddIdx]
                    val tIm = wRe * im[oddIdx] + wIm * re[oddIdx]
                    re[oddIdx] = re[evenIdx] - tRe
                    im[oddIdx] = im[evenIdx] - tIm
                    re[evenIdx] += tRe
                    im[evenIdx] += tIm
                    val nextWRe = wRe * wStepRe - wIm * wStepIm
                    wIm = wRe * wStepIm + wIm * wStepRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}
