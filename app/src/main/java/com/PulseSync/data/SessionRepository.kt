package com.PulseSync.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class SessionRepository(
    private val dao: SessionDao,
    private val appContext: Context
) {
    val allSessions: Flow<List<RecordingSession>> = dao.observeAllSessions()

    fun observeSession(sessionId: Long): Flow<RecordingSession?> = dao.observeSessionById(sessionId)

    fun observeSamples(sessionId: Long): Flow<List<TelemetrySample>> = dao.observeSamplesForSession(sessionId)

    fun observeMarkers(sessionId: Long): Flow<List<TrackMarker>> = dao.observeMarkersForSession(sessionId)

    suspend fun createSession(session: RecordingSession): Long = dao.insertSession(session)

    suspend fun updateSession(session: RecordingSession) = dao.updateSession(session)

    suspend fun getSession(sessionId: Long): RecordingSession? = dao.getSessionById(sessionId)

    suspend fun deleteSession(sessionId: Long) = dao.deleteSessionById(sessionId)

    suspend fun insertSamples(samples: List<TelemetrySample>) {
        if (samples.isNotEmpty()) {
            dao.insertSamples(samples)
        }
    }

    suspend fun insertMarker(marker: TrackMarker): Long = dao.insertMarker(marker)

    suspend fun prepareShareableCsvFile(sessionId: Long): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val session = dao.getSessionById(sessionId)
                ?: throw IllegalStateException("Session #$sessionId not found")
            val samples = dao.getSamplesForSession(sessionId)
            val exportsDir = File(appContext.cacheDir, "exports").apply { mkdirs() }
            val fileName = CsvExporter.buildSuggestedFileName(session)
            val outFile = File(exportsDir, fileName)
            FileOutputStream(outFile).use { fos ->
                CsvExporter.writeSessionCsv(samples, fos)
            }
            outFile
        }
    }

    suspend fun writeCsvToUri(sessionId: Long, destinationUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val samples = dao.getSamplesForSession(sessionId)
            val outputStream = appContext.contentResolver.openOutputStream(destinationUri)
                ?: throw IllegalStateException("Unable to open destination file stream")
            outputStream.use { os ->
                CsvExporter.writeSessionCsv(samples, os)
            }
            samples.size
        }
    }
}
