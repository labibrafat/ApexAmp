package com.labib.apexamp.library.lyrics

data class LyricWord(
  val timeMs: Long,
  val text: String,
)

data class LyricLine(
  val timeMs: Long,
  val text: String,
  val words: List<LyricWord> = emptyList(),
)

data class ParsedLyrics(
  val lines: List<LyricLine>,
  val isSynced: Boolean,
  val source: String = "",
) {
  fun activeLineIndex(positionMs: Long): Int {
    if (!isSynced || lines.isEmpty()) return -1
    var lo = 0
    var hi = lines.lastIndex
    var best = -1
    while (lo <= hi) {
      val mid = (lo + hi) ushr 1
      if (lines[mid].timeMs <= positionMs) {
        best = mid
        lo = mid + 1
      } else {
        hi = mid - 1
      }
    }
    return best
  }
}

object LrcParser {
  private val LINE_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
  private val WORD_TAG_REGEX = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>([^<]*)""")
  private val META_TAG_REGEX = Regex("""^\[(?:ar|ti|al|by|re|ve|offset|length):.*]$""", RegexOption.IGNORE_CASE)

  fun parse(raw: String, source: String = ""): ParsedLyrics {
    val clean = raw.replace("\r\n", "\n").replace('\r', '\n').trim()
    if (clean.isEmpty()) return ParsedLyrics(emptyList(), isSynced = false, source = source)

    val timed = ArrayList<LyricLine>()
    var offsetMs = 0L

    for (rawLine in clean.lineSequence()) {
      val trimmed = rawLine.trim()
      if (trimmed.isEmpty()) continue
      if (trimmed.startsWith("[offset:", ignoreCase = true) && trimmed.endsWith("]")) {
        offsetMs = trimmed.substring(8, trimmed.length - 1).trim().toLongOrNull() ?: 0L
        continue
      }
      if (META_TAG_REGEX.matches(trimmed)) continue

      val matches = LINE_TAG_REGEX.findAll(trimmed).toList()
      if (matches.isEmpty()) continue

      val body = trimmed.substring(matches.last().range.last + 1).trim()
      val words = parseEnhancedWords(body, offsetMs)
      val plainText = if (words.isNotEmpty()) {
        words.joinToString(separator = "") { it.text }.trim()
      } else {
        body
      }
      if (plainText.isEmpty()) continue

      for (m in matches) {
        val ts = parseTimestampMs(m.groupValues[1], m.groupValues[2], m.groupValues[3]) + offsetMs
        timed += LyricLine(
          timeMs = ts.coerceAtLeast(0L),
          text = plainText,
          words = words,
        )
      }
    }

    if (timed.isNotEmpty()) {
      timed.sortBy { it.timeMs }
      return ParsedLyrics(lines = timed, isSynced = true, source = source)
    }

    val unsynced = clean.lineSequence()
      .map { it.trim() }
      .filter { it.isNotEmpty() && !META_TAG_REGEX.matches(it) }
      .map { LyricLine(timeMs = -1L, text = it) }
      .toList()
    return ParsedLyrics(lines = unsynced, isSynced = false, source = source)
  }

  private fun parseEnhancedWords(body: String, offsetMs: Long): List<LyricWord> {
    val matches = WORD_TAG_REGEX.findAll(body).toList()
    if (matches.isEmpty()) return emptyList()
    return matches.mapNotNull { m ->
      val text = m.groupValues[4]
      if (text.isEmpty()) return@mapNotNull null
      val ts = (parseTimestampMs(m.groupValues[1], m.groupValues[2], m.groupValues[3]) + offsetMs)
        .coerceAtLeast(0L)
      LyricWord(timeMs = ts, text = text)
    }
  }

  private fun parseTimestampMs(minStr: String, secStr: String, fracStr: String): Long {
    val mins = minStr.toLongOrNull() ?: 0L
    val secs = secStr.toLongOrNull() ?: 0L
    val ms = when (fracStr.length) {
      0 -> 0L
      1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
      2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
      else -> fracStr.take(3).toLongOrNull() ?: 0L
    }
    return mins * 60_000L + secs * 1_000L + ms
  }
}
