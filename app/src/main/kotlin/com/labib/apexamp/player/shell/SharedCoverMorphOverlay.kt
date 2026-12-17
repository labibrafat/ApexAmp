package com.labib.apexamp.player.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/**
 * The album cover in flight between Now Playing and a thumbnail. It is laid out once at the big
 * cover's size; every frame only moves and scales a layer, so dragging never recomposes it.
 *
 * [progress] is 0 at the full cover and 1 at the thumbnail.
 */
@Composable
fun SharedCoverMorphOverlay(
  artworkUri: String?,
  accentColor: Color,
  startCoverRect: Rect?,
  targetThumbRect: () -> Rect?,
  progress: () -> Float,
  startCorner: Dp,
  endCorner: Dp = 14.dp,
) {
  val from = startCoverRect ?: return
  if (from.width <= 1f) return
  val density = LocalDensity.current
  val width = with(density) { from.width.toDp() }
  val height = with(density) { from.height.toDp() }

  Box(
    modifier = Modifier
      .size(width = width, height = height)
      .graphicsLayer {
        val t = progress().coerceIn(0f, 1f)
        val to = targetThumbRect()
        if (to == null || to.width <= 1f) {
          alpha = 0f
        } else {
          val current = lerp(from, to, t)
          val sx = current.width / from.width
          val sy = current.height / from.height
          transformOrigin = TransformOrigin(0f, 0f)
          translationX = current.left
          translationY = current.top
          scaleX = sx
          scaleY = sy
          // The layer is scaled, so the radius is divided back to stay visually correct.
          val radius = startCorner.toPx() + (endCorner.toPx() - startCorner.toPx()) * t
          shape = RoundedCornerShape(radius / sx.coerceAtLeast(0.01f))
          clip = true
        }
      }
      .background(Color(0xFF141822)),
    contentAlignment = Alignment.Center,
  ) {
    if (artworkUri != null) {
      AsyncImage(
        model = artworkUri,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Brush.radialGradient(listOf(accentColor.copy(alpha = 0.28f), Color(0xFF10131C)))),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          Icons.Rounded.Album,
          contentDescription = null,
          tint = accentColor.copy(alpha = 0.72f),
          modifier = Modifier.size(width * 0.36f),
        )
      }
    }
  }
}
