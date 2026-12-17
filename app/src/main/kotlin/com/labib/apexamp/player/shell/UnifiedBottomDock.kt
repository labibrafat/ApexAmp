package com.labib.apexamp.player.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.labib.apexamp.model.TrackItem
import com.labib.apexamp.player.nowplaying.rememberTrackArtUri
import kotlin.math.absoluteValue

enum class ApexDestination {
  PLAYER,
  LIBRARY,
  EQ,
  SEARCH,
  LYRICS,
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UnifiedBottomDock(
  showMiniPlayer: Boolean,
  queue: List<TrackItem>,
  currentIndex: Int,
  activeArtworkUri: String?,
  isPlaying: Boolean,
  positionProvider: () -> Long,
  durationMs: Long,
  seekbarEnabled: Boolean,
  activeDestination: ApexDestination,
  menuOpen: Boolean,
  accentColor: Color,
  onExpandPlayer: () -> Unit,
  onLongPressNavigateToOrigin: () -> Unit,
  onTogglePlay: () -> Unit,
  onSelectIndex: (Int) -> Unit,
  onSeekMs: (Long) -> Unit,
  onSelectLibrary: () -> Unit,
  onSelectEq: () -> Unit,
  onSelectSearch: () -> Unit,
  onToggleMenu: () -> Unit,
  onMiniThumbPositioned: ((Rect) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val haptic = LocalHapticFeedback.current

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .padding(horizontal = 12.dp, vertical = 6.dp),
    shape = RoundedCornerShape(26.dp),
    color = Color(0xFA141519),
    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.04f)),
    shadowElevation = 14.dp,
    tonalElevation = 10.dp,
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      AnimatedVisibility(
        visible = showMiniPlayer && queue.isNotEmpty(),
        enter = fadeIn(tween(180)) + expandVertically(tween(200, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(140)) + shrinkVertically(tween(180, easing = FastOutSlowInEasing)),
      ) {
        if (queue.isNotEmpty()) {
          val safeIndex = currentIndex.coerceIn(0, queue.lastIndex)
          val pagerState = rememberPagerState(initialPage = safeIndex, pageCount = { queue.size })

          LaunchedEffect(safeIndex, queue.size) {
            if (pagerState.currentPage != safeIndex && !pagerState.isScrollInProgress) {
              if ((pagerState.currentPage - safeIndex).absoluteValue <= 2) {
                pagerState.animateScrollToPage(safeIndex)
              } else {
                pagerState.scrollToPage(safeIndex)
              }
            }
          }

          // Only a real finger swipe may change the song. Programmatic page moves must never seek.
          val latestIndex by rememberUpdatedState(safeIndex)
          val latestSelect by rememberUpdatedState(onSelectIndex)
          val userSwiped = remember { booleanArrayOf(false) }
          LaunchedEffect(pagerState) {
            pagerState.interactionSource.interactions.collect { if (it is DragInteraction.Start) userSwiped[0] = true }
          }
          LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.isScrollInProgress to pagerState.settledPage }
              .collect { (scrolling, settled) ->
                if (!scrolling && userSwiped[0]) {
                  userSwiped[0] = false
                  if (settled != latestIndex && settled < pagerState.pageCount) latestSelect(settled)
                }
              }
          }

          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, top = 10.dp, bottom = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                beyondViewportPageCount = 1,
              ) { page ->
                val item = queue[page]
                val art = rememberTrackArtUri(item)
                val thumbPosMod = if (page == safeIndex && onMiniThumbPositioned != null) {
                  Modifier.onGloballyPositioned { if (it.isAttached) onMiniThumbPositioned(it.boundsInRoot()) }
                } else Modifier

                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .combinedClickable(
                      onClick = onExpandPlayer,
                      onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressNavigateToOrigin()
                      },
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Box(
                    modifier = thumbPosMod
                      .size(44.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .background(Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center,
                  ) {
                    if (art != null) {
                      AsyncImage(model = art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp))
                    } else {
                      Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = accentColor)
                    }
                  }
                  Spacer(Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = item.title,
                      fontSize = 15.sp,
                      fontWeight = FontWeight.Bold,
                      color = Color.White,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    val sub = if (item.album.isNotBlank()) "${item.artist} - ${item.album}" else item.artist
                    Text(
                      text = sub,
                      fontSize = 12.5.sp,
                      fontWeight = FontWeight.SemiBold,
                      color = Color.White.copy(alpha = 0.80f),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }

              IconButton(onClick = onTogglePlay, modifier = Modifier.size(44.dp)) {
                Icon(
                  imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                  contentDescription = if (isPlaying) "Pause" else "Play",
                  tint = Color.White,
                  modifier = Modifier.size(28.dp),
                )
              }
            }

            if (seekbarEnabled) {
              MiniCapsuleSeekBar(
                durationMs = durationMs,
                positionProvider = positionProvider,
                onSeekMs = onSeekMs,
              )
            }
          }
        }
      }

      // Clean borderless 4-icon bottom navbar inside the same unified card
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(52.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        DockNavIcon(Icons.Rounded.GridView, "Library", activeDestination == ApexDestination.LIBRARY) {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onSelectLibrary()
        }
        DockNavIcon(Icons.Rounded.Equalizer, "Equalizer", activeDestination == ApexDestination.EQ) {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onSelectEq()
        }
        DockNavIcon(Icons.Rounded.Search, "Search", activeDestination == ApexDestination.SEARCH) {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onSelectSearch()
        }
        DockNavIcon(Icons.Rounded.Menu, "Menu", menuOpen) {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onToggleMenu()
        }
      }
    }
  }
}

