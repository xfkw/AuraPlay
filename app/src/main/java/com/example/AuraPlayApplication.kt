package com.example

import android.app.Application
import com.example.data.MediaRepository
import com.example.data.local.AuraDatabase
import com.example.data.network.AppUpdateChecker
import com.example.data.network.CredentialVault
import com.example.data.network.NetworkRepository
import com.example.data.network.OnlineMetadataMatcher
import com.example.data.preferences.PlayerPreferences
import com.example.data.scanner.LocalMediaScanner
import com.example.playback.AudioEffectController
import com.example.playback.SleepTimerController

class AuraPlayApplication : Application() {

    lateinit var database: AuraDatabase
        private set
    lateinit var playerPreferences: PlayerPreferences
        private set
    lateinit var localMediaScanner: LocalMediaScanner
        private set
    lateinit var mediaRepository: MediaRepository
        private set
    lateinit var credentialVault: CredentialVault
        private set
    lateinit var networkRepository: NetworkRepository
        private set
    lateinit var onlineMetadataMatcher: OnlineMetadataMatcher
        private set
    lateinit var appUpdateChecker: AppUpdateChecker
        private set
    lateinit var audioEffectController: AudioEffectController
        private set
    lateinit var sleepTimerController: SleepTimerController
        private set

    override fun onCreate() {
        super.onCreate()
        database = AuraDatabase.getInstance(this)
        playerPreferences = PlayerPreferences(this)
        localMediaScanner = LocalMediaScanner(this)
        mediaRepository = MediaRepository(database.mediaDao(), localMediaScanner)
        credentialVault = CredentialVault()
        networkRepository = NetworkRepository(database.mediaDao(), credentialVault)
        onlineMetadataMatcher = OnlineMetadataMatcher(this)
        appUpdateChecker = AppUpdateChecker()
        audioEffectController = AudioEffectController(playerPreferences)
        sleepTimerController = SleepTimerController()
    }
}
