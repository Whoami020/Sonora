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
interface AlbumDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAlbum(album: AlbumEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAlbums(albums: List<AlbumEntity>): List<Long>

    @Update
    suspend fun updateAlbum(album: AlbumEntity)

    @Delete
    suspend fun deleteAlbum(album: AlbumEntity)

    @Query("DELETE FROM albums WHERE id = :albumId")
    suspend fun deleteAlbumById(albumId: Long)

    @Query("DELETE FROM albums WHERE artistId = :artistId")
    suspend fun deleteAlbumsByArtistId(artistId: Long)

    @Query("DELETE FROM albums")
    suspend fun deleteAllAlbums()

    @Query("SELECT * FROM albums ORDER BY releaseYear DESC, title ASC")
    fun observeAllAlbums(): Flow<List<AlbumEntity>>

    @Query(
        """
        SELECT al.*,
               ar.name AS artistName,
               COUNT(t.id) AS trackCount,
               COALESCE(SUM(t.durationMs), 0) AS totalDurationMs,
               COALESCE(SUM(CASE WHEN t.isOfflineReady = 1 THEN 1 ELSE 0 END), 0) AS offlineTrackCount
        FROM albums al
        INNER JOIN artists ar ON al.artistId = ar.id
        LEFT JOIN tracks t ON t.albumId = al.id
        GROUP BY al.id
        ORDER BY al.releaseYear DESC, al.title ASC
        """
    )
    fun observeAlbumSummaries(): Flow<List<AlbumSummary>>

    @Query(
        """
        SELECT al.*,
               ar.name AS artistName,
               COUNT(t.id) AS trackCount,
               COALESCE(SUM(t.durationMs), 0) AS totalDurationMs,
               COALESCE(SUM(CASE WHEN t.isOfflineReady = 1 THEN 1 ELSE 0 END), 0) AS offlineTrackCount
        FROM albums al
        INNER JOIN artists ar ON al.artistId = ar.id
        LEFT JOIN tracks t ON t.albumId = al.id
        WHERE al.id = :albumId
        GROUP BY al.id
        """
    )
    fun observeAlbumSummary(albumId: Long): Flow<AlbumSummary?>

    @Query(
        """
        SELECT al.*,
               ar.name AS artistName,
               COUNT(t.id) AS trackCount,
               COALESCE(SUM(t.durationMs), 0) AS totalDurationMs,
               COALESCE(SUM(CASE WHEN t.isOfflineReady = 1 THEN 1 ELSE 0 END), 0) AS offlineTrackCount
        FROM albums al
        INNER JOIN artists ar ON al.artistId = ar.id
        LEFT JOIN tracks t ON t.albumId = al.id
        WHERE al.artistId = :artistId
        GROUP BY al.id
        ORDER BY al.releaseYear DESC, al.title ASC
        """
    )
    fun observeAlbumsByArtist(artistId: Long): Flow<List<AlbumSummary>>

    @Query(
        """
        SELECT al.*,
               ar.name AS artistName,
               COUNT(t.id) AS trackCount,
               COALESCE(SUM(t.durationMs), 0) AS totalDurationMs,
               COALESCE(SUM(CASE WHEN t.isOfflineReady = 1 THEN 1 ELSE 0 END), 0) AS offlineTrackCount
        FROM albums al
        INNER JOIN artists ar ON al.artistId = ar.id
        LEFT JOIN tracks t ON t.albumId = al.id
        WHERE al.title LIKE '%' || :query || '%'
           OR ar.name LIKE '%' || :query || '%'
           OR al.genre LIKE '%' || :query || '%'
        GROUP BY al.id
        ORDER BY al.releaseYear DESC, al.title ASC
        """
    )
    fun searchAlbums(query: String): Flow<List<AlbumSummary>>

    @Transaction
    @Query("SELECT * FROM albums WHERE id = :albumId")
    fun observeAlbumWithTracks(albumId: Long): Flow<AlbumWithTracks?>

    @Query("SELECT * FROM albums WHERE id = :albumId")
    suspend fun getAlbumById(albumId: Long): AlbumEntity?

    @Query("SELECT * FROM albums WHERE LOWER(title) = LOWER(:title) AND artistId = :artistId LIMIT 1")
    suspend fun findByTitleAndArtist(title: String, artistId: Long): AlbumEntity?

    @Transaction
    suspend fun getOrCreateAlbum(
        title: String,
        artistId: Long,
        releaseYear: Int,
        genre: String,
        coverKey: String
    ): Long {
        val cleanTitle = title.trim().ifBlank { "Álbum sin título" }
        findByTitleAndArtist(cleanTitle, artistId)?.let { return it.id }
        val insertedId = insertAlbum(
            AlbumEntity(
                title = cleanTitle,
                artistId = artistId,
                releaseYear = releaseYear,
                genre = genre,
                coverKey = coverKey
            )
        )
        return if (insertedId != -1L) insertedId else findByTitleAndArtist(cleanTitle, artistId)!!.id
    }
}