@Composable
private fun DockNavIcon(
  icon: ImageVector,
  contentDescription: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val tint by animateColorAsState(
    targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.46f),
    animationSpec = tween(160),
    label = "dockIconTint",
  )
  Box(
    modifier = Modifier
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onClick,
      )
      .padding(horizontal = 24.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Icon(imageVector = icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(27.dp))
  }
}

@Composable
private fun MiniCapsuleSeekBar(
  durationMs: Long,
  positionProvider: () -> Long,
  onSeekMs: (Long) -> Unit,
) {
  val haptic = LocalHapticFeedback.current
  var isScrubbing by remember { mutableStateOf(false) }
  var scrubFrac by remember { mutableFloatStateOf(0f) }
  val activeAnim by animateFloatAsState(
    targetValue = if (isScrubbing) 1f else 0f,
    animationSpec = tween(120, easing = FastOutSlowInEasing),
    label = "capsuleThumbGrow",
  )

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(22.dp)
      .padding(horizontal = 14.dp)
      .pointerInput(durationMs) {
        if (durationMs <= 0L) return@pointerInput
        detectTapGestures { offset ->
          val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onSeekMs((frac * durationMs).toLong())
        }
      }
      .pointerInput(durationMs) {
        if (durationMs <= 0L) return@pointerInput
        detectHorizontalDragGestures(
          onDragStart = { offset ->
            isScrubbing = true
            scrubFrac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
          },
          onHorizontalDrag = { change, _ ->
            change.consume()
            scrubFrac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
          },
          onDragEnd = {
            val target = (scrubFrac * durationMs).toLong()
            isScrubbing = false
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSeekMs(target)
          },
          onDragCancel = { isScrubbing = false },
        )
      },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
      val frac = if (isScrubbing) {
        scrubFrac
      } else if (durationMs > 0L) {
        (positionProvider().toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
      } else {
        0f
      }

      val trackH = 8.dp.toPx()
      val trackY = (size.height - trackH) * 0.5f
      val trackRadius = CornerRadius(trackH / 2f, trackH / 2f)

      // Recessed dark pill groove
      drawRoundRect(
        color = Color.White.copy(alpha = 0.06f),
        topLeft = Offset(0f, trackY),
        size = Size(size.width, trackH),
        cornerRadius = trackRadius,
      )

      // Rounded grey/white capsule thumb (matches Poweramp's signature capsule seekbar!)
      val thumbW = (20f + 4f * activeAnim).dp.toPx()
      val thumbH = (10f + 2f * activeAnim).dp.toPx()
      val maxLeft = (size.width - thumbW).coerceAtLeast(0f)
      val thumbLeft = (maxLeft * frac).coerceIn(0f, maxLeft)
      val thumbY = (size.height - thumbH) * 0.5f

      if (thumbLeft > 2f) {
        drawRoundRect(
          color = Color.White.copy(alpha = 0.14f + 0.12f * activeAnim),
          topLeft = Offset(0f, trackY),
          size = Size(thumbLeft + thumbW * 0.5f, trackH),
          cornerRadius = trackRadius,
        )
      }

      drawRoundRect(
        color = if (isScrubbing) Color.White else Color(0xFFA0A4AE),
        topLeft = Offset(thumbLeft, thumbY),
        size = Size(thumbW, thumbH),
        cornerRadius = CornerRadius(thumbH / 2f, thumbH / 2f),
      )
    }
  }
}
