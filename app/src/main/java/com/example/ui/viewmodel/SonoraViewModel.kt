package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AlbumSummary
import com.example.data.local.ArtistSummary
import com.example.data.local.PlaylistSummary
import com.example.data.local.PlaylistTrackItem
import com.example.data.local.TrackEntity
import com.example.data.preferences.UserPreferences
import com.example.data.repository.MusicRepository
import com.example.player.PlayQueueResult
import com.example.player.PlaybackController
import com.example.player.PlaybackUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SonoraUiState(
    val isLoading: Boolean = true,
    val tracks: List<TrackEntity> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val artists: List<ArtistSummary> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val totalOfflineBytes: Long = 0L,
    val offlineTrackCount: Int = 0,
    val isScanningDevice: Boolean = false
)

data class PlaylistDetailUiState(
    val summary: PlaylistSummary? = null,
    val tracks: List<PlaylistTrackItem> = emptyList()
)

data class AlbumDetailUiState(
    val summary: AlbumSummary? = null,
    val tracks: List<TrackEntity> = emptyList()
)

data class ArtistDetailUiState(
    val summary: ArtistSummary? = null,
    val albums: List<AlbumSummary> = emptyList(),
    val tracks: List<TrackEntity> = emptyList()
)

class SonoraViewModel(
    private val repository: MusicRepository,
    val playbackController: PlaybackController
) : ViewModel() {

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _isScanningDevice = MutableStateFlow(false)

    val playbackState: StateFlow<PlaybackUiState> = playbackController.state
    val downloadProgress: StateFlow<Map<Long, Float>> = repository.downloadProgress

    private val libraryStateFlow = combine(
        repository.allTracks.onEach { playbackController.refreshTrackMetadata(it) },
        repository.albums,
        repository.artists,
        repository.playlists,
        repository.userPreferences
    ) { tracks, albums, artists, playlists, prefs ->
        val offlineTracks = tracks.filter { it.isOfflineReady }
        SonoraUiState(
            isLoading = false,
            tracks = tracks,
            albums = albums,
            artists = artists,
            playlists = playlists,
            preferences = prefs,
            totalOfflineBytes = offlineTracks.sumOf { it.fileSizeBytes },
            offlineTrackCount = offlineTracks.size
        )
    }

    val uiState: StateFlow<SonoraUiState> = combine(
        libraryStateFlow,
        _isScanningDevice
    ) { state, isScanning ->
        state.copy(isScanningDevice = isScanning)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SonoraUiState()
    )

    init {
        viewModelScope.launch {
            val (tracks, prefs) = combine(
                repository.allTracks,
                repository.userPreferences
            ) { tracks, prefs -> tracks to prefs }
                .first { (tracks, _) -> tracks.isNotEmpty() }

            if (prefs.lastPlayedTrackId > 0L) {
                playbackController.restoreSavedPlaybackIfNeeded(tracks, prefs, repository)
            }
        }
    }

    fun observePlaylistDetail(playlistId: Long): Flow<PlaylistDetailUiState> {
        return combine(
            repository.observePlaylist(playlistId),
            repository.observePlaylistTracks(playlistId)
        ) { summary, items ->
            PlaylistDetailUiState(summary = summary, tracks = items)
        }
    }

    fun observeAlbumDetail(albumId: Long): Flow<AlbumDetailUiState> {
        return combine(
            repository.observeAlbum(albumId),
            repository.observeTracksByAlbum(albumId)
        ) { summary, tracks ->
            AlbumDetailUiState(summary = summary, tracks = tracks)
        }
    }

    fun observeArtistDetail(artistId: Long): Flow<ArtistDetailUiState> {
        return combine(
            repository.observeArtist(artistId),
            repository.observeAlbumsByArtist(artistId),
            repository.observeTracksByArtist(artistId)
        ) { summary, albums, tracks ->
            ArtistDetailUiState(summary = summary, albums = albums, tracks = tracks)
        }
    }

    fun playTrack(
        track: TrackEntity,
        queue: List<TrackEntity>,
        playlistTitle: String? = null
    ) {
        viewModelScope.launch {
            val offlineMode = uiState.value.preferences.offlineModeEnabled
            val index = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            when (
                playbackController.playQueue(
                    tracks = queue,
                    startIndex = index,
                    playlistTitle = playlistTitle,
                    offlineModeEnabled = offlineMode,
                    repository = repository
                )
            ) {
                PlayQueueResult.Success -> repository.setLastPlayedTrackId(track.id)
                PlayQueueResult.BlockedByOfflineMode -> {
                    _snackbarMessages.tryEmit("Canción no disponible offline. Descárgala o desactiva el Modo Offline.")
                }
                PlayQueueResult.EmptyQueue -> {
                    _snackbarMessages.tryEmit("No hay pistas disponibles para reproducir.")
                }
            }
        }
    }

    fun playPlaylist(playlistId: Long, shuffle: Boolean = false) {
        viewModelScope.launch {
            val items = repository.observePlaylistTracks(playlistId).first()
            val summary = repository.observePlaylist(playlistId).first()
            val tracks = items.map { it.track }
            if (tracks.isEmpty()) {
                _snackbarMessages.tryEmit("Esta lista aún no tiene canciones.")
                return@launch
            }
            val offlineMode = uiState.value.preferences.offlineModeEnabled
            val playable = if (offlineMode) tracks.filter { it.isOfflineReady } else tracks
            if (playable.isEmpty()) {
                _snackbarMessages.tryEmit("Descarga esta lista para reproducirla en Modo Offline.")
                return@launch
            }
            val finalQueue = if (shuffle) playable.shuffled() else playable
            playbackController.playQueue(
                tracks = finalQueue,
                startIndex = 0,
                playlistTitle = summary?.playlist?.name,
                offlineModeEnabled = offlineMode,
                repository = repository
            )
        }
    }

    fun playAlbum(albumId: Long, shuffle: Boolean = false) {
        viewModelScope.launch {
            val summary = repository.observeAlbum(albumId).first()
            val tracks = repository.observeTracksByAlbum(albumId).first()
            if (tracks.isEmpty()) {
                _snackbarMessages.tryEmit("Este álbum no tiene canciones.")
                return@launch
            }
            val offlineMode = uiState.value.preferences.offlineModeEnabled
            val playable = if (offlineMode) tracks.filter { it.isOfflineReady } else tracks
            if (playable.isEmpty()) {
                _snackbarMessages.tryEmit("Descarga este álbum para reproducirlo en Modo Offline.")
                return@launch
            }
            val finalQueue = if (shuffle) playable.shuffled() else playable
            playbackController.playQueue(
                tracks = finalQueue,
                startIndex = 0,
                playlistTitle = summary?.album?.title,
                offlineModeEnabled = offlineMode,
                repository = repository
            )
        }
    }

    fun downloadAlbumOffline(albumId: Long) {
        viewModelScope.launch {
            val count = repository.downloadAlbumOffline(albumId)
            val msg = if (count > 0) {
                "Álbum guardado offline ($count pistas descargadas)"
            } else {
                "Todo el álbum ya está disponible sin conexión"
            }
            _snackbarMessages.tryEmit(msg)
        }
    }

    fun playNext(track: TrackEntity) {
        val offlineMode = uiState.value.preferences.offlineModeEnabled
        if (playbackState.value.currentTrack == null) {
            playTrack(track, listOf(track))
            return
        }
        val added = playbackController.playNext(track, offlineMode, repository)
        if (added) {
            _snackbarMessages.tryEmit("Se reproducirá a continuación: ${track.title}")
        } else {
            _snackbarMessages.tryEmit("No se pudo añadir a la cola en Modo Offline.")
        }
    }

    fun toggleFavorite(trackId: Long) {
        viewModelScope.launch { repository.toggleFavorite(trackId) }
    }

    fun downloadTrackOffline(trackId: Long) {
        viewModelScope.launch {
            val ok = repository.downloadTrackOffline(trackId)
            _snackbarMessages.tryEmit(
                if (ok) "Guardada para escuchar sin conexión" else "No se pudo guardar offline"
            )
        }
    }

    fun removeOfflineCopy(trackId: Long) {
        viewModelScope.launch {
            repository.removeOfflineCopy(trackId)
            _snackbarMessages.tryEmit("Copia offline eliminada")
        }
    }

    fun togglePlaylistOffline(playlistId: Long, downloadAll: Boolean) {
        viewModelScope.launch {
            if (downloadAll) {
                val count = repository.downloadPlaylistOffline(playlistId)
                val msg = if (count > 0) {
                    "Lista lista sin conexión ($count pistas descargadas)"
                } else {
                    "Toda la lista ya está disponible sin conexión"
                }
                _snackbarMessages.tryEmit(msg)
            } else {
                repository.unpinPlaylistOffline(playlistId)
                _snackbarMessages.tryEmit("Lista desanclada de sincronización offline")
            }
        }
    }

    fun downloadAllCatalogOffline() {
        viewModelScope.launch {
            val pending = uiState.value.tracks.filter { !it.isOfflineReady }
            if (pending.isEmpty()) {
                _snackbarMessages.tryEmit("Todas las canciones ya están offline")
                return@launch
            }
            var count = 0
            pending.forEach { if (repository.downloadTrackOffline(it.id)) count++ }
            _snackbarMessages.tryEmit("$count canciones guardadas para modo offline")
        }
    }

    fun importAudioUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val count = repository.importAudioFiles(uris)
            _snackbarMessages.tryEmit(
                if (count > 0) {
                    "$count archivo(s) importado(s) a tu biblioteca offline"
                } else {
                    "No se pudieron importar los archivos seleccionados"
                }
            )
        }
    }

    fun scanDeviceAudio() {
        if (_isScanningDevice.value) return
        viewModelScope.launch {
            _isScanningDevice.value = true
            try {
                val result = repository.scanDeviceAudio(MusicRepository.MIN_SCAN_DURATION_MS)
                val message = when {
                    result.addedCount > 0 && result.skippedExistingCount > 0 ->
                        "Se agregaron ${result.addedCount} audio(s) mayores a 2:40 min (${result.skippedExistingCount} ya existentes)"
                    result.addedCount > 0 ->
                        "Se agregaron ${result.addedCount} audio(s) mayores a 2:40 min a tu biblioteca"
                    result.skippedExistingCount > 0 ->
                        "Todos los audios mayores a 2:40 min (${result.skippedExistingCount}) ya están en tu biblioteca"
                    else ->
                        "No se encontraron audios mayores a 2:40 minutos en el teléfono"
                }
                _snackbarMessages.tryEmit(message)
            } catch (_: SecurityException) {
                _snackbarMessages.tryEmit("Activa el permiso de audio para escanear las pistas del teléfono.")
            } catch (_: Exception) {
                _snackbarMessages.tryEmit("No se pudo completar el escaneo de audios del teléfono.")
            } finally {
                _isScanningDevice.value = false
            }
        }
    }

    fun showMessage(message: String) {
        _snackbarMessages.tryEmit(message)
    }

    fun createPlaylist(name: String, description: String, coverKey: String, onCreated: (Long) -> Unit = {}) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repository.createPlaylist(name, description, coverKey)
            _snackbarMessages.tryEmit("Lista \"$name\" creada")
            onCreated(id)
        }
    }

    fun updatePlaylist(playlistId: Long, name: String, description: String, coverKey: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.updatePlaylist(playlistId, name, description, coverKey)
            _snackbarMessages.tryEmit("Lista actualizada")
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _snackbarMessages.tryEmit("Lista eliminada")
        }
    }

    fun addTracksToPlaylist(playlistId: Long, trackIds: List<Long>) {
        if (trackIds.isEmpty()) return
        viewModelScope.launch {
            repository.addTracksToPlaylist(playlistId, trackIds)
            _snackbarMessages.tryEmit("${trackIds.size} canción(es) añadida(s) a la lista")
        }
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: Long, playlistName: String) {
        viewModelScope.launch {
            repository.addTracksToPlaylist(playlistId, listOf(trackId))
            _snackbarMessages.tryEmit("Añadida a \"$playlistName\"")
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    fun moveTrackInPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            repository.moveTrackInPlaylist(playlistId, fromIndex, toIndex)
        }
    }

    fun setOfflineMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.setOfflineMode(enabled)
            _snackbarMessages.tryEmit(
                if (enabled) "Modo Offline activado: solo pistas descargadas"
                else "Modo Estudio activado: biblioteca completa"
            )
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { repository.setDarkTheme(enabled) }
    }

    fun toggleShuffle() {
        val enabled = playbackController.toggleShuffle()
        viewModelScope.launch { repository.setShuffleEnabled(enabled) }
    }

    fun cycleRepeatMode() {
        val mode = playbackController.cycleRepeatMode()
        viewModelScope.launch { repository.setRepeatMode(mode) }
    }

    class Factory(
        private val repository: MusicRepository,
        private val playbackController: PlaybackController
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SonoraViewModel(repository, playbackController) as T
        }
    }
}
