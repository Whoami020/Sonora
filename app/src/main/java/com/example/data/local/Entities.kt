package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "artists",
    indices = [Index(value = ["name"], unique = true)]
)
data class ArtistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val genre: String,
    val coverKey: String,
    val bio: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "albums",
    foreignKeys = [
        ForeignKey(
            entity = ArtistEntity::class,
            parentColumns = ["id"],
            childColumns = ["artistId"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["artistId"]),
        Index(value = ["title", "artistId"], unique = true)
    ]
)
data class AlbumEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val artistId: Long,
    val releaseYear: Int = 2025,
    val genre: String,
    val coverKey: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tracks",
    foreignKeys = [
        ForeignKey(
            entity = ArtistEntity::class,
            parentColumns = ["id"],
            childColumns = ["artistId"],
            onDelete = ForeignKey.SET_NULL,
            onUpdate = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = AlbumEntity::class,
            parentColumns = ["id"],
            childColumns = ["albumId"],
            onDelete = ForeignKey.SET_NULL,
            onUpdate = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["artistId"]),
        Index(value = ["albumId"])
    ]
)
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val durationMs: Long,
    val coverKey: String,
    val artistId: Long? = null,
    val albumId: Long? = null,
    val trackNumber: Int = 1,
    val rawResName: String? = null,
    val sourceUri: String? = null,
    val localOfflinePath: String? = null,
    val fileSizeBytes: Long = 0L,
    val isOfflineReady: Boolean = false,
    val isImported: Boolean = false,
    val isFavorite: Boolean = false,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String,
    val coverKey: String,
    val isOfflinePinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["playlistId"]),
        Index(value = ["trackId"])
    ]
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackId: Long,
    val position: Int,
    val addedAt: Long = System.currentTimeMillis()
)

// Explicit Room @Relation POJOs connecting Songs (TrackEntity), Albums (AlbumEntity), Artists (ArtistEntity), and Playlists

data class TrackWithDetails(
    @Embedded val track: TrackEntity,
    @Relation(
        parentColumn = "artistId",
        entityColumn = "id"
    )
    val artistEntity: ArtistEntity?,
    @Relation(
        parentColumn = "albumId",
        entityColumn = "id"
    )
    val albumEntity: AlbumEntity?
)

data class AlbumWithTracks(
    @Embedded val album: AlbumEntity,
    @Relation(
        parentColumn = "artistId",
        entityColumn = "id"
    )
    val artist: ArtistEntity?,
    @Relation(
        parentColumn = "id",
        entityColumn = "albumId"
    )
    val tracks: List<TrackEntity>
)

data class ArtistWithDiscography(
    @Embedded val artist: ArtistEntity,
    @Relation(
        entity = AlbumEntity::class,
        parentColumn = "id",
        entityColumn = "artistId"
    )
    val albums: List<AlbumWithTracks>,
    @Relation(
        parentColumn = "id",
        entityColumn = "artistId"
    )
    val tracks: List<TrackEntity>
)

data class PlaylistWithTracks(
    @Embedded val playlist: PlaylistEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = PlaylistTrackCrossRef::class,
            parentColumn = "playlistId",
            entityColumn = "trackId"
        )
    )
    val tracks: List<TrackEntity>
)

// Aggregate projection models for reactive UI lists

data class ArtistSummary(
    @Embedded val artist: ArtistEntity,
    val albumCount: Int,
    val trackCount: Int,
    val offlineTrackCount: Int
)

data class AlbumSummary(
    @Embedded val album: AlbumEntity,
    val artistName: String,
    val trackCount: Int,
    val totalDurationMs: Long,
    val offlineTrackCount: Int
)

data class PlaylistSummary(
    @Embedded val playlist: PlaylistEntity,
    val trackCount: Int,
    val totalDurationMs: Long,
    val offlineTrackCount: Int
)

data class PlaylistTrackItem(
    @Embedded val track: TrackEntity,
    val position: Int
)
