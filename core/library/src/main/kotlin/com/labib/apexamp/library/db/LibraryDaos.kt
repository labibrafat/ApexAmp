package com.labib.apexamp.library.db

import androidx.paging.PagingSource
import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.DaoReturnTypeConverters
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import androidx.room3.paging.PagingSourceDaoReturnTypeConverter
import kotlinx.coroutines.flow.Flow

data class TrackFingerprintRow(
  val id: Long,
  val uri: String,
  @ColumnInfo(name = "cue_track_number")
  val cueTrackNumber: Int,
  @ColumnInfo(name = "last_modified_ms")
  val lastModifiedMs: Long,
  @ColumnInfo(name = "file_size_bytes")
  val fileSizeBytes: Long,
)

data class AlbumSummary(
  val album: String,
  val artist: String,
  @ColumnInfo(name = "track_count")
  val trackCount: Int,
  @ColumnInfo(name = "total_duration_ms")
  val totalDurationMs: Long = 0L,
  val year: Int = 0,
  @ColumnInfo(name = "album_art_uri")
  val albumArtUri: String?,
)

data class ArtistSummary(
  val artist: String,
  @ColumnInfo(name = "album_count")
  val albumCount: Int,
  @ColumnInfo(name = "track_count")
  val trackCount: Int,
  @ColumnInfo(name = "total_duration_ms")
  val totalDurationMs: Long = 0L,
  @ColumnInfo(name = "album_art_uri")
  val albumArtUri: String? = null,
)

data class GenreSummary(
  val genre: String,
  @ColumnInfo(name = "track_count")
  val trackCount: Int,
  @ColumnInfo(name = "total_duration_ms")
  val totalDurationMs: Long = 0L,
  @ColumnInfo(name = "album_art_uri")
  val albumArtUri: String? = null,
)

data class YearSummary(
  val year: Int,
  @ColumnInfo(name = "track_count")
  val trackCount: Int,
  @ColumnInfo(name = "total_duration_ms")
  val totalDurationMs: Long,
  @ColumnInfo(name = "album_art_uri")
  val albumArtUri: String?,
)

data class AlbumArtistSummary(
  @ColumnInfo(name = "album_artist")
  val albumArtist: String,
  @ColumnInfo(name = "album_count")
  val albumCount: Int,
  @ColumnInfo(name = "track_count")
  val trackCount: Int,
  @ColumnInfo(name = "total_duration_ms")
  val totalDurationMs: Long = 0L,
  @ColumnInfo(name = "album_art_uri")
  val albumArtUri: String? = null,
)

data class FolderTrackSummary(
  @ColumnInfo(name = "folder_path")
  val folderPath: String,
  @ColumnInfo(name = "track_count")
  val trackCount: Int,
)

data class PlaylistSummary(
  val id: Long,
  val name: String,
  @ColumnInfo(name = "source_uri")
  val sourceUri: String?,
  @ColumnInfo(name = "track_count")
  val trackCount: Int,
  @ColumnInfo(name = "updated_at_ms")
  val updatedAtMs: Long,
)

@Dao
@DaoReturnTypeConverters(PagingSourceDaoReturnTypeConverter::class)
interface TrackDao {
  @Query("SELECT COUNT(*) FROM tracks")
  fun observeTrackCount(): Flow<Int>

  @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
  fun pagedAllTracks(): PagingSource<Int, TrackEntity>

  @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE DESC")
  fun pagedAllTracksTitleDesc(): PagingSource<Int, TrackEntity>

  @Query("SELECT * FROM tracks ORDER BY artist COLLATE NOCASE ASC, album COLLATE NOCASE ASC, track_number ASC")
  fun pagedAllTracksArtistAsc(): PagingSource<Int, TrackEntity>

  @Query("SELECT * FROM tracks ORDER BY album COLLATE NOCASE ASC, disc_number ASC, track_number ASC, title COLLATE NOCASE ASC")
  fun pagedAllTracksAlbumAsc(): PagingSource<Int, TrackEntity>

  @Query("SELECT * FROM tracks ORDER BY date_added_ms DESC, title COLLATE NOCASE ASC")
  fun pagedAllTracksDateAddedDesc(): PagingSource<Int, TrackEntity>

