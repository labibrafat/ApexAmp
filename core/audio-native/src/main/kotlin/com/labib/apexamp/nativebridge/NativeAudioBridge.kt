package com.labib.apexamp.nativebridge

data class AudioTrackInfo(
  val sampleRateHz: Int,
  val channels: Int,
  val nativeBitDepth: Int,
  val totalFrames: Long,
  val isLossless: Boolean,
  val codecName: String,
)

data class AudioFileProbeResult(
  val sampleRateHz: Int,
  val channels: Int,
  val nativeBitDepth: Int,
  val totalFrames: Long,
  val durationMs: Long,
  val isLossless: Boolean,
  val codecName: String,
  val title: String,
  val artist: String,
  val albumArtist: String,
  val album: String,
  val genre: String,
  val year: Int,
  val trackNumber: Int,
  val discNumber: Int,
  val replayGainTrackDb: Float,
  val replayGainAlbumDb: Float,
  val hasReplayGainTrack: Boolean,
  val hasReplayGainAlbum: Boolean,
)

class TelemetryOut {
  @JvmField var positionMs: Long = 0L
  @JvmField var durationMs: Long = 0L
  @JvmField var reachedEof: Boolean = false
  @JvmField var sourceSampleRateHz: Int = 0
  @JvmField var sourceChannels: Int = 0
  @JvmField var sourceBitDepth: Int = 0
  @JvmField var outputSampleRateHz: Int = 0
  @JvmField var actualSharingMode: Int = 0
  @JvmField var xrunCount: Int = 0
  @JvmField var currentTrackToken: Long = 0L
  @JvmField var nextDeckPreloaded: Boolean = false
  @JvmField var crossfadeMs: Int = 0
}

object NativeAudioBridge {
  init {
    System.loadLibrary("apexamp_native")
  }

  external fun nativeCreate(): Long

  external fun nativeDestroy(handle: Long)

  external fun nativeOpenFd(handle: Long, fd: Int): AudioTrackInfo?

  external fun nativeOpenFdRange(
    handle: Long,
    fd: Int,
    startFrame: Long,
    endFrame: Long,
    trackToken: Long,
  ): AudioTrackInfo?

  external fun nativePreloadNextFd(
    handle: Long,
    fd: Int,
    startFrame: Long,
    endFrame: Long,
    trackToken: Long,
  ): AudioTrackInfo?

  external fun nativeClearNextTrack(handle: Long)

  external fun nativeSetCrossfadeMs(handle: Long, crossfadeMs: Int)

  external fun nativeExtractWaveform(
    fd: Int,
    startFrame: Long,
    endFrame: Long,
    bucketCount: Int,
  ): ByteArray?

  external fun nativeExtractArtwork(fd: Int): ByteArray?

  external fun nativeProbeFile(fd: Int): AudioFileProbeResult?

  external fun nativePlay(handle: Long): Boolean

  external fun nativePause(handle: Long)

  external fun nativeStop(handle: Long)

  external fun nativeSeekToFrame(handle: Long, frameIndex: Long)

  external fun nativeUpdateDspSnapshot(
    handle: Long,
    preampDb: Float,
    eqBypassed: Boolean,
    bandTypes: IntArray,
    freqsHz: FloatArray,
    qs: FloatArray,
    gainsDb: FloatArray,
    enabled: BooleanArray,
  )

  external fun nativeSetDuckGain(handle: Long, targetDuckGain: Float)

  external fun nativePollTelemetry(handle: Long, outSnapshot: TelemetryOut)
}
