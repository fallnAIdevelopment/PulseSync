package com.PulseSync.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.PulseSync.R
import com.PulseSync.audio.AudioCaptureState
import com.PulseSync.audio.ExternalMusicApp
import com.PulseSync.ble.BleConnectionState
import com.PulseSync.ui.components.AcousticVisualizerCanvas
import com.PulseSync.ui.components.BleScannerModalSheet
import com.PulseSync.ui.components.PoincarePlotCanvas
import com.PulseSync.ui.components.RrTachogramCanvas
import com.PulseSync.ui.components.TrackTagDialog
import com.PulseSync.ui.theme.AcousticCyan
import com.PulseSync.ui.theme.CardiacCoral
import com.PulseSync.ui.theme.HairlineBorder
import com.PulseSync.ui.theme.StudioSurface
import com.PulseSync.ui.theme.StudioSurfaceElevated
import com.PulseSync.ui.theme.TelemetryAmber
import com.PulseSync.ui.theme.VagalEmerald
import com.PulseSync.ui.viewmodel.LiveSessionViewModel
import com.PulseSync.ui.viewmodel.LiveStudioUiState
import com.PulseSync.ui.viewmodel.TrackMetadata
import java.util.Locale

@Composable
fun LiveStudioScreen(
    uiState: LiveStudioUiState,
    quickLaunchApps: List<ExternalMusicApp>,
    viewModel: LiveSessionViewModel,
    onNavigateToSession: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showBleSheet by remember { mutableStateOf(false) }
    var showTrackDialog by remember { mutableStateOf(false) }
    var showStartSessionDialog by remember { mutableStateOf(false) }
    var pendingCaptureAfterPermission by remember { mutableStateOf(false) }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.startAudioCaptureService(result.resultCode, result.data!!)
        }
    }

    val audioPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val recordGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (recordGranted && pendingCaptureAfterPermission) {
            pendingCaptureAfterPermission = false
            launchMediaProjectionPrompt(context, mediaProjectionLauncher)
        } else {
            pendingCaptureAfterPermission = false
        }
    }

    val blePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshBluetoothFlags()
        if (viewModel.hasBlePermissions()) {
            viewModel.startBleScan()
        }
    }

    fun requestBlePermissions() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        blePermissionsLauncher.launch(perms)
    }

    fun toggleAudioCapture() {
        if (uiState.audioCaptureState is AudioCaptureState.Running) {
            viewModel.stopAudioCaptureService()
            return
        }
        val missing = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            missing.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isNotEmpty()) {
            pendingCaptureAfterPermission = true
            audioPermissionsLauncher.launch(missing.toTypedArray())
        } else {
            launchMediaProjectionPrompt(context, mediaProjectionLauncher)
        }
    }

    LaunchedEffect(uiState.lastSavedSessionId) {
        val savedId = uiState.lastSavedSessionId
        if (savedId != null) {
            viewModel.consumeLastSavedSession()
            onNavigateToSession(savedId)
        }
    }

    if (showBleSheet) {
        BleScannerModalSheet(
            bleAvailable = uiState.bleAvailable,
            bluetoothEnabled = uiState.bluetoothEnabled,
            hasPermissions = viewModel.hasBlePermissions(),
            connectionState = uiState.bleConnectionState,
            discoveredDevices = uiState.discoveredDevices,
            onRequestPermissions = ::requestBlePermissions,
            onStartScan = {
                if (viewModel.hasBlePermissions()) {
                    viewModel.startBleScan()
                } else {
                    requestBlePermissions()
                }
            },
            onStopScan = { viewModel.stopBleScan() },
            onSelectDevice = { device ->
                viewModel.connectBleDevice(device)
                showBleSheet = false
            },
            onDisconnect = { viewModel.disconnectBleDevice() },
            onDismiss = {
                viewModel.stopBleScan()
                showBleSheet = false
            }
        )
    }

    if (showTrackDialog) {
        TrackTagDialog(
            initial = uiState.trackMetadata,
            onSave = { updated ->
                viewModel.updateTrackMetadata(updated)
                showTrackDialog = false
            },
            onDismiss = { showTrackDialog = false }
        )
    }

    if (showStartSessionDialog) {
        StartSessionDialog(
            defaultTitle = uiState.trackMetadata.trackTitle.ifBlank {
                "${uiState.trackMetadata.sourceApp} HRV Session"
            },
            onConfirm = { title ->
                showStartSessionDialog = false
                viewModel.startRecordingSession(title)
            },
            onDismiss = { showStartSessionDialog = false }
        )
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize()
    ) {
        val isWideStudio = maxWidth >= 760.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            StudioHeaderStrip(
                uiState = uiState,
                onOpenBleSheet = {
                    viewModel.refreshBluetoothFlags()
                    showBleSheet = true
                },
                onToggleCapture = ::toggleAudioCapture
            )

            CardiacHeroCard(uiState = uiState)

            if (isWideStudio) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ExternalAudioDeckCard(
                            uiState = uiState,
                            quickLaunchApps = quickLaunchApps,
                            onLaunchApp = { viewModel.launchMusicApp(it) },
                            onPrevious = { viewModel.dispatchPrevious() },
                            onPlayPause = { viewModel.dispatchPlayPause() },
                            onNext = { viewModel.dispatchNext() },
                            onToggleCapture = ::toggleAudioCapture
                        )
                        TrackMarkerStripCard(
                            metadata = uiState.trackMetadata,
                            isRecording = uiState.isRecording,
                            lastMarker = uiState.lastDroppedMarker,
                            onEditTag = { showTrackDialog = true },
                            onDropMarker = { viewModel.dropMarker(it) }
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        HrvVisualizationCard(uiState = uiState)
                    }
                }
            } else {
                ExternalAudioDeckCard(
                    uiState = uiState,
                    quickLaunchApps = quickLaunchApps,
                    onLaunchApp = { viewModel.launchMusicApp(it) },
                    onPrevious = { viewModel.dispatchPrevious() },
                    onPlayPause = { viewModel.dispatchPlayPause() },
                    onNext = { viewModel.dispatchNext() },
                    onToggleCapture = ::toggleAudioCapture
                )

                HrvVisualizationCard(uiState = uiState)

                TrackMarkerStripCard(
                    metadata = uiState.trackMetadata,
                    isRecording = uiState.isRecording,
                    lastMarker = uiState.lastDroppedMarker,
                    onEditTag = { showTrackDialog = true },
                    onDropMarker = { viewModel.dropMarker(it) }
                )
            }

            RecordingControlCard(
                uiState = uiState,
                onStartRecording = { showStartSessionDialog = true },
                onStopRecording = { viewModel.stopRecordingSession() },
                onOpenBleSheet = { showBleSheet = true }
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun StudioHeaderStrip(
    uiState: LiveStudioUiState,
    onOpenBleSheet: () -> Unit,
    onToggleCapture: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "PulseSync Lab",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "External Audio Capture + BLE HRV",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (uiState.isRecording) {
                Surface(
                    shape = CircleShape,
                    color = CardiacCoral.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, CardiacCoral)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FiberManualRecord,
                            contentDescription = "Recording active",
                            tint = CardiacCoral,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = formatDuration(uiState.recordingElapsedMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = CardiacCoral
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val bleConnected = uiState.bleConnectionState as? BleConnectionState.Connected
            val bleColor = when (uiState.bleConnectionState) {
                is BleConnectionState.Connected -> VagalEmerald
                is BleConnectionState.Scanning,
                is BleConnectionState.Connecting -> AcousticCyan
                is BleConnectionState.Error -> TelemetryAmber
                is BleConnectionState.Disconnected -> MaterialTheme.colorScheme.onSurfaceVariant
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = StudioSurface,
                border = BorderStroke(1.dp, if (bleConnected != null) VagalEmerald.copy(alpha = 0.55f) else HairlineBorder),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onOpenBleSheet)
                    .testTag("ble_status_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (bleConnected != null) {
                            Icons.Rounded.BluetoothConnected
                        } else {
                            Icons.Rounded.Bluetooth
                        },
                        contentDescription = "Bluetooth sensor status",
                        tint = bleColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.sensor_ble_title),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = when (val s = uiState.bleConnectionState) {
                                is BleConnectionState.Connected -> buildString {
                                    append(s.deviceName)
                                    s.batteryPercent?.let { append(" • $it%") }
                                }
                                is BleConnectionState.Scanning -> "Scanning…"
                                is BleConnectionState.Connecting -> "Connecting…"
                                is BleConnectionState.Error -> "Check sensor"
                                is BleConnectionState.Disconnected -> "Tap to pair"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = bleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            val isCapturing = uiState.audioCaptureState is AudioCaptureState.Running
            val captureWarning = (uiState.audioCaptureState as? AudioCaptureState.Running)?.silentForOver3Sec == true
            val captureColor = when {
                captureWarning -> TelemetryAmber
                isCapturing -> AcousticCyan
                uiState.audioCaptureState is AudioCaptureState.Error -> CardiacCoral
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = StudioSurface,
                border = BorderStroke(1.dp, if (isCapturing) captureColor.copy(alpha = 0.55f) else HairlineBorder),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onToggleCapture)
                    .testTag("audio_capture_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Audio playback capture status",
                        tint = captureColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.capture_title),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = when {
                                captureWarning -> "Silent buffer"
                                isCapturing -> "Live PCM"
                                uiState.audioCaptureState is AudioCaptureState.Error -> "Capture error"
                                else -> "Tap to arm"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = captureColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CardiacHeroCard(uiState: LiveStudioUiState) {
    val pulseScale by animateFloatAsState(
        targetValue = if (uiState.liveBpm > 0 && System.currentTimeMillis() - uiState.lastBeatTimestampMs < 1500L) 1.08f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "beat_pulse"
    )

    Surface(
        shape = MaterialTheme.shapes.large,
        color = StudioSurface,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = CardiacCoral.copy(alpha = 0.14f),
                        modifier = Modifier
                            .size(50.dp)
                            .scale(pulseScale)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = "Live heart rate",
                                tint = CardiacCoral,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    Column {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (uiState.liveBpm > 0) "${uiState.liveBpm}" else "--",
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "BPM",
                                style = MaterialTheme.typography.labelLarge,
                                color = CardiacCoral,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                        Text(
                            text = when {
                                uiState.bleConnectionState !is BleConnectionState.Connected ->
                                    "Awaiting BLE Heart Rate Monitor"
                                !uiState.sensorContact ->
                                    "Sensor contact lost — moisten strap electrodes"
                                uiState.hrvSnapshot.latestRrMs != null ->
                                    String.format(Locale.US, "Latest RR: %.1f ms", uiState.hrvSnapshot.latestRrMs)
                                else -> "Connected • Reading heart rate…"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (!uiState.sensorContact) TelemetryAmber else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = "RMSSD",
                    value = formatMetric(uiState.hrvSnapshot.rmssdMs, "ms"),
                    accent = VagalEmerald,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "SDNN",
                    value = formatMetric(uiState.hrvSnapshot.sdnnMs, "ms"),
                    accent = AcousticCyan,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "pNN50",
                    value = formatMetric(uiState.hrvSnapshot.pnn50Pct, "%"),
                    accent = CardiacCoral,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = StudioSurfaceElevated,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExternalAudioDeckCard(
    uiState: LiveStudioUiState,
    quickLaunchApps: List<ExternalMusicApp>,
    onLaunchApp: (ExternalMusicApp) -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleCapture: () -> Unit
) {
    val isCapturing = uiState.audioCaptureState is AudioCaptureState.Running
    val silentWarning = (uiState.audioCaptureState as? AudioCaptureState.Running)?.silentForOver3Sec == true
    val frame = uiState.audioFrame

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Audio Playback Capture",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Waveform + 32-Band Spectrum",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onToggleCapture,
                    modifier = Modifier.testTag("deck_arm_capture_button")
                ) {
                    Text(if (isCapturing) "Stop Capture" else "Arm Capture")
                }
            }

            AnimatedVisibility(visible = silentWarning) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = TelemetryAmber.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, TelemetryAmber.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = "Silent audio buffer warning",
                            tint = TelemetryAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.capture_blocked_warning),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TelemetryAmber
                        )
                    }
                }
            }

            if (uiState.audioCaptureState is AudioCaptureState.Error) {
                Text(
                    text = uiState.audioCaptureState.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CardiacCoral
                )
            }

            AcousticVisualizerCanvas(
                waveformSamples = frame.waveformSamples,
                spectrumBands32 = frame.spectrumBands32,
                isActive = isCapturing && !frame.isSilentFrame
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = "RMS LEVEL",
                    value = if (isCapturing) String.format(Locale.US, "%.1f dB", frame.rmsDb) else "--",
                    accent = AcousticCyan,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "CENTROID",
                    value = if (isCapturing && frame.spectralCentroidHz > 0f) {
                        "${frame.spectralCentroidHz.toInt()} Hz"
                    } else "--",
                    accent = AcousticCyan,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "AUDIO BPM",
                    value = if (isCapturing && frame.estimatedAudioBpm > 0f) {
                        "${frame.estimatedAudioBpm.toInt()}"
                    } else "--",
                    accent = VagalEmerald,
                    modifier = Modifier.weight(1f)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BandEnergyRow("Bass (20–250 Hz)", frame.bassEnergy, AcousticCyan)
                BandEnergyRow("Mid (250–4k Hz)", frame.midEnergy, VagalEmerald)
                BandEnergyRow("Treble (4k–20k Hz)", frame.trebleEnergy, CardiacCoral)
            }

            Text(
                text = "Stream in External App & Control Playback",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickLaunchApps.forEach { app ->
                    AssistChip(
                        onClick = { onLaunchApp(app) },
                        label = { Text(app.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Open ${app.label}",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = StudioSurfaceElevated
                        ),
                        modifier = Modifier.testTag("launch_app_${app.label}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = onPrevious,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("media_prev_button")
                ) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous track")
                }
                Spacer(modifier = Modifier.width(18.dp))
                FilledTonalButton(
                    onClick = onPlayPause,
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("media_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (isCapturing && !frame.isSilentFrame) {
                            Icons.Rounded.Pause
                        } else {
                            Icons.Rounded.PlayArrow
                        },
                        contentDescription = "Play or pause external music app"
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Play / Pause")
                }
                Spacer(modifier = Modifier.width(18.dp))
                FilledTonalIconButton(
                    onClick = onNext,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("media_next_button")
                ) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next track")
                }
            }
        }
    }
}

@Composable
private fun BandEnergyRow(label: String, ratio: Float, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(114.dp)
        )
        LinearProgressIndicator(
            progress = { ratio.coerceIn(0f, 1f) },
            color = color,
            trackColor = StudioSurfaceElevated,
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
        )
        Text(
            text = "${(ratio * 100f).toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(34.dp)
        )
    }
}

