package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.local.TrackEntity
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MusicRepository
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val currentTrack: TrackEntity? = null,
    val queue: List<TrackEntity> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val activePlaylistTitle: String? = null
)

sealed interface PlayQueueResult {
    data object Success : PlayQueueResult
    data object BlockedByOfflineMode : PlayQueueResult
    data object EmptyQueue : PlayQueueResult
}

class PlaybackController(
    private val context: Context,
    private val preferencesRepository: UserPreferencesRepository? = null,
    private val persistenceScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val trackLookup = mutableMapOf<String, TrackEntity>()
    private var hasActiveSession = false
    private var pendingRestore: PendingRestore? = null
    private var pendingPlayAfterConnect = false

    private data class PendingRestore(
        val mediaItems: List<MediaItem>,
        val startIndex: Int,
        val positionMs: Long,
        val shuffleEnabled: Boolean,
        val repeatMode: Int
    )

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                hasActiveSession = true
                pendingRestore = null
            }
            _state.update { it.copy(isPlaying = isPlaying) }
            syncCurrentItemFromPlayer()
            if (isPlaying) {
                startProgressPolling()
            } else {
                stopProgressPolling()
                persistCurrentPlaybackState()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncCurrentItemFromPlayer()
            persistCurrentPlaybackState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncCurrentItemFromPlayer()
            if (playbackState == Player.STATE_READY && pendingRestore != null) {
                pendingRestore = null
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update { it.copy(repeatMode = repeatMode) }
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    if (controller.mediaItemCount > 0) {
                        hasActiveSession = true
                        pendingRestore = null
                        syncCurrentItemFromPlayer()
                        if (controller.isPlaying) {
                            startProgressPolling()
                        }
                    } else if (pendingRestore != null) {
                        applyPendingRestoreToController(controller)
                        if (pendingPlayAfterConnect) {
                            pendingPlayAfterConnect = false
                            controller.play()
                        }
                    }
                } catch (_: Exception) {
                    controllerFuture = null
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    fun disconnect() {
        persistCurrentPlaybackState()
        stopProgressPolling()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    fun restoreSavedPlaybackIfNeeded(
        tracks: List<TrackEntity>,
        prefs: UserPreferences,
        repository: MusicRepository
    ) {
        if (hasActiveSession || _state.value.currentTrack != null) return
        if (prefs.lastPlayedTrackId <= 0L || tracks.isEmpty()) return

        val trackById = tracks.associateBy { it.id }
        val candidateQueue = prefs.lastQueueTrackIds
            .mapNotNull { trackById[it] }
            .ifEmpty { listOfNotNull(trackById[prefs.lastPlayedTrackId]) }

        if (candidateQueue.isEmpty()) return

        val pairs = candidateQueue.mapNotNull { track ->
            val uri = repository.resolvePlayableUri(track, prefs.offlineModeEnabled) ?: return@mapNotNull null
            track to buildMediaItem(track, uri)
        }
        val fallbackPairs = if (pairs.isNotEmpty()) {
            pairs
        } else {
            val savedTrack = trackById[prefs.lastPlayedTrackId] ?: return
            val uri = repository.resolvePlayableUri(savedTrack, prefs.offlineModeEnabled) ?: return
            listOf(savedTrack to buildMediaItem(savedTrack, uri))
        }

        val playableTracks = fallbackPairs.map { it.first }
        val mediaItems = fallbackPairs.map { it.second }
        playableTracks.forEach { trackLookup[it.id.toString()] = it }

        val targetIndex = playableTracks.indexOfFirst { it.id == prefs.lastPlayedTrackId }
            .let { if (it >= 0) it else 0 }
        val targetTrack = playableTracks[targetIndex]
        val clampedPosition = prefs.lastPlayedPositionMs.coerceIn(0L, targetTrack.durationMs.coerceAtLeast(0L))

        val restore = PendingRestore(
            mediaItems = mediaItems,
            startIndex = targetIndex,
            positionMs = clampedPosition,
            shuffleEnabled = prefs.shuffleEnabled,
            repeatMode = prefs.repeatMode
        )
        pendingRestore = restore

        _state.update {
            it.copy(
                currentTrack = targetTrack,
                queue = playableTracks,
                currentIndex = targetIndex,
                isPlaying = false,
                positionMs = clampedPosition,
                durationMs = targetTrack.durationMs,
                shuffleEnabled = prefs.shuffleEnabled,
                repeatMode = prefs.repeatMode,
                activePlaylistTitle = prefs.lastPlaylistTitle
            )
        }

        val controller = mediaController
        if (controller != null && controller.mediaItemCount == 0) {
            applyPendingRestoreToController(controller)
        }
    }

    suspend fun playQueue(
        tracks: List<TrackEntity>,
        startIndex: Int,
        playlistTitle: String?,
        offlineModeEnabled: Boolean,
        repository: MusicRepository
    ): PlayQueueResult {
        if (tracks.isEmpty() || startIndex !in tracks.indices) return PlayQueueResult.EmptyQueue
        val targetTrack = tracks[startIndex]
        if (offlineModeEnabled && !targetTrack.isOfflineReady) {
            return PlayQueueResult.BlockedByOfflineMode
        }

        val filteredTracks = if (offlineModeEnabled) {
            tracks.filter { it.isOfflineReady }
        } else {
            tracks
        }
        if (filteredTracks.isEmpty()) return PlayQueueResult.BlockedByOfflineMode

        val mappedStartIndex = filteredTracks.indexOfFirst { it.id == targetTrack.id }.coerceAtLeast(0)
        val pairs = filteredTracks.mapNotNull { track ->
            val uri = repository.resolvePlayableUri(track, offlineModeEnabled) ?: return@mapNotNull null
            track to buildMediaItem(track, uri)
        }
        if (pairs.isEmpty()) return PlayQueueResult.BlockedByOfflineMode

        val playableTracks = pairs.map { it.first }
        val mediaItems = pairs.map { it.second }
        playableTracks.forEach { trackLookup[it.id.toString()] = it }

        val controller = ensureController() ?: return PlayQueueResult.EmptyQueue
        val clampedIndex = mappedStartIndex.coerceIn(0, mediaItems.lastIndex)

        hasActiveSession = true
        pendingRestore = null

        _state.update {
            it.copy(
                queue = playableTracks,
                currentIndex = clampedIndex,
                currentTrack = playableTracks[clampedIndex],
                activePlaylistTitle = playlistTitle,
                durationMs = playableTracks[clampedIndex].durationMs,
                positionMs = 0L
            )
        }

        controller.setMediaItems(mediaItems, clampedIndex, 0L)
        controller.prepare()
        controller.play()
        persistCurrentPlaybackState()
        return PlayQueueResult.Success
    }

    fun playNext(
        track: TrackEntity,
        offlineModeEnabled: Boolean,
        repository: MusicRepository
    ): Boolean {
        val controller = mediaController
        val currentQueue = _state.value.queue
        if (controller == null || currentQueue.isEmpty()) {
            return false
        }
        if (controller.mediaItemCount == 0 && pendingRestore != null) {
            applyPendingRestoreToController(controller)
        }
        val uri = repository.resolvePlayableUri(track, offlineModeEnabled) ?: return false
        trackLookup[track.id.toString()] = track
        val insertIndex = (controller.currentMediaItemIndex + 1).coerceIn(0, controller.mediaItemCount)
        controller.addMediaItem(insertIndex, buildMediaItem(track, uri))
        val updatedQueue = currentQueue.toMutableList().apply {
            add(insertIndex.coerceIn(0, size), track)
        }
        _state.update { it.copy(queue = updatedQueue) }
        persistCurrentPlaybackState()
        return true
    }

    fun togglePlayPause() {
        val controller = mediaController
        if (controller == null) {
            if (_state.value.currentTrack != null) {
                pendingPlayAfterConnect = true
                connect()
            }
            return
        }
        if (controller.mediaItemCount == 0 && pendingRestore != null) {
            applyPendingRestoreToController(controller)
        }
        if (controller.isPlaying) {
            controller.pause()
            persistCurrentPlaybackState()
        } else {
            if (controller.playbackState == Player.STATE_IDLE && controller.mediaItemCount > 0) {
                controller.prepare()
            }
            hasActiveSession = true
            pendingRestore = null
            controller.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController
        val clamped = positionMs.coerceAtLeast(0L)
        if (controller != null) {
            if (controller.mediaItemCount == 0 && pendingRestore != null) {
                applyPendingRestoreToController(controller)
            }
            controller.seekTo(clamped)
        }
        pendingRestore = pendingRestore?.copy(positionMs = clamped)
        _state.update { it.copy(positionMs = clamped) }
        persistCurrentPlaybackState(explicitPositionMs = clamped)
    }

    fun skipToNext() {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0 && pendingRestore != null) {
            applyPendingRestoreToController(controller)
        }
        if (controller.hasNextMediaItem()) {
            pendingRestore = null
            controller.seekToNextMediaItem()
        }
    }

    fun skipToPrevious() {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0 && pendingRestore != null) {
            applyPendingRestoreToController(controller)
        }
        if (controller.currentPosition > 3_000L) {
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            pendingRestore = null
            controller.seekToPreviousMediaItem()
        } else {
            controller.seekTo(0L)
        }
    }

    fun skipToQueueIndex(index: Int) {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0 && pendingRestore != null) {
            applyPendingRestoreToController(controller)
        }
        if (index in 0 until controller.mediaItemCount) {
            pendingRestore = null
            hasActiveSession = true
            controller.seekTo(index, 0L)
            controller.play()
        }
    }

    fun removeFromQueue(index: Int) {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0 && pendingRestore != null) {
            applyPendingRestoreToController(controller)
        }
        val queue = _state.value.queue
        if (index !in queue.indices || queue.size <= 1) return
        if (index == controller.currentMediaItemIndex) return
        controller.removeMediaItem(index)
        val updated = queue.toMutableList().apply { removeAt(index) }
        val newCurrentIdx = controller.currentMediaItemIndex.coerceIn(0, updated.lastIndex)
        _state.update {
            it.copy(
                queue = updated,
                currentIndex = newCurrentIdx,
                currentTrack = updated.getOrNull(newCurrentIdx)
            )
        }
        persistCurrentPlaybackState()
    }

    fun toggleShuffle(): Boolean {
        val controller = mediaController ?: return false
        val newValue = !controller.shuffleModeEnabled
        controller.shuffleModeEnabled = newValue
        _state.update { it.copy(shuffleEnabled = newValue) }
        return newValue
    }

    fun cycleRepeatMode(): Int {
        val controller = mediaController ?: return Player.REPEAT_MODE_OFF
        val nextMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        controller.repeatMode = nextMode
        _state.update { it.copy(repeatMode = nextMode) }
        return nextMode
    }

    fun refreshTrackMetadata(updatedTracks: List<TrackEntity>) {
        updatedTracks.forEach { trackLookup[it.id.toString()] = it }
        _state.update { state ->
            val updatedCurrent = state.currentTrack?.let { trackLookup[it.id.toString()] ?: it }
            val updatedQueue = state.queue.map { trackLookup[it.id.toString()] ?: it }
            state.copy(currentTrack = updatedCurrent, queue = updatedQueue)
        }
    }

    private fun applyPendingRestoreToController(controller: MediaController) {
        val restore = pendingRestore ?: return
        controller.setMediaItems(restore.mediaItems, restore.startIndex, restore.positionMs)
        controller.shuffleModeEnabled = restore.shuffleEnabled
        controller.repeatMode = restore.repeatMode
        controller.prepare()
    }

    private fun persistCurrentPlaybackState(explicitPositionMs: Long? = null) {
        val prefsRepo = preferencesRepository ?: return
        val currentState = _state.value
        val track = currentState.currentTrack ?: return
        val livePosition = mediaController?.takeIf { it.mediaItemCount > 0 }?.currentPosition
        val positionToSave = explicitPositionMs
            ?: livePosition?.takeIf { it > 0L || pendingRestore == null }
            ?: currentState.positionMs
        val queueIds = currentState.queue.map { it.id }.ifEmpty { listOf(track.id) }
        val playlistTitle = currentState.activePlaylistTitle

        persistenceScope.launch(NonCancellable) {
            prefsRepo.savePlaybackSnapshot(
                trackId = track.id,
                positionMs = positionToSave.coerceAtLeast(0L),
                queueTrackIds = queueIds,
                playlistTitle = playlistTitle
            )
        }
    }

    private fun ensureController(): MediaController? {
        if (mediaController != null) return mediaController
        connect()
        return mediaController
    }

    private fun syncCurrentItemFromPlayer() {
        val controller = mediaController ?: return
        val index = controller.currentMediaItemIndex
        val mediaId = controller.currentMediaItem?.mediaId
        val track = mediaId?.let { trackLookup[it] } ?: _state.value.queue.getOrNull(index)
        val duration = controller.duration.takeIf { it > 0L } ?: track?.durationMs ?: 0L
        val controllerPos = controller.currentPosition.coerceAtLeast(0L)
        val restoredPos = pendingRestore?.positionMs
        val finalPos = if (restoredPos != null && controllerPos == 0L && restoredPos > 0L) {
            restoredPos
        } else {
            controllerPos
        }

        _state.update {
            it.copy(
                currentTrack = track ?: it.currentTrack,
                currentIndex = if (index >= 0) index else it.currentIndex,
                isPlaying = controller.isPlaying,
                positionMs = finalPos,
                durationMs = duration,
                shuffleEnabled = controller.shuffleModeEnabled,
                repeatMode = controller.repeatMode
            )
        }
    }

    private fun startProgressPolling() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            var tickCount = 0
            while (isActive) {
                val controller = mediaController
                if (controller != null) {
                    val duration = controller.duration.takeIf { it > 0L }
                        ?: _state.value.currentTrack?.durationMs ?: 0L
                    _state.update {
                        it.copy(
                            positionMs = controller.currentPosition.coerceAtLeast(0L),
                            durationMs = duration,
                            isPlaying = controller.isPlaying
                        )
                    }
                    tickCount++
                    if (tickCount % 8 == 0) {
                        persistCurrentPlaybackState()
                    }
                }
                delay(250L)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun buildMediaItem(track: TrackEntity, uri: Uri): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .build()
        return MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(uri)
            .setMediaMetadata(metadata)
            .build()
    }
}
