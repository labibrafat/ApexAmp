package com.labib.apexamp.library.scanner

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.labib.apexamp.library.db.ApexAmpDatabase
import com.labib.apexamp.library.db.PlaylistEntity
import com.labib.apexamp.library.db.TrackEntity
import com.labib.apexamp.library.db.TrackLyricsEntity
import com.labib.apexamp.library.db.TrackSourceType
import com.labib.apexamp.library.parser.CueSheetParser
import com.labib.apexamp.library.parser.M3uPlaylistParser
import com.labib.apexamp.nativebridge.AudioFileProbeResult
import com.labib.apexamp.nativebridge.NativeAudioBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

data class ScanProgress(
  val isScanning: Boolean = false,
  val scannedFiles: Int = 0,
  val indexedTracks: Int = 0,
  val cueSheetsFound: Int = 0,
  val playlistsFound: Int = 0,
  val currentFolder: String = "",
  val lastError: String? = null,
)

class LibraryScanner(
  private val context: Context,
  private val db: ApexAmpDatabase,
) {
  private val _progress = MutableStateFlow(ScanProgress())
  val progress: StateFlow<ScanProgress> = _progress.asStateFlow()

  private data class SafEntry(
    val docId: String,
    val uriString: String,
    val displayName: String,
    val folderPath: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
  )

  private data class MediaStoreHint(
    val title: String,
    val artist: String,
    val album: String,
    val trackNumber: Int,
    val year: Int,
    val durationMs: Long,
    val albumArtUri: String?,
  )

  suspend fun scanAllEnabledFolders(): ScanProgress = withContext(Dispatchers.IO) {
    if (_progress.value.isScanning) {
      return@withContext _progress.value
    }
    _progress.value = ScanProgress(isScanning = true, currentFolder = "Starting scan...")
    try {
      val folders = db.musicFolderDao().getEnabledFolders()
        .sortedBy { runCatching { DocumentsContract.getTreeDocumentId(Uri.parse(it.treeUri)).count { c -> c == '/' } }.getOrDefault(0) }
      val existing = db.trackDao().getExistingFingerprints()
        .associateBy { it.uri to it.cueTrackNumber }
      val mediaHints = loadMediaStoreHints()

      val seenKeys = HashSet<Pair<String, Int>>(existing.size.coerceAtLeast(256))
      val seenDocIds = HashSet<Pair<String, Int>>(existing.size.coerceAtLeast(256))
      val pendingUpserts = ArrayList<TrackEntity>(BATCH_SIZE)
      val pendingLrcLinks = ArrayList<Pair<String, String>>()
      val cueReferencedFiles = HashSet<Pair<String, String>>()
      val parsedPlaylists = mutableListOf<Triple<String, String, List<com.labib.apexamp.library.parser.M3uEntry>>>()

      var scannedFiles = 0
      var indexedTracks = 0
      var cueCount = 0
      var playlistCount = 0

      for (folder in folders) {
        val treeUri = Uri.parse(folder.treeUri)
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootName = folder.displayName.ifBlank { deriveTreeDisplayName(treeUri) }

        val folderTracksCountBefore = indexedTracks
        val audioByFolder = mutableMapOf<Pair<String, String>, SafEntry>()
        val folderCoverArt = mutableMapOf<String, String>()
        val folderLrcByStem = mutableMapOf<Pair<String, String>, String>()
        val cueEntries = mutableListOf<SafEntry>()
        val m3uEntries = mutableListOf<SafEntry>()

        // Iterative BFS using DocumentsContract cursor projections (zero DocumentFile overhead)
        val queue = ArrayDeque<Pair<String, String>>()
        queue.addLast(rootDocId to rootName)

        val projection = arrayOf(
          DocumentsContract.Document.COLUMN_DOCUMENT_ID,
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
          DocumentsContract.Document.COLUMN_MIME_TYPE,
          DocumentsContract.Document.COLUMN_SIZE,
          DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )

        while (queue.isNotEmpty()) {
          val (docId, folderPath) = queue.removeFirst()
          _progress.value = _progress.value.copy(currentFolder = folderPath)

          val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
          runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
              val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
              val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
              val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
              val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
              val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

              while (cursor.moveToNext()) {
                val childId = cursor.getString(idCol) ?: continue
                val name = cursor.getString(nameCol) ?: continue
                val mime = cursor.getString(mimeCol) ?: ""
                if (name.startsWith(".")) continue

                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                  queue.addLast(childId to "$folderPath/$name")
                  continue
                }

                scannedFiles += 1
                val ext = name.substringAfterLast('.', "").lowercase()
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId).toString()
                val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                val mod = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) else 0L
                val entry = SafEntry(childId, docUri, name, folderPath, size, mod)

                when (ext) {
                  "wav", "mp3", "flac" -> {
                    audioByFolder[folderPath to name.lowercase()] = entry
                  }
                  "jpg", "jpeg", "png", "webp" -> {
                    val lowerName = name.lowercase()
                    if (lowerName.startsWith("cover.") ||
                      lowerName.startsWith("folder.") ||
                      lowerName.startsWith("front.") ||
                      lowerName.startsWith("album.")
                    ) {
                      folderCoverArt.putIfAbsent(folderPath, docUri)
                    }
                  }
                  "cue" -> {
                    cueEntries += entry
                  }
                  "m3u", "m3u8" -> {
                    m3uEntries += entry
                  }
                  "lrc" -> {
                    val stem = name.substringBeforeLast('.').lowercase()
                    folderLrcByStem[folderPath to stem] = docUri
                  }
                }
              }
            }
          }
        }

        // First resolve CUE sheets so we know which monolithic audio files are split into virtual tracks
        for (cueSaf in cueEntries) {
          val rawText = readTextFromUri(Uri.parse(cueSaf.uriString)) ?: continue
          val parsed = CueSheetParser.parse(rawText)
          if (parsed.tracks.isEmpty()) continue
          cueCount += 1

          val audioInfoCache = mutableMapOf<String, AudioFileProbeResult?>()
          for (cueTrack in parsed.tracks) {
            val targetKey = cueSaf.folderPath to cueTrack.referencedFileName.lowercase()
            val audioEntry = audioByFolder[targetKey] ?: continue
            cueReferencedFiles += targetKey

            val probe = audioInfoCache.getOrPut(audioEntry.uriString) {
              probeSafFile(Uri.parse(audioEntry.uriString))
            } ?: continue

            val docKey = audioEntry.docId to cueTrack.trackNumber
            if (!seenDocIds.add(docKey)) continue
            val key = audioEntry.uriString to cueTrack.trackNumber
            seenKeys += key

            val existingRow = existing[key]
            if (existingRow != null &&
              existingRow.lastModifiedMs == audioEntry.lastModifiedMs &&
              existingRow.fileSizeBytes == audioEntry.sizeBytes
            ) {
              indexedTracks += 1
              continue
            }

            val startSample = CueSheetParser.frames75ToSampleFrame(cueTrack.index01Frames75, probe.sampleRateHz)
            val rawEndSample = cueTrack.endFrames75?.let {
              CueSheetParser.frames75ToSampleFrame(it, probe.sampleRateHz)
            } ?: probe.totalFrames
            val endSample = rawEndSample.coerceAtMost(probe.totalFrames.coerceAtLeast(startSample))
            val durationMs = if (probe.sampleRateHz > 0 && endSample > startSample) {
              ((endSample - startSample) * 1000L) / probe.sampleRateHz
            } else {
              probe.durationMs
            }

            val hint = mediaHints[audioEntry.displayName.lowercase() to audioEntry.sizeBytes]
            val trackEntity = TrackEntity(
              id = existingRow?.id ?: 0L,
              uri = audioEntry.uriString,
              sourceType = TrackSourceType.CUE_SUBTRACK,
              cueSheetUri = cueSaf.uriString,
              cueTrackNumber = cueTrack.trackNumber,
              startFrame = startSample,
              endFrame = endSample,
              title = cueTrack.title,
              artist = cueTrack.performer.ifBlank { probe.artist.ifBlank { "Unknown Artist" } },
              albumArtist = parsed.albumPerformer.ifBlank { probe.albumArtist },
              album = parsed.albumTitle.ifBlank { probe.album.ifBlank { cueSaf.folderPath.substringAfterLast('/') } },
              genre = parsed.genre.ifBlank { probe.genre },
              year = if (parsed.year > 0) parsed.year else probe.year,
              trackNumber = cueTrack.trackNumber,
              discNumber = probe.discNumber,
              durationMs = durationMs,
              folderPath = audioEntry.folderPath,
              displayName = audioEntry.displayName,
              fileSizeBytes = audioEntry.sizeBytes,
              lastModifiedMs = audioEntry.lastModifiedMs,
              sampleRateHz = probe.sampleRateHz,
              bitDepth = probe.nativeBitDepth,
              channels = probe.channels,
              codecName = probe.codecName,
              isLossless = probe.isLossless,
              albumArtUri = hint?.albumArtUri ?: folderCoverArt[audioEntry.folderPath],
              replayGainTrackDb = if (probe.hasReplayGainTrack) probe.replayGainTrackDb else null,
              replayGainAlbumDb = if (probe.hasReplayGainAlbum) probe.replayGainAlbumDb else null,
              dateAddedMs = System.currentTimeMillis(),
            )
            pendingUpserts += trackEntity
            indexedTracks += 1
            if (pendingUpserts.size >= BATCH_SIZE) {
              flushBatch(pendingUpserts)
            }
          }
        }

        // Now process regular audio files (excluding files already split by valid CUE sheets)
        for ((folderFileKey, entry) in audioByFolder) {
          if (folderFileKey in cueReferencedFiles) continue
          // Deduplicate by canonical SAF documentId so overlapping enabled folders never index a file twice
          if (!seenDocIds.add(entry.docId to 0)) continue
          val key = entry.uriString to 0
          seenKeys += key

          val stem = entry.displayName.substringBeforeLast('.').lowercase()
          folderLrcByStem[entry.folderPath to stem]?.let { lrcUri ->
            pendingLrcLinks += (entry.uriString to lrcUri)
          }

          val existingRow = existing[key]
          if (existingRow != null &&
            existingRow.lastModifiedMs == entry.lastModifiedMs &&
            existingRow.fileSizeBytes == entry.sizeBytes
          ) {
            indexedTracks += 1
            continue
          }

          val probe = probeSafFile(Uri.parse(entry.uriString)) ?: continue
          val hint = mediaHints[entry.displayName.lowercase() to entry.sizeBytes]
          val retrieverFallback = if (probe.title.isBlank() && hint == null) {
            readFallbackRetriever(Uri.parse(entry.uriString))
          } else {
            null
          }

          val resolvedTitle = probe.title
            .ifBlank { hint?.title.orEmpty() }
            .ifBlank { retrieverFallback?.title.orEmpty() }
            .ifBlank { entry.displayName.substringBeforeLast('.') }
          val resolvedArtist = probe.artist
            .ifBlank { hint?.artist.orEmpty() }
            .ifBlank { retrieverFallback?.artist.orEmpty() }
            .ifBlank { "Unknown Artist" }
          val resolvedAlbum = probe.album
            .ifBlank { hint?.album.orEmpty() }
            .ifBlank { retrieverFallback?.album.orEmpty() }
            .ifBlank { entry.folderPath.substringAfterLast('/') }

          pendingUpserts += TrackEntity(
            id = existingRow?.id ?: 0L,
            uri = entry.uriString,
            sourceType = TrackSourceType.FILE,
            cueSheetUri = null,
            cueTrackNumber = 0,
            startFrame = 0L,
            endFrame = 0L,
            title = resolvedTitle,
            artist = resolvedArtist,
            albumArtist = probe.albumArtist,
            album = resolvedAlbum,
            genre = probe.genre.ifBlank { retrieverFallback?.genre.orEmpty() },
            year = when {
              probe.year > 0 -> probe.year
              (hint?.year ?: 0) > 0 -> hint!!.year
              else -> retrieverFallback?.year ?: 0
            },
            trackNumber = if (probe.trackNumber > 0) probe.trackNumber else (hint?.trackNumber ?: 0),
            discNumber = probe.discNumber,
            durationMs = if (probe.durationMs > 0) probe.durationMs else (hint?.durationMs ?: 0L),
            folderPath = entry.folderPath,
            displayName = entry.displayName,
            fileSizeBytes = entry.sizeBytes,
            lastModifiedMs = entry.lastModifiedMs,
            sampleRateHz = probe.sampleRateHz,
            bitDepth = probe.nativeBitDepth,
            channels = probe.channels,
            codecName = probe.codecName,
            isLossless = probe.isLossless,
            albumArtUri = hint?.albumArtUri ?: folderCoverArt[entry.folderPath],
            replayGainTrackDb = if (probe.hasReplayGainTrack) probe.replayGainTrackDb else null,
            replayGainAlbumDb = if (probe.hasReplayGainAlbum) probe.replayGainAlbumDb else null,
            dateAddedMs = System.currentTimeMillis(),
          )
          indexedTracks += 1

          if (pendingUpserts.size >= BATCH_SIZE) {
            flushBatch(pendingUpserts)
          }
          if (indexedTracks % 25 == 0) {
            _progress.value = _progress.value.copy(
              scannedFiles = scannedFiles,
              indexedTracks = indexedTracks,
              cueSheetsFound = cueCount,
              playlistsFound = playlistCount,
            )
          }
        }

        // Parse M3U/M3U8 playlists in folder
        for (m3uSaf in m3uEntries) {
          val rawText = readTextFromUri(Uri.parse(m3uSaf.uriString)) ?: continue
          val entries = M3uPlaylistParser.parse(rawText)
          if (entries.isNotEmpty()) {
            playlistCount += 1
            parsedPlaylists += Triple(
              m3uSaf.displayName.substringBeforeLast('.'),
              m3uSaf.uriString,
              entries,
            )
          }
        }

        val folderTracksDelta = indexedTracks - folderTracksCountBefore
        db.musicFolderDao().updateScanStats(
          treeUri = folder.treeUri,
          scannedMs = System.currentTimeMillis(),
          trackCount = folderTracksDelta,
        )
      }

      if (pendingUpserts.isNotEmpty()) {
        flushBatch(pendingUpserts)
      }

      if (pendingLrcLinks.isNotEmpty()) {
        val now = System.currentTimeMillis()
        for ((audioUri, lrcUri) in pendingLrcLinks) {
          val trackId = db.trackDao().findIdByUriAndCue(audioUri, 0) ?: continue
          val existingLyrics = db.lyricsDao().getLyrics(trackId)
          if (existingLyrics == null || existingLyrics.lrcUri != lrcUri) {
            db.lyricsDao().upsertLyrics(
              TrackLyricsEntity(
                trackId = trackId,
                rawLyrics = "",
                source = "LRC",
                lrcUri = lrcUri,
                updatedAtMs = now,
              ),
            )
          }
        }
      }

      // Remove tracks deleted from enabled folders or shadowed by CUE sheets
      val staleIds = existing.entries
        .filter { (key, _) -> key !in seenKeys }
        .map { it.value.id }
      staleIds.chunked(BATCH_SIZE).forEach { chunk ->
        db.trackDao().deleteByIds(chunk)
      }

      // Materialize discovered M3U8 playlists against indexed tracks
      if (parsedPlaylists.isNotEmpty()) {
        materializePlaylists(parsedPlaylists)
      }

      val done = ScanProgress(
        isScanning = false,
        scannedFiles = scannedFiles,
        indexedTracks = indexedTracks,
        cueSheetsFound = cueCount,
        playlistsFound = playlistCount,
        currentFolder = "",
      )
      _progress.value = done
      done
    } catch (t: Throwable) {
      val err = ScanProgress(
        isScanning = false,
        lastError = t.message ?: "Scan failed",
      )
      _progress.value = err
      err
    }
  }

  private suspend fun flushBatch(batch: MutableList<TrackEntity>) {
    if (batch.isEmpty()) return
    db.trackDao().upsertTracks(batch.toList())
    batch.clear()
  }

  private suspend fun materializePlaylists(
    playlists: List<Triple<String, String, List<com.labib.apexamp.library.parser.M3uEntry>>>,
  ) {
    val allTracks = db.trackDao().getAllTracksLimited(limit = 50000)
    val byUri = allTracks.associateBy { it.uri }
    val bySuffix = allTracks.associateBy { "${it.folderPath}/${it.displayName}".lowercase() }
    val byDisplay = allTracks.associateBy { it.displayName.lowercase() }

    val now = System.currentTimeMillis()
    for ((name, sourceUri, entries) in playlists) {
      val resolvedIds = entries.mapNotNull { entry ->
        if (entry.isUri) {
          byUri[entry.rawLocation]?.id
        } else {
          val rel = entry.normalizedRelativePath?.lowercase() ?: return@mapNotNull null
          bySuffix.entries.firstOrNull { (k, _) -> k.endsWith("/$rel") || k == rel }?.value?.id
            ?: byDisplay[rel.substringAfterLast('/')]?.id
        }
      }.distinct()
      if (resolvedIds.isEmpty()) continue

      val existingPlaylist = db.playlistDao().findByName(name)
      val playlistId = existingPlaylist?.id ?: db.playlistDao().insertPlaylist(
        PlaylistEntity(
          name = name,
          sourceUri = sourceUri,
          createdAtMs = now,
          updatedAtMs = now,
        ),
      )
      db.playlistDao().replacePlaylistTracks(playlistId, resolvedIds, now)
    }
  }

  private fun probeSafFile(uri: Uri): AudioFileProbeResult? = runCatching {
    context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
      NativeAudioBridge.nativeProbeFile(pfd.detachFd())
    }
  }.getOrNull()

  private fun readTextFromUri(uri: Uri): String? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { input ->
      val bytes = input.readBytes()
      if (bytes.size > 4 * 1024 * 1024) return null
      String(bytes, StandardCharsets.UTF_8)
    }
  }.getOrNull()

  private data class RetrieverTags(
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val year: Int,
  )

  private fun readFallbackRetriever(uri: Uri): RetrieverTags? {
    val r = MediaMetadataRetriever()
    return try {
      r.setDataSource(context, uri)
      RetrieverTags(
        title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty(),
        artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty(),
        album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty(),
        genre = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE).orEmpty(),
        year = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)?.take(4)?.toIntOrNull() ?: 0,
      )
    } catch (_: Exception) {
      null
    } finally {
      runCatching { r.release() }
    }
  }

  private fun loadMediaStoreHints(): Map<Pair<String, Long>, MediaStoreHint> {
    val perm = if (Build.VERSION.SDK_INT >= 33) {
      Manifest.permission.READ_MEDIA_AUDIO
    } else {
      Manifest.permission.READ_EXTERNAL_STORAGE
    }
    if (ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED) {
      return emptyMap()
    }
    val map = HashMap<Pair<String, Long>, MediaStoreHint>(1024)
    val projection = arrayOf(
      MediaStore.Audio.Media.DISPLAY_NAME,
      MediaStore.Audio.Media.SIZE,
      MediaStore.Audio.Media.TITLE,
      MediaStore.Audio.Media.ARTIST,
      MediaStore.Audio.Media.ALBUM,
      MediaStore.Audio.Media.ALBUM_ID,
      MediaStore.Audio.Media.TRACK,
      MediaStore.Audio.Media.YEAR,
      MediaStore.Audio.Media.DURATION,
    )
    runCatching {
      context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        projection,
        "${MediaStore.Audio.Media.IS_MUSIC} != 0",
        null,
        null,
      )?.use { c ->
        val nameCol = c.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
        val sizeCol = c.getColumnIndex(MediaStore.Audio.Media.SIZE)
        val titleCol = c.getColumnIndex(MediaStore.Audio.Media.TITLE)
        val artistCol = c.getColumnIndex(MediaStore.Audio.Media.ARTIST)
        val albumCol = c.getColumnIndex(MediaStore.Audio.Media.ALBUM)
        val albumIdCol = c.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
        val trackCol = c.getColumnIndex(MediaStore.Audio.Media.TRACK)
        val yearCol = c.getColumnIndex(MediaStore.Audio.Media.YEAR)
        val durCol = c.getColumnIndex(MediaStore.Audio.Media.DURATION)
        val artBase = Uri.parse("content://media/external/audio/albumart")

        while (c.moveToNext()) {
          val disp = if (nameCol >= 0) c.getString(nameCol) else null
          val size = if (sizeCol >= 0) c.getLong(sizeCol) else 0L
          if (disp.isNullOrBlank() || size <= 0L) continue
          val albumId = if (albumIdCol >= 0) c.getLong(albumIdCol) else 0L
          val artUri = if (albumId > 0L) ContentUris.withAppendedId(artBase, albumId).toString() else null
          val rawTrack = if (trackCol >= 0) c.getInt(trackCol) else 0
          map[disp.lowercase() to size] = MediaStoreHint(
            title = if (titleCol >= 0) c.getString(titleCol).orEmpty() else "",
            artist = if (artistCol >= 0) c.getString(artistCol).orEmpty() else "",
            album = if (albumCol >= 0) c.getString(albumCol).orEmpty() else "",
            trackNumber = rawTrack % 1000,
            year = if (yearCol >= 0) c.getInt(yearCol) else 0,
            durationMs = if (durCol >= 0) c.getLong(durCol) else 0L,
            albumArtUri = artUri,
          )
        }
      }
    }
    return map
  }

  private fun deriveTreeDisplayName(treeUri: Uri): String {
    val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrDefault("")
    return docId.substringAfter(':').ifBlank { "Music" }
  }

  companion object {
    private const val BATCH_SIZE = 500
  }
}
