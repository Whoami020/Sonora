package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "sonora_prefs")

data class UserPreferences(
    val offlineModeEnabled: Boolean = false,
    val darkThemeEnabled: Boolean = true,
    val lastPlayedTrackId: Long = -1L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val OFFLINE_MODE = booleanPreferencesKey("offline_mode_enabled")
        val DARK_THEME = booleanPreferencesKey("dark_theme_enabled")
        val LAST_TRACK_ID = longPreferencesKey("last_played_track_id")
        val SHUFFLE = booleanPreferencesKey("shuffle_enabled")
        val REPEAT_MODE = intPreferencesKey("repeat_mode")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            offlineModeEnabled = prefs[Keys.OFFLINE_MODE] ?: false,
            darkThemeEnabled = prefs[Keys.DARK_THEME] ?: true,
            lastPlayedTrackId = prefs[Keys.LAST_TRACK_ID] ?: -1L,
            shuffleEnabled = prefs[Keys.SHUFFLE] ?: false,
            repeatMode = prefs[Keys.REPEAT_MODE] ?: 0
        )
    }

    suspend fun setOfflineMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.OFFLINE_MODE] = enabled }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setLastPlayedTrackId(trackId: Long) {
        context.dataStore.edit { it[Keys.LAST_TRACK_ID] = trackId }
    }

    suspend fun setShuffleEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHUFFLE] = enabled }
    }

    suspend fun setRepeatMode(mode: Int) {
        context.dataStore.edit { it[Keys.REPEAT_MODE] = mode }
    }
}
