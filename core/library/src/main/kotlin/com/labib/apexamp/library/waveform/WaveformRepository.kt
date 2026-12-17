package com.labib.apexamp.library.waveform

import android.content.Context
import android.net.Uri
import com.labib.apexamp.library.db.TrackEntity
import com.labib.apexamp.library.db.TrackWaveformEntity
import com.labib.apexamp.library.db.WaveformDao
import com.labib.apexamp.nativebridge.NativeAudioBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class WaveformRepository(
  private val context: Context,
  private val waveformDao: WaveformDao,
) {
  private val extractionDispatcher = Dispatchers.IO.limitedParallelism(2)

  fun observeOrExtract(
    trackId: Long,
    uriString: String,
    startFrame: Long = 0L,
    endFrame: Long = 0L,
    bucketCount: Int = DEFAULT_BUCKETS,
  ): Flow<ByteArray?> = flow {
    if (trackId > 0L) {
      val cached = waveformDao.getWaveform(trackId)
      if (cached != null && cached.peaks.isNotEmpty()) {
        emit(cached.peaks)
        return@flow
      }
    }

    emit(null)
    val extracted = withContext(extractionDispatcher) {
      runCatching {
        context.contentResolver.openFileDescriptor(Uri.parse(uriString), "r")?.use { pfd ->
          NativeAudioBridge.nativeExtractWaveform(
            fd = pfd.detachFd(),
            startFrame = startFrame,
            endFrame = endFrame,
            bucketCount = bucketCount,
          )
        }
      }.getOrNull()
    }

    if (extracted != null && extracted.isNotEmpty() && trackId > 0L) {
      waveformDao.upsertWaveform(
        TrackWaveformEntity(
          trackId = trackId,
          peaks = extracted,
          bucketCount = extracted.size,
          updatedAtMs = System.currentTimeMillis(),
        ),
      )
    }
    emit(extracted)
  }.flowOn(Dispatchers.IO)

  fun observeOrExtract(track: TrackEntity, bucketCount: Int = DEFAULT_BUCKETS): Flow<ByteArray?> =
    observeOrExtract(
      trackId = track.id,
      uriString = track.uri,
      startFrame = track.startFrame,
      endFrame = track.endFrame,
      bucketCount = bucketCount,
    )

  companion object {
    const val DEFAULT_BUCKETS = 256
  }
}
