package com.labib.apexamp.feature.library

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ScrollingWaveformSeekBar(
  peaks: ByteArray?,
  durationMs: Long,
  positionProvider: () -> Long,
  isPlaying: Boolean,
  proButtons: Boolean,
  accentColor: Color,
  onSeekToMs: (Long) -> Unit,
  onTogglePlay: () -> Unit,
  onPrev: () -> Unit,
  onNext: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptic = LocalHapticFeedback.current
  var isDragging by remember { mutableStateOf(false) }
  var dragFraction by remember { mutableFloatStateOf(0f) }

  val playPillMorph by animateFloatAsState(
    targetValue = if (isPlaying && !proButtons) 1f else 0f,
    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
    label = "playPillMorph",
  )
  val buttonAlpha by animateFloatAsState(
    targetValue = if (isDragging) 0f else 1f,
    animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
    label = "waveBtnAlpha",
  )
  val dragShrink by animateFloatAsState(
    targetValue = if (isDragging) 0.45f else 1f,
    animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
    label = "waveDragShrink",
  )
  val pillOffsetDp by animateFloatAsState(
    targetValue = when {
      isDragging -> 42f
      isPlaying && !proButtons -> 46f
      else -> 68f
    },
    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
    label = "timePillOffset",
  )

  val elapsedSeconds by remember(durationMs) {
    derivedStateOf {
      val ms = if (isDragging) (dragFraction * durationMs).toLong() else positionProvider()
      (ms / 1000L).coerceAtLeast(0L)
    }
  }

  val barCount = 120
  val targetBars = remember(peaks) {
    waveformBars(peaks, barCount).also { bars ->
      for (i in bars.indices) bars[i] = bars[i].coerceIn(0.12f, 1f)
    }
  }
  val barHeights = rememberWaveformMorph(targetBars)

  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(112.dp)
      .pointerInput(durationMs) {
        if (durationMs <= 0L) return@pointerInput
        detectHorizontalDragGestures(
          onDragStart = {
            dragFraction = (positionProvider().toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            isDragging = true
          },
          onHorizontalDrag = { change, dragAmount ->
            change.consume()
            val totalWavePx = (size.width * 1.65f).coerceAtLeast(1f)
            dragFraction = (dragFraction - dragAmount / totalWavePx).coerceIn(0f, 1f)
          },
          onDragEnd = {
            val targetMs = (dragFraction * durationMs).toLong()
            isDragging = false
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSeekToMs(targetMs)
          },
          onDragCancel = { isDragging = false },
        )
      },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val centerX = size.width * 0.5f
      val centerY = size.height * 0.5f
      val barStep = 6.2.dp.toPx()
      val barWidth = 4.0.dp.toPx()
      val corner = CornerRadius(barWidth / 2f, barWidth / 2f)
      val maxHalfH = size.height * 0.46f
      val totalWaveWidth = barCount * barStep
      val activeFraction = if (isDragging) {
        dragFraction
      } else if (durationMs > 0L) {
        (positionProvider().toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
      } else {
        0f
      }
      val scrollOffset = activeFraction * totalWaveWidth

      for (i in 0 until barCount) {
        val x = centerX + (i * barStep - scrollOffset)
        if (x < -barStep || x > size.width + barStep) continue
        val h = (barHeights[i] * maxHalfH).coerceAtLeast(4.dp.toPx())
        val isPlayed = x < centerX
        val edgeFade = (1f - (abs(x - centerX) / (size.width * 0.53f))).coerceIn(0.22f, 1f)
        val color = if (isPlayed) {
          Color.White.copy(alpha = 0.25f * edgeFade)
        } else {
          Color.White.copy(alpha = 0.85f * edgeFade)
        }
        drawRoundRect(
          color = color,
          topLeft = Offset(x - barWidth / 2f, centerY - h),
          size = Size(barWidth, h * 2f),
          cornerRadius = corner,
        )
      }

      if (isDragging) {
        drawLine(
          color = Color.White.copy(alpha = 0.92f),
          start = Offset(centerX, size.height * 0.04f),
          end = Offset(centerX, size.height * 0.96f),
          strokeWidth = 1.6.dp.toPx(),
        )
      }
    }

    // Pure-black 72dp Play circle (paused) <-> 32x24dp [||] pill (playing)
    Box(
      modifier = Modifier
        .size(74.dp)
        .graphicsLayer {
          alpha = buttonAlpha
          scaleX = dragShrink
          scaleY = dragShrink
        }
        .drawBehind {
          val w = (72f - 40f * playPillMorph).dp.toPx()
          val h = (72f - 47f * playPillMorph).dp.toPx()
          val r = (36f - 27f * playPillMorph).dp.toPx()
          drawRoundRect(
            color = Color(0xF507080B),
            topLeft = Offset((size.width - w) * 0.5f, (size.height - h) * 0.5f),
            size = Size(w, h),
            cornerRadius = CornerRadius(r, r),
          )
        }
        .clickable(
          enabled = !isDragging,
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = onTogglePlay,
        ),
      contentAlignment = Alignment.Center,
    ) {
      val iconScale = 1f - 0.52f * playPillMorph
      Icon(
        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
        contentDescription = if (isPlaying) "Pause" else "Play",
        tint = Color.White,
        modifier = Modifier
          .size(38.dp)
          .graphicsLayer {
            scaleX = iconScale
            scaleY = iconScale
          },
      )
    }

    if (proButtons) {
      Surface(
        shape = CircleShape,
        color = Color(0xEB07080B),
        modifier = Modifier
          .size(46.dp)
          .offset { IntOffset(-74.dp.toPx().roundToInt(), 0) }
          .graphicsLayer { alpha = buttonAlpha; scaleX = dragShrink; scaleY = dragShrink }
          .clickable(enabled = !isDragging, onClick = onPrev),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(26.dp))
        }
      }
      Surface(
        shape = CircleShape,
        color = Color(0xEB07080B),
        modifier = Modifier
          .size(46.dp)
          .offset { IntOffset(74.dp.toPx().roundToInt(), 0) }
          .graphicsLayer { alpha = buttonAlpha; scaleX = dragShrink; scaleY = dragShrink }
          .clickable(enabled = !isDragging, onClick = onNext),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(26.dp))
        }
      }
      TimePill(
        text = formatScrollSec(elapsedSeconds),
        modifier = Modifier.align(Alignment.BottomStart).padding(start = 6.dp),
      )
      TimePill(
        text = formatScrollSec((durationMs / 1000L).coerceAtLeast(0L)),
        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 6.dp),
      )
    } else {
      TimePill(
        text = formatScrollSec(elapsedSeconds),
        modifier = Modifier.graphicsLayer { translationX = -pillOffsetDp.dp.toPx() },
      )
      TimePill(
        text = formatScrollSec((durationMs / 1000L).coerceAtLeast(0L)),
        modifier = Modifier.graphicsLayer { translationX = pillOffsetDp.dp.toPx() },
      )
    }
  }
}

@Composable
private fun TimePill(
  text: String,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .height(25.dp)
      .background(Color(0xF507080B), RoundedCornerShape(12.dp))
      .padding(horizontal = 9.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall.copy(
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
      ),
      color = Color.White,
    )
  }
}

private fun formatScrollSec(totalSec: Long): String =
  String.format(Locale.US, "%d:%02d", totalSec / 60L, totalSec % 60L)
