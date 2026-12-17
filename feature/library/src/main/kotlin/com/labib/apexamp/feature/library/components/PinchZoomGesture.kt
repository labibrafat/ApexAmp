package com.labib.apexamp.feature.library.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Strictly 1-level-per-gesture two-finger pinch detector on [PointerEventPass.Initial]:
 * - Once a single pinch crosses [1.20f] (zoom in / larger tiles) or [0.82f] (zoom out / smaller tiles),
 *   [hasSteppedThisGesture] locks out further steps until ALL pointers lift off the screen.
 */
fun Modifier.pinchToStepZoom(
  onStepZoom: (zoomIn: Boolean) -> Unit,
  onLiveScaleChange: (Float) -> Unit = {},
): Modifier = composed {
  val stepState by rememberUpdatedState(onStepZoom)
  val scaleState by rememberUpdatedState(onLiveScaleChange)

  pointerInput(Unit) {
    awaitEachGesture {
      awaitFirstDown(requireUnconsumed = false)
      var cumulativeZoom = 1f
      var hasSteppedThisGesture = false
      var isPinching = false

      do {
        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
        val pressedCount = event.changes.count { it.pressed }
        if (pressedCount >= 2) {
          isPinching = true
          val delta = event.calculateZoom()
          if (!hasSteppedThisGesture && delta > 0f && delta != 1f) {
            cumulativeZoom *= delta
            scaleState(cumulativeZoom.coerceIn(0.93f, 1.07f))
            if (cumulativeZoom >= 1.20f) {
              hasSteppedThisGesture = true
              scaleState(1f)
              stepState(true)
            } else if (cumulativeZoom <= 0.82f) {
              hasSteppedThisGesture = true
              scaleState(1f)
              stepState(false)
            }
          }
          event.changes.forEach { it.consume() }
        }
      } while (event.changes.any { it.pressed })

      if (isPinching) {
        scaleState(1f)
      }
    }
  }
}
