package com.PulseSync

import android.app.Application
import com.PulseSync.audio.ExternalMusicController
import com.PulseSync.ble.BleHeartRateManager
import com.PulseSync.ble.RealTimeHrvEngine
import com.PulseSync.data.PulseSyncDatabase
import com.PulseSync.data.SessionRepository

class PulseSyncApplication : Application() {
    val database: PulseSyncDatabase by lazy { PulseSyncDatabase.getInstance(this) }
    val sessionRepository: SessionRepository by lazy {
        SessionRepository(database.sessionDao(), this)
    }
    val bleHeartRateManager: BleHeartRateManager by lazy { BleHeartRateManager(this) }
    val hrvEngine: RealTimeHrvEngine by lazy { RealTimeHrvEngine() }
    val externalMusicController: ExternalMusicController by lazy { ExternalMusicController(this) }
}
