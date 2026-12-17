package com.labib.apexamp.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.labib.apexamp.feature.library.PlaybackOrigin
import com.labib.apexamp.library.db.TrackEntity
import com.labib.apexamp.model.EqBandConfig
import com.labib.apexamp.model.EqFilterType
import com.labib.apexamp.model.SignalPathReport
import com.labib.apexamp.model.TrackItem
import com.labib.apexamp.nativebridge.AudioTrackInfo
import com.labib.apexamp.nativebridge.NativeAudioBridge
import com.labib.apexamp.nativebridge.TelemetryOut
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AudioEngineController {
  private val handleLock = Any()
  @Volatile private var nativeHandle: Long = 0L

  private val _bands = MutableStateFlow(EqBandConfig.defaultM1Bands())
  val bands: StateFlow<List<EqBandConfig>> = _bands.asStateFlow()

  private val _preampDb = MutableStateFlow(0f)
  val preampDb: StateFlow<Float> = _preampDb.asStateFlow()

  private val _eqBypassed = MutableStateFlow(false)
  val eqBypassed: StateFlow<Boolean> = _eqBypassed.asStateFlow()

  private val _crossfadeMs = MutableStateFlow(0)
  val crossfadeMs: StateFlow<Int> = _crossfadeMs.asStateFlow()

  private val _signalPath = MutableStateFlow(SignalPathReport())
  val signalPath: StateFlow<SignalPathReport> = _signalPath.asStateFlow()

  private val _queue = MutableStateFlow<List<TrackItem>>(emptyList())
  val queue: StateFlow<List<TrackItem>> = _queue.asStateFlow()

  private val _playbackOrigin = MutableStateFlow(PlaybackOrigin())
  val playbackOrigin: StateFlow<PlaybackOrigin> = _playbackOrigin.asStateFlow()

  private var currentCodecName: String = "--"

  fun ensureHandle(): Long = synchronized(handleLock) {
    if (nativeHandle == 0L) {
      nativeHandle = NativeAudioBridge.nativeCreate()
      pushDspLocked()
      NativeAudioBridge.nativeSetCrossfadeMs(nativeHandle, _crossfadeMs.value)
    }
    nativeHandle
  }

  fun destroyHandle() = synchronized(handleLock) {
    if (nativeHandle != 0L) {
      NativeAudioBridge.nativeDestroy(nativeHandle)
      nativeHandle = 0L
    }
  }

  fun setQueue(items: List<TrackItem>, origin: PlaybackOrigin = PlaybackOrigin()) {
    _queue.value = items
    _playbackOrigin.value = origin
  }

  fun insertNextInQueue(track: TrackItem, afterIndex: Int): Int {
    val list = _queue.value.toMutableList()
    val insertPos = if (list.isEmpty()) 0 else (afterIndex + 1).coerceIn(0, list.size)
    list.add(insertPos, track)
    _queue.value = list
    return insertPos
  }

  fun openUri(context: Context, uri: Uri): AudioTrackInfo? =
    openTrackRange(context, uri, 0L, 0L, 0L)

  fun openTrackRange(
    context: Context,
    uri: Uri,
    startFrame: Long,
    endFrame: Long,
    trackToken: Long,
  ): AudioTrackInfo? {
    val handle = ensureHandle()
    val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
      ?: return null
    val fd = pfd.detachFd()
    val info = NativeAudioBridge.nativeOpenFdRange(handle, fd, startFrame, endFrame, trackToken)
    if (info != null) {
      currentCodecName = info.codecName
      _signalPath.value = _signalPath.value.copy(
        sourceCodec = info.codecName,
        sourceRateHz = info.sampleRateHz,
        sourceChannels = info.channels,
        sourceBitDepth = info.nativeBitDepth,
      )
    }
    return info
  }

  fun preloadNextTrackRange(
    context: Context,
    uri: Uri,
    startFrame: Long,
    endFrame: Long,
    trackToken: Long,
  ): AudioTrackInfo? {
    val handle = nativeHandle
    if (handle == 0L) return null
    val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
      ?: return null
    val fd = pfd.detachFd()
    return NativeAudioBridge.nativePreloadNextFd(handle, fd, startFrame, endFrame, trackToken)
  }

  fun clearNextTrack() {
    val handle = nativeHandle
    if (handle != 0L) {
      NativeAudioBridge.nativeClearNextTrack(handle)
    }
  }

  fun setCrossfadeMs(crossfadeMs: Int) {
    val clamped = crossfadeMs.coerceIn(0, 10000)
    _crossfadeMs.value = clamped
    val handle = nativeHandle
    if (handle != 0L) {
      NativeAudioBridge.nativeSetCrossfadeMs(handle, clamped)
    }
  }

  fun play(): Boolean {
    val handle = ensureHandle()
    return NativeAudioBridge.nativePlay(handle)
  }

  fun pause() {
    val handle = nativeHandle
    if (handle != 0L) {
      NativeAudioBridge.nativePause(handle)
    }
  }

  fun stop() {
    val handle = nativeHandle
    if (handle != 0L) {
      NativeAudioBridge.nativeStop(handle)
    }
  }

  fun seekToMs(positionMs: Long) {
    val handle = nativeHandle
    if (handle == 0L) return
    val rate = _signalPath.value.sourceRateHz
    val frame = if (rate > 0) (positionMs.coerceAtLeast(0L) * rate) / 1000L else 0L
    NativeAudioBridge.nativeSeekToFrame(handle, frame)
  }

  fun setDuckGain(gain: Float) {
    val handle = nativeHandle
    if (handle != 0L) {
      NativeAudioBridge.nativeSetDuckGain(handle, gain)
    }
  }

  fun updatePreampDb(valueDb: Float) {
    val clamped = valueDb.coerceIn(-15f, 15f)
    _preampDb.value = clamped
    synchronized(handleLock) { pushDspLocked() }
  }

  fun setEqBypassed(bypassed: Boolean) {
    _eqBypassed.value = bypassed
    synchronized(handleLock) { pushDspLocked() }
  }

  fun updateBand(
    index: Int,
    type: EqFilterType? = null,
    freqHz: Float? = null,
    q: Float? = null,
    gainDb: Float? = null,
    enabled: Boolean? = null,
  ) {
    val updated = _bands.value.map { band ->
      if (band.index != index) band
      else band.copy(
        type = type ?: band.type,
        freqHz = (freqHz ?: band.freqHz).coerceIn(20f, 20000f),
        q = (q ?: band.q).coerceIn(0.1f, 12f),
        gainDb = (gainDb ?: band.gainDb).coerceIn(-15f, 15f),
        enabled = enabled ?: band.enabled,
      )
    }
    _bands.value = updated
    synchronized(handleLock) { pushDspLocked() }
  }

  fun resetEq() {
    _preampDb.value = 0f
    _eqBypassed.value = false
    _bands.value = EqBandConfig.defaultM1Bands()
    synchronized(handleLock) { pushDspLocked() }
  }

  fun pollTelemetry(out: TelemetryOut): TelemetryOut {
    val handle = nativeHandle
    if (handle == 0L) return out
    NativeAudioBridge.nativePollTelemetry(handle, out)
    val sharingLabel = when (out.actualSharingMode) {
      1 -> "Exclusive"
      2 -> "Shared"
      else -> "Idle"
    }
    _signalPath.value = SignalPathReport(
      activeMode = if (_eqBypassed.value) "Normal 64-bit DSP (EQ Bypassed)" else "Normal 64-bit DSP",
      sourceCodec = currentCodecName,
      sourceRateHz = out.sourceSampleRateHz,
      sourceChannels = out.sourceChannels,
      sourceBitDepth = out.sourceBitDepth,
      outputBackend = "Oboe / AAudio",
      actualSharingMode = sharingLabel,
      outputRateHz = out.outputSampleRateHz,
      xrunCount = out.xrunCount,
      nextTrackPreloaded = out.nextDeckPreloaded,
      crossfadeMs = out.crossfadeMs,
    )
    return out
  }

  fun extractSafMetadata(context: Context, uri: Uri): TrackItem {
    var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Unknown Track"
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && !cursor.isNull(idx)) {
              displayName = cursor.getString(idx)
            }
          }
        }
    }

    var title = displayName.substringBeforeLast('.')
    var artist = "Local File"
    var album = ""
    var durationMs = 0L

    val retriever = MediaMetadataRetriever()
    try {
      retriever.setDataSource(context, uri)
      retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
        ?.takeIf { it.isNotBlank() }?.let { title = it }
      retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
        ?.takeIf { it.isNotBlank() }?.let { artist = it }
      retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
        ?.takeIf { it.isNotBlank() }?.let { album = it }
      retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
        ?.toLongOrNull()?.let { durationMs = it }
    } catch (_: Exception) {
      // Fallback to display name
    } finally {
      runCatching { retriever.release() }
    }

    return TrackItem(
      uriString = uri.toString(),
      title = title,
      artist = artist,
      durationMs = durationMs,
      album = album,
    )
  }

  private fun pushDspLocked() {
    val handle = nativeHandle
    if (handle == 0L) return
    val currentBands = _bands.value
    NativeAudioBridge.nativeUpdateDspSnapshot(
      handle = handle,
      preampDb = _preampDb.value,
      eqBypassed = _eqBypassed.value,
      bandTypes = IntArray(currentBands.size) { currentBands[it].type.nativeId },
      freqsHz = FloatArray(currentBands.size) { currentBands[it].freqHz },
      qs = FloatArray(currentBands.size) { currentBands[it].q },
      gainsDb = FloatArray(currentBands.size) { currentBands[it].gainDb },
      enabled = BooleanArray(currentBands.size) { currentBands[it].enabled },
    )
  }
}

fun TrackEntity.toTrackItem(): TrackItem = TrackItem(
  uriString = uri,
  title = title,
  artist = artist,
  durationMs = durationMs,
  codecName = codecName,
  sampleRateHz = sampleRateHz,
  channels = channels,
  nativeBitDepth = bitDepth,
  trackId = id,
  album = album,
  albumArtUri = albumArtUri,
  startFrame = startFrame,
  endFrame = endFrame,
  cueTrackNumber = cueTrackNumber,
  folderPath = folderPath,
)
