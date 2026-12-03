package com.example

import android.content.Context
import androidx.media3.common.Player
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.TrackEntity
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MusicRepository
import com.example.player.PlaybackController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaybackPersistenceTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var prefsRepo: UserPreferencesRepository
    private lateinit var repository: MusicRepository
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsRepo = UserPreferencesRepository(context)
        repository = MusicRepository(
            context = context,
            trackDao = db.trackDao(),
            artistDao = db.artistDao(),
            albumDao = db.albumDao(),
            playlistDao = db.playlistDao(),
            preferences = prefsRepo
        )
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `savePlaybackSnapshot persists track position queue and playlist title across reads`() = runTest {
        prefsRepo.savePlaybackSnapshot(
            trackId = 42L,
            positionMs = 94_500L,
            queueTrackIds = listOf(10L, 42L, 77L),
            playlistTitle = "Sesión Nocturna"
        )

        val saved = prefsRepo.preferencesFlow.first()
        assertEquals(42L, saved.lastPlayedTrackId)
        assertEquals(94_500L, saved.lastPlayedPositionMs)
        assertEquals(listOf(10L, 42L, 77L), saved.lastQueueTrackIds)
        assertEquals("Sesión Nocturna", saved.lastPlaylistTitle)
    }

    @Test
    fun `restoreSavedPlaybackIfNeeded restores paused track exact position and queue`() = runTest {
        val tracks = listOf(
            TrackEntity(
                id = 1L,
                title = "Lluvia en Tokio",
                artist = "Kaito Watanabe",
                album = "Noches de Neón",
                genre = "Lo-Fi",
                durationMs = 180_000L,
                coverKey = "midnight",
                rawResName = "track_lluvia_en_tokio",
                isOfflineReady = true
            ),
            TrackEntity(
                id = 2L,
                title = "Brisa Acústica",
                artist = "Clara Mendoza",
                album = "Maderas del Sur",
                genre = "Folk",
                durationMs = 210_000L,
                coverKey = "acoustic",
                rawResName = "track_brisa_acustica",
                isOfflineReady = true
            )
        )

        val savedPrefs = UserPreferences(
            offlineModeEnabled = false,
            darkThemeEnabled = true,
            lastPlayedTrackId = 2L,
            lastPlayedPositionMs = 123_456L,
            lastQueueTrackIds = listOf(1L, 2L),
            lastPlaylistTitle = "Enfoque Acústico",
            shuffleEnabled = true,
            repeatMode = Player.REPEAT_MODE_ALL
        )

        val controller = PlaybackController(context, prefsRepo)
        controller.restoreSavedPlaybackIfNeeded(tracks, savedPrefs, repository)

        val restored = controller.state.value
        assertEquals(2L, restored.currentTrack?.id)
        assertEquals("Brisa Acústica", restored.currentTrack?.title)
        assertEquals(123_456L, restored.positionMs)
        assertEquals(210_000L, restored.durationMs)
        assertEquals(listOf(1L, 2L), restored.queue.map { it.id })
        assertEquals(1, restored.currentIndex)
        assertEquals("Enfoque Acústico", restored.activePlaylistTitle)
        assertEquals(true, restored.shuffleEnabled)
        assertEquals(Player.REPEAT_MODE_ALL, restored.repeatMode)
        assertFalse(restored.isPlaying)
    }

    @Test
    fun `restoreSavedPlaybackIfNeeded clamps oversized position and ignores missing tracks`() = runTest {
        val tracks = listOf(
            TrackEntity(
                id = 5L,
                title = "Ecos del Alba",
                artist = "Lucía Valdés",
                album = "Horizontes",
                genre = "Ambient",
                durationMs = 60_000L,
                coverKey = "studio",
                rawResName = "track_ecos_del_alba",
                isOfflineReady = true
            )
        )

        val controllerA = PlaybackController(context, prefsRepo)
        controllerA.restoreSavedPlaybackIfNeeded(
            tracks = tracks,
            prefs = UserPreferences(lastPlayedTrackId = 5L, lastPlayedPositionMs = 999_999L),
            repository = repository
        )
        assertEquals(60_000L, controllerA.state.value.positionMs)

        val controllerB = PlaybackController(context, prefsRepo)
        controllerB.restoreSavedPlaybackIfNeeded(
            tracks = tracks,
            prefs = UserPreferences(lastPlayedTrackId = 999L, lastPlayedPositionMs = 10_000L),
            repository = repository
        )
        assertNull(controllerB.state.value.currentTrack)
    }
}
