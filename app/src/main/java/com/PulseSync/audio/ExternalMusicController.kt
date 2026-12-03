package com.PulseSync.audio

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent

data class ExternalMusicApp(
    val label: String,
    val packageName: String
)

class ExternalMusicController(private val context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)

    val supportedQuickApps: List<ExternalMusicApp> = listOf(
        ExternalMusicApp("Pandora", "com.pandora.android"),
        ExternalMusicApp("YouTube", "com.google.android.youtube"),
        ExternalMusicApp("YT Music", "com.google.android.apps.youtube.music"),
        ExternalMusicApp("Spotify", "com.spotify.music")
    )

    fun isAppInstalled(packageName: String): Boolean {
        return appContext.packageManager.getLaunchIntentForPackage(packageName) != null
    }

    fun launchApp(packageName: String): Boolean {
        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(packageName)
            ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(launchIntent)
        return true
    }

    fun launchDefaultMusicApp(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_MUSIC)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            appContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun dispatchPlayPause() = sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)

    fun dispatchNext() = sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)

    fun dispatchPrevious() = sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    private fun sendMediaKey(keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0)
        val up = KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0)
        audioManager?.dispatchMediaKeyEvent(down)
        audioManager?.dispatchMediaKeyEvent(up)
    }
}
