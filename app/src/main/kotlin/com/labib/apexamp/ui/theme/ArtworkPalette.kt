package com.labib.apexamp.ui.theme

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.graphics.Color as AndroidColor

@Immutable
data class ArtworkPalette(
  val accent: Color = AudiophileCyan,
  val accentSoft: Color = AudiophileCyan.copy(alpha = 0.24f),
  val backdropTop: Color = Color(0xFF162436),
  val backdropBottom: Color = ObsidianBg,
)

fun lerpPalette(a: ArtworkPalette, b: ArtworkPalette, fraction: Float): ArtworkPalette {
  val t = fraction.coerceIn(0f, 1f)
  if (t <= 0.001f) return a
  if (t >= 0.999f) return b
  val acc = lerp(a.accent, b.accent, t)
  return ArtworkPalette(
    accent = acc,
    accentSoft = acc.copy(alpha = 0.24f),
    backdropTop = lerp(a.backdropTop, b.backdropTop, t),
    backdropBottom = lerp(a.backdropBottom, b.backdropBottom, t),
  )
}

object ArtworkPaletteExtractor {
  suspend fun extract(context: Context, artUriString: String?): ArtworkPalette {
    if (artUriString.isNullOrBlank()) return ArtworkPalette()
    return withContext(Dispatchers.Default) {
      val pixels = loadSampledPixels(context, artUriString) ?: return@withContext ArtworkPalette()
      derivePalette(pixels)
    }
  }

  private fun loadSampledPixels(context: Context, uriString: String): IntArray? = runCatching {
    val uri = Uri.parse(uriString)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, bounds)
    }
    val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
    if (maxDim <= 0) return@runCatching null

    var sample = 1
    while ((maxDim / sample) > 32) sample *= 2

    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    val bmp = context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, opts)
    } ?: return@runCatching null

    try {
      val out = IntArray(bmp.width * bmp.height)
      bmp.getPixels(out, 0, bmp.width, 0, 0, bmp.width, bmp.height)
      out
    } finally {
      bmp.recycle()
    }
  }.getOrNull()

  private fun derivePalette(pixels: IntArray): ArtworkPalette {
    val hsv = FloatArray(3)
    var bestScore = -1f
    var bestHue = 196f
    var bestSat = 0.72f
    var avgR = 0f
    var avgG = 0f
    var avgB = 0f
    var count = 0

    for (px in pixels) {
      val a = AndroidColor.alpha(px)
      if (a < 180) continue
      val r = AndroidColor.red(px)
      val g = AndroidColor.green(px)
      val b = AndroidColor.blue(px)
      avgR += r
      avgG += g
      avgB += b
      count += 1

      AndroidColor.RGBToHSV(r, g, b, hsv)
      val sat = hsv[1]
      val value = hsv[2]
      // Prefer vibrant colors that aren't near-black or washed-out white
      if (value in 0.22f..0.95f && sat >= 0.25f) {
        val score = sat * (0.4f + 0.6f * value)
        if (score > bestScore) {
          bestScore = score
          bestHue = hsv[0]
          bestSat = sat
        }
      }
    }

    if (count == 0) return ArtworkPalette()

    val accentColor = if (bestScore > 0f) {
      val tunedHsv = floatArrayOf(bestHue, bestSat.coerceIn(0.48f, 0.85f), 0.94f)
      Color(AndroidColor.HSVToColor(tunedHsv))
    } else {
      AudiophileCyan
    }

    val topTint = if (bestScore > 0f) {
      val bgHsv = floatArrayOf(bestHue, (bestSat * 0.65f).coerceIn(0.25f, 0.7f), 0.22f)
      Color(AndroidColor.HSVToColor(bgHsv))
    } else {
      Color(
        red = ((avgR / count) / 255f * 0.24f).coerceIn(0.05f, 0.22f),
        green = ((avgG / count) / 255f * 0.24f).coerceIn(0.05f, 0.22f),
        blue = ((avgB / count) / 255f * 0.24f).coerceIn(0.07f, 0.26f),
      )
    }

    return ArtworkPalette(
      accent = accentColor,
      accentSoft = accentColor.copy(alpha = 0.22f),
      backdropTop = topTint,
      backdropBottom = ObsidianBg,
    )
  }
}
