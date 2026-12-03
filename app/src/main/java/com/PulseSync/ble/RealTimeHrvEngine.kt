package com.PulseSync.ble

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

class RealTimeHrvEngine(
    private val windowDurationMs: Long = 30_000L,
    private val maxDisplayPoints: Int = 90
) {
    private val windowNnPoints = ArrayDeque<RrPoint>()
    private val displayPoints = ArrayDeque<RrPoint>()
    private val allValidNn = mutableListOf<Float>()
    private val allBpmSamples = mutableListOf<Int>()

    private var totalArtifacts = 0
    private var hasAnyRr = false

    @Synchronized
    fun reset() {
        windowNnPoints.clear()
        displayPoints.clear()
        allValidNn.clear()
        allBpmSamples.clear()
        totalArtifacts = 0
        hasAnyRr = false
    }

    @Synchronized
    fun addBeat(elapsedMs: Long, bpm: Int, rrMs: Float?): BeatResult {
        if (bpm in 25..240) {
            allBpmSamples.add(bpm)
        }

        if (rrMs == null || rrMs <= 0f) {
            return BeatResult(
                isArtifact = false,
                snapshot = currentSnapshot(latestRr = null, lastArtifact = false)
            )
        }

        hasAnyRr = true
        val isArtifact = classifyArtifact(rrMs)
        val point = RrPoint(elapsedMs = elapsedMs, rrMs = rrMs, isArtifact = isArtifact)

        displayPoints.addLast(point)
        while (displayPoints.size > maxDisplayPoints) {
            displayPoints.removeFirst()
        }

        if (isArtifact) {
            totalArtifacts++
        } else {
            windowNnPoints.addLast(point)
            allValidNn.add(rrMs)
            while (windowNnPoints.isNotEmpty() && elapsedMs - windowNnPoints.first().elapsedMs > windowDurationMs) {
                windowNnPoints.removeFirst()
            }
        }

        return BeatResult(
            isArtifact = isArtifact,
            snapshot = currentSnapshot(latestRr = rrMs, lastArtifact = isArtifact)
        )
    }

    @Synchronized
    fun computeCumulativeSummary(): HrvSummary {
        val meanBpm = if (allBpmSamples.isEmpty()) 0f else allBpmSamples.average().toFloat()
        val stats = computeStats(allValidNn)
        return HrvSummary(
            meanBpm = meanBpm,
            rmssdMs = stats.rmssdMs,
            sdnnMs = stats.sdnnMs,
            pnn50Pct = stats.pnn50Pct
        )
    }

    private fun classifyArtifact(rrMs: Float): Boolean {
        if (rrMs < 300f || rrMs > 2000f) return true
        if (windowNnPoints.size < 3) return false

        val recent = windowNnPoints.takeLast(5).map { it.rrMs }.sorted()
        val median = recent[recent.size / 2]
        if (median <= 0f) return false
        val relDiff = abs(rrMs - median) / median
        return relDiff > 0.25f
    }

    private fun currentSnapshot(latestRr: Float?, lastArtifact: Boolean): HrvSnapshot {
        val nnValues = windowNnPoints.map { it.rrMs }
        val stats = computeStats(nnValues)
        val meanBpm = if (allBpmSamples.isEmpty()) 0f else allBpmSamples.takeLast(30).average().toFloat()

        return HrvSnapshot(
            meanBpm = meanBpm,
            rmssdMs = stats.rmssdMs,
            sdnnMs = stats.sdnnMs,
            pnn50Pct = stats.pnn50Pct,
            sd1Ms = stats.sd1Ms,
            sd2Ms = stats.sd2Ms,
            validBeatCount = allValidNn.size,
            artifactCount = totalArtifacts,
            latestRrMs = latestRr,
            lastBeatIsArtifact = lastArtifact,
            hasRrTelemetry = hasAnyRr,
            recentRrSeries = displayPoints.toList()
        )
    }

    companion object {
        fun computeStats(nnIntervals: List<Float>): HrvStats {
            val n = nnIntervals.size
            if (n < 2) {
                return HrvStats(0f, 0f, 0f, 0f, 0f)
            }

            var sum = 0.0
            for (v in nnIntervals) sum += v
            val mean = sum / n

            var sqDiffSum = 0.0
            for (v in nnIntervals) {
                val d = v - mean
                sqDiffSum += d * d
            }
            val sdnn = sqrt(sqDiffSum / n).toFloat()

            var succSqSum = 0.0
            var nn50Count = 0
            for (i in 1 until n) {
                val diff = abs(nnIntervals[i] - nnIntervals[i - 1])
                succSqSum += diff * diff
                if (diff > 50f) {
                    nn50Count++
                }
            }
            val rmssd = sqrt(succSqSum / (n - 1)).toFloat()
            val pnn50 = (nn50Count * 100f) / (n - 1)

            val sd1 = (rmssd / sqrt(2.0)).toFloat()
            val sd2Squared = max(0.0, 2.0 * sdnn * sdnn - 0.5 * rmssd * rmssd)
            val sd2 = sqrt(sd2Squared).toFloat()

            return HrvStats(
                rmssdMs = rmssd,
                sdnnMs = sdnn,
                pnn50Pct = pnn50,
                sd1Ms = sd1,
                sd2Ms = sd2
            )
        }
    }
}

data class HrvStats(
    val rmssdMs: Float,
    val sdnnMs: Float,
    val pnn50Pct: Float,
    val sd1Ms: Float,
    val sd2Ms: Float
)

data class HrvSummary(
    val meanBpm: Float,
    val rmssdMs: Float,
    val sdnnMs: Float,
    val pnn50Pct: Float
)

data class BeatResult(
    val isArtifact: Boolean,
    val snapshot: HrvSnapshot
)
