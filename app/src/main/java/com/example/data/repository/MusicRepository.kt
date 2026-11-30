package com.example.data.repository

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.data.local.AlbumDao
import com.example.data.local.AlbumSummary
import com.example.data.local.ArtistDao
import com.example.data.local.ArtistSummary
import com.example.data.local.PlaylistDao
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistSummary
import com.example.data.local.PlaylistTrackItem
import com.example.data.local.TrackDao
import com.example.data.local.TrackEntity
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class DeviceScanResult(
    val addedCount: Int,
    val skippedExistingCount: Int,
    val totalMatchedCount: Int
)

data class ScannedAudioItem(
    val contentUri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val trackNumber: Int = 1,
    val releaseYear: Int = 2025
)

class MusicRepository(
    private val context: Context,
    private val trackDao: TrackDao,
    private val artistDao: ArtistDao,
    private val albumDao: AlbumDao,
    private val playlistDao: PlaylistDao,
    private val preferences: UserPreferencesRepository
) {
    companion object {
        const val MIN_SCAN_DURATION_MS = 160_000L // 2 minutos 40 segundos
    }

    private val seedMutex = Mutex()
    private val offlineDir = File(context.filesDir, "offline_tracks").apply { mkdirs() }
    private val coversDir = File(context.filesDir, "imported_covers").apply { mkdirs() }

    private val _downloadProgress = MutableStateFlow<Map<Long, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<Long, Float>> = _downloadProgress.asStateFlow()

    val allTracks: Flow<List<TrackEntity>> = trackDao.observeAllTracks()
    val offlineTracks: Flow<List<TrackEntity>> = trackDao.observeOfflineTracks()
    val artists: Flow<List<ArtistSummary>> = artistDao.observeArtistSummaries()
    val albums: Flow<List<AlbumSummary>> = albumDao.observeAlbumSummaries()
    val playlists: Flow<List<PlaylistSummary>> = playlistDao.observePlaylistSummaries()
    val userPreferences: Flow<UserPreferences> = preferences.preferencesFlow

    fun observeArtist(artistId: Long): Flow<ArtistSummary?> = artistDao.observeArtistSummary(artistId)
    fun observeAlbumsByArtist(artistId: Long): Flow<List<AlbumSummary>> = albumDao.observeAlbumsByArtist(artistId)
    fun observeTracksByArtist(artistId: Long): Flow<List<TrackEntity>> = trackDao.observeTracksByArtist(artistId)

    fun observeAlbum(albumId: Long): Flow<AlbumSummary?> = albumDao.observeAlbumSummary(albumId)
    fun observeTracksByAlbum(albumId: Long): Flow<List<TrackEntity>> = trackDao.observeTracksByAlbum(albumId)

    fun observePlaylist(playlistId: Long): Flow<PlaylistSummary?> = playlistDao.observePlaylistSummary(playlistId)
    fun observePlaylistTracks(playlistId: Long): Flow<List<PlaylistTrackItem>> = playlistDao.observeTracksForPlaylist(playlistId)

    suspend fun ensureInitialCatalogSeeded() = seedMutex.withLock {
        if (trackDao.getTrackCount() > 0) return

        val now = System.currentTimeMillis()
        val seedSpecs = listOf(
            SeedTrack(
                title = "Lluvia en Tokio",
                artist = "Kaito Watanabe",
                artistBio = "Productor de lo-fi y pianos eléctricos grabados en cinta analógica.",
                album = "Noches de Neón",
                releaseYear = 2024,
                trackNumber = 1,
                genre = "Lo-Fi Studio",
                durationMs = 32_000L,
                coverKey = "midnight",
                rawResName = "track_lluvia_en_tokio",
                preCacheOffline = true,
                isFavorite = true
            ),
            SeedTrack(
                title = "Brisa Acústica",
                artist = "Clara Mendoza",
                artistBio = "Compositora e intérprete de guitarra acústica y folk minimalista.",
                album = "Maderas del Sur",
                releaseYear = 2025,
                trackNumber = 1,
                genre = "Folk Acústico",
                durationMs = 30_000L,
                coverKey = "acoustic",
                rawResName = "track_brisa_acustica",
                preCacheOffline = true,
                isFavorite = true
            ),
            SeedTrack(
                title = "Horizonte Analógico",
                artist = "Estudio Órbita",
                artistBio = "Colectivo de síntesis modular y paisajes sonoros atmosféricos.",
                album = "Cintas de 1984",
                releaseYear = 2023,
                trackNumber = 1,
                genre = "Synthwave",
                durationMs = 34_000L,
                coverKey = "synth",
                rawResName = "track_horizonte_analogico",
                preCacheOffline = true,
                isFavorite = false
            ),
            SeedTrack(
                title = "Café de Medianoche",
                artist = "Trío Ámbar",
                artistBio = "Sesiones íntimas de jazz instrumental para noches tranquilas.",
                album = "Sesiones Nocturnas",
                releaseYear = 2024,
                trackNumber = 1,
                genre = "Chill Jazz",
                durationMs = 30_000L,
                coverKey = "midnight",
                rawResName = "track_cafe_medianoche",
                preCacheOffline = true,
                isFavorite = false
            ),
            SeedTrack(
                title = "Ecos del Alba",
                artist = "Lucía Valdés",
                artistBio = "Exploradora de texturas ambientales y campanas armónicas.",
                album = "Horizontes Calmados",
                releaseYear = 2025,
                trackNumber = 1,
                genre = "Ambient",
                durationMs = 36_000L,
                coverKey = "studio",
                rawResName = "track_ecos_del_alba",
                preCacheOffline = true,
                isFavorite = true
            ),
            SeedTrack(
                title = "Pulso Urbano",
                artist = "Mateo & Beats",
                artistBio = "Ritmos electrónicos de bajo profundo y percusión melódica.",
                album = "Asfalto Vivo",
                releaseYear = 2024,
                trackNumber = 1,
                genre = "Electrónica",
                durationMs = 28_000L,
                coverKey = "synth",
                rawResName = "track_pulso_urbano",
                preCacheOffline = false,
                isFavorite = false
            ),
            SeedTrack(
                title = "Sendero Dorado",
                artist = "Clara Mendoza",
                artistBio = "Compositora e intérprete de guitarra acústica y folk minimalista.",
                album = "Maderas del Sur",
                releaseYear = 2025,
                trackNumber = 2,
                genre = "Indie Folk",
                durationMs = 32_000L,
                coverKey = "acoustic",
                rawResName = "track_sendero_dorado",
                preCacheOffline = false,
                isFavorite = false
            ),
            SeedTrack(
                title = "Órbita Silenciosa",
                artist = "Estudio Órbita",
                artistBio = "Colectivo de síntesis modular y paisajes sonoros atmosféricos.",
                album = "Frecuencia Profunda",
                releaseYear = 2025,
                trackNumber = 1,
                genre = "Deep Focus",
                durationMs = 34_000L,
                coverKey = "studio",
                rawResName = "track_orbita_silenciosa",
                preCacheOffline = false,
                isFavorite = false
            )
        )

        val insertedIds = mutableListOf<Long>()
        seedSpecs.forEachIndexed { index, spec ->
            val artistId = artistDao.getOrCreateArtist(
                name = spec.artist,
                genre = spec.genre,
                coverKey = spec.coverKey,
                bio = spec.artistBio
            )
            val albumId = albumDao.getOrCreateAlbum(
                title = spec.album,
                artistId = artistId,
                releaseYear = spec.releaseYear,
                genre = spec.genre,
                coverKey = spec.coverKey
            )

            val resId = context.resources.getIdentifier(spec.rawResName, "raw", context.packageName)
            var localPath: String? = null
            var fileSize = 0L
            var isOffline = false

            if (spec.preCacheOffline && resId != 0) {
                val destFile = File(offlineDir, "${spec.rawResName}.ogg")
                copyRawToFile(resId, destFile)
                localPath = destFile.absolutePath
                fileSize = destFile.length()
                isOffline = true
            } else if (resId != 0) {
                fileSize = estimateRawSize(resId)
            }

            val id = trackDao.insertTrack(
                TrackEntity(
                    title = spec.title,
                    artist = spec.artist,
                    album = spec.album,
                    genre = spec.genre,
                    durationMs = spec.durationMs,
                    coverKey = spec.coverKey,
                    artistId = artistId,
                    albumId = albumId,
                    trackNumber = spec.trackNumber,
                    rawResName = spec.rawResName,
                    localOfflinePath = localPath,
                    fileSizeBytes = fileSize,
                    isOfflineReady = isOffline,
                    isImported = false,
                    isFavorite = spec.isFavorite,
                    addedAt = now - (index * 60_000L)
                )
            )
            insertedIds.add(id)
        }

        // Seed curated playlists
        val p1 = playlistDao.insertPlaylist(
            PlaylistEntity(
                name = "Sesión Nocturna",
                description = "Lo-fi cálido y jazz nocturno listo para escuchar sin conexión.",
                coverKey = "midnight",
                isOfflinePinned = true,
                createdAt = now - 300_000L,
                updatedAt = now - 10_000L
            )
        )
        playlistDao.addTracksToPlaylist(p1, listOf(insertedIds[0], insertedIds[3], insertedIds[4]))

        val p2 = playlistDao.insertPlaylist(
            PlaylistEntity(
                name = "Enfoque Acústico",
                description = "Cuerdas orgánicas y ambientes serenos para concentrarse.",
                coverKey = "acoustic",
                isOfflinePinned = false,
                createdAt = now - 200_000L,
                updatedAt = now - 20_000L
            )
        )
        playlistDao.addTracksToPlaylist(p2, listOf(insertedIds[1], insertedIds[6], insertedIds[4]))

        val p3 = playlistDao.insertPlaylist(
            PlaylistEntity(
                name = "Ruta Analógica",
                description = "Sintetizadores retro y pulsos electrónicos para viajar.",
                coverKey = "synth",
                isOfflinePinned = false,
                createdAt = now - 100_000L,
                updatedAt = now - 30_000L
            )
        )
        playlistDao.addTracksToPlaylist(p3, listOf(insertedIds[2], insertedIds[5], insertedIds[7]))
    }

    suspend fun downloadTrackOffline(trackId: Long): Boolean = withContext(Dispatchers.IO) {
        val track = trackDao.getTrackById(trackId) ?: return@withContext false
        if (track.isOfflineReady && track.localOfflinePath != null && File(track.localOfflinePath).exists()) {
            return@withContext true
        }

        _downloadProgress.update { it + (trackId to 0.05f) }
        try {
            val destFile = File(offlineDir, "track_${track.id}.ogg")
            val rawName = track.rawResName
            if (rawName != null) {
                val resId = context.resources.getIdentifier(rawName, "raw", context.packageName)
                if (resId == 0) return@withContext false
                val totalBytes = estimateRawSize(resId).coerceAtLeast(1L)
                context.resources.openRawResource(resId).use { input ->
                    FileOutputStream(destFile).use { output ->
                        val buffer = ByteArray(8192)
                        var copied = 0L
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            copied += read
                            val fraction = (copied.toFloat() / totalBytes.toFloat()).coerceIn(0.1f, 0.95f)
                            _downloadProgress.update { it + (trackId to fraction) }
                            delay(25L)
                        }
                    }
                }
                _downloadProgress.update { it + (trackId to 1f) }
                trackDao.updateOfflineState(
                    trackId = trackId,
                    isReady = true,
                    localPath = destFile.absolutePath,
                    sizeBytes = destFile.length()
                )
                return@withContext true
            } else if (track.sourceUri != null) {
                val uri = Uri.parse(track.sourceUri)
                val extDest = File(offlineDir, "imported_${track.id}.audio")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(extDest).use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext false
                trackDao.updateOfflineState(
                    trackId = trackId,
                    isReady = true,
                    localPath = extDest.absolutePath,
                    sizeBytes = extDest.length()
                )
                return@withContext true
            }
            false
        } catch (_: Exception) {
            false
        } finally {
            _downloadProgress.update { it - trackId }
        }
    }

    suspend fun removeOfflineCopy(trackId: Long) = withContext(Dispatchers.IO) {
        val track = trackDao.getTrackById(trackId) ?: return@withContext
        track.localOfflinePath?.let { path ->
            File(path).takeIf { it.exists() }?.delete()
        }
        if (track.isImported) {
            trackDao.deleteTrackById(trackId)
        } else {
            val fallbackSize = track.rawResName?.let { name ->
                val resId = context.resources.getIdentifier(name, "raw", context.packageName)
                if (resId != 0) estimateRawSize(resId) else track.fileSizeBytes
            } ?: track.fileSizeBytes
            trackDao.updateOfflineState(
                trackId = trackId,
                isReady = false,
                localPath = null,
                sizeBytes = fallbackSize
            )
        }
    }

    suspend fun downloadPlaylistOffline(playlistId: Long): Int {
        playlistDao.updatePlaylistOfflinePin(playlistId, true)
        val tracks = playlistDao.getTracksForPlaylistOnce(playlistId)
        var downloaded = 0
        tracks.forEach { track ->
            if (!track.isOfflineReady) {
                if (downloadTrackOffline(track.id)) downloaded++
            }
        }
        return downloaded
    }

    suspend fun downloadAlbumOffline(albumId: Long): Int {
        val tracks = trackDao.getTracksByAlbumOnce(albumId)
        var downloaded = 0
        tracks.forEach { track ->
            if (!track.isOfflineReady) {
                if (downloadTrackOffline(track.id)) downloaded++
            }
        }
        return downloaded
    }

    suspend fun unpinPlaylistOffline(playlistId: Long) {
        playlistDao.updatePlaylistOfflinePin(playlistId, false)
    }

    suspend fun importAudioFiles(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        var importedCount = 0
        for (uri in uris) {
            try {
                val timestamp = System.currentTimeMillis()
                val rawDisplayName = queryDisplayName(uri) ?: "Pista local"
                val cleanBaseName = rawDisplayName.substringBeforeLast('.').ifBlank { "Pista local" }

                val outFile = File(offlineDir, "local_${timestamp}_${importedCount}.audio")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: continue

                if (outFile.length() == 0L) {
                    outFile.delete()
                    continue
                }

                val retriever = MediaMetadataRetriever()
                var title = cleanBaseName
                var artist = "Archivo local"
                var album = "Importadas"
                var genre = "Local"
                var durationMs = 0L
                var releaseYear = 2025
                var trackNumber = 1
                var coverKey = "studio"

                try {
                    retriever.setDataSource(outFile.absolutePath)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        ?.takeIf { it.isNotBlank() }?.let { title = it }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                        ?.takeIf { it.isNotBlank() }?.let { artist = it }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                        ?.takeIf { it.isNotBlank() }?.let { album = it }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                        ?.takeIf { it.isNotBlank() }?.let { genre = it }
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                        ?.take(4)?.toIntOrNull()?.let { releaseYear = it }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                        ?.substringBefore('/')?.trim()?.toIntOrNull()?.let { trackNumber = it }

                    val embeddedArt = retriever.embeddedPicture
                    if (embeddedArt != null && embeddedArt.isNotEmpty()) {
                        val coverFile = File(coversDir, "cover_${timestamp}_${importedCount}.jpg")
                        coverFile.writeBytes(embeddedArt)
                        coverKey = "file://${coverFile.absolutePath}"
                    }
                } catch (_: Exception) {
                    // Fallback to filename metadata
                } finally {
                    retriever.release()
                }

                val artistId = artistDao.getOrCreateArtist(
                    name = artist,
                    genre = genre,
                    coverKey = coverKey
                )
                val albumId = albumDao.getOrCreateAlbum(
                    title = album,
                    artistId = artistId,
                    releaseYear = releaseYear,
                    genre = genre,
                    coverKey = coverKey
                )

                trackDao.insertTrack(
                    TrackEntity(
                        title = title,
                        artist = artist,
                        album = album,
                        genre = genre,
                        durationMs = durationMs.coerceAtLeast(1_000L),
                        coverKey = coverKey,
                        artistId = artistId,
                        albumId = albumId,
                        trackNumber = trackNumber,
                        rawResName = null,
                        sourceUri = uri.toString(),
                        localOfflinePath = outFile.absolutePath,
                        fileSizeBytes = outFile.length(),
                        isOfflineReady = true,
                        isImported = true,
                        isFavorite = false,
                        addedAt = System.currentTimeMillis()
                    )
                )
                importedCount++
            } catch (_: Exception) {
                // Skip unreadable URI gracefully
            }
        }
        importedCount
    }

    suspend fun scanDeviceAudio(
        minDurationMs: Long = MIN_SCAN_DURATION_MS
    ): DeviceScanResult = withContext(Dispatchers.IO) {
        val candidates = mutableListOf<ScannedAudioItem>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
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
        val selection = "${MediaStore.Audio.Media.DURATION} > ?"
        val selectionArgs = arrayOf(minDurationMs.toString())
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        context.contentResolver.query(
            collection,
            projection,
            selection,
            selectionArgs,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
            val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
            val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val trackCol = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
            val yearCol = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)
            val displayNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val durationMs = if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                if (durationMs <= minDurationMs) continue

                val displayName = if (displayNameCol >= 0) cursor.getString(displayNameCol) else null
                val rawTitle = if (titleCol >= 0) cursor.getString(titleCol) else null
                val cleanDisplayName = displayName?.substringBeforeLast('.')?.trim()
                val title = rawTitle
                    ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                    ?: cleanDisplayName?.takeIf { it.isNotBlank() }
                    ?: "Audio del teléfono"

                val rawArtist = if (artistCol >= 0) cursor.getString(artistCol) else null
                val artist = rawArtist
                    ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                    ?: "Artista desconocido"

                val rawAlbum = if (albumCol >= 0) cursor.getString(albumCol) else null
                val album = rawAlbum
                    ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                    ?: "Audios del teléfono"

                val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                val rawTrackNum = if (trackCol >= 0) cursor.getInt(trackCol) else 1
                val trackNumber = (rawTrackNum % 1000).takeIf { it > 0 } ?: 1
                val releaseYear = if (yearCol >= 0) cursor.getInt(yearCol).takeIf { it > 1900 } ?: 2025 else 2025
                val contentUri = ContentUris.withAppendedId(collection, id)

                candidates.add(
                    ScannedAudioItem(
                        contentUri = contentUri,
                        title = title.trim(),
                        artist = artist.trim(),
                        album = album.trim(),
                        durationMs = durationMs,
                        sizeBytes = sizeBytes,
                        trackNumber = trackNumber,
                        releaseYear = releaseYear
                    )
                )
            }
        }

        importScannedAudioCandidates(candidates, minDurationMs)
    }

    suspend fun importScannedAudioCandidates(
        candidates: List<ScannedAudioItem>,
        minDurationMs: Long = MIN_SCAN_DURATION_MS
    ): DeviceScanResult = withContext(Dispatchers.IO) {
        val eligible = candidates.filter { it.durationMs > minDurationMs }
        if (eligible.isEmpty()) {
            return@withContext DeviceScanResult(
                addedCount = 0,
                skippedExistingCount = 0,
                totalMatchedCount = 0
            )
        }

        val existingUris = trackDao.getExistingSourceUris().toHashSet()
        var addedCount = 0
        var skippedExistingCount = 0
        val now = System.currentTimeMillis()

        eligible.forEachIndexed { index, item ->
            val uriString = item.contentUri.toString()
            if (existingUris.contains(uriString)) {
                skippedExistingCount++
                return@forEachIndexed
            }

            var genre = "Local"
            var coverKey = "studio"
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, item.contentUri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                    ?.takeIf { it.isNotBlank() }?.let { genre = it }
                val embeddedArt = retriever.embeddedPicture
                if (embeddedArt != null && embeddedArt.isNotEmpty()) {
                    val coverFile = File(coversDir, "scan_cover_${now}_${index}.jpg")
                    coverFile.writeBytes(embeddedArt)
                    coverKey = "file://${coverFile.absolutePath}"
                }
            } catch (_: Exception) {
                // Keep defaults when device metadata retriever cannot open URI (e.g. unit tests)
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }

            val artistId = artistDao.getOrCreateArtist(
                name = item.artist,
                genre = genre,
                coverKey = coverKey
            )
            val albumId = albumDao.getOrCreateAlbum(
                title = item.album,
                artistId = artistId,
                releaseYear = item.releaseYear,
                genre = genre,
                coverKey = coverKey
            )

            trackDao.insertTrack(
                TrackEntity(
                    title = item.title,
                    artist = item.artist,
                    album = item.album,
                    genre = genre,
                    durationMs = item.durationMs,
                    coverKey = coverKey,
                    artistId = artistId,
                    albumId = albumId,
                    trackNumber = item.trackNumber,
                    rawResName = null,
                    sourceUri = uriString,
                    localOfflinePath = null,
                    fileSizeBytes = item.sizeBytes,
                    isOfflineReady = true,
                    isImported = true,
                    isFavorite = false,
                    addedAt = now + index
                )
            )
            existingUris.add(uriString)
            addedCount++
        }

        DeviceScanResult(
            addedCount = addedCount,
            skippedExistingCount = skippedExistingCount,
            totalMatchedCount = eligible.size
        )
    }

    suspend fun toggleFavorite(trackId: Long) {
        trackDao.toggleFavorite(trackId)
    }

    suspend fun createPlaylist(name: String, description: String, coverKey: String): Long {
        val now = System.currentTimeMillis()
        return playlistDao.insertPlaylist(
            PlaylistEntity(
                name = name.trim(),
                description = description.trim(),
                coverKey = coverKey,
                isOfflinePinned = false,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun updatePlaylist(playlistId: Long, name: String, description: String, coverKey: String) {
        val existing = playlistDao.getPlaylistById(playlistId) ?: return
        playlistDao.updatePlaylist(
            existing.copy(
                name = name.trim(),
                description = description.trim(),
                coverKey = coverKey,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deletePlaylist(playlistId: Long) {
        playlistDao.deletePlaylistById(playlistId)
    }

    suspend fun addTracksToPlaylist(playlistId: Long, trackIds: List<Long>) {
        if (trackIds.isEmpty()) return
        playlistDao.addTracksToPlaylist(playlistId, trackIds)
        val playlist = playlistDao.getPlaylistById(playlistId)
        if (playlist?.isOfflinePinned == true) {
            trackIds.forEach { downloadTrackOffline(it) }
        }
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        playlistDao.removeTrackAndReindex(playlistId, trackId)
    }

    suspend fun moveTrackInPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
        playlistDao.moveTrackInPlaylist(playlistId, fromIndex, toIndex)
    }

    suspend fun setOfflineMode(enabled: Boolean) {
        preferences.setOfflineMode(enabled)
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        preferences.setDarkTheme(enabled)
    }

    suspend fun setLastPlayedTrackId(trackId: Long) {
        preferences.setLastPlayedTrackId(trackId)
    }

    suspend fun setShuffleEnabled(enabled: Boolean) {
        preferences.setShuffleEnabled(enabled)
    }

    suspend fun setRepeatMode(mode: Int) {
        preferences.setRepeatMode(mode)
    }

    fun resolvePlayableUri(track: TrackEntity, offlineModeEnabled: Boolean): Uri? {
        val localFile = track.localOfflinePath?.let { File(it) }
        if (localFile != null && localFile.exists()) {
            return Uri.fromFile(localFile)
        }
        if (track.isOfflineReady && track.sourceUri != null) {
            return Uri.parse(track.sourceUri)
        }
        if (offlineModeEnabled) {
            return null
        }
        val rawName = track.rawResName
        if (rawName != null) {
            val resId = context.resources.getIdentifier(rawName, "raw", context.packageName)
            if (resId != 0) {
                return Uri.parse("android.resource://${context.packageName}/$resId")
            }
        }
        return track.sourceUri?.let { Uri.parse(it) }
    }

    private fun copyRawToFile(resId: Int, destFile: File) {
        context.resources.openRawResource(resId).use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        }
    }

    private fun estimateRawSize(resId: Int): Long {
        return try {
            context.resources.openRawResourceFd(resId).use { it.length }
        } catch (_: Exception) {
            350_000L
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        } catch (_: Exception) {
            null
        }
    }

    private data class SeedTrack(
        val title: String,
        val artist: String,
        val artistBio: String,
        val album: String,
        val releaseYear: Int,
        val trackNumber: Int,
        val genre: String,
        val durationMs: Long,
        val coverKey: String,
        val rawResName: String,
        val preCacheOffline: Boolean,
        val isFavorite: Boolean
    )
}
