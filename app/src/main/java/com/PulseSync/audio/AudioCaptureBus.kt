package com.PulseSync.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface AudioCaptureState {
    data object Idle : AudioCaptureState
    data class Running(val silentForOver3Sec: Boolean = false) : AudioCaptureState
    data class Error(val message: String) : AudioCaptureState
}

object AudioCaptureBus {
    private val _captureState = MutableStateFlow<AudioCaptureState>(AudioCaptureState.Idle)
    val captureState: StateFlow<AudioCaptureState> = _captureState.asStateFlow()

    private val _latestFrame = MutableStateFlow(AudioFeatureFrame())
    val latestFrame: StateFlow<AudioFeatureFrame> = _latestFrame.asStateFlow()

    fun updateState(state: AudioCaptureState) {
        _captureState.value = state
    }

    fun publishFrame(frame: AudioFeatureFrame) {
        _latestFrame.value = frame
    }

    fun reset() {
        _captureState.value = AudioCaptureState.Idle
        _latestFrame.value = AudioFeatureFrame()
    }
}
