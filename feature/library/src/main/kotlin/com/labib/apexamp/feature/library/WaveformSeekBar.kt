package com.labib.apexamp.feature.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToLong

@Composable
fun WaveformSeekBar(
  peaks: ByteArray?,
  durationMs: Long,
  positionMs: Long,
  onSeekToMs: (Long) -> Unit,
  modifier: Modifier = Modifier,
  accentColor: Color = MaterialTheme.colorScheme.primary,
) {
  var isDragging by remember { mutableStateOf(false) }
  var dragFraction by remember { mutableFloatStateOf(0f) }

  val safeDuration = max(durationMs, 0L)
  val liveFraction = if (safeDuration > 0L) {
    (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
  } else {
    0f
  }
  val activeFraction = if (isDragging) dragFraction else liveFraction
  val displayPositionMs = if (isDragging && safeDuration > 0L) {
    (dragFraction * safeDuration).roundToLong()
  } else {
    positionMs.coerceAtLeast(0L)
  }

  val targetBars = remember(peaks) { waveformBars(peaks, 112) }
  val bars = rememberWaveformMorph(targetBars)

  val playedUpperColor = accentColor
  val playedLowerColor = accentColor.copy(alpha = 0.45f)
  val unplayedUpperColor = Color.White.copy(alpha = 0.22f)
  val unplayedLowerColor = Color.White.copy(alpha = 0.10f)

  Column(modifier = modifier.fillMaxWidth()) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(66.dp),
      contentAlignment = Alignment.TopCenter,
    ) {
      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(54.dp)
          .align(Alignment.BottomCenter)
          .pointerInput(safeDuration) {
            if (safeDuration <= 0L) return@pointerInput
            detectTapGestures { offset ->
              val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
              onSeekToMs((frac * safeDuration).roundToLong())
            }
          }
          .pointerInput(safeDuration) {
            if (safeDuration <= 0L) return@pointerInput
            detectHorizontalDragGestures(
              onDragStart = { offset ->
                isDragging = true
                dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
              },
              onHorizontalDrag = { change, _ ->
                change.consume()
                dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
              },
              onDragEnd = {
                val target = (dragFraction * safeDuration).roundToLong()
                isDragging = false
                onSeekToMs(target)
              },
              onDragCancel = { isDragging = false },
            )
          },
      ) {
        val barCount = 112
        val stepX = size.width / barCount
        val barWidth = (stepX * 0.56f).coerceAtLeast(2f)
        val axisY = size.height * 0.62f
        val maxUp = (axisY - 2.dp.toPx()).coerceAtLeast(6f)
        val maxDown = (size.height - axisY - 2.dp.toPx()).coerceAtLeast(4f)
        val minBar = 1.8.dp.toPx()

        for (i in 0 until barCount) {
          val amp = bars[i]

          val upH = (minBar + amp * (maxUp - minBar)).coerceAtLeast(minBar)
          val downH = (minBar * 0.7f + amp * (maxDown - minBar * 0.7f)).coerceAtLeast(1.5f)
          val x = i * stepX + (stepX - barWidth) / 2f
          val isPlayed = ((i + 0.5f) / barCount.toFloat()) <= activeFraction

          drawRoundRect(
            color = if (isPlayed) playedUpperColor else unplayedUpperColor,
            topLeft = Offset(x, axisY - upH),
            size = Size(barWidth, upH),
            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
          )
          drawRoundRect(
            color = if (isPlayed) playedLowerColor else unplayedLowerColor,
            topLeft = Offset(x, axisY + 1f),
            size = Size(barWidth, downH),
            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
          )
        }

        val headX = (activeFraction * size.width).coerceIn(2f, (size.width - 2f).coerceAtLeast(2f))
        drawLine(
          color = Color.White,
          start = Offset(headX, 0f),
          end = Offset(headX, size.height),
          strokeWidth = 2.dp.toPx(),
        )
      }

      if (isDragging) {
        Surface(
          color = accentColor.copy(alpha = 0.92f),
          shape = RoundedCornerShape(10.dp),
        ) {
          Text(
            text = formatTimeMs(displayPositionMs),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = Color.Black,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
          )
        }
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 4.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = formatTimeMs(displayPositionMs),
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
        color = accentColor,
      )
      Text(
        text = formatTimeMs(safeDuration),
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

fun formatTimeMs(ms: Long): String {
  val totalSec = (ms / 1000L).coerceAtLeast(0L)
  val min = totalSec / 60L
  val sec = totalSec % 60L
  return String.format(Locale.US, "%d:%02d", min, sec)
}
