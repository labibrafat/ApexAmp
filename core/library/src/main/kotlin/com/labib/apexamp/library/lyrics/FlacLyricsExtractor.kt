package com.labib.apexamp.library.lyrics

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

/**
 * Fast, zero-decode extractor for embedded lyrics in FLAC Vorbis Comment blocks
 * (LYRICS, SYNCEDLYRICS, UNSYNCEDLYRICS) and ID3v2 USLT frames.
 */
object FlacLyricsExtractor {
  private const val MAX_BLOCK_BYTES = 2 * 1024 * 1024

  fun extract(context: Context, uriString: String): String? = runCatching {
    context.contentResolver.openInputStream(Uri.parse(uriString))?.use { raw ->
      val input = BufferedInputStream(raw, 16 * 1024)
      input.mark(16)
      val magic = ByteArray(4)
      if (readFully(input, magic) < 4) return null
      input.reset()

      when {
        magic[0] == 'f'.code.toByte() &&
          magic[1] == 'L'.code.toByte() &&
          magic[2] == 'a'.code.toByte() &&
          magic[3] == 'C'.code.toByte() -> readFlacVorbisLyrics(input)
        magic[0] == 'I'.code.toByte() &&
          magic[1] == 'D'.code.toByte() &&
          magic[2] == '3'.code.toByte() -> readId3v2UsltLyrics(input)
        else -> null
      }
    }
  }.getOrNull()

  private fun readFlacVorbisLyrics(input: InputStream): String? {
    val dis = DataInputStream(input)
    dis.skipBytes(4) // "fLaC"
    var isLast = false
    while (!isLast) {
      val header = dis.read()
      if (header < 0) return null
      isLast = (header and 0x80) != 0
      val blockType = header and 0x7F
      val b1 = dis.read()
      val b2 = dis.read()
      val b3 = dis.read()
      if (b1 < 0 || b2 < 0 || b3 < 0) return null
      val length = (b1 shl 16) or (b2 shl 8) or b3
      if (length <= 0 || length > MAX_BLOCK_BYTES) return null

      if (blockType == 4) { // VORBIS_COMMENT
        val payload = ByteArray(length)
        dis.readFully(payload)
        return parseVorbisCommentForLyrics(payload)
      } else {
        skipExactly(dis, length.toLong())
      }
    }
    return null
  }

  private fun parseVorbisCommentForLyrics(data: ByteArray): String? {
    var pos = 0
    if (pos + 4 > data.size) return null
    val vendorLen = readLeInt(data, pos)
    pos += 4 + vendorLen
    if (pos < 0 || pos + 4 > data.size) return null
    val commentCount = readLeInt(data, pos)
    pos += 4

    var unsyncedFallback: String? = null
    for (i in 0 until commentCount.coerceAtMost(4096)) {
      if (pos + 4 > data.size) break
      val len = readLeInt(data, pos)
      pos += 4
      if (len < 0 || pos + len > data.size) break
      val entry = String(data, pos, len, StandardCharsets.UTF_8)
      pos += len

      val eq = entry.indexOf('=')
      if (eq <= 0) continue
      val key = entry.substring(0, eq).uppercase()
      val value = entry.substring(eq + 1).trim()
      if (value.isEmpty()) continue

      when (key) {
        "SYNCEDLYRICS" -> return value
        "LYRICS" -> {
          if (value.contains("[") && value.contains(":")) return value
          if (unsyncedFallback == null) unsyncedFallback = value
        }
        "UNSYNCEDLYRICS", "USLT" -> {
          if (unsyncedFallback == null) unsyncedFallback = value
        }
      }
    }
    return unsyncedFallback
  }

  private fun readId3v2UsltLyrics(input: InputStream): String? {
    val dis = DataInputStream(input)
    val header = ByteArray(10)
    dis.readFully(header)
    val version = header[3].toInt() and 0xFF
    if (version !in 3..4) return null
    val tagSize = ((header[6].toInt() and 0x7F) shl 21) or
      ((header[7].toInt() and 0x7F) shl 14) or
      ((header[8].toInt() and 0x7F) shl 7) or
      (header[9].toInt() and 0x7F)
    if (tagSize <= 0 || tagSize > MAX_BLOCK_BYTES) return null

    var remaining = tagSize
    val frameHeader = ByteArray(10)
    while (remaining >= 10) {
      dis.readFully(frameHeader)
      remaining -= 10
      val frameId = String(frameHeader, 0, 4, StandardCharsets.ISO_8859_1)
      if (frameId[0] == '\u0000') break
      val frameSize = if (version == 4) {
        ((frameHeader[4].toInt() and 0x7F) shl 21) or
          ((frameHeader[5].toInt() and 0x7F) shl 14) or
          ((frameHeader[6].toInt() and 0x7F) shl 7) or
          (frameHeader[7].toInt() and 0x7F)
      } else {
        ((frameHeader[4].toInt() and 0xFF) shl 24) or
          ((frameHeader[5].toInt() and 0xFF) shl 16) or
          ((frameHeader[6].toInt() and 0xFF) shl 8) or
          (frameHeader[7].toInt() and 0xFF)
      }
      if (frameSize <= 0 || frameSize > remaining) break
      if (frameId == "USLT") {
        val payload = ByteArray(frameSize)
        dis.readFully(payload)
        return decodeUsltPayload(payload)
      } else {
        skipExactly(dis, frameSize.toLong())
      }
      remaining -= frameSize
    }
    return null
  }

  private fun decodeUsltPayload(payload: ByteArray): String? {
    if (payload.size <= 5) return null
    val encoding = payload[0].toInt() and 0xFF
    var idx = 4 // skip encoding (1) + language (3)
    val charset = when (encoding) {
      1 -> StandardCharsets.UTF_16
      2 -> StandardCharsets.UTF_16BE
      3 -> StandardCharsets.UTF_8
      else -> StandardCharsets.ISO_8859_1
    }
    if (encoding == 1 || encoding == 2) {
      while (idx + 1 < payload.size && !(payload[idx] == 0.toByte() && payload[idx + 1] == 0.toByte())) {
        idx += 2
      }
      idx += 2
    } else {
      while (idx < payload.size && payload[idx] != 0.toByte()) idx += 1
      idx += 1
    }
    if (idx >= payload.size) return null
    return String(payload, idx, payload.size - idx, charset).trim().ifBlank { null }
  }

  private fun readLeInt(b: ByteArray, offset: Int): Int =
    (b[offset].toInt() and 0xFF) or
      ((b[offset + 1].toInt() and 0xFF) shl 8) or
      ((b[offset + 2].toInt() and 0xFF) shl 16) or
      ((b[offset + 3].toInt() and 0xFF) shl 24)

  private fun readFully(input: InputStream, buf: ByteArray): Int {
    var total = 0
    while (total < buf.size) {
      val n = input.read(buf, total, buf.size - total)
      if (n < 0) break
      total += n
    }
    return total
  }

  private fun skipExactly(input: InputStream, bytes: Long) {
    var left = bytes
    while (left > 0L) {
      val skipped = input.skip(left)
      if (skipped <= 0L) {
        if (input.read() < 0) break
        left -= 1L
      } else {
        left -= skipped
      }
    }
  }
}
