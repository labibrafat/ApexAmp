package com.labib.apexamp.feature.library.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.RecentActors
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labib.apexamp.feature.library.LibraryCategory
import com.labib.apexamp.library.prefs.ListZoomLevel

data class HomeCatItem(
  val category: LibraryCategory,
  val icon: ImageVector,
  val tint: Color,
)

val HOME_CATEGORIES = listOf(
  HomeCatItem(LibraryCategory.ALL_SONGS, Icons.Rounded.MusicNote, Color(0xFF6B7CFF)),
  HomeCatItem(LibraryCategory.FOLDERS, Icons.Rounded.Folder, Color(0xFF538EFF)),
  HomeCatItem(LibraryCategory.ALBUMS, Icons.Rounded.Album, Color(0xFF6864D8)),
  HomeCatItem(LibraryCategory.ARTISTS, Icons.Rounded.Person, Color(0xFF5D6A8A)),
  HomeCatItem(LibraryCategory.ALBUM_ARTISTS, Icons.Rounded.RecentActors, Color(0xFF685BA8)),
  HomeCatItem(LibraryCategory.GENRES, Icons.Rounded.Piano, Color(0xFF7B4A8B)),
  HomeCatItem(LibraryCategory.YEARS, Icons.Rounded.CalendarMonth, Color(0xFF58A4B0)),
  HomeCatItem(LibraryCategory.PLAYLISTS, Icons.AutoMirrored.Rounded.PlaylistPlay, Color(0xFF9C6058)),
  HomeCatItem(LibraryCategory.MOST_PLAYED, Icons.AutoMirrored.Rounded.TrendingUp, Color(0xFFA07BC8)),
  HomeCatItem(LibraryCategory.RECENTLY_PLAYED, Icons.Rounded.Replay, Color(0xFF5A5FC2)),
  HomeCatItem(LibraryCategory.RECENTLY_ADDED, Icons.Rounded.History, Color(0xFF5F8A5E)),
  HomeCatItem(LibraryCategory.LONG, Icons.Rounded.Schedule, Color(0xFF6D63B8)),
)

fun categoryMetaFor(category: LibraryCategory): Pair<ImageVector, Color> =
  HOME_CATEGORIES.firstOrNull { it.category == category }?.let { it.icon to it.tint }
    ?: (Icons.Rounded.MusicNote to Color(0xFF6B7CFF))

private val HOME_STOPS = listOf(
  ListZoomLevel.LIST, // 0: 1-col large
  ListZoomLevel.LIST_SMALL, // 1: 1-col medium
  ListZoomLevel.LIST_COMPACT, // 2: 1-col compact
  ListZoomLevel.GRID, // 3: 2-col grid
)

private fun homeStopIndex(level: ListZoomLevel): Int = when (level) {
  ListZoomLevel.LIST -> 0
  ListZoomLevel.LIST_SMALL -> 1
  ListZoomLevel.LIST_COMPACT,
  ListZoomLevel.LIST_NO_IMAGES,
  ListZoomLevel.ONE_LINE,
  ListZoomLevel.ONE_LINE_EXTRA_SMALL -> 2
  ListZoomLevel.GRID,
  ListZoomLevel.GRID_SMALL,
  ListZoomLevel.GRID_EXTRA_SMALL,
  ListZoomLevel.GRID_ONE_LINE_SMALL -> 3
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun LibraryHomeView(
  zoomLevel: ListZoomLevel,
  onZoomChange: (ListZoomLevel) -> Unit,
  onSelectCategory: (LibraryCategory) -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptic = LocalHapticFeedback.current
  var livePinchScale by remember { mutableFloatStateOf(1f) }
  val smoothPinchScale by animateFloatAsState(
    targetValue = livePinchScale,
    animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing),
    label = "homePinchScale",
  )

  val stopIdx = homeStopIndex(zoomLevel)

  Box(
    modifier = modifier
      .fillMaxSize()
      .pinchToStepZoom(
        onStepZoom = { zoomIn ->
          val nextIdx = if (zoomIn) (stopIdx - 1).coerceAtLeast(0) else (stopIdx + 1).coerceAtMost(HOME_STOPS.lastIndex)
          val next = HOME_STOPS[nextIdx]
          if (next != zoomLevel) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onZoomChange(next)
          }
        },
        onLiveScaleChange = { livePinchScale = it },
      ),
  ) {
    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
      AnimatedContent(
        targetState = stopIdx,
        transitionSpec = {
          fadeIn(tween(230, easing = FastOutSlowInEasing)) togetherWith
            fadeOut(tween(180, easing = FastOutSlowInEasing))
        },
        label = "homeZoomSharedFlight",
      ) { idx ->
        val columns = if (idx == 3) 2 else 1
        val iconCircle = when (idx) {
          0 -> 48.dp
          1 -> 40.dp
          2 -> 32.dp
          else -> 42.dp
        }
        val rowVertPad = when (idx) {
          0 -> 11.dp
          1 -> 7.dp
          2 -> 4.dp
          else -> 9.dp
        }

        LazyVerticalGrid(
          columns = GridCells.Fixed(columns),
          modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
              scaleX = smoothPinchScale
              scaleY = smoothPinchScale
            },
          contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 176.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          items(HOME_CATEGORIES, key = { it.category.name }) { item ->
            Row(
              modifier = Modifier
                .sharedBounds(
                  sharedContentState = rememberSharedContentState(key = "home_${item.category.name}"),
                  animatedVisibilityScope = this@AnimatedContent,
                  boundsTransform = { _, _ -> tween(250, easing = FastOutSlowInEasing) },
                )
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { onSelectCategory(item.category) }
                .padding(horizontal = 6.dp, vertical = rowVertPad),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .size(iconCircle)
                  .clip(CircleShape)
                  .background(item.tint),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = item.icon,
                  contentDescription = null,
                  tint = Color(0xFF0E1016),
                  modifier = Modifier.size(iconCircle * 0.56f),
                )
              }
              Spacer(Modifier.width(14.dp))
              Text(
                text = item.category.label,
                style = when (idx) {
                  0 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                  else -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                },
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }
}
