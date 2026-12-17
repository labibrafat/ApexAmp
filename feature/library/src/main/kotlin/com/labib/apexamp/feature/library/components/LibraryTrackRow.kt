package com.labib.apexamp.feature.library.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.labib.apexamp.feature.library.formatTimeMs
import com.labib.apexamp.library.artwork.ArtworkRepository
import com.labib.apexamp.library.db.TrackEntity
import com.labib.apexamp.library.db.TrackSourceType
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryTrackRow(
  track: TrackEntity,
  artworkRepository: ArtworkRepository,
  accentColor: Color,
  onClick: () -> Unit,
  onPlayNext: () -> Unit = {},
  onAddToPlaylist: () -> Unit = {},
  onLongPress: (() -> Unit)? = null,
  artSize: Dp = 66.dp,
  showTitlesOnly: Boolean = false,
  isActive: Boolean = false,
  onActiveThumbPositioned: ((Rect) -> Unit)? = null,
  artSharedModifier: Modifier = Modifier,
) {
  val haptic = LocalHapticFeedback.current
  val resolvedArt by produceState(initialValue = track.albumArtUri, track.id, track.uri, track.albumArtUri) {
    value = artworkRepository.resolveArtworkUri(track.id, track.uri, track.albumArtUri)
  }

  val pillBg = if (isActive) {
    Modifier
      .padding(horizontal = 4.dp, vertical = 2.dp)
      .clip(RoundedCornerShape(22.dp))
      .background(Color.White.copy(alpha = 0.10f))
  } else {
    Modifier.padding(horizontal = 4.dp)
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .then(pillBg)
      .combinedClickable(
        onClick = onClick,
        onLongClick = {
          haptic.performHapticFeedback(HapticFeedbackType.LongPress)
          onLongPress?.invoke()
        },
      )
      .padding(horizontal = 10.dp, vertical = if (artSize >= 56.dp) 8.dp else 5.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val thumbPosMod = if (isActive && onActiveThumbPositioned != null) {
      Modifier.onGloballyPositioned { coords ->
        if (coords.isAttached) onActiveThumbPositioned(coords.boundsInRoot())
      }
    } else {
      Modifier
    }

    Box(
      modifier = artSharedModifier
        .then(thumbPosMod)
        .size(artSize)
        .clip(RoundedCornerShape(if (artSize >= 60.dp) 15.dp else 11.dp))
        .background(Color.White.copy(alpha = 0.07f)),
      contentAlignment = Alignment.Center,
    ) {
      if (resolvedArt != null) {
        AsyncImage(
          model = resolvedArt,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        Icon(
          Icons.Rounded.MusicNote,
          contentDescription = null,
          tint = accentColor.copy(alpha = 0.72f),
          modifier = Modifier.size(artSize * 0.44f),
        )
      }
    }

    Spacer(Modifier.width(14.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = track.title,
        fontSize = if (artSize >= 56.dp) 16.5.sp else 14.5.sp,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!showTitlesOnly) {
        Spacer(Modifier.height(1.dp))
        val line2 = if (track.album.isNotBlank()) "${track.artist} - ${track.album}" else track.artist
        Text(
          text = line2,
          fontSize = if (artSize >= 56.dp) 13.5.sp else 12.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = Color.White.copy(alpha = 0.84f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(1.dp))
        val cuePrefix = if (track.sourceType == TrackSourceType.CUE_SUBTRACK) "CUE #${track.cueTrackNumber} | " else ""
        val codecLower = track.codecName.lowercase(Locale.US).ifBlank { "audio" }
        val hiResSuffix = buildString {
          if (track.sampleRateHz > 48_000) append(" | ${track.sampleRateHz / 1000} kHz")
          if (track.bitDepth > 16) append(" | ${track.bitDepth} bit")
        }
        Text(
          text = "🎼 $cuePrefix${formatTimeMs(track.durationMs)} | $codecLower$hiResSuffix",
          fontSize = 12.sp,
          fontWeight = FontWeight.Medium,
          color = Color.White.copy(alpha = 0.50f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
