package com.labib.apexamp.player.nowplaying

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Segment
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.labib.apexamp.model.TrackItem
import kotlin.math.absoluteValue

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SwipeableAlbumArt(
  queue: List<TrackItem>,
  currentIndex: Int,
  activeArtworkUri: String?,
  accentColor: Color,
  blendedCover: Boolean,
  hideCoverForMorph: Boolean,
  onCoverPositioned: ((Rect) -> Unit)? = null,
  onSelectIndex: (Int) -> Unit,
  onPageDragFraction: (basePage: Int, offsetFraction: Float) -> Unit,
  onTapCoverToList: () -> Unit,
  onVerticalCollapseDelta: (Float) -> Unit,
  onVerticalCollapseEnd: (velocityY: Float) -> Unit,
  onSwipeUpToLyrics: () -> Unit,
  onOpenLyrics: () -> Unit,
  onLongPressCover: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val pageCount = queue.size.coerceAtLeast(1)
  val safeIndex = currentIndex.coerceIn(0, pageCount - 1)
  val pagerState = rememberPagerState(initialPage = safeIndex, pageCount = { pageCount })

  val onDragFracUpdated by rememberUpdatedState(onPageDragFraction)
  val onCollapseDeltaUpdated by rememberUpdatedState(onVerticalCollapseDelta)
  val onCollapseEndUpdated by rememberUpdatedState(onVerticalCollapseEnd)
  val onLyricsUpdated by rememberUpdatedState(onSwipeUpToLyrics)

  LaunchedEffect(safeIndex, pageCount) {
    if (pagerState.currentPage != safeIndex && !pagerState.isScrollInProgress) {
      if ((pagerState.currentPage - safeIndex).absoluteValue <= 2) {
        pagerState.animateScrollToPage(safeIndex)
      } else {
        pagerState.scrollToPage(safeIndex)
      }
    }
  }

  LaunchedEffect(pagerState) {
    snapshotFlow { pagerState.currentPage to pagerState.currentPageOffsetFraction }
      .collect { (page, frac) -> onDragFracUpdated(page, frac) }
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

  var upwardAccum by remember { mutableFloatStateOf(0f) }
  var isCollapsingDown by remember { mutableFloatStateOf(0f) }

  Box(
    modifier = modifier
      .fillMaxWidth()
      .pointerInput(Unit) {
        val velocity = VelocityTracker()
        detectVerticalDragGestures(
          onDragStart = { velocity.resetTracking(); upwardAccum = 0f; isCollapsingDown = 0f },
          onVerticalDrag = { change, dragAmount ->
            velocity.addPointerInputChange(change)
            if (isCollapsingDown > 0f || dragAmount > 2f) {
              change.consume()
              isCollapsingDown = (isCollapsingDown + dragAmount).coerceAtLeast(0f)
              onCollapseDeltaUpdated(dragAmount)
            } else {
              upwardAccum += dragAmount
            }
          },
          onDragEnd = {
            if (isCollapsingDown > 0f) onCollapseEndUpdated(velocity.calculateVelocity().y)
            else if (upwardAccum <= -90f) onLyricsUpdated()
            upwardAccum = 0f; isCollapsingDown = 0f
          },
          onDragCancel = {
            if (isCollapsingDown > 0f) onCollapseEndUpdated(0f)
            upwardAccum = 0f; isCollapsingDown = 0f
          },
        )
      },
    contentAlignment = Alignment.Center,
  ) {
    HorizontalPager(
      state = pagerState,
      modifier = Modifier.fillMaxWidth(),
      beyondViewportPageCount = 1,
    ) { page ->
      val item = queue.getOrNull(page)
      val uri = rememberTrackArtUri(item)
      val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
      val coverPosMod = if (page == safeIndex && onCoverPositioned != null) {
        Modifier.onGloballyPositioned { if (it.isAttached) onCoverPositioned(it.boundsInRoot()) }
      } else Modifier

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .graphicsLayer {
            val scale = 1f - (pageOffset.coerceIn(0f, 1f) * 0.08f)
            scaleX = scale; scaleY = scale
            alpha = 1f - (pageOffset.coerceIn(0f, 1f) * 0.30f)
          },
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        if (blendedCover) {
          Box(
            modifier = coverPosMod
              .fillMaxWidth()
              .aspectRatio(0.98f)
              .graphicsLayer(
                alpha = if (hideCoverForMorph && page == safeIndex) 0f else 1f,
                compositingStrategy = CompositingStrategy.Offscreen,
              )
              .drawWithContent {
                drawContent()
                drawRect(
                  brush = Brush.verticalGradient(
                    0.0f to Color.Black,
                    0.68f to Color.Black,
                    1.0f to Color.Transparent,
                  ),
                  blendMode = BlendMode.DstIn,
                )
              }
              .combinedClickable(onClick = onTapCoverToList, onLongClick = onLongPressCover),
            contentAlignment = Alignment.Center,
          ) {
            ArtworkImage(uri = uri, accentColor = accentColor)
          }
        } else {
          Surface(
            modifier = coverPosMod
              .fillMaxWidth(0.86f)
              .aspectRatio(1f)
              .graphicsLayer { alpha = if (hideCoverForMorph && page == safeIndex) 0f else 1f }
              .shadow(22.dp, RoundedCornerShape(22.dp), ambientColor = accentColor.copy(alpha = 0.42f), spotColor = accentColor.copy(alpha = 0.42f))
              .combinedClickable(onClick = onTapCoverToList, onLongClick = onLongPressCover),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF141822),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
          ) {
            ArtworkImage(uri = uri, accentColor = accentColor)
          }
        }

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 20.dp, top = 4.dp),
        ) {
          Text(
            text = item?.title ?: "No Track Loaded",
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(Modifier.height(3.dp))
          val sub = if (item != null) {
            if (item.album.isNotBlank()) "${item.artist} - ${item.album}" else item.artist
          } else {
            "Tap Library below to pick a song"
          }
          Text(
            text = sub,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.88f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            IconButton(onClick = onOpenLyrics, modifier = Modifier.size(32.dp)) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Segment,
                contentDescription = "Lyrics",
                tint = Color.White.copy(alpha = 0.86f),
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ArtworkImage(uri: String?, accentColor: Color) {
  if (uri != null) {
    AsyncImage(model = uri, contentDescription = "Album Artwork", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
  } else {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Brush.radialGradient(listOf(accentColor.copy(alpha = 0.28f), Color(0xFF10131C)))),
      contentAlignment = Alignment.Center,
    ) {
      Icon(Icons.Rounded.Album, contentDescription = null, modifier = Modifier.size(112.dp), tint = accentColor.copy(alpha = 0.72f))
    }
  }
}
