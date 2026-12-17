package com.labib.apexamp.library.artwork

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import com.labib.apexamp.library.db.TrackDao
import com.labib.apexamp.nativebridge.NativeAudioBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

@OptIn(ExperimentalCoroutinesApi::class)
class ArtworkRepository(
  private val context: Context,
  private val trackDao: TrackDao,
) {
  private val dispatcher = Dispatchers.IO.limitedParallelism(2)
  private val cacheDir = File(context.cacheDir, "artwork").apply { mkdirs() }
  private val memoryHits = LruCache<String, String>(512)
  private val negativeMisses = LruCache<String, Boolean>(512)

  /** Already-resolved artwork, without suspending. */
  fun peekArtworkUri(uriString: String): String? = memoryHits.get(uriString)

  suspend fun resolveArtworkUri(
    trackId: Long,
    uriString: String,
    existingArtUri: String? = null,
  ): String? {
    if (uriString.isBlank()) return existingArtUri

    if (!existingArtUri.isNullOrBlank() && existingArtUri.startsWith("file://")) {
      val path = Uri.parse(existingArtUri).path
      if (path != null && File(path).exists()) {
        memoryHits.put(uriString, existingArtUri)
        return existingArtUri
      }
    }

    memoryHits.get(uriString)?.let { return it }
    if (negativeMisses.get(uriString) == true) return existingArtUri

    return withContext(dispatcher) {
      val diskFile = File(cacheDir, "${sha256Short(uriString)}.jpg")
      if (diskFile.exists() && diskFile.length() > 0L) {
        val fileUri = Uri.fromFile(diskFile).toString()
        memoryHits.put(uriString, fileUri)
        if (trackId > 0L && existingArtUri != fileUri) {
          runCatching { trackDao.updateAlbumArtUri(trackId, fileUri) }
        }
        return@withContext fileUri
      }

      val rawBytes = extractRawPictureBytes(Uri.parse(uriString))
      if (rawBytes != null && rawBytes.isNotEmpty() && decodeAndSaveJpeg(rawBytes, diskFile)) {
        val fileUri = Uri.fromFile(diskFile).toString()
        memoryHits.put(uriString, fileUri)
        if (trackId > 0L) {
          runCatching { trackDao.updateAlbumArtUri(trackId, fileUri) }
        }
        return@withContext fileUri
      }

      negativeMisses.put(uriString, true)
      existingArtUri
    }
  }

  private fun extractRawPictureBytes(uri: Uri): ByteArray? {
    val nativeArt = runCatching {
      context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
        NativeAudioBridge.nativeExtractArtwork(pfd.detachFd())
      }
    }.getOrNull()
    if (nativeArt != null && nativeArt.isNotEmpty()) {
      return nativeArt
    }

    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      retriever.embeddedPicture
    } catch (_: Exception) {
      null
    } finally {
      runCatching { retriever.release() }
    }
  }

  private fun decodeAndSaveJpeg(bytes: ByteArray, destFile: File): Boolean {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
    if (maxDim <= 0) return false

    var sampleSize = 1
    while ((maxDim / sampleSize) > MAX_ART_PX) {
      sampleSize *= 2
    }

    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return false
    return try {
      val tmp = File(destFile.parentFile, "${destFile.name}.tmp")
      FileOutputStream(tmp).use { out ->
        bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
      }
      if (tmp.exists() && tmp.length() > 0L) {
        tmp.renameTo(destFile)
      } else {
        tmp.delete()
        false
      }
    } finally {
      bmp.recycle()
    }
  }

  private fun sha256Short(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
    return digest.take(12).joinToString("") { "%02x".format(it) }
  }

  companion object {
    private const val MAX_ART_PX = 720
  }
}
