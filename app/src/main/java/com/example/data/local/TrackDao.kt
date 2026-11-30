package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: TrackEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTracks(tracks: List<TrackEntity>): List<Long>

    @Update
    suspend fun updateTrack(track: TrackEntity)

    @Query("UPDATE tracks SET isFavorite = NOT isFavorite WHERE id = :trackId")
    suspend fun toggleFavorite(trackId: Long)

    @Query(
        "UPDATE tracks SET isOfflineReady = :isReady, localOfflinePath = :localPath, fileSizeBytes = :sizeBytes WHERE id = :trackId"
    )
    suspend fun updateOfflineState(
        trackId: Long,
        isReady: Boolean,
        localPath: String?,
        sizeBytes: Long
    )

    @Delete
    suspend fun deleteTrack(track: TrackEntity)

    @Query("DELETE FROM tracks WHERE id = :trackId")
    suspend fun deleteTrackById(trackId: Long)

    @Query("DELETE FROM tracks WHERE albumId = :albumId")
    suspend fun deleteTracksByAlbumId(albumId: Long)

    @Query("DELETE FROM tracks")
    suspend fun deleteAllTracks()

    @Query("SELECT * FROM tracks ORDER BY addedAt DESC, id ASC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isOfflineReady = 1 ORDER BY addedAt DESC, id ASC")
    fun observeOfflineTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isFavorite = 1 ORDER BY title ASC")
    fun observeFavoriteTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE artistId = :artistId ORDER BY albumId ASC, trackNumber ASC, title ASC")
    fun observeTracksByArtist(artistId: Long): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE albumId = :albumId ORDER BY trackNumber ASC, title ASC")
    fun observeTracksByAlbum(albumId: Long): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT * FROM tracks
        WHERE title LIKE '%' || :query || '%'
           OR artist LIKE '%' || :query || '%'
           OR album LIKE '%' || :query || '%'
        ORDER BY title ASC
        """
    )
    fun searchTracks(query: String): Flow<List<TrackEntity>>

    @Transaction
    @Query("SELECT * FROM tracks WHERE id = :trackId")
    fun observeTrackWithDetails(trackId: Long): Flow<TrackWithDetails?>

    @Transaction
    @Query("SELECT * FROM tracks ORDER BY addedAt DESC, id ASC")
    fun observeAllTracksWithDetails(): Flow<List<TrackWithDetails>>

    @Query("SELECT * FROM tracks WHERE id = :trackId")
    suspend fun getTrackById(trackId: Long): TrackEntity?

    @Query("SELECT * FROM tracks WHERE albumId = :albumId ORDER BY trackNumber ASC, title ASC")
    suspend fun getTracksByAlbumOnce(albumId: Long): List<TrackEntity>

    @Query("SELECT COUNT(*) FROM tracks")
    suspend fun getTrackCount(): Int

    @Query("SELECT sourceUri FROM tracks WHERE sourceUri IS NOT NULL")
    suspend fun getExistingSourceUris(): List<String>
}