  @Query("SELECT * FROM tracks ORDER BY duration_ms DESC, title COLLATE NOCASE ASC")
  fun pagedAllTracksDurationDesc(): PagingSource<Int, TrackEntity>

  @Query("SELECT * FROM tracks ORDER BY is_lossless DESC, bit_depth DESC, sample_rate_hz DESC, title COLLATE NOCASE ASC")
  fun pagedAllTracksQualityDesc(): PagingSource<Int, TrackEntity>

  @Query("SELECT * FROM tracks ORDER BY play_count DESC, title COLLATE NOCASE ASC")
  fun pagedAllTracksPlayCountDesc(): PagingSource<Int, TrackEntity>

  @Query("SELECT * FROM tracks ORDER BY disc_number ASC, track_number ASC, title COLLATE NOCASE ASC")
  fun pagedAllTracksTrackNumAsc(): PagingSource<Int, TrackEntity>

  @Query("SELECT * FROM tracks WHERE play_count > 0 ORDER BY play_count DESC, last_played_ms DESC LIMIT :limit")
  suspend fun getMostPlayed(limit: Int = 200): List<TrackEntity>

  @Query("SELECT * FROM tracks WHERE last_played_ms > 0 ORDER BY last_played_ms DESC LIMIT :limit")
  suspend fun getRecentlyPlayed(limit: Int = 200): List<TrackEntity>

  @Query("SELECT * FROM tracks WHERE duration_ms >= :minDurationMs ORDER BY duration_ms DESC LIMIT :limit")
  suspend fun getLongTracks(minDurationMs: Long = 300_000L, limit: Int = 500): List<TrackEntity>

  @Query("SELECT * FROM tracks ORDER BY date_added_ms DESC LIMIT :limit")
  suspend fun getRecentlyAdded(limit: Int = 200): List<TrackEntity>

  @Query("SELECT * FROM tracks WHERE year = :year ORDER BY album COLLATE NOCASE ASC, disc_number ASC, track_number ASC, title COLLATE NOCASE ASC")
  suspend fun getTracksByYear(year: Int): List<TrackEntity>

  @Query("SELECT * FROM tracks WHERE (album_artist = :albumArtist OR (album_artist = '' AND artist = :albumArtist)) ORDER BY album COLLATE NOCASE ASC, disc_number ASC, track_number ASC")
  suspend fun getTracksByAlbumArtist(albumArtist: String): List<TrackEntity>

  @Query("SELECT * FROM tracks WHERE folder_path = :folderPath ORDER BY track_number ASC, title COLLATE NOCASE ASC")
  suspend fun getTracksByFolder(folderPath: String): List<TrackEntity>

  @Query("SELECT * FROM tracks WHERE album = :album ORDER BY disc_number ASC, track_number ASC, title COLLATE NOCASE ASC")
  suspend fun getTracksByAlbum(album: String): List<TrackEntity>

  @Query("SELECT * FROM tracks WHERE artist = :artist ORDER BY album COLLATE NOCASE ASC, track_number ASC, title COLLATE NOCASE ASC")
  suspend fun getTracksByArtist(artist: String): List<TrackEntity>

  @Query("SELECT * FROM tracks WHERE genre = :genre ORDER BY artist COLLATE NOCASE ASC, album COLLATE NOCASE ASC, track_number ASC")
  suspend fun getTracksByGenre(genre: String): List<TrackEntity>

  @Query("SELECT * FROM tracks WHERE uri IN (:uris)")
  suspend fun getTracksByUris(uris: List<String>): List<TrackEntity>

  @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC LIMIT :limit")
  suspend fun getAllTracksLimited(limit: Int = 5000): List<TrackEntity>

  @Query(
    """
    SELECT album,
           MAX(CASE WHEN album_artist != '' THEN album_artist ELSE artist END) AS artist,
           COUNT(*) AS track_count,
           SUM(duration_ms) AS total_duration_ms,
           MAX(year) AS year,
           MAX(album_art_uri) AS album_art_uri
    FROM tracks
    WHERE album != ''
    GROUP BY album
    ORDER BY album COLLATE NOCASE ASC
    """,
  )
  fun observeAlbums(): Flow<List<AlbumSummary>>

