package com.labib.apexamp.model

enum class EqFilterType(val nativeId: Int, val label: String) {
  PEAK(0, "Peak"),
  LOW_SHELF(1, "Low Shelf"),
  HIGH_SHELF(2, "High Shelf"),
  LOW_PASS(3, "LPF"),
  HIGH_PASS(4, "HPF"),
}

data class EqBandConfig(
  val index: Int,
  val type: EqFilterType = EqFilterType.PEAK,
  val freqHz: Float,
  val q: Float = 0.707f,
  val gainDb: Float = 0f,
  val enabled: Boolean = true,
) {
  companion object {
    val DEFAULT_FREQS_HZ = floatArrayOf(
      31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f,
    )

    fun defaultM1Bands(): List<EqBandConfig> =
      DEFAULT_FREQS_HZ.mapIndexed { idx, freq ->
        EqBandConfig(
          index = idx,
          type = EqFilterType.PEAK,
          freqHz = freq,
          q = 1.41f,
          gainDb = 0f,
          enabled = true,
        )
      }
  }
}

data class TrackItem(
  val uriString: String,
  val title: String,
  val artist: String,
  val durationMs: Long,
  val codecName: String = "",
  val sampleRateHz: Int = 0,
  val channels: Int = 0,
  val nativeBitDepth: Int = 0,
  val trackId: Long = 0L,
  val album: String = "",
  val albumArtUri: String? = null,
  val startFrame: Long = 0L,
  val endFrame: Long = 0L,
  val cueTrackNumber: Int = 0,
  val folderPath: String = "",
)

data class SignalPathReport(
  val activeMode: String = "Normal 64-bit DSP",
  val sourceCodec: String = "--",
  val sourceRateHz: Int = 0,
  val sourceChannels: Int = 0,
  val sourceBitDepth: Int = 0,
  val outputBackend: String = "Oboe / AAudio",
  val actualSharingMode: String = "Idle",
  val outputRateHz: Int = 0,
  val xrunCount: Int = 0,
  val nextTrackPreloaded: Boolean = false,
  val crossfadeMs: Int = 0,
)
