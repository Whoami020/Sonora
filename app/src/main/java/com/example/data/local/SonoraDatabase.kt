package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ArtistEntity::class,
        AlbumEntity::class,
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class
    ],
    version = 2,
    exportSchema = false
)
abstract class SonoraDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun albumDao(): AlbumDao
    abstract fun artistDao(): ArtistDao
    abstract fun playlistDao(): PlaylistDao

    companion object {
        @Volatile
        private var INSTANCE: SonoraDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `artists` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `genre` TEXT NOT NULL,
                        `coverKey` TEXT NOT NULL,
                        `bio` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_artists_name` ON `artists` (`name`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `albums` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artistId` INTEGER NOT NULL,
                        `releaseYear` INTEGER NOT NULL,
                        `genre` TEXT NOT NULL,
                        `coverKey` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`artistId`) REFERENCES `artists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_albums_artistId` ON `albums` (`artistId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_albums_title_artistId` ON `albums` (`title`, `artistId`)"
                )

                db.execSQL("ALTER TABLE `tracks` ADD COLUMN `artistId` INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE `tracks` ADD COLUMN `albumId` INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE `tracks` ADD COLUMN `trackNumber` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_artistId` ON `tracks` (`artistId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_albumId` ON `tracks` (`albumId`)")

                // Backfill artists and albums from existing tracks
                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO artists (name, genre, coverKey, bio, createdAt)
                    SELECT DISTINCT artist, genre, coverKey, '', $now FROM tracks
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE tracks
                    SET artistId = (SELECT id FROM artists WHERE artists.name = tracks.artist LIMIT 1)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO albums (title, artistId, releaseYear, genre, coverKey, createdAt)
                    SELECT DISTINCT album, artistId, 2025, genre, coverKey, $now
                    FROM tracks
                    WHERE artistId IS NOT NULL
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE tracks
                    SET albumId = (
                        SELECT id FROM albums
                        WHERE albums.title = tracks.album AND albums.artistId = tracks.artistId
                        LIMIT 1
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): SonoraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SonoraDatabase::class.java,
                    "sonora_music.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
