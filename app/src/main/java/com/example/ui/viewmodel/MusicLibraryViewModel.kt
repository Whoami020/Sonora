package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AlbumSummary
import com.example.data.local.ArtistSummary
import com.example.data.local.TrackEntity
import com.example.data.repository.MusicRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class MusicLibraryUiState(
    val isLoading: Boolean = true,
    val tracks: List<TrackEntity> = emptyList(),
    val artists: List<ArtistSummary> = emptyList(),
    val albums: List<AlbumSummary> = emptyList()
)

class MusicLibraryViewModel(
    private val repository: MusicRepository
) : ViewModel() {

    val tracks: StateFlow<List<TrackEntity>> = repository.allTracks
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val artists: StateFlow<List<ArtistSummary>> = repository.artists
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val albums: StateFlow<List<AlbumSummary>> = repository.albums
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val uiState: StateFlow<MusicLibraryUiState> = combine(
        repository.allTracks,
        repository.artists,
        repository.albums
    ) { trackList, artistList, albumList ->
        MusicLibraryUiState(
            isLoading = false,
            tracks = trackList,
            artists = artistList,
            albums = albumList
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MusicLibraryUiState()
    )

    fun observeAlbumDetail(albumId: Long): Flow<AlbumDetailUiState> {
        return combine(
            repository.observeAlbum(albumId),
            repository.observeTracksByAlbum(albumId)
        ) { summary, albumTracks ->
            AlbumDetailUiState(summary = summary, tracks = albumTracks)
        }
    }

    fun observeArtistDetail(artistId: Long): Flow<ArtistDetailUiState> {
        return combine(
            repository.observeArtist(artistId),
            repository.observeAlbumsByArtist(artistId),
            repository.observeTracksByArtist(artistId)
        ) { summary, artistAlbums, artistTracks ->
            ArtistDetailUiState(summary = summary, albums = artistAlbums, tracks = artistTracks)
        }
    }

    class Factory(
        private val repository: MusicRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MusicLibraryViewModel(repository) as T
        }
    }
}
