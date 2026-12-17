package com.labib.apexamp.library.parser

data class CueParsedSheet(
  val albumTitle: String,
  val albumPerformer: String,
  val genre: String,
  val year: Int,
  val tracks: List<CueParsedTrack>,
)

data class CueParsedTrack(
  val trackNumber: Int,
  val referencedFileName: String,
  val title: String,
  val performer: String,
  val index01Frames75: Long,
  val endFrames75: Long?, // exclusive, or null for last track in referenced file
)

object CueSheetParser {
  private val fileLineRegex = Regex("""^\s*FILE\s+"([^"]+)"\s+\S+.*$""", RegexOption.IGNORE_CASE)
  private val fileUnquotedRegex = Regex("""^\s*FILE\s+(\S+)\s+\S+.*$""", RegexOption.IGNORE_CASE)
  private val trackLineRegex = Regex("""^\s*TRACK\s+(\d+)\s+AUDIO\b.*$""", RegexOption.IGNORE_CASE)
  private val indexLineRegex = Regex("""^\s*INDEX\s+(\d+)\s+(\d+):(\d{1,2}):(\d{1,2})\s*$""", RegexOption.IGNORE_CASE)
  private val quotedArgRegex = Regex(""""([^"]*)"""")

  fun parse(rawContent: String): CueParsedSheet {
    val content = rawContent.removePrefix("\uFEFF")
    val lines = content.lineSequence().toList()

    var albumTitle = ""
    var albumPerformer = ""
    var genre = ""
    var year = 0
    var currentFile: String? = null

    data class MutableTrack(
      val number: Int,
      val fileName: String,
      var title: String = "",
      var performer: String = "",
      var index01Frames75: Long? = null,
    )

    val parsedTracks = mutableListOf<MutableTrack>()
    var activeTrack: MutableTrack? = null

    for (rawLine in lines) {
      val trimmed = rawLine.trim()
      if (trimmed.isEmpty()) continue

      val fileMatch = fileLineRegex.matchEntire(trimmed) ?: fileUnquotedRegex.matchEntire(trimmed)
      if (fileMatch != null) {
        val candidate = fileMatch.groupValues[1].trim()
        currentFile = if (isSafeRelativeFileName(candidate)) candidate else null
        activeTrack = null
        continue
      }

      val trackMatch = trackLineRegex.matchEntire(trimmed)
      if (trackMatch != null) {
        val trackNum = trackMatch.groupValues[1].toIntOrNull()
        val fileRef = currentFile
        if (trackNum != null && trackNum > 0 && fileRef != null) {
          val t = MutableTrack(number = trackNum, fileName = fileRef)
          parsedTracks += t
          activeTrack = t
        } else {
          activeTrack = null
        }
        continue
      }

      val indexMatch = indexLineRegex.matchEntire(trimmed)
      if (indexMatch != null) {
        val t = activeTrack ?: continue
        val indexNum = indexMatch.groupValues[1].toIntOrNull() ?: continue
        if (indexNum == 1) {
          val mm = indexMatch.groupValues[2].toLongOrNull() ?: 0L
          val ss = indexMatch.groupValues[3].toLongOrNull() ?: 0L
          val ff = indexMatch.groupValues[4].toLongOrNull() ?: 0L
          if (ss in 0..59 && ff in 0..74) {
            t.index01Frames75 = (mm * 60L + ss) * 75L + ff
          }
        }
        continue
      }

      val upper = trimmed.uppercase()
      when {
        upper.startsWith("TITLE ") -> {
          val value = extractValue(trimmed.substring(6))
          if (activeTrack != null) {
            activeTrack.title = value
          } else if (albumTitle.isEmpty()) {
            albumTitle = value
          }
        }
        upper.startsWith("PERFORMER ") -> {
          val value = extractValue(trimmed.substring(10))
          if (activeTrack != null) {
            activeTrack.performer = value
          } else if (albumPerformer.isEmpty()) {
            albumPerformer = value
          }
        }
        upper.startsWith("REM GENRE ") -> {
          if (genre.isEmpty()) {
            genre = extractValue(trimmed.substring(10))
          }
        }
        upper.startsWith("REM DATE ") -> {
          if (year == 0) {
            year = extractValue(trimmed.substring(9)).take(4).toIntOrNull() ?: 0
          }
        }
      }
    }

    val withIndex01 = parsedTracks.filter { it.index01Frames75 != null }
    val resolved = mutableListOf<CueParsedTrack>()
    val byFile = withIndex01.groupBy { it.fileName }
    for ((fileName, tracksInFile) in byFile) {
      val sorted = tracksInFile.sortedBy { it.index01Frames75!! }
      for (i in sorted.indices) {
        val current = sorted[i]
        val nextStart = sorted.getOrNull(i + 1)?.index01Frames75
        val start75 = current.index01Frames75!!
        if (nextStart != null && nextStart <= start75) {
          continue
        }
        resolved += CueParsedTrack(
          trackNumber = current.number,
          referencedFileName = fileName,
          title = current.title.ifBlank { "Track ${current.number}" },
          performer = current.performer.ifBlank { albumPerformer },
          index01Frames75 = start75,
          endFrames75 = nextStart,
        )
      }
    }

    return CueParsedSheet(
      albumTitle = albumTitle,
      albumPerformer = albumPerformer,
      genre = genre,
      year = year,
      tracks = resolved.sortedWith(compareBy({ it.trackNumber }, { it.index01Frames75 })),
    )
  }

  /** Converts 1/75s CD frames accurately to sample frames at [sampleRateHz]. */
  fun frames75ToSampleFrame(frames75: Long, sampleRateHz: Int): Long {
    if (frames75 <= 0L || sampleRateHz <= 0) return 0L
    val seconds = frames75 / 75L
    val remFrames = frames75 % 75L
    return seconds * sampleRateHz.toLong() + (remFrames * sampleRateHz.toLong()) / 75L
  }

  /**
   * Rejects path traversal (`..`), absolute paths (`/`, `\`), drive letters (`C:`), or URI schemes
   * so CUE sheets can only reference sibling audio files inside their own folder.
   */
  fun isSafeRelativeFileName(candidate: String): Boolean {
    if (candidate.isBlank()) return false
    if (candidate.startsWith("/") || candidate.startsWith("\\")) return false
    if (candidate.contains("..") || candidate.contains(":")) return false
    if (candidate.contains('/') || candidate.contains('\\')) return false
    return true
  }

  private fun extractValue(rawArg: String): String {
    val trimmed = rawArg.trim()
    val match = quotedArgRegex.find(trimmed)
    return (match?.groupValues?.getOrNull(1) ?: trimmed).trim()
  }
}
