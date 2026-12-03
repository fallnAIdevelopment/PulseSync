package com.PulseSync.ui.viewmodel

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.PulseSync.PulseSyncApplication
import com.PulseSync.audio.AudioCaptureBus
import com.PulseSync.audio.AudioCaptureState
import com.PulseSync.audio.AudioFeatureFrame
import com.PulseSync.audio.AudioHrvCaptureService
import com.PulseSync.audio.ExternalMusicApp
import com.PulseSync.ble.BleConnectionState
import com.PulseSync.ble.BleDeviceUi
import com.PulseSync.ble.HrvSnapshot
import com.PulseSync.data.RecordingSession
import com.PulseSync.data.TelemetrySample
import com.PulseSync.data.TrackMarker
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class TrackMetadata(
    val sourceApp: String = "Pandora",
    val trackTitle: String = "",
    val trackArtist: String = "",
    val moodOrGenreTag: String = "Focus"
)

data class LiveStudioUiState(
    val bleAvailable: Boolean = true,
    val bluetoothEnabled: Boolean = true,
    val bleConnectionState: BleConnectionState = BleConnectionState.Disconnected,
    val discoveredDevices: List<BleDeviceUi> = emptyList(),
    val audioCaptureState: AudioCaptureState = AudioCaptureState.Idle,
    val audioFrame: AudioFeatureFrame = AudioFeatureFrame(),
    val liveBpm: Int = 0,
    val sensorContact: Boolean = true,
    val lastBeatTimestampMs: Long = 0L,
    val hrvSnapshot: HrvSnapshot = HrvSnapshot(),
    val isRecording: Boolean = false,
    val activeSessionId: Long? = null,
    val activeSessionTitle: String = "",
    val recordingElapsedMs: Long = 0L,
    val recordedSampleCount: Int = 0,
    val trackMetadata: TrackMetadata = TrackMetadata(),
    val lastDroppedMarker: String? = null,
    val lastSavedSessionId: Long? = null,
    val statusMessage: String? = null
)

class LiveSessionViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PulseSyncApplication
    private val bleManager = app.bleHeartRateManager
    private val hrvEngine = app.hrvEngine
    private val repository = app.sessionRepository
    private val musicController = app.externalMusicController

    private val _uiState = MutableStateFlow(
        LiveStudioUiState(
            bleAvailable = bleManager.isBleHardwareAvailable(),
            bluetoothEnabled = bleManager.isBluetoothEnabled()
        )
    )
    val uiState: StateFlow<LiveStudioUiState> = _uiState.asStateFlow()

    val quickLaunchApps: List<ExternalMusicApp> = musicController.supportedQuickApps

    private val sampleBuffer = mutableListOf<TelemetrySample>()
    private var recordingStartWallMs = 0L
    private var lastSampleElapsedMs = 0L
    private var pendingEventMarker = ""
    private var timerJob: Job? = null

    init {
        viewModelScope.launch {
            bleManager.connectionState.collect { state ->
                _uiState.update {
                    it.copy(
                        bleConnectionState = state,
                        bleAvailable = bleManager.isBleHardwareAvailable(),
                        bluetoothEnabled = bleManager.isBluetoothEnabled()
                    )
                }
            }
        }

        viewModelScope.launch {
            bleManager.discoveredDevices.collect { devices ->
                _uiState.update { it.copy(discoveredDevices = devices) }
            }
        }

        viewModelScope.launch {
            AudioCaptureBus.captureState.collect { state ->
                _uiState.update { it.copy(audioCaptureState = state) }
            }
        }

        viewModelScope.launch {
            AudioCaptureBus.latestFrame.collect { frame ->
                _uiState.update { it.copy(audioFrame = frame) }
            }
        }

        viewModelScope.launch {
            bleManager.heartRatePackets.collect { packet ->
                val stateNow = _uiState.value
                val baseElapsed = if (stateNow.isRecording) {
                    (packet.timestampMs - recordingStartWallMs).coerceAtLeast(0L)
                } else {
                    (packet.timestampMs - appLaunchWallMs).coerceAtLeast(0L)
                }

                val intervals = packet.rrIntervalsMs
                var latestSnapshot = stateNow.hrvSnapshot

                if (intervals.isEmpty()) {
                    val result = hrvEngine.addBeat(baseElapsed, packet.bpm, null)
                    latestSnapshot = result.snapshot
                    if (stateNow.isRecording && stateNow.activeSessionId != null) {
                        enqueueSample(
                            sessionId = stateNow.activeSessionId,
                            timestampUtcMs = packet.timestampMs,
                            elapsedMs = baseElapsed,
                            bpm = packet.bpm,
                            rrMs = 0f,
                            isArtifact = false,
                            sensorContact = packet.sensorContact,
                            snapshot = latestSnapshot,
                            audio = AudioCaptureBus.latestFrame.value,
                            meta = stateNow.trackMetadata
                        )
                    }
                } else {
                    var cumulativeOffset = 0L
                    for (rrMs in intervals) {
                        val beatElapsed = maxOf(lastSampleElapsedMs + 1L, baseElapsed + cumulativeOffset)
                        lastSampleElapsedMs = beatElapsed
                        val result = hrvEngine.addBeat(beatElapsed, packet.bpm, rrMs)
                        latestSnapshot = result.snapshot

                        if (stateNow.isRecording && stateNow.activeSessionId != null) {
                            enqueueSample(
                                sessionId = stateNow.activeSessionId,
                                timestampUtcMs = packet.timestampMs + cumulativeOffset,
                                elapsedMs = beatElapsed,
                                bpm = packet.bpm,
                                rrMs = rrMs,
                                isArtifact = result.isArtifact,
                                sensorContact = packet.sensorContact,
                                snapshot = latestSnapshot,
                                audio = AudioCaptureBus.latestFrame.value,
                                meta = stateNow.trackMetadata
                            )
                        }
                        cumulativeOffset += rrMs.toLong().coerceAtLeast(1L)
                    }
                }

                _uiState.update {
                    it.copy(
                        liveBpm = packet.bpm,
                        sensorContact = packet.sensorContact,
                        lastBeatTimestampMs = packet.timestampMs,
                        hrvSnapshot = latestSnapshot,
                        recordedSampleCount = if (it.isRecording) recordedTotalCount else it.recordedSampleCount
                    )
                }
            }
        }
    }

    private var recordedTotalCount = 0
    private val appLaunchWallMs = System.currentTimeMillis()

    private suspend fun enqueueSample(
        sessionId: Long,
        timestampUtcMs: Long,
        elapsedMs: Long,
        bpm: Int,
        rrMs: Float,
        isArtifact: Boolean,
        sensorContact: Boolean,
        snapshot: HrvSnapshot,
        audio: AudioFeatureFrame,
        meta: TrackMetadata
    ) {
        val markerToAttach = pendingEventMarker
        if (markerToAttach.isNotEmpty()) {
            pendingEventMarker = ""
        }

        val sample = TelemetrySample(
            sessionId = sessionId,
            timestampUtcMs = timestampUtcMs,
            elapsedMs = elapsedMs,
            bpm = bpm,
            rrIntervalMs = rrMs,
            rollingRmssdMs = snapshot.rmssdMs,
            rollingSdnnMs = snapshot.sdnnMs,
            rollingPnn50Pct = snapshot.pnn50Pct,
            sd1Ms = snapshot.sd1Ms,
            sd2Ms = snapshot.sd2Ms,
            isArtifact = isArtifact,
            sensorContact = sensorContact,
            audioRmsDb = audio.rmsDb,
            spectralCentroidHz = audio.spectralCentroidHz,
            bassEnergy = audio.bassEnergy,
            midEnergy = audio.midEnergy,
            trebleEnergy = audio.trebleEnergy,
            estimatedAudioBpm = audio.estimatedAudioBpm,
            audioCaptureSilent = audio.isSilentFrame,
            activeTrackTitle = meta.trackTitle,
            activeTrackArtist = meta.trackArtist,
            activeSourceApp = meta.sourceApp,
            activeMoodTag = meta.moodOrGenreTag,
            eventMarker = markerToAttach
        )
        sampleBuffer.add(sample)
        recordedTotalCount++

        if (sampleBuffer.size >= 5) {
            val batch = sampleBuffer.toList()
            sampleBuffer.clear()
            repository.insertSamples(batch)
        }
    }

    fun refreshBluetoothFlags() {
        _uiState.update {
            it.copy(
                bleAvailable = bleManager.isBleHardwareAvailable(),
                bluetoothEnabled = bleManager.isBluetoothEnabled()
            )
        }
    }

    fun hasBlePermissions(): Boolean = bleManager.hasScanAndConnectPermissions()

    fun startBleScan() = bleManager.startScan()

    fun stopBleScan() = bleManager.stopScan()

    fun connectBleDevice(device: BleDeviceUi) = bleManager.connect(device.address, device.name)

    fun disconnectBleDevice() = bleManager.disconnect()

    fun startAudioCaptureService(resultCode: Int, data: Intent) {
        val intent = AudioHrvCaptureService.createStartIntent(app, resultCode, data)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            app.startForegroundService(intent)
        } else {
            app.startService(intent)
        }
    }

    fun stopAudioCaptureService() {
        app.startService(AudioHrvCaptureService.createStopIntent(app))
    }

    fun isMusicAppInstalled(packageName: String): Boolean = musicController.isAppInstalled(packageName)

    fun launchMusicApp(appInfo: ExternalMusicApp) {
        val launched = musicController.launchApp(appInfo.packageName)
        if (launched) {
            _uiState.update {
                it.copy(
                    trackMetadata = it.trackMetadata.copy(sourceApp = appInfo.label),
                    statusMessage = "Opened ${appInfo.label} — start playback and return to PulseSync"
                )
            }
        } else {
            val fallback = musicController.launchDefaultMusicApp()
            _uiState.update {
                it.copy(
                    statusMessage = if (fallback) {
                        "${appInfo.label} not installed; opened default music player"
                    } else {
                        "${appInfo.label} is not installed on this device"
                    }
                )
            }
        }
    }

    fun dispatchPlayPause() = musicController.dispatchPlayPause()
    fun dispatchNext() = musicController.dispatchNext()
    fun dispatchPrevious() = musicController.dispatchPrevious()

    fun updateTrackMetadata(meta: TrackMetadata) {
        _uiState.update { it.copy(trackMetadata = meta) }
        val state = _uiState.value
        if (state.isRecording && state.activeSessionId != null) {
            val now = System.currentTimeMillis()
            val elapsed = (now - recordingStartWallMs).coerceAtLeast(0L)
            pendingEventMarker = "Track: ${meta.trackTitle.ifBlank { meta.sourceApp }}"
            viewModelScope.launch {
                repository.insertMarker(
                    TrackMarker(
                        sessionId = state.activeSessionId,
                        timestampUtcMs = now,
                        elapsedMs = elapsed,
                        sourceApp = meta.sourceApp,
                        trackTitle = meta.trackTitle,
                        trackArtist = meta.trackArtist,
                        moodOrGenreTag = meta.moodOrGenreTag,
                        markerNote = "Track Metadata Updated"
                    )
                )
            }
        }
    }

    fun dropMarker(label: String) {
        val state = _uiState.value
        if (!state.isRecording || state.activeSessionId == null) {
            _uiState.update { it.copy(statusMessage = "Start recording a session before dropping markers") }
            return
        }
        val now = System.currentTimeMillis()
        val elapsed = (now - recordingStartWallMs).coerceAtLeast(0L)
        pendingEventMarker = label
        val meta = state.trackMetadata
        viewModelScope.launch {
            repository.insertMarker(
                TrackMarker(
                    sessionId = state.activeSessionId,
                    timestampUtcMs = now,
                    elapsedMs = elapsed,
                    sourceApp = meta.sourceApp,
                    trackTitle = meta.trackTitle,
                    trackArtist = meta.trackArtist,
                    moodOrGenreTag = meta.moodOrGenreTag,
                    markerNote = label
                )
            )
            _uiState.update { it.copy(lastDroppedMarker = label, statusMessage = "Marker logged: $label") }
        }
    }

    fun startRecordingSession(customTitle: String = "") {
        val state = _uiState.value
        if (state.isRecording) return

        val bleConnected = state.bleConnectionState as? BleConnectionState.Connected
        if (bleConnected == null) {
            _uiState.update { it.copy(statusMessage = "Connect a Bluetooth LE heart rate monitor first") }
            return
        }

        val now = System.currentTimeMillis()
        recordingStartWallMs = now
        lastSampleElapsedMs = 0L
        recordedTotalCount = 0
        pendingEventMarker = "Session Start"
        sampleBuffer.clear()
        hrvEngine.reset()

        val meta = state.trackMetadata
        val resolvedTitle = customTitle.trim().ifBlank {
            val baseTrack = meta.trackTitle.ifBlank { meta.sourceApp.ifBlank { "Bio-Acoustic Session" } }
            baseTrack
        }

        viewModelScope.launch {
            val session = RecordingSession(
                title = resolvedTitle,
                startedAtUtcMs = now,
                bleDeviceName = bleConnected.deviceName,
                bleDeviceAddress = bleConnected.address,
                primarySourceApp = meta.sourceApp
            )
            val id = repository.createSession(session)

            if (meta.trackTitle.isNotBlank()) {
                repository.insertMarker(
                    TrackMarker(
                        sessionId = id,
                        timestampUtcMs = now,
                        elapsedMs = 0L,
                        sourceApp = meta.sourceApp,
                        trackTitle = meta.trackTitle,
                        trackArtist = meta.trackArtist,
                        moodOrGenreTag = meta.moodOrGenreTag,
                        markerNote = "Session Start"
                    )
                )
            }

            _uiState.update {
                it.copy(
                    isRecording = true,
                    activeSessionId = id,
                    activeSessionTitle = resolvedTitle,
                    recordingElapsedMs = 0L,
                    recordedSampleCount = 0,
                    hrvSnapshot = HrvSnapshot(),
                    lastSavedSessionId = null,
                    statusMessage = "Recording session \"$resolvedTitle\""
                )
            }

            timerJob?.cancel()
            timerJob = viewModelScope.launch {
                while (isActive && _uiState.value.isRecording) {
                    val elapsed = (System.currentTimeMillis() - recordingStartWallMs).coerceAtLeast(0L)
                    _uiState.update { it.copy(recordingElapsedMs = elapsed) }
                    delay(500L)
                }
            }
        }
    }

    fun stopRecordingSession() {
        val state = _uiState.value
        val sessionId = state.activeSessionId ?: return
        if (!state.isRecording) return

        timerJob?.cancel()
        timerJob = null

        viewModelScope.launch {
            if (sampleBuffer.isNotEmpty()) {
                val batch = sampleBuffer.toList()
                sampleBuffer.clear()
                repository.insertSamples(batch)
            }

            val summary = hrvEngine.computeCumulativeSummary()
            val existing = repository.getSession(sessionId)
            if (existing != null) {
                repository.updateSession(
                    existing.copy(
                        endedAtUtcMs = System.currentTimeMillis(),
                        meanBpm = summary.meanBpm,
                        rmssdMs = summary.rmssdMs,
                        sdnnMs = summary.sdnnMs,
                        pnn50Pct = summary.pnn50Pct,
                        sampleCount = recordedTotalCount,
                        primarySourceApp = state.trackMetadata.sourceApp
                    )
                )
            }

            _uiState.update {
                it.copy(
                    isRecording = false,
                    activeSessionId = null,
                    lastSavedSessionId = sessionId,
                    statusMessage = "Session saved ($recordedTotalCount samples)"
                )
            }
        }
    }

    fun consumeStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun consumeLastSavedSession() {
        _uiState.update { it.copy(lastSavedSessionId = null) }
    }

    override fun onCleared() {
        timerJob?.cancel()
        super.onCleared()
    }
}
