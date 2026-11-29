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
interface ArtistDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertArtist(artist: ArtistEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertArtists(artists: List<ArtistEntity>): List<Long>

    @Update
    suspend fun updateArtist(artist: ArtistEntity)

    @Delete
    suspend fun deleteArtist(artist: ArtistEntity)

    @Query("DELETE FROM artists WHERE id = :artistId")
    suspend fun deleteArtistById(artistId: Long)

    @Query("DELETE FROM artists")
    suspend fun deleteAllArtists()

    @Query("SELECT * FROM artists ORDER BY name ASC")
    fun observeAllArtists(): Flow<List<ArtistEntity>>

    @Query(
        """
        SELECT ar.*,
               COUNT(DISTINCT al.id) AS albumCount,
               COUNT(DISTINCT t.id) AS trackCount,
               COUNT(DISTINCT CASE WHEN t.isOfflineReady = 1 THEN t.id END) AS offlineTrackCount
        FROM artists ar
        LEFT JOIN albums al ON al.artistId = ar.id
        LEFT JOIN tracks t ON t.artistId = ar.id
        GROUP BY ar.id
        ORDER BY ar.name ASC
        """
    )
    fun observeArtistSummaries(): Flow<List<ArtistSummary>>

    @Query(
        """
        SELECT ar.*,
               COUNT(DISTINCT al.id) AS albumCount,
               COUNT(DISTINCT t.id) AS trackCount,
               COUNT(DISTINCT CASE WHEN t.isOfflineReady = 1 THEN t.id END) AS offlineTrackCount
        FROM artists ar
        LEFT JOIN albums al ON al.artistId = ar.id
        LEFT JOIN tracks t ON t.artistId = ar.id
        WHERE ar.id = :artistId
        GROUP BY ar.id
        """
    )
    fun observeArtistSummary(artistId: Long): Flow<ArtistSummary?>

    @Query(
        """
        SELECT ar.*,
               COUNT(DISTINCT al.id) AS albumCount,
               COUNT(DISTINCT t.id) AS trackCount,
               COUNT(DISTINCT CASE WHEN t.isOfflineReady = 1 THEN t.id END) AS offlineTrackCount
        FROM artists ar
        LEFT JOIN albums al ON al.artistId = ar.id
        LEFT JOIN tracks t ON t.artistId = ar.id
        WHERE ar.name LIKE '%' || :query || '%'
           OR ar.genre LIKE '%' || :query || '%'
        GROUP BY ar.id
        ORDER BY ar.name ASC
        """
    )
    fun searchArtists(query: String): Flow<List<ArtistSummary>>

    @Transaction
    @Query("SELECT * FROM artists WHERE id = :artistId")
    fun observeArtistWithDiscography(artistId: Long): Flow<ArtistWithDiscography?>

    @Query("SELECT * FROM artists WHERE id = :artistId")
    suspend fun getArtistById(artistId: Long): ArtistEntity?

    @Query("SELECT * FROM artists WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findByName(name: String): ArtistEntity?

    @Transaction
    suspend fun getOrCreateArtist(
        name: String,
        genre: String,
        coverKey: String,
        bio: String = ""
    ): Long {
        val cleanName = name.trim().ifBlank { "Artista desconocido" }
        findByName(cleanName)?.let { return it.id }
        val insertedId = insertArtist(
            ArtistEntity(
                name = cleanName,
                genre = genre,
                coverKey = coverKey,
                bio = bio
            )
        )
        return if (insertedId != -1L) insertedId else findByName(cleanName)!!.id
    }
}
