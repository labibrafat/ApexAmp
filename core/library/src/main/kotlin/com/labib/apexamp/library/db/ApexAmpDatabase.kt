package com.labib.apexamp.library.db

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers

@Database(
  entities = [
    TrackEntity::class,
    TrackFtsEntity::class,
    TrackWaveformEntity::class,
    TrackLyricsEntity::class,
    MusicFolderEntity::class,
    PlaylistEntity::class,
    PlaylistTrackEntity::class,
  ],
  version = 2,
  exportSchema = true,
)
abstract class ApexAmpDatabase : RoomDatabase() {
  abstract fun trackDao(): TrackDao
  abstract fun waveformDao(): WaveformDao
  abstract fun lyricsDao(): LyricsDao
  abstract fun musicFolderDao(): MusicFolderDao
  abstract fun playlistDao(): PlaylistDao

  companion object {
    private const val DB_NAME = "apexamp_library.db"

    val MIGRATION_1_2 = object : Migration(1, 2) {
      override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `track_lyrics` (
            `track_id` INTEGER NOT NULL,
            `raw_lyrics` TEXT NOT NULL,
            `source` TEXT NOT NULL,
            `lrc_uri` TEXT,
            `updated_at_ms` INTEGER NOT NULL,
            PRIMARY KEY(`track_id`),
            FOREIGN KEY(`track_id`) REFERENCES `tracks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
          )
          """.trimIndent(),
        )
      }
    }

    @Volatile
    private var instance: ApexAmpDatabase? = null

    fun create(context: Context): ApexAmpDatabase =
      instance ?: synchronized(this) {
        instance ?: buildDatabase(context.applicationContext).also { instance = it }
      }

    private fun buildDatabase(appContext: Context): ApexAmpDatabase {
      val dbFile = appContext.getDatabasePath(DB_NAME)
      return Room.databaseBuilder<ApexAmpDatabase>(
        context = appContext,
        name = dbFile.absolutePath,
      )
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addMigrations(MIGRATION_1_2)
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()
    }

    fun createInMemory(): ApexAmpDatabase =
      Room.inMemoryDatabaseBuilder<ApexAmpDatabase>()
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
  }
}