  @Query(
    """
    SELECT artist,
           COUNT(DISTINCT album) AS album_count,
           COUNT(*) AS track_count,
           SUM(duration_ms) AS total_duration_ms,
           MAX(album_art_uri) AS album_art_uri
    FROM tracks
    WHERE artist != ''
    GROUP BY artist
    ORDER BY artist COLLATE NOCASE ASC
    """,
  )
  fun observeArtists(): Flow<List<ArtistSummary>>

  @Query(
    """
    SELECT genre,
           COUNT(*) AS track_count,
           SUM(duration_ms) AS total_duration_ms,
           MAX(album_art_uri) AS album_art_uri
    FROM tracks
    WHERE genre != ''
    GROUP BY genre
    ORDER BY genre COLLATE NOCASE ASC
    """,
  )
  fun observeGenres(): Flow<List<GenreSummary>>

  @Query(
    """
    SELECT year,
           COUNT(*) AS track_count,
           SUM(duration_ms) AS total_duration_ms,
           MAX(album_art_uri) AS album_art_uri
    FROM tracks
    WHERE year > 0
    GROUP BY year
    ORDER BY year DESC
    """,
  )
  fun observeYears(): Flow<List<YearSummary>>

  @Query(
    """
    SELECT CASE WHEN album_artist != '' THEN album_artist ELSE artist END AS album_artist,
           COUNT(DISTINCT album) AS album_count,
           COUNT(*) AS track_count,
           SUM(duration_ms) AS total_duration_ms,
           MAX(album_art_uri) AS album_art_uri
    FROM tracks
    WHERE artist != '' OR album_artist != ''
    GROUP BY 1
    ORDER BY 1 COLLATE NOCASE ASC
    """,
  )
  fun observeAlbumArtists(): Flow<List<AlbumArtistSummary>>

  @Query(
    """
    SELECT folder_path, COUNT(*) AS track_count
    FROM tracks
    GROUP BY folder_path
    ORDER BY folder_path COLLATE NOCASE ASC
    """,
  )
  fun observeFolderSummaries(): Flow<List<FolderTrackSummary>>

  @Query(
    """
    SELECT tracks.*
    FROM tracks
    JOIN tracks_fts ON tracks.id = tracks_fts.rowid
    WHERE tracks_fts MATCH :ftsQuery
    ORDER BY tracks.title COLLATE NOCASE ASC
    LIMIT :limit
    """,
  )
  suspend fun searchTracksFts(ftsQuery: String, limit: Int = 200): List<TrackEntity>

  @Query("SELECT id, uri, cue_track_number, last_modified_ms, file_size_bytes FROM tracks")
  suspend fun getExistingFingerprints(): List<TrackFingerprintRow>

  @Upsert
  suspend fun upsertTracks(tracks: List<TrackEntity>): List<Long>

  @Query("SELECT id FROM tracks WHERE uri = :uri AND cue_track_number = :cueTrackNumber LIMIT 1")
  suspend fun findIdByUriAndCue(uri: String, cueTrackNumber: Int): Long?

  @Query("DELETE FROM tracks WHERE id IN (:ids)")
  suspend fun deleteByIds(ids: List<Long>)

  @Query("DELETE FROM tracks WHERE folder_path = :folderPath OR folder_path LIKE :folderPrefix")
  suspend fun deleteByFolderPrefix(folderPath: String, folderPrefix: String)

  @Query("UPDATE tracks SET play_count = play_count + 1, last_played_ms = :playedAtMs WHERE id = :trackId")
  suspend fun recordPlay(trackId: Long, playedAtMs: Long)

  @Query("UPDATE tracks SET album_art_uri = :artUri WHERE id = :trackId")
  suspend fun updateAlbumArtUri(trackId: Long, artUri: String)

  @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): TrackEntity?
}

@Dao
interface WaveformDao {
  @Query("SELECT * FROM track_waveforms WHERE track_id = :trackId LIMIT 1")
  suspend fun getWaveform(trackId: Long): TrackWaveformEntity?

  @Query("SELECT * FROM track_waveforms WHERE track_id = :trackId LIMIT 1")
  fun observeWaveform(trackId: Long): Flow<TrackWaveformEntity?>

  @Upsert
  suspend fun upsertWaveform(entity: TrackWaveformEntity)

