package com.labib.apexamp.feature.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember

/** Reshapes the bars from whatever is on screen now into the next track's waveform. */
internal class WaveformMorph(initial: FloatArray) {
  private var from = initial
  private var to = initial
  private val progress = Animatable(1f)

  /** Read while drawing, so the animation only redraws. */
  operator fun get(index: Int): Float = from[index] + (to[index] - from[index]) * progress.value

  suspend fun morphTo(target: FloatArray) {
    if (target === to) return
    from = FloatArray(target.size) { this[it] }
    to = target
    progress.snapTo(0f)
    progress.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
  }
}

@Composable
internal fun rememberWaveformMorph(target: FloatArray): WaveformMorph {
  val morph = remember { WaveformMorph(target) }
  LaunchedEffect(target) { morph.morphTo(target) }
  return morph
}

/** Peaks resampled to [count] bars. Without data the bars rest low until it arrives. */
internal fun waveformBars(peaks: ByteArray?, count: Int): FloatArray =
  FloatArray(count) { index ->
    if (peaks != null && peaks.isNotEmpty()) {
      val source = ((index.toFloat() / count) * peaks.size).toInt().coerceIn(0, peaks.lastIndex)
      ((peaks[source].toInt() and 0xFF) / 255f)
    } else {
      0.06f
    }
  }
