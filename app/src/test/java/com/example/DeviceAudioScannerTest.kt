package com.example

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MusicRepository
import com.example.player.PlaybackUiState
import com.example.ui.screens.OfflineScreen
import com.example.ui.theme.SonoraTheme
import com.example.ui.viewmodel.SonoraUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DeviceAudioScannerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: MusicRepository
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MusicRepository(
            context = context,
            trackDao = db.trackDao(),
            artistDao = db.artistDao(),
            albumDao = db.albumDao(),
            playlistDao = db.playlistDao(),
            preferences = UserPreferencesRepository(context)
        )
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `scanDeviceAudio imports only audio files longer than 2m40s and deduplicates rescans`() = runTest {
        val fakeProvider = FakeAudioMediaProvider()
        ShadowContentResolver.registerProviderInternal(MediaStore.AUTHORITY, fakeProvider)

        val firstScan = repository.scanDeviceAudio()
        assertEquals(2, firstScan.addedCount)
        assertEquals(0, firstScan.skippedExistingCount)
        assertEquals(2, firstScan.totalMatchedCount)

        val storedTracks = db.trackDao().observeAllTracks().first()
        assertEquals(2, storedTracks.size)
        assertTrue(storedTracks.all { it.durationMs > MusicRepository.MIN_SCAN_DURATION_MS })
        assertTrue(storedTracks.all { it.isImported && it.isOfflineReady })

        val titles = storedTracks.map { it.title }.toSet()
        assertEquals(setOf("Sinfonía Larga", "Podcast Nocturno"), titles)

        // Ensure scanned tracks resolve even when Offline Mode is enabled
        val playable = repository.resolvePlayableUri(storedTracks.first(), offlineModeEnabled = true)
        assertNotNull(playable)

        // Second scan must not duplicate already imported tracks
        val secondScan = repository.scanDeviceAudio()
        assertEquals(0, secondScan.addedCount)
        assertEquals(2, secondScan.skippedExistingCount)
        assertEquals(2, db.trackDao().getTrackCount())
    }

    @Test
    fun `offline screen scan button triggers scan callback`() {
        var scanClicked = 0
        composeTestRule.setContent {
            SonoraTheme(darkTheme = true) {
                OfflineScreen(
                    uiState = SonoraUiState(isLoading = false),
                    playbackState = PlaybackUiState(),
                    downloadProgress = emptyMap(),
                    bottomPadding = PaddingValues(0.dp),
                    onToggleOfflineMode = {},
                    onDownloadAllCatalog = {},
                    onScanDeviceAudio = { scanClicked++ },
                    onImportAudioUris = {},
                    onPlayTrack = { _, _ -> },
                    onToggleFavorite = {},
                    onDownloadOffline = {},
                    onRemoveOffline = {},
                    onAddToPlaylist = {},
                    onPlayNext = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("scan_phone_audio_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        assertEquals(1, scanClicked)
    }

    private class FakeAudioMediaProvider : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor {
            val cols = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.SIZE,
                MediaStore.Audio.Media.TRACK,
                MediaStore.Audio.Media.YEAR,
                MediaStore.Audio.Media.DISPLAY_NAME
            )
            val cursor = MatrixCursor(cols)
            // Short clip (45s) -> excluded
            cursor.addRow(arrayOf<Any>(1L, "Nota Corta", "Voz", "Notas", 45_000L, 120_000L, 1, 2025, "nota.mp3"))
            // Exact boundary 2:40 (160,000 ms) -> excluded since strictly > 2:40
            cursor.addRow(arrayOf<Any>(2L, "Exacto 2m40", "Artista", "Álbum", 160_000L, 500_000L, 1, 2025, "exacto.mp3"))
            // > 2:40 (161,000 ms) -> included
            cursor.addRow(arrayOf<Any>(3L, "Sinfonía Larga", "Orquesta Sur", "Conciertos", 161_000L, 4_200_000L, 1, 2024, "sinfonia.mp3"))
            // > 2:40 (245,000 ms) -> included with <unknown> metadata fallback
            cursor.addRow(arrayOf<Any>(4L, "<unknown>", "<unknown>", "<unknown>", 245_000L, 6_400_000L, 2, 2025, "Podcast Nocturno.mp3"))
            return cursor
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }
}