  @Query("SELECT COUNT(*) FROM track_waveforms WHERE track_id = :trackId")
  suspend fun countForTrack(trackId: Long): Int
}

@Dao
interface LyricsDao {
  @Query("SELECT * FROM track_lyrics WHERE track_id = :trackId LIMIT 1")
  suspend fun getLyrics(trackId: Long): TrackLyricsEntity?

  @Upsert
  suspend fun upsertLyrics(entity: TrackLyricsEntity)

  @Query("DELETE FROM track_lyrics WHERE track_id = :trackId")
  suspend fun deleteLyrics(trackId: Long)
}

@Dao
interface MusicFolderDao {
  @Query("SELECT * FROM music_folders ORDER BY display_name COLLATE NOCASE ASC")
  fun observeFolders(): Flow<List<MusicFolderEntity>>

  @Query("SELECT * FROM music_folders WHERE enabled = 1")
  suspend fun getEnabledFolders(): List<MusicFolderEntity>

  @Upsert
  suspend fun upsertFolder(folder: MusicFolderEntity)

  @Query("UPDATE music_folders SET enabled = :enabled WHERE tree_uri = :treeUri")
  suspend fun setEnabled(treeUri: String, enabled: Boolean)

  @Query("UPDATE music_folders SET last_scanned_ms = :scannedMs, track_count = :trackCount WHERE tree_uri = :treeUri")
  suspend fun updateScanStats(treeUri: String, scannedMs: Long, trackCount: Int)

  @Query("DELETE FROM music_folders WHERE tree_uri = :treeUri")
  suspend fun deleteFolder(treeUri: String)
}

@Dao
interface PlaylistDao {
  @Query(
    """
    SELECT p.id, p.name, p.source_uri, COUNT(pt.track_id) AS track_count, p.updated_at_ms
    FROM playlists p
    LEFT JOIN playlist_tracks pt ON p.id = pt.playlist_id
    GROUP BY p.id
    ORDER BY p.name COLLATE NOCASE ASC
    """,
  )
  fun observePlaylists(): Flow<List<PlaylistSummary>>

  @Query("SELECT * FROM playlists WHERE name = :name LIMIT 1")
  suspend fun findByName(name: String): PlaylistEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPlaylist(playlist: PlaylistEntity): Long

  @Query("DELETE FROM playlists WHERE id = :playlistId")
  suspend fun deletePlaylist(playlistId: Long)

  @Query(
    """
    SELECT tracks.*
    FROM tracks
    INNER JOIN playlist_tracks pt ON tracks.id = pt.track_id
    WHERE pt.playlist_id = :playlistId
    ORDER BY pt.position ASC
    """,
  )
  suspend fun getPlaylistTracks(playlistId: Long): List<TrackEntity>

  @Query("DELETE FROM playlist_tracks WHERE playlist_id = :playlistId")
  suspend fun clearPlaylistTracks(playlistId: Long)

  @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_tracks WHERE playlist_id = :playlistId")
  suspend fun maxPosition(playlistId: Long): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPlaylistTracks(entries: List<PlaylistTrackEntity>)

  @Query("UPDATE playlists SET updated_at_ms = :updatedAtMs WHERE id = :playlistId")
  suspend fun touchPlaylist(playlistId: Long, updatedAtMs: Long)

  @Transaction
  suspend fun replacePlaylistTracks(playlistId: Long, trackIds: List<Long>, updatedAtMs: Long) {
    clearPlaylistTracks(playlistId)
    if (trackIds.isNotEmpty()) {
      insertPlaylistTracks(
        trackIds.mapIndexed { idx, trackId ->
          PlaylistTrackEntity(playlistId = playlistId, position = idx, trackId = trackId)
        },
      )
    }
    touchPlaylist(playlistId, updatedAtMs)
  }

  @Transaction
  suspend fun appendTrack(playlistId: Long, trackId: Long, updatedAtMs: Long) {
    val nextPos = maxPosition(playlistId) + 1
    insertPlaylistTracks(
      listOf(PlaylistTrackEntity(playlistId = playlistId, position = nextPos, trackId = trackId)),
    )
    touchPlaylist(playlistId, updatedAtMs)
  }
}
