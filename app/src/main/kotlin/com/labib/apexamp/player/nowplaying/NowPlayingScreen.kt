package com.labib.apexamp.player.nowplaying

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.labib.apexamp.feature.library.ScrollingWaveformSeekBar
import com.labib.apexamp.feature.library.WaveformSeekBar
import com.labib.apexamp.model.SignalPathReport
import com.labib.apexamp.model.TrackItem
import com.labib.apexamp.ui.theme.ArtworkPalette
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NowPlayingScreen(
  queue: List<TrackItem>,
  activeArtworkUri: String?,
  originBadge: String,
  palette: ArtworkPalette,
  queueIndex: Int,
  isPlaying: Boolean,
  shuffleEnabled: Boolean,
  repeatMode: Int,
  positionProvider: () -> Long,
  durationMs: Long,
  waveformPeaks: ByteArray?,
  signalPath: SignalPathReport,
  crossfadeMs: Int,
  blendedCover: Boolean,
  scrollingWaveform: Boolean,
  proButtons: Boolean,
  hideCoverForMorph: Boolean = false,
  onCoverPositioned: ((Rect) -> Unit)? = null,
  onSelectIndex: (Int) -> Unit,
  onPageDragFraction: (basePage: Int, offsetFraction: Float) -> Unit,
  onVerticalCollapseDelta: (Float) -> Unit,
  onVerticalCollapseEnd: (velocityY: Float) -> Unit,
  controlsShift: () -> Float = { 0f },
  onOpenLyrics: () -> Unit,
  onOpenQueue: () -> Unit,
  onOpenSignalPath: () -> Unit,
  onCycleCrossfade: () -> Unit,
  onTapCoverToLibrary: () -> Unit,
  onSeekMs: (Long) -> Unit,
  onPrev: () -> Unit,
  onTogglePlay: () -> Unit,
  onNext: () -> Unit,
  onToggleShuffle: () -> Unit,
  onCycleRepeat: () -> Unit,
  bottomContentPadding: Dp = 68.dp,
  modifier: Modifier = Modifier,
) {
  var infoTickerMode by remember { mutableIntStateOf(0) }
  val nextTrack = queue.getOrNull(queueIndex + 1)
  // Controls trail the finger. The cover's gesture area is not moved, so drag deltas stay true.
  val shift = Modifier.graphicsLayer { translationY = controlsShift() }

  Column(
    modifier = modifier
      .fillMaxSize()
      .then(if (blendedCover) Modifier else Modifier.statusBarsPadding())
      .padding(bottom = bottomContentPadding),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    SwipeableAlbumArt(
      queue = queue,
      currentIndex = queueIndex,
      activeArtworkUri = activeArtworkUri,
      accentColor = palette.accent,
      blendedCover = blendedCover,
      hideCoverForMorph = hideCoverForMorph,
      onCoverPositioned = onCoverPositioned,
      onSelectIndex = onSelectIndex,
      onPageDragFraction = onPageDragFraction,
      onTapCoverToList = onTapCoverToLibrary,
      onVerticalCollapseDelta = onVerticalCollapseDelta,
      onVerticalCollapseEnd = onVerticalCollapseEnd,
      onSwipeUpToLyrics = onOpenLyrics,
      onOpenLyrics = onOpenLyrics,
      onLongPressCover = onOpenQueue,
      modifier = Modifier.weight(1f, fill = false),
    )

    // 4 Clean Utility Icons matching ref_nowplaying.png
    Row(
      modifier = shift
        .fillMaxWidth()
        .padding(horizontal = 24.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCycleCrossfade) {
          Icon(
            Icons.Rounded.GraphicEq,
            contentDescription = "Crossfade",
            tint = if (crossfadeMs > 0) Color.White else Color.White.copy(alpha = 0.50f),
            modifier = Modifier.size(25.dp),
          )
        }
        IconButton(onClick = onOpenQueue) {
          Icon(
            Icons.Rounded.AccessTime,
            contentDescription = "Queue",
            tint = Color.White.copy(alpha = 0.50f),
            modifier = Modifier.size(24.dp),
          )
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCycleRepeat, enabled = queue.isNotEmpty()) {
          Icon(
            imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            contentDescription = "Repeat",
            tint = if (repeatMode != Player.REPEAT_MODE_OFF) Color.White else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(25.dp),
          )
        }
        IconButton(onClick = onToggleShuffle, enabled = queue.isNotEmpty()) {
          Icon(
            Icons.Rounded.Shuffle,
            contentDescription = "Shuffle",
            tint = if (shuffleEnabled) Color.White else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(25.dp),
          )
        }
      }
    }

    if (scrollingWaveform) {
      ScrollingWaveformSeekBar(
        peaks = waveformPeaks,
        durationMs = durationMs,
        positionProvider = positionProvider,
        isPlaying = isPlaying,
        proButtons = proButtons,
        accentColor = palette.accent,
        onSeekToMs = onSeekMs,
        onTogglePlay = onTogglePlay,
        onPrev = onPrev,
        onNext = onNext,
        modifier = shift.padding(horizontal = 4.dp),
      )
    } else {
      Column(
        modifier = shift.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        LiveWaveformSeekBar(waveformPeaks, durationMs, positionProvider, onSeekMs, palette.accent)
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = onPrev, enabled = queue.isNotEmpty(), modifier = Modifier.size(52.dp)) {
            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(34.dp))
          }
          Surface(
            shape = CircleShape,
            color = palette.accent,
            modifier = Modifier.size(64.dp).shadow(14.dp, CircleShape, ambientColor = palette.accent, spotColor = palette.accent).clickable(enabled = queue.isNotEmpty(), onClick = onTogglePlay),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(34.dp))
            }
          }
          IconButton(onClick = onNext, enabled = queue.isNotEmpty(), modifier = Modifier.size(52.dp)) {
            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(34.dp))
          }
        }
      }
    }

    // Clean borderless metadata ticker matching ref_nowplaying.png ("🎼 ALL SONGS - 14 / 930")
    val tickerText = when (infoTickerMode % 4) {
      0 -> if (queue.isNotEmpty() && queueIndex >= 0) "🎼 $originBadge - ${queueIndex + 1} / ${queue.size}" else "QUEUE EMPTY"
      1 -> if (signalPath.sourceRateHz > 0) {
        val khz = String.format(Locale.US, "%.1f KHZ", signalPath.sourceRateHz / 1000.0)
        val bits = if (signalPath.sourceBitDepth > 0) "${signalPath.sourceBitDepth} BIT " else ""
        "$bits$khz ${signalPath.sourceCodec}"
      } else {
        "64-BIT SVF ENGINE • IDLE"
      }
      2 -> "${signalPath.outputBackend.uppercase(Locale.US)} • ${signalPath.outputRateHz / 1000} KHZ • ${signalPath.actualSharingMode.uppercase(Locale.US)}"
      else -> if (nextTrack != null) "NEXT: ${nextTrack.title.uppercase(Locale.US)}" else if (crossfadeMs > 0) "CROSSFADE ${crossfadeMs / 1000}S" else "GAPLESS"
    }

    Text(
      text = tickerText,
      fontSize = 11.5.sp,
      fontWeight = FontWeight.Bold,
      letterSpacing = 0.4.sp,
      color = Color.White.copy(alpha = 0.86f),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = shift
        .combinedClickable(
          onClick = { infoTickerMode = (infoTickerMode + 1) % 4 },
          onLongClick = onOpenSignalPath,
        )
        .padding(horizontal = 16.dp, vertical = 6.dp),
    )
  }
}

/** Reads the per-frame position here so only the seek bar recomposes, not the whole screen. */
@Composable
private fun LiveWaveformSeekBar(
  peaks: ByteArray?,
  durationMs: Long,
  positionProvider: () -> Long,
  onSeekMs: (Long) -> Unit,
  accentColor: Color,
) {
  WaveformSeekBar(
    peaks = peaks,
    durationMs = durationMs,
    positionMs = positionProvider(),
    onSeekToMs = onSeekMs,
    accentColor = accentColor,
  )
}
