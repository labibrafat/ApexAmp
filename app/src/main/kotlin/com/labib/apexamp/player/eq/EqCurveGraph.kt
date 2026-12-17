package com.labib.apexamp.player.eq

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.labib.apexamp.model.EqBandConfig
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow

@Composable
fun EqCurveGraph(
  bands: List<EqBandConfig>,
  selectedBandIndex: Int,
  preampDb: Float,
  eqBypassed: Boolean,
  accentColor: Color,
  onSelectBand: (Int) -> Unit,
  onBandDrag: (index: Int, freqHz: Float, gainDb: Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val latestBands by rememberUpdatedState(bands)
  val latestSelected by rememberUpdatedState(selectedBandIndex)
  val latestOnSelect by rememberUpdatedState(onSelectBand)
  val latestOnDrag by rememberUpdatedState(onBandDrag)
  var draggedBand by remember { mutableIntStateOf(-1) }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .height(178.dp),
    shape = RoundedCornerShape(16.dp),
    color = Color(0xFF0A0D13),
    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.10f)),
  ) {
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(178.dp)
        .pointerInput(Unit) {
          detectTapGestures { tap ->
            val nearest = findNearestBand(latestBands, tap, size.width.toFloat(), size.height.toFloat())
            if (nearest >= 0) latestOnSelect(nearest)
          }
        }
        .pointerInput(Unit) {
          detectDragGestures(
            onDragStart = { start ->
              val picked = findNearestBand(latestBands, start, size.width.toFloat(), size.height.toFloat())
              draggedBand = if (picked >= 0) picked else latestSelected
              latestOnSelect(draggedBand)
            },
            onDrag = { change, _ ->
              change.consume()
              val idx = draggedBand
              if (idx in latestBands.indices) {
                val freq = xToFreq(change.position.x, size.width.toFloat())
                val gain = yToGain(change.position.y, size.height.toFloat())
                latestOnDrag(idx, freq, gain)
              }
            },
            onDragEnd = { draggedBand = -1 },
            onDragCancel = { draggedBand = -1 },
          )
        },
    ) {
      val w = size.width
      val h = size.height
      val zeroY = gainToY(0f, h)

      // Horizontal dB reference lines (+12, +6, 0, -6, -12)
      listOf(12f, 6f, 0f, -6f, -12f).forEach { db ->
        val y = gainToY(db, h)
        drawLine(
          color = if (db == 0f) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.07f),
          start = Offset(0f, y),
          end = Offset(w, y),
          strokeWidth = if (db == 0f) 1.2.dp.toPx() else 0.7.dp.toPx(),
        )
      }

      // Logarithmic vertical frequency grid lines
      listOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f).forEach { f ->
        val x = freqToX(f, w)
        drawLine(
          color = Color.White.copy(alpha = 0.06f),
          start = Offset(x, 0f),
          end = Offset(x, h),
          strokeWidth = 0.7.dp.toPx(),
        )
      }

      // Combined SVF transfer curve + translucent fill
      val linePath = Path()
      val fillPath = Path()
      val steps = 96
      for (s in 0..steps) {
        val norm = s.toFloat() / steps.toFloat()
        val freq = 20.0 * (20000.0 / 20.0).pow(norm.toDouble())
        val db = SvfResponseMath.evalCombinedResponseDb(latestBands, freq, preampDb, eqBypassed)
        val x = norm * w
        val y = gainToY(db.toFloat(), h)
        if (s == 0) {
          linePath.moveTo(x, y)
          fillPath.moveTo(x, zeroY)
          fillPath.lineTo(x, y)
        } else {
          linePath.lineTo(x, y)
          fillPath.lineTo(x, y)
        }
      }
      fillPath.lineTo(w, zeroY)
      fillPath.close()

      val curveColor = if (eqBypassed) Color.White.copy(alpha = 0.35f) else accentColor
      drawPath(
        path = fillPath,
        brush = Brush.verticalGradient(
          listOf(curveColor.copy(alpha = 0.28f), curveColor.copy(alpha = 0.03f)),
        ),
      )
      drawPath(
        path = linePath,
        color = curveColor,
        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
      )

      // Draggable EQ Band Nodes
      latestBands.forEach { band ->
        val bx = freqToX(band.freqHz, w)
        val by = gainToY(band.gainDb, h)
        val isSel = band.index == latestSelected
        if (isSel) {
          drawCircle(
            color = accentColor.copy(alpha = 0.28f),
            radius = 13.dp.toPx(),
            center = Offset(bx, by),
          )
        }
        drawCircle(
          color = if (!band.enabled) Color(0xFF454E5E) else if (isSel) Color.White else accentColor,
          radius = if (isSel) 6.5.dp.toPx() else 4.5.dp.toPx(),
          center = Offset(bx, by),
        )
      }
    }
  }
}

private fun freqToX(freqHz: Float, width: Float): Float {
  val norm = (log10(freqHz.coerceIn(20f, 20000f) / 20f) / log10(20000f / 20f)).coerceIn(0f, 1f)
  return 16f + norm * (width - 32f).coerceAtLeast(1f)
}

private fun xToFreq(x: Float, width: Float): Float {
  val norm = ((x - 16f) / (width - 32f).coerceAtLeast(1f)).coerceIn(0f, 1f)
  return (20.0 * (20000.0 / 20.0).pow(norm.toDouble())).toFloat()
}

private fun gainToY(gainDb: Float, height: Float): Float {
  val norm = ((gainDb.coerceIn(-16f, 16f) + 16f) / 32f)
  return height - 14f - norm * (height - 28f).coerceAtLeast(1f)
}

private fun yToGain(y: Float, height: Float): Float {
  val norm = ((height - 14f - y) / (height - 28f).coerceAtLeast(1f)).coerceIn(0f, 1f)
  return (-15f + norm * 30f).coerceIn(-15f, 15f)
}

private fun findNearestBand(bands: List<EqBandConfig>, pt: Offset, width: Float, height: Float): Int {
  var bestIdx = -1
  var bestDist = Float.MAX_VALUE
  for (b in bands) {
    val d = hypot(pt.x - freqToX(b.freqHz, width), pt.y - gainToY(b.gainDb, height))
    if (d < bestDist) {
      bestDist = d
      bestIdx = b.index
    }
  }
  return bestIdx
}
