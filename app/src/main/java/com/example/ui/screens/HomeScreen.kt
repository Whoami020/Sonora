package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Brightness4
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AlbumSummary
import com.example.data.local.ArtistSummary
import com.example.data.local.PlaylistSummary
import com.example.data.local.TrackEntity
import com.example.player.PlaybackUiState
import com.example.ui.components.CoverArtwork
import com.example.ui.components.TrackRow
import com.example.ui.util.formatBytes
import com.example.ui.util.formatDuration
import com.example.ui.viewmodel.SonoraUiState

private enum class LibraryTab(val label: String) {
    TRACKS("Canciones"),
    ALBUMS("Álbumes"),
    ARTISTS("Artistas")
}

private enum class HomeTrackFilter(val label: String) {
    ALL("Todas"),
    OFFLINE("Offline"),
    FAVORITES("Favoritas")
}

@Composable
fun HomeScreen(
    uiState: SonoraUiState,
    tracks: List<TrackEntity>,
    albums: List<AlbumSummary>,
    artists: List<ArtistSummary>,
    playbackState: PlaybackUiState,
    downloadProgress: Map<Long, Float>,
    bottomPadding: PaddingValues,
    onToggleOfflineMode: (Boolean) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onScanDeviceAudio: () -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onDownloadOffline: (Long) -> Unit,
    onRemoveOffline: (Long) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (Long) -> Unit,
    onOpenCreatePlaylist: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(LibraryTab.TRACKS) }
    var selectedFilter by remember { mutableStateOf(HomeTrackFilter.ALL) }

    val filteredTracks = remember(tracks, searchQuery, selectedFilter) {
        tracks.filter { track ->
            val matchesFilter = when (selectedFilter) {
                HomeTrackFilter.ALL -> true
                HomeTrackFilter.OFFLINE -> track.isOfflineReady
                HomeTrackFilter.FAVORITES -> track.isFavorite
            }
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                track.title.contains(q, ignoreCase = true) ||
                track.artist.contains(q, ignoreCase = true) ||
                track.album.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    val filteredAlbums = remember(albums, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) albums
        else albums.filter {
            it.album.title.contains(q, ignoreCase = true) ||
                it.artistName.contains(q, ignoreCase = true) ||
                it.album.genre.contains(q, ignoreCase = true)
        }
    }

    val filteredArtists = remember(artists, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) artists
        else artists.filter {
            it.artist.name.contains(q, ignoreCase = true) ||
                it.artist.genre.contains(q, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomPadding.calculateBottomPadding() + 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Tu estudio musical sin conexión",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val offlineActive = uiState.preferences.offlineModeEnabled
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (offlineActive) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier
                            .testTag("home_offline_toggle")
                            .clickable { onToggleOfflineMode(!offlineActive) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (offlineActive) Icons.Rounded.WifiOff else Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (offlineActive) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (offlineActive) "Solo Offline" else "Estudio",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (offlineActive) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }

                    IconButton(
                        onClick = { onToggleDarkTheme(!uiState.preferences.darkThemeEnabled) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("toggle_theme_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Brightness4,
                            contentDescription = "Cambiar tema"
                        )
                    }
                }
            }
        }

        // Studio Hero Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(24.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_studio),
                    contentDescription = "Banner de estudio Sonora",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.85f),
                                    Color.Black.copy(alpha = 0.35f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f)
                        ) {
                            Text(
                                text = "${uiState.offlineTrackCount} pistas offline • ${formatBytes(uiState.totalOfflineBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = "Listas listas para viajar",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Organiza canciones, álbumes y artistas en tu biblioteca local.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 2
                        )
                    }

                    val offlineList = uiState.tracks.filter { it.isOfflineReady }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                offlineList.firstOrNull()?.let { first ->
                                    onPlayTrack(first, offlineList)
                                }
                            },
                            enabled = offlineList.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("hero_play_offline_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Escuchar Offline", maxLines = 1)
                        }

                        FilledTonalButton(
                            onClick = onScanDeviceAudio,
                            enabled = !uiState.isScanningDevice,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("home_scan_audio_button")
                        ) {
                            if (uiState.isScanningDevice) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Escaneando…", maxLines = 1)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Escanear (+2:40)", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Playlists Quick Carousel
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tus Listas",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${uiState.playlists.size} listas",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(uiState.playlists, key = { it.playlist.id }) { summary ->
                        HomePlaylistCard(
                            summary = summary,
                            onClick = { onOpenPlaylist(summary.playlist.id) }
                        )
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .width(136.dp)
                                .height(176.dp)
                                .testTag("home_create_playlist_card")
                                .clickable(onClick = onOpenCreatePlaylist)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = stringResource(R.string.create_playlist),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Nueva lista",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Library Section Header + Canciones/Álbumes/Artistas Segmented Switch + Search
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Biblioteca Musical",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${tracks.size} • ${albums.size} álb. • ${artists.size} art.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    LibraryTab.entries.forEachIndexed { index, tab ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index, LibraryTab.entries.size),
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            icon = {
                                Icon(
                                    imageVector = when (tab) {
                                        LibraryTab.TRACKS -> Icons.Rounded.MusicNote
                                        LibraryTab.ALBUMS -> Icons.Rounded.Album
                                        LibraryTab.ARTISTS -> Icons.Rounded.Person
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("library_tab_${tab.name.lowercase()}")
                        ) {
                            Text(tab.label, maxLines = 1)
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            when (selectedTab) {
                                LibraryTab.TRACKS -> "Buscar canción, artista o álbum..."
                                LibraryTab.ALBUMS -> "Buscar álbum o artista..."
                                LibraryTab.ARTISTS -> "Buscar artista o género..."
                            }
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Limpiar búsqueda")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_search_input")
                )

                if (selectedTab == LibraryTab.TRACKS) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HomeTrackFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { selectedFilter = filter },
                                label = { Text(filter.label) },
                                modifier = Modifier.testTag("home_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        when (selectedTab) {
            LibraryTab.TRACKS -> {
                if (filteredTracks.isEmpty()) {
                    item {
                        EmptyLibraryNotice(offlineModeEnabled = uiState.preferences.offlineModeEnabled)
                    }
                } else {
                    items(filteredTracks, key = { it.id }) { track ->
                        TrackRow(
                            track = track,
                            isCurrentTrack = playbackState.currentTrack?.id == track.id,
                            isPlaying = playbackState.isPlaying,
                            offlineModeEnabled = uiState.preferences.offlineModeEnabled,
                            downloadProgress = downloadProgress[track.id],
                            onPlayClick = { onPlayTrack(track, filteredTracks) },
                            onToggleFavorite = { onToggleFavorite(track.id) },
                            onDownloadOffline = { onDownloadOffline(track.id) },
                            onRemoveOffline = { onRemoveOffline(track.id) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onPlayNext = { onPlayNext(track) }
                        )
                    }
                }
            }

            LibraryTab.ALBUMS -> {
                if (filteredAlbums.isEmpty()) {
                    item { EmptyLibraryNotice(offlineModeEnabled = false) }
                } else {
                    items(filteredAlbums, key = { it.album.id }) { albumSummary ->
                        AlbumLibraryRow(
                            summary = albumSummary,
                            onClick = { onOpenAlbum(albumSummary.album.id) }
                        )
                    }
                }
            }

            LibraryTab.ARTISTS -> {
                if (filteredArtists.isEmpty()) {
                    item { EmptyLibraryNotice(offlineModeEnabled = false) }
                } else {
                    items(filteredArtists, key = { it.artist.id }) { artistSummary ->
                        ArtistLibraryRow(
                            summary = artistSummary,
                            onClick = { onOpenArtist(artistSummary.artist.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryNotice(offlineModeEnabled: Boolean) {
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (offlineModeEnabled) Icons.Rounded.CloudOff else Icons.Rounded.LibraryMusic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = stringResource(R.string.empty_tracks_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.empty_tracks_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AlbumLibraryRow(
    summary: AlbumSummary,
    onClick: () -> Unit
) {
    val allOffline = summary.trackCount > 0 && summary.offlineTrackCount == summary.trackCount
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("album_row_${summary.album.id}")
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoverArtwork(
                coverKey = summary.album.coverKey,
                contentDescription = summary.album.title,
                modifier = Modifier.size(60.dp),
                cornerRadius = 12.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = summary.album.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${summary.artistName} • ${summary.album.releaseYear}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${summary.trackCount} pistas • ${formatDuration(summary.totalDurationMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (allOffline) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Álbum offline",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ArtistLibraryRow(
    summary: ArtistSummary,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("artist_row_${summary.artist.id}")
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoverArtwork(
                coverKey = summary.artist.coverKey,
                contentDescription = summary.artist.name,
                modifier = Modifier.size(60.dp),
                cornerRadius = 30.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = summary.artist.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = summary.artist.genre,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "${summary.albumCount} álbum(es) • ${summary.trackCount} canciones (${summary.offlineTrackCount} offline)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HomePlaylistCard(
    summary: PlaylistSummary,
    onClick: () -> Unit
) {
    val allOffline = summary.trackCount > 0 && summary.offlineTrackCount == summary.trackCount
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = Modifier
            .width(152.dp)
            .testTag("home_playlist_card_${summary.playlist.id}")
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box {
                CoverArtwork(
                    coverKey = summary.playlist.coverKey,
                    contentDescription = summary.playlist.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(114.dp),
                    cornerRadius = 12.dp
                )
                if (allOffline || summary.playlist.isOfflinePinned) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.7f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Disponible offline",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier
                                .padding(4.dp)
                                .size(14.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = summary.playlist.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${summary.trackCount} pistas",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
