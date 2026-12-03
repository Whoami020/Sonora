package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MusicRepository
import com.example.player.PlaybackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SonoraApplication : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val preferencesRepository: UserPreferencesRepository by lazy { UserPreferencesRepository(this) }
    val musicRepository: MusicRepository by lazy {
        MusicRepository(
            context = this,
            trackDao = database.trackDao(),
            artistDao = database.artistDao(),
            albumDao = database.albumDao(),
            playlistDao = database.playlistDao(),
            preferences = preferencesRepository
        )
    }
    val playbackController: PlaybackController by lazy {
        PlaybackController(
            context = this,
            preferencesRepository = preferencesRepository,
            persistenceScope = applicationScope
        )
    }

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch {
            musicRepository.ensureInitialCatalogSeeded()
        }
    }
}
