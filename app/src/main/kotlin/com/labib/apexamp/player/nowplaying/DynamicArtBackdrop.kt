package com.labib.apexamp.player.nowplaying

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.labib.apexamp.ui.theme.AmoledBlack
import com.labib.apexamp.ui.theme.ApexAmpSkin
import com.labib.apexamp.ui.theme.ArtworkPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DynamicArtBackdrop(
  artworkUri: String?,
  palette: ArtworkPalette,
  skin: ApexAmpSkin,
  dimForList: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val topColor by animateColorAsState(
    targetValue = if (skin == ApexAmpSkin.AMOLED) AmoledBlack else palette.backdropTop,
    animationSpec = tween(550),
    label = "backdropTop",
  )
  val baseColor by animateColorAsState(
    targetValue = if (skin == ApexAmpSkin.AMOLED) AmoledBlack else palette.backdropBottom,
    animationSpec = tween(550),
    label = "backdropBottom",
  )
  val accentGlow by animateColorAsState(
    targetValue = palette.accent.copy(
      alpha = when {
        skin == ApexAmpSkin.AMOLED -> 0.12f
        dimForList -> 0.18f
        else -> 0.28f
      },
    ),
    animationSpec = tween(550),
    label = "accentGlow",
  )
  val artAlpha by animateFloatAsState(
    targetValue = when {
      skin == ApexAmpSkin.AMOLED -> 0.26f
      dimForList -> 0.36f
      else -> 0.54f
    },
    animationSpec = tween(350),
    label = "artAlpha",
  )

  // Blurred once per track from a tiny copy, instead of blurring the full screen every frame.
  var blurred by remember { mutableStateOf<ImageBitmap?>(null) }
  LaunchedEffect(artworkUri) {
    blurred = artworkUri?.let { loadBlurredArt(context, it) }
  }

  Box(modifier = modifier.fillMaxSize().background(baseColor)) {
    Crossfade(
      targetState = blurred,
      animationSpec = tween(480),
      label = "artBackdropCrossfade",
    ) { bitmap ->
      if (bitmap != null) {
        Image(
          bitmap = bitmap,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          filterQuality = FilterQuality.Low,
          modifier = Modifier
            .fillMaxSize()
            .alpha(artAlpha),
        )
      }
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colorStops = arrayOf(
              0.0f to topColor.copy(alpha = if (dimForList) 0.72f else 0.48f),
              0.42f to accentGlow,
              0.80f to baseColor.copy(alpha = if (dimForList) 0.90f else 0.86f),
              1.0f to baseColor,
            ),
          ),
        ),
    )
  }
}

private suspend fun loadBlurredArt(context: Context, uri: String): ImageBitmap? {
  val request = ImageRequest.Builder(context)
    .data(uri)
    .size(64)
    .allowHardware(false)
    .build()
  val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return null
  return withContext(Dispatchers.Default) {
    runCatching { boxBlur(result.image.toBitmap(), radius = 4, passes = 3).asImageBitmap() }.getOrNull()
  }
}

private fun boxBlur(source: Bitmap, radius: Int, passes: Int): Bitmap {
  val width = source.width
  val height = source.height
  var input = IntArray(width * height)
  var output = IntArray(width * height)
  source.getPixels(input, 0, width, 0, 0, width, height)

  repeat(passes * 2) { pass ->
    val horizontal = pass % 2 == 0
    for (y in 0 until height) {
      for (x in 0 until width) {
        var r = 0
        var g = 0
        var b = 0
        for (k in -radius..radius) {
          val sx = if (horizontal) (x + k).coerceIn(0, width - 1) else x
          val sy = if (horizontal) y else (y + k).coerceIn(0, height - 1)
          val c = input[sy * width + sx]
          r += (c shr 16) and 0xFF
          g += (c shr 8) and 0xFF
          b += c and 0xFF
        }
        val n = radius * 2 + 1
        output[y * width + x] = (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
      }
    }
    val swap = input
    input = output
    output = swap
  }

  return Bitmap.createBitmap(input, width, height, Bitmap.Config.ARGB_8888)
}