@Composable
private fun HrvVisualizationCard(uiState: LiveStudioUiState) {
    var selectedChart by remember { mutableIntStateOf(0) }
    val chartLabels = listOf("RR Tachogram", "Poincaré Plot")
    val snap = uiState.hrvSnapshot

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Cardiac HRV Telemetry",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${snap.validBeatCount} NN beats • ${snap.artifactCount} artifacts filtered",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                chartLabels.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = selectedChart == index,
                        onClick = { selectedChart = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = chartLabels.size),
                        modifier = Modifier.testTag("hrv_tab_$index")
                    ) {
                        Text(label)
                    }
                }
            }

            if (selectedChart == 0) {
                RrTachogramCanvas(points = snap.recentRrSeries)
                Text(
                    text = if (snap.hasRrTelemetry) {
                        "30s sliding window RR intervals (amber dots mark ectopic/motion jumps >25%)"
                    } else {
                        "Waiting for RR-interval packets (0x2A37 bit 4) from BLE heart rate strap"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                PoincarePlotCanvas(
                    points = snap.recentRrSeries,
                    sd1Ms = snap.sd1Ms,
                    sd2Ms = snap.sd2Ms
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricTile(
                        label = "SD1 (Short-Term)",
                        value = formatMetric(snap.sd1Ms, "ms"),
                        accent = VagalEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "SD2 (Long-Term)",
                        value = formatMetric(snap.sd2Ms, "ms"),
                        accent = AcousticCyan,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackMarkerStripCard(
    metadata: TrackMetadata,
    isRecording: Boolean,
    lastMarker: String?,
    onEditTag: () -> Unit,
    onDropMarker: (String) -> Unit
) {
    val quickMarkers = listOf("Track Switch", "Chorus Drop", "Deep Calm", "Tempo Shift")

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = AcousticCyan
                    )
                    Column {
                        Text(
                            text = metadata.trackTitle.ifBlank { "Untagged Track (${metadata.sourceApp})" },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(metadata.sourceApp)
                                if (metadata.trackArtist.isNotBlank()) append(" • ${metadata.trackArtist}")
                                if (metadata.moodOrGenreTag.isNotBlank()) append(" • ${metadata.moodOrGenreTag}")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                OutlinedButton(
                    onClick = onEditTag,
                    modifier = Modifier.testTag("edit_track_tag_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tag Track")
                }
            }

            Text(
                text = if (isRecording) {
                    "Drop Timestamped CSV Marker" + (lastMarker?.let { " (Last: $it)" } ?: "")
                } else {
                    "Event Markers (enabled while recording)"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickMarkers.forEach { marker ->
                    AssistChip(
                        onClick = { onDropMarker(marker) },
                        enabled = isRecording,
                        label = { Text(marker) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("marker_chip_$marker")
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordingControlCard(
    uiState: LiveStudioUiState,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onOpenBleSheet: () -> Unit
) {
    val bleConnected = uiState.bleConnectionState is BleConnectionState.Connected

    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (uiState.isRecording) CardiacCoral.copy(alpha = 0.12f) else StudioSurfaceElevated,
        border = BorderStroke(
            1.dp,
            if (uiState.isRecording) CardiacCoral.copy(alpha = 0.7f) else HairlineBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (uiState.isRecording) {
                        "Logging: ${uiState.activeSessionTitle}"
                    } else {
                        "Research Session Logger"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = if (uiState.isRecording) {
                        "${formatDuration(uiState.recordingElapsedMs)} • ${uiState.recordedSampleCount} beat rows saved"
                    } else if (bleConnected) {
                        "Ready to log synchronized RR & acoustic CSV rows"
                    } else {
                        "Link a physical BLE heart rate monitor to start logging"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            if (uiState.isRecording) {
                Button(
                    onClick = onStopRecording,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CardiacCoral,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("stop_recording_button")
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Stop & Save")
                }
            } else {
                Button(
                    onClick = { if (bleConnected) onStartRecording() else onOpenBleSheet() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (bleConnected) VagalEmerald else AcousticCyan,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("start_recording_button")
                ) {
                    Icon(
                        imageVector = if (bleConnected) Icons.Rounded.FiberManualRecord else Icons.Rounded.Bluetooth,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (bleConnected) "Record" else "Pair Sensor")
                }
            }
        }
    }
}

@Composable
private fun StartSessionDialog(
    defaultTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(defaultTitle) { mutableStateOf(defaultTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start Bio-Acoustic Session") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Name this research log before recording synchronized heartbeats and audio acoustics.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Session Title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("session_title_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title) },
                modifier = Modifier.testTag("confirm_start_session_button")
            ) {
                Text("Start Logging")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun launchMediaProjectionPrompt(
    context: Context,
    launcher: androidx.activity.result.ActivityResultLauncher<android.content.Intent>
) {
    val manager = context.getSystemService(MediaProjectionManager::class.java)
    if (manager != null) {
        launcher.launch(manager.createScreenCaptureIntent())
    }
}

private fun formatMetric(value: Float, unit: String): String {
    return if (value <= 0f) "--" else String.format(Locale.US, "%.1f %s", value, unit)
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
