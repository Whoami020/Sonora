package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AlbumDao
import com.example.data.local.AppDatabase
import com.example.data.local.ArtistDao
import com.example.data.local.PlaylistDao
import com.example.data.local.PlaylistEntity
import com.example.data.local.TrackDao
import com.example.data.local.TrackEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MusicRepository
import com.example.ui.viewmodel.MusicLibraryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SonoraDatabaseTest {
    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var trackDao: TrackDao
    private lateinit var artistDao: ArtistDao
    private lateinit var albumDao: AlbumDao
    private lateinit var playlistDao: PlaylistDao
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        trackDao = db.trackDao()
        artistDao = db.artistDao()
        albumDao = db.albumDao()
        playlistDao = db.playlistDao()
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `AppDatabase DAOs handle insert search retrieval and delete across tracks albums artists and playlists`() = runTest {
        val artistId = artistDao.getOrCreateArtist(
            name = "Clara Mendoza",
            genre = "Folk Acústico",
            coverKey = "acoustic",
            bio = "Compositora acústica"
        )
        val sameArtistId = artistDao.getOrCreateArtist(
            name = "clara mendoza",
            genre = "Folk",
            coverKey = "acoustic"
        )
        assertEquals(artistId, sameArtistId)

        val albumId = albumDao.getOrCreateAlbum(
            title = "Maderas del Sur",
            artistId = artistId,
            releaseYear = 2025,
            genre = "Folk Acústico",
            coverKey = "acoustic"
        )

        val t1 = trackDao.insertTrack(
            TrackEntity(
                title = "Brisa Acústica",
                artist = "Clara Mendoza",
                album = "Maderas del Sur",
                genre = "Folk Acústico",
                durationMs = 30_000L,
                coverKey = "acoustic",
                artistId = artistId,
                albumId = albumId,
                trackNumber = 1,
                isOfflineReady = true,
                fileSizeBytes = 320_000L
            )
        )
        val t2 = trackDao.insertTrack(
            TrackEntity(
                title = "Sendero Dorado",
                artist = "Clara Mendoza",
                album = "Maderas del Sur",
                genre = "Folk Acústico",
                durationMs = 45_000L,
                coverKey = "acoustic",
                artistId = artistId,
                albumId = albumId,
                trackNumber = 2,
                isOfflineReady = false,
                fileSizeBytes = 410_000L
            )
        )

        assertEquals(1, trackDao.searchTracks("Brisa").first().size)
        assertEquals(1, albumDao.searchAlbums("Maderas").first().size)
        assertEquals(1, artistDao.searchArtists("Clara").first().size)

        val artistSummary = artistDao.observeArtistSummary(artistId).first()!!
        assertEquals(1, artistSummary.albumCount)
        assertEquals(2, artistSummary.trackCount)
        assertEquals(1, artistSummary.offlineTrackCount)

        val albumSummary = albumDao.observeAlbumSummary(albumId).first()!!
        assertEquals("Clara Mendoza", albumSummary.artistName)
        assertEquals(2, albumSummary.trackCount)
        assertEquals(75_000L, albumSummary.totalDurationMs)

        val albumTracks = trackDao.observeTracksByAlbum(albumId).first()
        assertEquals(listOf("Brisa Acústica", "Sendero Dorado"), albumTracks.map { it.title })

        val albumWithTracks = albumDao.observeAlbumWithTracks(albumId).first()!!
        assertEquals("Clara Mendoza", albumWithTracks.artist?.name)
        assertEquals(2, albumWithTracks.tracks.size)

        val artistWithDiscography = artistDao.observeArtistWithDiscography(artistId).first()!!
        assertEquals(1, artistWithDiscography.albums.size)
        assertEquals(2, artistWithDiscography.tracks.size)

        val trackWithDetails = trackDao.observeTrackWithDetails(t1).first()!!
        assertEquals("Clara Mendoza", trackWithDetails.artistEntity?.name)
        assertEquals("Maderas del Sur", trackWithDetails.albumEntity?.title)

        val playlistId = playlistDao.insertPlaylist(
            PlaylistEntity(
                name = "Mi Lista",
                description = "Prueba",
                coverKey = "acoustic"
            )
        )

        playlistDao.addTracksToPlaylist(playlistId, listOf(t1, t2))
        var tracks = playlistDao.observeTracksForPlaylist(playlistId).first()
        assertEquals(listOf("Brisa Acústica", "Sendero Dorado"), tracks.map { it.track.title })

        playlistDao.moveTrackInPlaylist(playlistId, fromIndex = 1, toIndex = 0)
        tracks = playlistDao.observeTracksForPlaylist(playlistId).first()
        assertEquals(listOf("Sendero Dorado", "Brisa Acústica"), tracks.map { it.track.title })

        trackDao.updateOfflineState(t2, isReady = true, localPath = "/tmp/t2.ogg", sizeBytes = 410_000L)
        val updatedAlbum = albumDao.observeAlbumSummary(albumId).first()!!
        assertEquals(2, updatedAlbum.offlineTrackCount)

        playlistDao.removeTrackAndReindex(playlistId, t2)
        tracks = playlistDao.observeTracksForPlaylist(playlistId).first()
        assertEquals(1, tracks.size)
        assertEquals(0, tracks.first().position)
        assertFalse(tracks.first().track.isFavorite)

        trackDao.toggleFavorite(t1)
        assertTrue(trackDao.getTrackById(t1)!!.isFavorite)
        assertEquals(1, trackDao.observeFavoriteTracks().first().size)

        trackDao.deleteTrackById(t2)
        assertNull(trackDao.getTrackById(t2))
        assertEquals(1, trackDao.getTrackCount())
    }

    @Test
    fun `MusicLibraryViewModel exposes tracks and artists StateFlows from MusicRepository`() = runTest {
        val repository = MusicRepository(
            context = context,
            trackDao = trackDao,
            artistDao = artistDao,
            albumDao = albumDao,
            playlistDao = playlistDao,
            preferences = UserPreferencesRepository(context)
        )
        val viewModel = MusicLibraryViewModel(repository)

        val collectTracks = launch { viewModel.tracks.collect {} }
        val collectArtists = launch { viewModel.artists.collect {} }

        val artistId = artistDao.getOrCreateArtist("Kaito Watanabe", "Lo-Fi", "midnight")
        val albumId = albumDao.getOrCreateAlbum("Noches de Neón", artistId, 2024, "Lo-Fi", "midnight")
        trackDao.insertTrack(
            TrackEntity(
                title = "Lluvia en Tokio",
                artist = "Kaito Watanabe",
                album = "Noches de Neón",
                genre = "Lo-Fi",
                durationMs = 32_000L,
                coverKey = "midnight",
                artistId = artistId,
                albumId = albumId,
                isOfflineReady = true
            )
        )

        val emittedTracks = viewModel.tracks.first { it.isNotEmpty() }
        val emittedArtists = viewModel.artists.first { it.isNotEmpty() }
        assertEquals("Lluvia en Tokio", emittedTracks.first().title)
        assertEquals("Kaito Watanabe", emittedArtists.first().artist.name)

        collectTracks.cancel()
        collectArtists.cancel()
    }
}
