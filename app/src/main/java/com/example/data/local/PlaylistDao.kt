package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {

    @Query(
        """
        SELECT p.*,
               COUNT(pt.trackId) AS trackCount,
               COALESCE(SUM(t.durationMs), 0) AS totalDurationMs,
               COALESCE(SUM(CASE WHEN t.isOfflineReady = 1 THEN 1 ELSE 0 END), 0) AS offlineTrackCount
        FROM playlists p
        LEFT JOIN playlist_tracks pt ON p.id = pt.playlistId
        LEFT JOIN tracks t ON pt.trackId = t.id
        GROUP BY p.id
        ORDER BY p.updatedAt DESC, p.id ASC
        """
    )
    fun observePlaylistSummaries(): Flow<List<PlaylistSummary>>

    @Query(
        """
        SELECT p.*,
               COUNT(pt.trackId) AS trackCount,
               COALESCE(SUM(t.durationMs), 0) AS totalDurationMs,
               COALESCE(SUM(CASE WHEN t.isOfflineReady = 1 THEN 1 ELSE 0 END), 0) AS offlineTrackCount
        FROM playlists p
        LEFT JOIN playlist_tracks pt ON p.id = pt.playlistId
        LEFT JOIN tracks t ON pt.trackId = t.id
        WHERE p.id = :playlistId
        GROUP BY p.id
        """
    )
    fun observePlaylistSummary(playlistId: Long): Flow<PlaylistSummary?>

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    suspend fun getPlaylistById(playlistId: Long): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Update
    suspend fun updatePlaylist(playlist: PlaylistEntity)

    @Query("UPDATE playlists SET isOfflinePinned = :pinned, updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun updatePlaylistOfflinePin(
        playlistId: Long,
        pinned: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylistById(playlistId: Long)

    @Query(
        """
        SELECT t.*, pt.position AS position
        FROM tracks t
        INNER JOIN playlist_tracks pt ON t.id = pt.trackId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.position ASC
        """
    )
    fun observeTracksForPlaylist(playlistId: Long): Flow<List<PlaylistTrackItem>>

    @Query(
        """
        SELECT t.*
        FROM tracks t
        INNER JOIN playlist_tracks pt ON t.id = pt.trackId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.position ASC
        """
    )
    suspend fun getTracksForPlaylistOnce(playlistId: Long): List<TrackEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getMaxPositionInPlaylist(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistTrack(crossRef: PlaylistTrackCrossRef)

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getPlaylistCrossRefs(playlistId: Long): List<PlaylistTrackCrossRef>

    @Query("UPDATE playlist_tracks SET position = :position WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun updateCrossRefPosition(playlistId: Long, trackId: Long, position: Int)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylistRaw(playlistId: Long, trackId: Long)

    @Query("UPDATE playlists SET updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun touchPlaylist(playlistId: Long, updatedAt: Long = System.currentTimeMillis())

    @Transaction
    suspend fun addTracksToPlaylist(playlistId: Long, trackIds: List<Long>) {
        var nextPos = getMaxPositionInPlaylist(playlistId) + 1
        trackIds.forEach { trackId ->
            insertPlaylistTrack(
                PlaylistTrackCrossRef(
                    playlistId = playlistId,
                    trackId = trackId,
                    position = nextPos++
                )
            )
        }
        touchPlaylist(playlistId)
    }

    @Transaction
    suspend fun removeTrackAndReindex(playlistId: Long, trackId: Long) {
        removeTrackFromPlaylistRaw(playlistId, trackId)
        val remaining = getPlaylistCrossRefs(playlistId)
        remaining.forEachIndexed { index, ref ->
            if (ref.position != index) {
                updateCrossRefPosition(playlistId, ref.trackId, index)
            }
        }
        touchPlaylist(playlistId)
    }

    @Transaction
    suspend fun moveTrackInPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
        val refs = getPlaylistCrossRefs(playlistId).toMutableList()
        if (fromIndex !in refs.indices || toIndex !in refs.indices || fromIndex == toIndex) return
        val moved = refs.removeAt(fromIndex)
        refs.add(toIndex, moved)
        refs.forEachIndexed { index, ref ->
            updateCrossRefPosition(playlistId, ref.trackId, index)
        }
        touchPlaylist(playlistId)
    }
}
