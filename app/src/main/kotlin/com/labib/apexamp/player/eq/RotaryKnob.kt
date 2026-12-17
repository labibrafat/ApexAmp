package com.labib.apexamp.player.eq

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun RotaryKnob(
  label: String,
  value: Float,
  valueRange: ClosedFloatingPointRange<Float>,
  defaultValue: Float,
  valueText: String,
  accentColor: Color,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
  bidirectional: Boolean = true,
) {
  val latestValue by rememberUpdatedState(value)
  val latestOnChange by rememberUpdatedState(onValueChange)
  val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-4f)
  val norm = ((value - valueRange.start) / span).coerceIn(0f, 1f)

  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Canvas(
      modifier = Modifier
        .size(72.dp)
        .pointerInput(valueRange, defaultValue) {
          detectTapGestures(onDoubleTap = { latestOnChange(defaultValue) })
        }
        .pointerInput(valueRange) {
          detectVerticalDragGestures { change, dragAmount ->
            change.consume()
            val deltaNorm = -dragAmount / 220f
            val next = (latestValue + deltaNorm * span)
              .coerceIn(valueRange.start, valueRange.endInclusive)
            latestOnChange(next)
          }
        },
    ) {
      val startAngle = 135f
      val sweepTotal = 270f
      val pad = 7.dp.toPx()
      val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
      val arcTopLeft = Offset(pad, pad)

      // Background recessed LED arc track
      drawArc(
        color = Color.White.copy(alpha = 0.12f),
        startAngle = startAngle,
        sweepAngle = sweepTotal,
        useCenter = false,
        topLeft = arcTopLeft,
        size = arcSize,
        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
      )

      // Active arc glow
      if (bidirectional) {
        val midAngle = startAngle + sweepTotal * 0.5f
        val deltaSweep = (norm - 0.5f) * sweepTotal
        drawArc(
          color = accentColor,
          startAngle = midAngle,
          sweepAngle = deltaSweep,
          useCenter = false,
          topLeft = arcTopLeft,
          size = arcSize,
          style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round),
        )
      } else {
        drawArc(
          color = accentColor,
          startAngle = startAngle,
          sweepAngle = norm * sweepTotal,
          useCenter = false,
          topLeft = arcTopLeft,
          size = arcSize,
          style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round),
        )
      }

      // Metallic brushed-dark dial cap
      val center = Offset(size.width / 2f, size.height / 2f)
      val dialRadius = size.minDimension * 0.34f
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(Color(0xFF282E3D), Color(0xFF12151E)),
          center = Offset(center.x - dialRadius * 0.25f, center.y - dialRadius * 0.25f),
          radius = dialRadius * 1.4f,
        ),
        radius = dialRadius,
        center = center,
      )
      drawCircle(
        color = Color.White.copy(alpha = 0.14f),
        radius = dialRadius,
        center = center,
        style = Stroke(width = 1.dp.toPx()),
      )

      // Indicator line on knob cap
      val angleDeg = startAngle + norm * sweepTotal
      val rad = angleDeg * (PI / 180.0)
      val inner = Offset(
        x = center.x + (dialRadius * 0.30f) * cos(rad).toFloat(),
        y = center.y + (dialRadius * 0.30f) * sin(rad).toFloat(),
      )
      val outer = Offset(
        x = center.x + (dialRadius * 0.85f) * cos(rad).toFloat(),
        y = center.y + (dialRadius * 0.85f) * sin(rad).toFloat(),
      )
      drawLine(
        color = accentColor,
        start = inner,
        end = outer,
        strokeWidth = 2.6.dp.toPx(),
        cap = StrokeCap.Round,
      )
    }

    Spacer(Modifier.height(2.dp))
    Text(
      text = valueText,
      style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold),
      color = accentColor,
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
