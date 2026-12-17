package com.labib.apexamp.library.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.labib.apexamp.library.db.AlbumArtistSummary
import com.labib.apexamp.library.db.AlbumSummary
import com.labib.apexamp.library.db.ApexAmpDatabase
import com.labib.apexamp.library.db.ArtistSummary
import com.labib.apexamp.library.db.FolderTrackSummary
import com.labib.apexamp.library.db.FtsQuerySanitizer
import com.labib.apexamp.library.db.GenreSummary
import com.labib.apexamp.library.db.MusicFolderEntity
import com.labib.apexamp.library.db.PlaylistEntity
import com.labib.apexamp.library.db.PlaylistSummary
import com.labib.apexamp.library.db.TrackEntity
import com.labib.apexamp.library.db.YearSummary
import com.labib.apexamp.library.parser.M3uPlaylistExporter
import com.labib.apexamp.library.parser.M3uPlaylistParser
import com.labib.apexamp.library.scanner.LibraryScanner
import com.labib.apexamp.library.scanner.ScanProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

class LibraryRepository(
  private val context: Context,
  private val db: ApexAmpDatabase,
  private val scanner: LibraryScanner,
) {
  val scanProgress: StateFlow<ScanProgress> = scanner.progress

  fun observeTrackCount(): Flow<Int> = db.trackDao().observeTrackCount()

  fun observeFolders(): Flow<List<MusicFolderEntity>> = db.musicFolderDao().observeFolders()

  fun observeFolderSummaries(): Flow<List<FolderTrackSummary>> = db.trackDao().observeFolderSummaries()

  fun observeAlbums(): Flow<List<AlbumSummary>> = db.trackDao().observeAlbums()

  fun observeArtists(): Flow<List<ArtistSummary>> = db.trackDao().observeArtists()

  fun observeGenres(): Flow<List<GenreSummary>> = db.trackDao().observeGenres()

  fun observeYears(): Flow<List<YearSummary>> = db.trackDao().observeYears()

  fun observeAlbumArtists(): Flow<List<AlbumArtistSummary>> = db.trackDao().observeAlbumArtists()

  fun observePlaylists(): Flow<List<PlaylistSummary>> = db.playlistDao().observePlaylists()

  fun pagedAllTracks(sortOrder: TrackSortOrder = TrackSortOrder.TITLE): Flow<PagingData<TrackEntity>> =
    Pager(
      config = PagingConfig(pageSize = 60, prefetchDistance = 20, enablePlaceholders = false),
      pagingSourceFactory = {
        when (sortOrder) {
          TrackSortOrder.ARTIST -> db.trackDao().pagedAllTracksArtistAsc()
          TrackSortOrder.ALBUM -> db.trackDao().pagedAllTracksAlbumAsc()
          TrackSortOrder.DATE_ADDED,
          TrackSortOrder.DATE_MODIFIED -> db.trackDao().pagedAllTracksDateAddedDesc()
          TrackSortOrder.DURATION -> db.trackDao().pagedAllTracksDurationDesc()
          TrackSortOrder.QUALITY -> db.trackDao().pagedAllTracksQualityDesc()
          TrackSortOrder.PLAY_COUNT -> db.trackDao().pagedAllTracksPlayCountDesc()
          TrackSortOrder.TRACK_NUM,
          TrackSortOrder.DISC_AND_TRACK -> db.trackDao().pagedAllTracksTrackNumAsc()
          else -> db.trackDao().pagedAllTracks()
        }
      },
    ).flow

  suspend fun getMostPlayed(limit: Int = 200): List<TrackEntity> =
    db.trackDao().getMostPlayed(limit)

  suspend fun getRecentlyPlayed(limit: Int = 200): List<TrackEntity> =
    db.trackDao().getRecentlyPlayed(limit)

  suspend fun getLongTracks(minDurationMs: Long = 300_000L, limit: Int = 500): List<TrackEntity> =
    db.trackDao().getLongTracks(minDurationMs, limit)

  suspend fun getRecentlyAdded(limit: Int = 200): List<TrackEntity> =
    db.trackDao().getRecentlyAdded(limit)

  suspend fun getTracksByYear(year: Int): List<TrackEntity> =
    db.trackDao().getTracksByYear(year)

  suspend fun getTracksByAlbumArtist(albumArtist: String): List<TrackEntity> =
    db.trackDao().getTracksByAlbumArtist(albumArtist)

  suspend fun getTracksByFolder(folderPath: String): List<TrackEntity> =
    db.trackDao().getTracksByFolder(folderPath)

  suspend fun getTracksByAlbum(album: String): List<TrackEntity> =
    db.trackDao().getTracksByAlbum(album)

  suspend fun getTracksByArtist(artist: String): List<TrackEntity> =
    db.trackDao().getTracksByArtist(artist)

  suspend fun getTracksByGenre(genre: String): List<TrackEntity> =
    db.trackDao().getTracksByGenre(genre)

  suspend fun getPlaylistTracks(playlistId: Long): List<TrackEntity> =
    db.playlistDao().getPlaylistTracks(playlistId)

  suspend fun getAllTracksSnapshot(limit: Int = 5000): List<TrackEntity> =
    db.trackDao().getAllTracksLimited(limit)

  suspend fun searchTracks(rawQuery: String, limit: Int = 200): List<TrackEntity> {
    val sanitized = FtsQuerySanitizer.sanitize(rawQuery)
    if (sanitized.isEmpty()) return emptyList()
    return db.trackDao().searchTracksFts(sanitized, limit)
  }

  suspend fun addMusicFolderAndScan(treeUri: Uri): ScanProgress {
    val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrDefault("Music")
    val displayName = docId.substringAfter(':').ifBlank { "Music" }
    db.musicFolderDao().upsertFolder(
      MusicFolderEntity(
        treeUri = treeUri.toString(),
        displayName = displayName,
        enabled = true,
      ),
    )
    return scanner.scanAllEnabledFolders()
  }

  suspend fun setFolderEnabled(treeUri: String, enabled: Boolean) {
    db.musicFolderDao().setEnabled(treeUri, enabled)
  }

  suspend fun removeFolder(treeUri: String) {
    db.musicFolderDao().deleteFolder(treeUri)
  }

  suspend fun rescanLibrary(): ScanProgress = scanner.scanAllEnabledFolders()

  suspend fun createPlaylist(name: String): Long {
    val clean = name.trim().ifBlank { "New Playlist" }
    val now = System.currentTimeMillis()
    return db.playlistDao().insertPlaylist(
      PlaylistEntity(name = clean, createdAtMs = now, updatedAtMs = now),
    )
  }

  suspend fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
    if (trackId <= 0L) return
    db.playlistDao().appendTrack(playlistId, trackId, System.currentTimeMillis())
  }

  suspend fun deletePlaylist(playlistId: Long) {
    db.playlistDao().deletePlaylist(playlistId)
  }

  suspend fun importM3u8FromUri(uri: Uri, playlistName: String): Long? = withContext(Dispatchers.IO) {
    val raw = context.contentResolver.openInputStream(uri)?.use {
      String(it.readBytes(), StandardCharsets.UTF_8)
    } ?: return@withContext null
    val entries = M3uPlaylistParser.parse(raw)
    if (entries.isEmpty()) return@withContext null

    val all = db.trackDao().getAllTracksLimited(50000)
    val byUri = all.associateBy { it.uri }
    val byPath = all.associateBy { "${it.folderPath}/${it.displayName}".lowercase() }
    val byName = all.associateBy { it.displayName.lowercase() }

    val ids = entries.mapNotNull { e ->
      if (e.isUri) {
        byUri[e.rawLocation]?.id
      } else {
        val rel = e.normalizedRelativePath?.lowercase() ?: return@mapNotNull null
        byPath.entries.firstOrNull { (k, _) -> k.endsWith("/$rel") || k == rel }?.value?.id
          ?: byName[rel.substringAfterLast('/')]?.id
      }
    }.distinct()
    if (ids.isEmpty()) return@withContext null

    val now = System.currentTimeMillis()
    val plId = db.playlistDao().insertPlaylist(
      PlaylistEntity(
        name = playlistName.trim().ifBlank { "Imported Playlist" },
        sourceUri = uri.toString(),
        createdAtMs = now,
        updatedAtMs = now,
      ),
    )
    db.playlistDao().replacePlaylistTracks(plId, ids, now)
    plId
  }

  suspend fun exportPlaylistToM3u8(playlistId: Long, destUri: Uri): Boolean = withContext(Dispatchers.IO) {
    val tracks = db.playlistDao().getPlaylistTracks(playlistId)
    val content = M3uPlaylistExporter.export(tracks)
    runCatching {
      context.contentResolver.openOutputStream(destUri, "wt")?.use { out ->
        out.write(content.toByteArray(StandardCharsets.UTF_8))
      } != null
    }.getOrDefault(false)
  }

  suspend fun recordTrackPlayed(trackId: Long) {
    if (trackId > 0L) {
      db.trackDao().recordPlay(trackId, System.currentTimeMillis())
    }
  }
}
