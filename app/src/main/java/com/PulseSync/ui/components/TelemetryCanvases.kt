package com.PulseSync.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.PulseSync.ble.RrPoint
import com.PulseSync.ui.theme.AcousticCyan
import com.PulseSync.ui.theme.CardiacCoral
import com.PulseSync.ui.theme.HairlineBorder
import com.PulseSync.ui.theme.TelemetryAmber
import com.PulseSync.ui.theme.TextMuted
import com.PulseSync.ui.theme.VagalEmerald
import kotlin.math.max
import kotlin.math.min

@Composable
fun AcousticVisualizerCanvas(
    waveformSamples: List<Float>,
    spectrumBands32: List<Float>,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(148.dp)
    ) {
        val w = size.width
        val h = size.height
        val midY = h * 0.42f

        val gridLines = 4
        for (i in 1 until gridLines) {
            val y = h * (i / gridLines.toFloat())
            drawLine(
                color = HairlineBorder.copy(alpha = 0.45f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1f
            )
        }

        val bandsCount = spectrumBands32.size.coerceAtLeast(1)
        val gap = 4f
        val barWidth = max(2f, (w - gap * (bandsCount - 1)) / bandsCount)
        val maxBarHeight = h * 0.56f

        for (i in 0 until bandsCount) {
            val level = if (isActive) spectrumBands32[i].coerceIn(0f, 1f) else 0.03f
            val barH = max(3f, level * maxBarHeight)
            val x = i * (barWidth + gap)
            val top = h - barH

            val barBrush = Brush.verticalGradient(
                colors = listOf(
                    AcousticCyan.copy(alpha = if (isActive) 0.9f else 0.25f),
                    AcousticCyan.copy(alpha = if (isActive) 0.22f else 0.08f)
                ),
                startY = top,
                endY = h
            )

            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(x, top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(4f, 4f)
            )
        }

        if (waveformSamples.size >= 2) {
            val path = Path()
            val stepX = w / (waveformSamples.size - 1).toFloat()
            val amplitudeScale = h * 0.34f
            for (i in waveformSamples.indices) {
                val x = i * stepX
                val sample = if (isActive) waveformSamples[i].coerceIn(-1f, 1f) else 0f
                val y = midY - sample * amplitudeScale
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = if (isActive) Color(0xFFBAE6FD) else TextMuted.copy(alpha = 0.5f),
                style = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
fun RrTachogramCanvas(
    points: List<RrPoint>,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(156.dp)
    ) {
        val w = size.width
        val h = size.height
        val padTop = 14f
        val padBottom = 18f
        val usableH = (h - padTop - padBottom).coerceAtLeast(20f)

        for (i in 0..3) {
            val y = padTop + usableH * (i / 3f)
            drawLine(
                color = HairlineBorder.copy(alpha = 0.5f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1f
            )
        }

        if (points.size < 2) {
            drawLine(
                color = CardiacCoral.copy(alpha = 0.35f),
                start = Offset(0f, h / 2f),
                end = Offset(w, h / 2f),
                strokeWidth = 2f
            )
            return@Canvas
        }

        val validValues = points.filter { !it.isArtifact }.map { it.rrMs }
        val minRr = ((validValues.minOrNull() ?: 600f) - 60f).coerceAtLeast(300f)
        val maxRr = ((validValues.maxOrNull() ?: 1050f) + 60f).coerceAtMost(2000f)
        val span = (maxRr - minRr).coerceAtLeast(120f)

        val linePath = Path()
        val areaPath = Path()
        val stepX = w / (points.size - 1).coerceAtLeast(1).toFloat()

        points.forEachIndexed { idx, pt ->
            val x = idx * stepX
            val clampedRr = pt.rrMs.coerceIn(minRr, maxRr)
            val norm = (clampedRr - minRr) / span
            val y = padTop + usableH * (1f - norm)
            if (idx == 0) {
                linePath.moveTo(x, y)
                areaPath.moveTo(x, h - padBottom)
                areaPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                areaPath.lineTo(x, y)
            }
            if (idx == points.lastIndex) {
                areaPath.lineTo(x, h - padBottom)
                areaPath.close()
            }
        }

        drawPath(
            path = areaPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    CardiacCoral.copy(alpha = 0.28f),
                    CardiacCoral.copy(alpha = 0.02f)
                ),
                startY = padTop,
                endY = h - padBottom
            )
        )

        drawPath(
            path = linePath,
            color = CardiacCoral,
            style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        points.forEachIndexed { idx, pt ->
            val x = idx * stepX
            val clampedRr = pt.rrMs.coerceIn(minRr, maxRr)
            val norm = (clampedRr - minRr) / span
            val y = padTop + usableH * (1f - norm)
            val nodeColor = if (pt.isArtifact) TelemetryAmber else CardiacCoral
            val radius = if (idx == points.lastIndex) 5.5f else if (pt.isArtifact) 4.5f else 2.5f
            drawCircle(
                color = nodeColor,
                radius = radius,
                center = Offset(x, y)
            )
        }
    }
}

@Composable
fun PoincarePlotCanvas(
    points: List<RrPoint>,
    sd1Ms: Float,
    sd2Ms: Float,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(172.dp)
    ) {
        val side = min(size.width, size.height) - 16f
        val left = (size.width - side) / 2f
        val top = (size.height - side) / 2f

        drawRect(
            color = HairlineBorder.copy(alpha = 0.65f),
            topLeft = Offset(left, top),
            size = Size(side, side),
            style = Stroke(width = 1.5f)
        )

        drawLine(
            color = HairlineBorder.copy(alpha = 0.85f),
            start = Offset(left, top + side),
            end = Offset(left + side, top),
            strokeWidth = 1.5f
        )

        val valid = points.filter { !it.isArtifact }.map { it.rrMs }
        if (valid.size < 3) return@Canvas

        val minAxis = (valid.min() - 80f).coerceAtLeast(300f)
        val maxAxis = (valid.max() + 80f).coerceAtMost(1800f)
        val span = (maxAxis - minAxis).coerceAtLeast(150f)

        fun mapCoord(rrX: Float, rrY: Float): Offset {
            val nx = ((rrX - minAxis) / span).coerceIn(0f, 1f)
            val ny = ((rrY - minAxis) / span).coerceIn(0f, 1f)
            return Offset(
                x = left + nx * side,
                y = top + side * (1f - ny)
            )
        }

        val meanRr = valid.average().toFloat()
        val center = mapCoord(meanRr, meanRr)

        if (sd1Ms > 1f && sd2Ms > 1f) {
            val pxPerMs = side / span
            val rx = (sd2Ms * 2f * pxPerMs).coerceIn(8f, side * 0.45f)
            val ry = (sd1Ms * 2f * pxPerMs).coerceIn(6f, side * 0.45f)

            rotate(degrees = -45f, pivot = center) {
                drawOval(
                    color = VagalEmerald.copy(alpha = 0.14f),
                    topLeft = Offset(center.x - rx, center.y - ry),
                    size = Size(rx * 2f, ry * 2f)
                )
                drawOval(
                    color = VagalEmerald.copy(alpha = 0.75f),
                    topLeft = Offset(center.x - rx, center.y - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = Stroke(width = 2f)
                )
            }
        }

        for (i in 0 until valid.size - 1) {
            val pt = mapCoord(valid[i], valid[i + 1])
            val ageAlpha = 0.35f + 0.65f * ((i + 1).toFloat() / valid.size)
            drawCircle(
                color = VagalEmerald.copy(alpha = ageAlpha),
                radius = if (i == valid.size - 2) 5f else 3.2f,
                center = pt
            )
        }
    }
}
