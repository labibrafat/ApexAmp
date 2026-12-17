package com.labib.apexamp.player.lyrics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.labib.apexamp.library.lyrics.ParsedLyrics
import com.labib.apexamp.model.TrackItem
import java.util.Locale

data class ResolvedLyricsDisplay(
  val trackKey: String,
  val track: TrackItem?,
  val artworkUri: String?,
  val lyrics: ParsedLyrics?,
)

@Composable
fun LyricsScreen(
  display: ResolvedLyricsDisplay,
  positionProvider: () -> Long,
  fontScale: Float,
  accentColor: Color,
  bottomContentPadding: Dp,
  onFontScaleChange: (Float) -> Unit,
  onSeekToMs: (Long) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptic = LocalHapticFeedback.current
  var liveScale by remember(fontScale) { mutableFloatStateOf(fontScale) }
  val onScaleUpdated by rememberUpdatedState(onFontScaleChange)

  Box(
    modifier = modifier
      .fillMaxSize()
      .statusBarsPadding()
      .padding(bottom = bottomContentPadding)
      .pointerInput(Unit) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false)
          var zoomed = false
          do {
            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
            if (event.changes.count { it.pressed } >= 2) {
              val zoom = event.calculateZoom()
              if (zoom != 1f && zoom > 0f) {
                val next = (liveScale * zoom).coerceIn(0.65f, 1.65f)
                liveScale = next
                zoomed = true
              }
              event.changes.forEach { it.consume() }
            }
          } while (event.changes.any { it.pressed })
          // Save once, after the fingers lift.
          if (zoomed) onScaleUpdated(liveScale)
        }
      }
      .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
      .drawWithContent {
        drawContent()
        drawRect(
          brush = Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.04f to Color.Black,
            0.91f to Color.Black,
            1.0f to Color.Transparent,
          ),
          blendMode = BlendMode.DstIn,
        )
      },
  ) {
    AnimatedContent(
      targetState = display,
      contentKey = { it.trackKey },
      transitionSpec = {
        fadeIn(tween(260, easing = FastOutSlowInEasing)) togetherWith
          fadeOut(tween(190, easing = FastOutSlowInEasing))
      },
      label = "lyricsZeroFlashTransition",
    ) { snap ->
      val listState = rememberLazyListState()
      val parsed = snap.lyrics
      // Recomposes only when the active line changes, not on every playback frame.
      val activeIdx by remember(parsed) { derivedStateOf { parsed?.activeLineIndex(positionProvider()) ?: -1 } }

      LaunchedEffect(activeIdx, snap.trackKey) {
        if (activeIdx >= 0 && !listState.isScrollInProgress) {
          // +1 accounts for the scrollable header item at index 0; -210 places active line in upper-third
          listState.animateScrollToItem(index = activeIdx + 1, scrollOffset = -210)
        }
      }

      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 180.dp),
        verticalArrangement = Arrangement.spacedBy((14f * liveScale).dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        // Scrollable top header (moves up cleanly with the lyrics when scrolling!)
        item(key = "lyrics_header") {
          LyricsHeaderRow(
            track = snap.track,
            artworkUri = snap.artworkUri,
            accentColor = accentColor,
            onTapHeader = onClose,
          )
        }

        if (parsed == null || parsed.lines.isEmpty()) {
          item(key = "lyrics_empty") {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(top = 120.dp, start = 16.dp, end = 16.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = "No lyrics found",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.88f),
              )
              Spacer(Modifier.height(6.dp))
              Text(
                text = "Place a .lrc file next to the track or embed LYRICS/USLT tags",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.52f),
                textAlign = TextAlign.Center,
              )
            }
          }
        } else {
          itemsIndexed(parsed.lines) { idx, line ->
            val isActive = parsed.isSynced && idx == activeIdx
            val textColor by animateColorAsState(
              targetValue = when {
                !parsed.isSynced -> Color.White.copy(alpha = 0.85f)
                isActive -> Color.White
                else -> Color.White.copy(alpha = 0.36f)
              },
              animationSpec = tween(200),
              label = "lyricColor",
            )
            // Scale instead of changing the font size, so lines never reflow while playing.
            val emphasis by animateFloatAsState(
              targetValue = if (isActive) 1.06f else 1f,
              animationSpec = tween(220),
              label = "lyricScale",
            )
            val fontSize = (21f * liveScale).sp

            Text(
              text = line.text,
              fontSize = fontSize,
              lineHeight = fontSize * 1.30f,
              fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
              color = textColor,
              textAlign = TextAlign.Center,
              modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { scaleX = emphasis; scaleY = emphasis }
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = parsed.isSynced && line.timeMs >= 0L) {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onSeekToMs(line.timeMs)
                }
                .padding(vertical = 3.dp, horizontal = 6.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun LyricsHeaderRow(
  track: TrackItem?,
  artworkUri: String?,
  accentColor: Color,
  onTapHeader: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onTapHeader)
      .padding(bottom = 14.dp, top = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .size(52.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(Color.White.copy(alpha = 0.08f)),
      contentAlignment = Alignment.Center,
    ) {
      if (artworkUri != null) {
        AsyncImage(model = artworkUri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
      } else {
        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = accentColor)
      }
    }
    Spacer(Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = track?.title ?: "No Track",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      val sub = buildString {
        append(track?.artist.orEmpty())
        if (!track?.album.isNullOrBlank()) append(" - ${track.album}")
      }
      Text(
        text = sub,
        style = MaterialTheme.typography.bodySmall,
        color = Color.White.copy(alpha = 0.78f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (track != null) {
        val sec = (track.durationMs / 1000L).coerceAtLeast(0L)
        val dur = String.format(Locale.US, "%d:%02d", sec / 60L, sec % 60L)
        Text(
          text = "$dur | ${track.codecName.lowercase()}",
          style = MaterialTheme.typography.labelSmall,
          color = Color.White.copy(alpha = 0.56f),
          maxLines = 1,
        )
      }
    }
  }
}
