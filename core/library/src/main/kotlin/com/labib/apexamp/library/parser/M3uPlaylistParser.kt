package com.labib.apexamp.library.parser

import com.labib.apexamp.library.db.TrackEntity
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class M3uEntry(
  val rawLocation: String,
  val normalizedRelativePath: String?,
  val isUri: Boolean,
  val extInfSeconds: Int,
  val extInfTitle: String,
)

object M3uPlaylistParser {
  private val extInfRegex = Regex("""^#EXTINF:(-?\d+(?:\.\d+)?)\s*,(.*)$""", RegexOption.IGNORE_CASE)

  fun parse(rawContent: String): List<M3uEntry> {
    val content = rawContent.removePrefix("\uFEFF")
    val entries = mutableListOf<M3uEntry>()
    var pendingSeconds = -1
    var pendingTitle = ""

    for (rawLine in content.lineSequence()) {
      val line = rawLine.trim()
      if (line.isEmpty()) continue
      if (line.startsWith("#")) {
        val match = extInfRegex.matchEntire(line)
        if (match != null) {
          pendingSeconds = match.groupValues[1].toDoubleOrNull()?.toInt() ?: -1
          pendingTitle = match.groupValues[2].trim()
        }
        continue
      }

      val isContentOrFileUri = line.startsWith("content://", ignoreCase = true) ||
        line.startsWith("file://", ignoreCase = true)

      val normalizedRel = if (isContentOrFileUri) {
        null
      } else {
        sanitizeRelativePath(line) ?: run {
          // Reject directory traversal / absolute local paths safely
          pendingSeconds = -1
          pendingTitle = ""
          continue
        }
      }

      entries += M3uEntry(
        rawLocation = line,
        normalizedRelativePath = normalizedRel,
        isUri = isContentOrFileUri,
        extInfSeconds = pendingSeconds,
        extInfTitle = pendingTitle,
      )
      pendingSeconds = -1
      pendingTitle = ""
    }
    return entries
  }

  /**
   * Normalizes slashes and relative `./` segments while rejecting `..` parent escapes,
   * leading `/`, `\\`, and Windows drive letters (`C:\`).
   */
  fun sanitizeRelativePath(rawPath: String): String? {
    val decoded = runCatching { URLDecoder.decode(rawPath, StandardCharsets.UTF_8.name()) }
      .getOrDefault(rawPath)
      .trim()
    if (decoded.isEmpty()) return null
    val slashNormalized = decoded.replace('\\', '/')
    if (slashNormalized.startsWith("/")) return null
    if (Regex("^[A-Za-z]:").containsMatchIn(slashNormalized)) return null

    val segments = mutableListOf<String>()
    for (part in slashNormalized.split('/')) {
      when (part) {
        "", "." -> Unit
        ".." -> {
          if (segments.isEmpty()) return null // Escapes playlist root!
          segments.removeAt(segments.lastIndex)
        }
        else -> segments += part
      }
    }
    if (segments.isEmpty()) return null
    return segments.joinToString("/")
  }
}

object M3uPlaylistExporter {
  fun export(tracks: List<TrackEntity>): String {
    val sb = StringBuilder()
    sb.append("#EXTM3U\n")
    for (t in tracks) {
      val sec = (t.durationMs / 1000L).coerceAtLeast(0L)
      val displayTitle = if (t.artist.isNotBlank()) "${t.artist} - ${t.title}" else t.title
      sb.append("#EXTINF:").append(sec).append(',').append(displayTitle).append('\n')
      sb.append(t.uri).append('\n')
    }
    return sb.toString()
  }
}
