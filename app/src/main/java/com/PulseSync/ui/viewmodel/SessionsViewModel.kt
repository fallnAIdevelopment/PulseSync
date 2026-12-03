package com.PulseSync.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.PulseSync.PulseSyncApplication
import com.PulseSync.data.CsvExporter
import com.PulseSync.data.RecordingSession
import com.PulseSync.data.TelemetrySample
import com.PulseSync.data.TrackMarker
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class SessionDetailUiState(
    val session: RecordingSession? = null,
    val samples: List<TelemetrySample> = emptyList(),
    val markers: List<TrackMarker> = emptyList(),
    val shareFileEvent: File? = null,
    val statusMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class SessionsViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PulseSyncApplication
    private val repository = app.sessionRepository

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val sessions: StateFlow<List<RecordingSession>> = combine(
        repository.allSessions,
        _searchQuery
    ) { all, query ->
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            all
        } else {
            all.filter {
                it.title.lowercase().contains(q) ||
                    it.primarySourceApp.lowercase().contains(q) ||
                    it.bleDeviceName.lowercase().contains(q)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    private val _selectedSessionId = MutableStateFlow<Long?>(null)
    private val _shareFileEvent = MutableStateFlow<File?>(null)
    private val _detailStatusMessage = MutableStateFlow<String?>(null)

    val detailState: StateFlow<SessionDetailUiState> = _selectedSessionId.flatMapLatest { id ->
        if (id == null) {
            flowOf(SessionDetailUiState())
        } else {
            combine(
                repository.observeSession(id),
                repository.observeSamples(id),
                repository.observeMarkers(id),
                _shareFileEvent,
                _detailStatusMessage
            ) { session, samples, markers, shareFile, msg ->
                SessionDetailUiState(
                    session = session,
                    samples = samples,
                    markers = markers,
                    shareFileEvent = shareFile,
                    statusMessage = msg
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SessionDetailUiState()
    )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectSession(sessionId: Long) {
        _selectedSessionId.value = sessionId
    }

    fun clearSelectedSession() {
        _selectedSessionId.value = null
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            if (_selectedSessionId.value == sessionId) {
                _selectedSessionId.value = null
            }
            _detailStatusMessage.value = "Session deleted"
        }
    }

    fun prepareShareCsv(sessionId: Long) {
        viewModelScope.launch {
            repository.prepareShareableCsvFile(sessionId)
                .onSuccess { file -> _shareFileEvent.value = file }
                .onFailure { err -> _detailStatusMessage.value = "Export failed: ${err.message}" }
        }
    }

    fun saveCsvToUri(sessionId: Long, uri: Uri) {
        viewModelScope.launch {
            repository.writeCsvToUri(sessionId, uri)
                .onSuccess { rows ->
                    _detailStatusMessage.value = "Saved CSV ($rows telemetry rows)"
                }
                .onFailure { err ->
                    _detailStatusMessage.value = "Save failed: ${err.message}"
                }
        }
    }

    fun buildSuggestedFileName(session: RecordingSession): String {
        return CsvExporter.buildSuggestedFileName(session)
    }

    fun consumeShareFileEvent() {
        _shareFileEvent.update { null }
    }

    fun consumeDetailStatusMessage() {
        _detailStatusMessage.update { null }
    }
}
