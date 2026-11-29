package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.TrackEntity
import com.example.player.PlaybackUiState
import com.example.ui.components.CoverArtwork
import com.example.ui.components.PickTracksForPlaylistSheet
import com.example.ui.components.PlaylistEditorSheet
import com.example.ui.components.TrackRow
import com.example.ui.util.formatDuration
import com.example.ui.viewmodel.PlaylistDetailUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    detailState: PlaylistDetailUiState,
    allLibraryTracks: List<TrackEntity>,
    playbackState: PlaybackUiState,
    offlineModeEnabled: Boolean,
    downloadProgress: Map<Long, Float>,
    bottomPadding: PaddingValues,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>, String) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onDownloadTrackOffline: (Long) -> Unit,
    onRemoveTrackOffline: (Long) -> Unit,
    onAddToAnotherPlaylist: (TrackEntity) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onTogglePlaylistOffline: (Boolean) -> Unit,
    onUpdatePlaylist: (name: String, description: String, coverKey: String) -> Unit,
    onDeletePlaylist: () -> Unit,
    onAddTracksToPlaylist: (List<Long>) -> Unit,
    onRemoveTrackFromPlaylist: (Long) -> Unit,
    onMoveTrack: (fromIndex: Int, toIndex: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val summary = detailState.summary
    var isOrganizing by remember { mutableStateOf(false) }
    var showEditSheet by remember { mutableStateOf(false) }
    var showAddTracksSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = summary?.playlist?.name ?: "Lista",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("playlist_detail_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    if (summary != null) {
                        IconButton(
                            onClick = { showEditSheet = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("edit_playlist_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.edit_playlist)
                            )
                        }
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("delete_playlist_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.delete_playlist),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        if (summary == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Lista no encontrada")
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = onBack) { Text("Volver") }
            }
            return@Scaffold
        }

        val orderedTracks = remember(detailState.tracks) { detailState.tracks.map { it.track } }
        val allOffline = summary.trackCount > 0 && summary.offlineTrackCount == summary.trackCount

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = bottomPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Playlist Header Card
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CoverArtwork(
                                coverKey = summary.playlist.coverKey,
                                contentDescription = summary.playlist.name,
                                modifier = Modifier.size(104.dp),
                                cornerRadius = 18.dp
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = summary.playlist.name,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (summary.playlist.description.isNotBlank()) {
                                    Text(
                                        text = summary.playlist.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${summary.trackCount} canciones • ${formatDuration(summary.totalDurationMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onPlayAll,
                                enabled = orderedTracks.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("playlist_play_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.play_all))
                            }

                            FilledTonalButton(
                                onClick = onShufflePlay,
                                enabled = orderedTracks.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("playlist_shuffle_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.shuffle_play))
                            }
                        }
                    }
                }
            }

            // Offline Sync Card for Playlist
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (allOffline) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (allOffline) {
                                Icons.Rounded.DownloadDone
                            } else {
                                Icons.Rounded.DownloadForOffline
                            },
                            contentDescription = null,
                            tint = if (allOffline) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Disponible sin conexión",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${summary.offlineTrackCount} de ${summary.trackCount} descargadas en el dispositivo",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = summary.playlist.isOfflinePinned || allOffline,
                            onCheckedChange = { checked ->
                                onTogglePlaylistOffline(checked)
                            },
                            modifier = Modifier.testTag("playlist_offline_switch")
                        )
                    }
                }
            }

            // Organize & Add Controls
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = isOrganizing,
                        onClick = { isOrganizing = !isOrganizing },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isOrganizing) Icons.Rounded.Check else Icons.Rounded.SwapVert,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = {
                            Text(
                                if (isOrganizing) stringResource(R.string.done_organizing)
                                else stringResource(R.string.organize_tracks)
                            )
                        },
                        enabled = orderedTracks.isNotEmpty(),
                        modifier = Modifier.testTag("playlist_organize_toggle")
                    )

                    FilledTonalButton(
                        onClick = { showAddTracksSheet = true },
                        modifier = Modifier.testTag("playlist_add_tracks_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.add_tracks))
                    }
                }
            }

            if (orderedTracks.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "Lista vacía",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Añade canciones de tu biblioteca o importa archivos locales para armar esta lista.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = { showAddTracksSheet = true }) {
                                Text(stringResource(R.string.add_tracks))
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(orderedTracks, key = { _, track -> track.id }) { index, track ->
                    TrackRow(
                        track = track,
                        isCurrentTrack = playbackState.currentTrack?.id == track.id,
                        isPlaying = playbackState.isPlaying,
                        offlineModeEnabled = offlineModeEnabled,
                        downloadProgress = downloadProgress[track.id],
                        onPlayClick = {
                            onPlayTrack(track, orderedTracks, summary.playlist.name)
                        },
                        onToggleFavorite = { onToggleFavorite(track.id) },
                        onDownloadOffline = { onDownloadTrackOffline(track.id) },
                        onRemoveOffline = { onRemoveTrackOffline(track.id) },
                        onAddToPlaylist = { onAddToAnotherPlaylist(track) },
                        onPlayNext = { onPlayNext(track) },
                        isOrganizeMode = isOrganizing,
                        canMoveUp = index > 0,
                        canMoveDown = index < orderedTracks.lastIndex,
                        onMoveUp = { onMoveTrack(index, index - 1) },
                        onMoveDown = { onMoveTrack(index, index + 1) },
                        onRemoveFromPlaylist = { onRemoveTrackFromPlaylist(track.id) }
                    )
                }
            }
        }
    }

    if (showEditSheet && summary != null) {
        PlaylistEditorSheet(
            title = "Editar lista",
            initialName = summary.playlist.name,
            initialDescription = summary.playlist.description,
            initialCoverKey = summary.playlist.coverKey,
            confirmLabel = "Actualizar",
            onDismiss = { showEditSheet = false },
            onConfirm = { name, desc, cover ->
                onUpdatePlaylist(name, desc, cover)
                showEditSheet = false
            }
        )
    }

    if (showAddTracksSheet && summary != null) {
        PickTracksForPlaylistSheet(
            playlistName = summary.playlist.name,
            allTracks = allLibraryTracks,
            existingTrackIds = detailState.tracks.map { it.track.id }.toSet(),
            onDismiss = { showAddTracksSheet = false },
            onAddSelected = { ids ->
                onAddTracksToPlaylist(ids)
                showAddTracksSheet = false
            }
        )
    }

    if (showDeleteConfirm && summary != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Eliminar lista") },
            text = { Text("¿Seguro que quieres eliminar \"${summary.playlist.name}\"? Las canciones seguirán en tu biblioteca.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeletePlaylist()
                    }
                ) {
                    Text("Eliminar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
