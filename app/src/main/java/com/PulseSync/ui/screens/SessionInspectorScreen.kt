package com.PulseSync.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.PulseSync.ble.RealTimeHrvEngine
import com.PulseSync.ble.RrPoint
import com.PulseSync.data.TrackMarker
import com.PulseSync.ui.components.PoincarePlotCanvas
import com.PulseSync.ui.components.RrTachogramCanvas
import com.PulseSync.ui.theme.AcousticCyan
import com.PulseSync.ui.theme.CardiacCoral
import com.PulseSync.ui.theme.HairlineBorder
import com.PulseSync.ui.theme.ObsidianCanvas
import com.PulseSync.ui.theme.StudioSurface
import com.PulseSync.ui.theme.StudioSurfaceElevated
import com.PulseSync.ui.theme.VagalEmerald
import com.PulseSync.ui.viewmodel.SessionDetailUiState
import com.PulseSync.ui.viewmodel.SessionsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionInspectorScreen(
    sessionId: Long,
    detailState: SessionDetailUiState,
    viewModel: SessionsViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(onBack = onBack)

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.saveCsvToUri(sessionId, uri)
        }
    }

    LaunchedEffect(sessionId) {
        viewModel.selectSession(sessionId)
    }

    LaunchedEffect(detailState.shareFileEvent) {
        val file = detailState.shareFileEvent ?: return@LaunchedEffect
        viewModel.consumeShareFileEvent()
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "PulseSync HRV Research Log (${file.name})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Export CSV Research Log"))
    }

    LaunchedEffect(detailState.statusMessage) {
        val msg = detailState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeDetailStatusMessage()
    }

    val session = detailState.session
    val rrPoints = remember(detailState.samples) {
        detailState.samples.filter { it.rrIntervalMs > 0f }.map {
            RrPoint(elapsedMs = it.elapsedMs, rrMs = it.rrIntervalMs, isArtifact = it.isArtifact)
        }
    }
    val poincareStats = remember(rrPoints) {
        RealTimeHrvEngine.computeStats(rrPoints.filter { !it.isArtifact }.map { it.rrMs })
    }

    Scaffold(
        containerColor = ObsidianCanvas,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ObsidianCanvas
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("inspector_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to sessions"
                        )
                    }
                },
                title = {
                    Text(
                        text = session?.title ?: "Session Inspector",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            )
        }
    ) { innerPadding ->
        if (session == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Loading session telemetry…", style = MaterialTheme.typography.bodyLarge)
            }
            return@Scaffold
        }

        val dateFormatter = remember { SimpleDateFormat("MMM d, yyyy • HH:mm:ss", Locale.US) }
        val durationSec = ((session.endedAtUtcMs ?: session.startedAtUtcMs) - session.startedAtUtcMs)
            .coerceAtLeast(0L) / 1000L

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = StudioSurface,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = dateFormatter.format(Date(session.startedAtUtcMs)),
                            style = MaterialTheme.typography.labelMedium,
                            color = AcousticCyan
                        )
                        Text(
                            text = "Sensor: ${session.bleDeviceName} (${session.bleDeviceAddress}) • Duration ${durationSec / 60}m ${durationSec % 60}s",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            InspectorStat("MEAN HR", "${session.meanBpm.toInt()} bpm", CardiacCoral, Modifier.weight(1f))
                            InspectorStat("RMSSD", String.format(Locale.US, "%.1f ms", session.rmssdMs), VagalEmerald, Modifier.weight(1f))
                            InspectorStat("SDNN", String.format(Locale.US, "%.1f ms", session.sdnnMs), AcousticCyan, Modifier.weight(1f))
                            InspectorStat("pNN50", String.format(Locale.US, "%.1f%%", session.pnn50Pct), VagalEmerald, Modifier.weight(1f))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { viewModel.prepareShareCsv(sessionId) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AcousticCyan,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("share_csv_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share CSV")
                            }
                            OutlinedButton(
                                onClick = {
                                    saveCsvLauncher.launch(viewModel.buildSuggestedFileName(session))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("save_csv_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save CSV")
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = StudioSurface,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Full-Session RR Tachogram", style = MaterialTheme.typography.titleLarge)
                        RrTachogramCanvas(points = rrPoints)
                        Text(
                            text = "${detailState.samples.size} total telemetry rows • ${rrPoints.count { it.isArtifact }} artifacts flagged",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = StudioSurface,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Poincaré Nonlinear Dispersion", style = MaterialTheme.typography.titleLarge)
                        PoincarePlotCanvas(
                            points = rrPoints,
                            sd1Ms = poincareStats.sd1Ms,
                            sd2Ms = poincareStats.sd2Ms
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "SD1: %.1f ms • SD2: %.1f ms",
                                poincareStats.sd1Ms,
                                poincareStats.sd2Ms
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = VagalEmerald
                        )
                    }
                }
            }

            if (detailState.markers.isNotEmpty()) {
                item {
                    Text(
                        text = "Track & Event Markers (${detailState.markers.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                items(detailState.markers, key = { it.id }) { marker ->
                    MarkerTimelineCard(marker)
                }
            }
        }
    }
}

@Composable
private fun InspectorStat(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = StudioSurfaceElevated,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun MarkerTimelineCard(marker: TrackMarker) {
    val sec = marker.elapsedMs / 1000L
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = StudioSurface,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = AcousticCyan)
            Column(modifier = Modifier.weight(1f)) {
                Text(text = marker.markerNote, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = buildString {
                        append(marker.sourceApp)
                        if (marker.trackTitle.isNotBlank()) append(" • ${marker.trackTitle}")
                        if (marker.trackArtist.isNotBlank()) append(" - ${marker.trackArtist}")
                        if (marker.moodOrGenreTag.isNotBlank()) append(" [${marker.moodOrGenreTag}]")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L),
                style = MaterialTheme.typography.labelMedium,
                color = AcousticCyan
            )
        }
    }
}
