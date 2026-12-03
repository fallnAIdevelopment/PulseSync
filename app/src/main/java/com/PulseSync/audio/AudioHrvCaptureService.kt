package com.PulseSync.audio

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import com.PulseSync.MainActivity
import com.PulseSync.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AudioHrvCaptureService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var captureJob: Job? = null
    private var mediaProjection: MediaProjection? = null
    private var audioRecord: AudioRecord? = null
    private val dspAnalyzer = AudioDspAnalyzer(sampleRateHz = SAMPLE_RATE_HZ, fftSize = FFT_SIZE)

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.d(TAG, "MediaProjection stopped by system or user")
            stopCaptureAndSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_CAPTURE -> {
                stopCaptureAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START_CAPTURE -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    AudioCaptureBus.updateState(
                        AudioCaptureState.Error("Internal audio capture requires Android 10 (API 29) or higher")
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }

                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    AudioCaptureBus.updateState(AudioCaptureState.Error("MediaProjection consent was not granted"))
                    stopSelf()
                    return START_NOT_STICKY
                }

                startForegroundWithNotification()
                beginAudioPlaybackCapture(resultCode, resultData)
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundWithNotification() {
        ensureNotificationChannel()
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPending = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, AudioHrvCaptureService::class.java).apply {
            action = ACTION_STOP_CAPTURE
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.capture_active))
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setContentIntent(openAppPending)
            .addAction(0, getString(R.string.action_stop_session), stopPending)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var serviceTypes = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val hasBtConnect = checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) ==
                    PackageManager.PERMISSION_GRANTED
                if (hasBtConnect) {
                    serviceTypes = serviceTypes or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                }
            }
            startForeground(NOTIFICATION_ID, notification, serviceTypes)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @SuppressLint("MissingPermission")
    private fun beginAudioPlaybackCapture(resultCode: Int, resultData: Intent) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return

        stopResourcesOnly()

        try {
            val projectionManager = getSystemService(MediaProjectionManager::class.java)
            val projection = projectionManager.getMediaProjection(resultCode, resultData)
            if (projection == null) {
                AudioCaptureBus.updateState(AudioCaptureState.Error("Unable to initialize MediaProjection"))
                stopCaptureAndSelf()
                return
            }
            mediaProjection = projection
            projection.registerCallback(projectionCallback, null)

            val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()

            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferBytes = maxOf(minBuffer, FFT_SIZE * 4)

            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(SAMPLE_RATE_HZ)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .build()

            val record = AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferBytes)
                .setAudioPlaybackCaptureConfig(config)
                .build()

            if (record.state != AudioRecord.STATE_INITIALIZED) {
                record.release()
                AudioCaptureBus.updateState(AudioCaptureState.Error("AudioRecord initialization failed"))
                stopCaptureAndSelf()
                return
            }

            audioRecord = record
            record.startRecording()
            AudioCaptureBus.updateState(AudioCaptureState.Running(silentForOver3Sec = false))

            captureJob = serviceScope.launch {
                val buffer = ShortArray(FFT_SIZE)
                var silentStartElapsed = 0L
                var lastSilentWarning = false

                while (isActive && record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    val read = record.read(buffer, 0, FFT_SIZE)
                    if (read > 0) {
                        val nowWall = System.currentTimeMillis()
                        val frame = dspAnalyzer.analyze(buffer, read, nowWall)
                        AudioCaptureBus.publishFrame(frame)

                        if (frame.isSilentFrame) {
                            val nowMono = SystemClock.elapsedRealtime()
                            if (silentStartElapsed == 0L) {
                                silentStartElapsed = nowMono
                            } else if (nowMono - silentStartElapsed > 3000L && !lastSilentWarning) {
                                lastSilentWarning = true
                                AudioCaptureBus.updateState(AudioCaptureState.Running(silentForOver3Sec = true))
                            }
                        } else {
                            silentStartElapsed = 0L
                            if (lastSilentWarning) {
                                lastSilentWarning = false
                                AudioCaptureBus.updateState(AudioCaptureState.Running(silentForOver3Sec = false))
                            }
                        }
                    }
                }
            }
        } catch (se: SecurityException) {
            AudioCaptureBus.updateState(AudioCaptureState.Error("Audio recording permission denied"))
            stopCaptureAndSelf()
        } catch (t: Throwable) {
            Log.e(TAG, "Capture error", t)
            AudioCaptureBus.updateState(AudioCaptureState.Error("Audio capture error: ${t.message}"))
            stopCaptureAndSelf()
        }
    }

    private fun stopResourcesOnly() {
        captureJob?.cancel()
        captureJob = null
        try {
            audioRecord?.stop()
        } catch (_: Throwable) {
        }
        try {
            audioRecord?.release()
        } catch (_: Throwable) {
        }
        audioRecord = null
        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Throwable) {
        }
        mediaProjection = null
    }

    private fun stopCaptureAndSelf() {
        stopResourcesOnly()
        AudioCaptureBus.reset()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.notification_channel_desc)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    override fun onDestroy() {
        stopResourcesOnly()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AudioHrvCaptureService"
        private const val CHANNEL_ID = "pulsesync_capture_channel"
        private const val NOTIFICATION_ID = 4102
        private const val SAMPLE_RATE_HZ = 44_100
        private const val FFT_SIZE = 1024

        const val ACTION_START_CAPTURE = "com.PulseSync.action.START_AUDIO_CAPTURE"
        const val ACTION_STOP_CAPTURE = "com.PulseSync.action.STOP_AUDIO_CAPTURE"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        fun createStartIntent(context: Context, resultCode: Int, data: Intent): Intent {
            return Intent(context, AudioHrvCaptureService::class.java).apply {
                action = ACTION_START_CAPTURE
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
        }

        fun createStopIntent(context: Context): Intent {
            return Intent(context, AudioHrvCaptureService::class.java).apply {
                action = ACTION_STOP_CAPTURE
            }
        }
    }
}
