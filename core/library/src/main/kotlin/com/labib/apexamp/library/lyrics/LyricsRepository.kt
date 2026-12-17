package com.labib.apexamp.library.lyrics

import android.content.Context
import android.net.Uri
import android.util.LruCache
import com.labib.apexamp.library.db.LyricsDao
import com.labib.apexamp.library.db.TrackLyricsEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

class LyricsRepository(
  private val context: Context,
  private val lyricsDao: LyricsDao,
) {
  private val memoryCache = LruCache<String, ParsedLyrics>(64)

  suspend fun loadLyrics(trackId: Long, audioUri: String): ParsedLyrics? = withContext(Dispatchers.IO) {
    val cacheKey = "${trackId}_$audioUri"
    memoryCache.get(cacheKey)?.let { return@withContext it }

    if (trackId > 0L) {
      val cached = lyricsDao.getLyrics(trackId)
      if (cached != null) {
        val raw = if (cached.rawLyrics.isNotBlank()) {
          cached.rawLyrics
        } else if (!cached.lrcUri.isNullOrBlank()) {
          readUriText(cached.lrcUri).orEmpty()
        } else {
          ""
        }
        if (raw.isNotBlank()) {
          val parsed = LrcParser.parse(raw, source = cached.source)
          if (parsed.lines.isNotEmpty()) {
            memoryCache.put(cacheKey, parsed)
            return@withContext parsed
          }
        }
      }
    }

    val embedded = FlacLyricsExtractor.extract(context, audioUri)
    if (!embedded.isNullOrBlank()) {
      val parsed = LrcParser.parse(embedded, source = "Embedded")
      if (parsed.lines.isNotEmpty()) {
        if (trackId > 0L) {
          lyricsDao.upsertLyrics(
            TrackLyricsEntity(
              trackId = trackId,
              rawLyrics = embedded,
              source = "Embedded",
              lrcUri = null,
              updatedAtMs = System.currentTimeMillis(),
            ),
          )
        }
        memoryCache.put(cacheKey, parsed)
        return@withContext parsed
      }
    }

    null
  }

  private fun readUriText(uriString: String): String? = runCatching {
    context.contentResolver.openInputStream(Uri.parse(uriString))?.use { input ->
      val bytes = input.readBytes()
      if (bytes.size > 1024 * 1024) return null
      String(bytes, StandardCharsets.UTF_8)
    }
  }.getOrNull()
}
