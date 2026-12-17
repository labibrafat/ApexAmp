package com.labib.apexamp.feature.library.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import com.labib.apexamp.library.prefs.ListZoomLevel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Duration shared by the fades and the per-item bounds, so finger progress maps to all of them. */
const val ZOOM_MORPH_MS = 280

/**
 * Finger-driven zoom between list layouts. The pinch distance scrubs the transition, and the
 * result is only committed (or rolled back) after the fingers lift.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ZoomMorphContent(
  zoomLevel: ListZoomLevel,
  onZoomStart: () -> Unit,
  onZoomChange: (ListZoomLevel) -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable SharedTransitionScope.(level: ListZoomLevel, visibility: AnimatedVisibilityScope) -> Unit,
) {
  val scope = rememberCoroutineScope()
  val haptic = LocalHapticFeedback.current
  val seek = remember { SeekableTransitionState(zoomLevel) }
  var edgeScale by remember { mutableFloatStateOf(1f) }

  val latestLevel by rememberUpdatedState(zoomLevel)
  val latestStart by rememberUpdatedState(onZoomStart)
  val latestChange by rememberUpdatedState(onZoomChange)
  val settleJob = remember { arrayOfNulls<Job>(1) }

  // Zoom changed from somewhere else (sort sheet, saved preference).
  LaunchedEffect(zoomLevel) {
    if (seek.currentState != zoomLevel || seek.targetState != zoomLevel) seek.animateTo(zoomLevel)
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .pointerInput(Unit) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false)
          var zoom = 1f
          var pinching = false
          var target: ListZoomLevel? = null
          var fraction = 0f
          var velocity = 0f
          var lastTime = 0L

          do {
            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
            if (event.changes.count { it.pressed } >= 2) {
              if (!pinching) {
                pinching = true
                settleJob[0]?.cancel()
                latestStart()
              }
              val delta = event.calculateZoom()
              if (delta > 0f) zoom *= delta

              val zoomingIn = zoom > 1f
              val next = if (zoomingIn) latestLevel.zoomIn() else latestLevel.zoomOut()
              val amount = if (zoomingIn) (zoom - 1.03f) / 0.42f else (0.97f - zoom) / 0.30f
              val now = event.changes.first().uptimeMillis

              if (next == latestLevel) {
                edgeScale = (1f + (zoom - 1f) * 0.12f).coerceIn(0.95f, 1.05f)
                if (target != null) {
                  target = null
                  fraction = 0f
                  settleJob[0] = scope.launch { seek.snapTo(latestLevel) }
                }
              } else {
                edgeScale = 1f
                val newFraction = amount.coerceIn(0f, 1f)
                if (lastTime > 0L && now > lastTime && target == next) {
                  val instant = (newFraction - fraction) * 1000f / (now - lastTime)
                  velocity = velocity * 0.4f + instant * 0.6f
                }
                target = next
                fraction = newFraction
                scope.launch { seek.seekTo(newFraction, next) }
              }
              lastTime = now
            }
            if (pinching) event.changes.forEach { it.consume() }
          } while (event.changes.any { it.pressed })

          if (!pinching) return@awaitEachGesture
          edgeScale = 1f
          val destination = target ?: return@awaitEachGesture
          val commit = velocity > 1.2f || (fraction > 0.35f && velocity > -1.2f)
          val releasedAt = fraction
          settleJob[0] = scope.launch {
            if (commit) {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              seek.animateTo(destination)
              latestChange(destination)
            } else {
              animate(releasedAt, 0f, animationSpec = tween(180)) { value, _ ->
                this@launch.launch { seek.seekTo(value.coerceIn(0f, 1f), destination) }
              }
              seek.snapTo(latestLevel)
            }
          }
        }
      }
      .graphicsLayer {
        scaleX = edgeScale
        scaleY = edgeScale
      },
  ) {
    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
      val transition = rememberTransition(seek, label = "zoomMorph")
      transition.AnimatedContent(
        transitionSpec = {
          fadeIn(tween(ZOOM_MORPH_MS, easing = LinearEasing)) togetherWith
            fadeOut(tween(ZOOM_MORPH_MS, easing = LinearEasing))
        },
      ) { level ->
        this@SharedTransitionLayout.content(level, this)
      }
    }
  }
}
