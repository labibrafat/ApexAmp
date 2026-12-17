package com.labib.apexamp.player.nowplaying

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.media3.session.MediaController
import kotlin.math.abs

/**
 * VSync-driven (60/90/120 Hz) playback clock that smoothly interpolates track position
 * between MediaController updates, eliminating 7 Hz polling stutter while gently re-syncing
 * if real player position drifts by more than 45 ms.
 */
@Composable
fun rememberSmoothPositionMs(
  controller: MediaController?,
  isPlaying: Boolean,
  anchorPosMs: Long,
  durationMs: Long,
  trackKey: String,
): State<Long> {
  val smoothPos = remember { mutableLongStateOf(anchorPosMs.coerceAtLeast(0L)) }

  LaunchedEffect(controller, isPlaying, anchorPosMs, durationMs, trackKey) {
    val maxPos = durationMs.coerceAtLeast(1L)
    var basePos = anchorPosMs.coerceIn(0L, maxPos)
    var baseElapsedMs = SystemClock.elapsedRealtime()
    smoothPos.longValue = basePos

    if (!isPlaying || controller == null) {
      return@LaunchedEffect
    }

    var lastResyncElapsedMs = baseElapsedMs
    while (true) {
      withFrameNanos { frameNanos ->
        val elapsedSinceAnchor = (SystemClock.elapsedRealtime() - baseElapsedMs).coerceAtLeast(0L)
        val projected = (basePos + elapsedSinceAnchor).coerceIn(0L, maxPos)
        smoothPos.longValue = projected

        val nowElapsed = frameNanos / 1_000_000L
        if (nowElapsed - lastResyncElapsedMs >= 450L) {
          lastResyncElapsedMs = nowElapsed
          val actual = controller.currentPosition.coerceIn(0L, maxPos)
          if (abs(actual - projected) > 45L) {
            basePos = actual
            baseElapsedMs = SystemClock.elapsedRealtime()
            smoothPos.longValue = actual
          }
        }
      }
    }
  }

  return smoothPos
}
