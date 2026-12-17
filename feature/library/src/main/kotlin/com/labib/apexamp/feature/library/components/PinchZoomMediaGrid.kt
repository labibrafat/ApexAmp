package com.labib.apexamp.feature.library.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.labib.apexamp.library.prefs.ListZoomLevel
import kotlinx.coroutines.launch
import java.util.Locale

data class MediaCategoryCardItem<T>(
  val key: String,
  val title: String,
  val subtitle: String = "",
  val trailingMeta: String = "",
  val artUri: String? = null,
  val roundArt: Boolean = false,
  val payload: T,
)

fun formatCountAndDuration(trackCount: Int, totalDurationMs: Long): String {
  val totalSec = (totalDurationMs / 1000L).coerceAtLeast(0L)
  val hrs = totalSec / 3600L
  val mins = (totalSec % 3600L) / 60L
  val secs = totalSec % 60L
  val dur = if (hrs > 0) {
    String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
  } else {
    String.format(Locale.US, "%d:%02d", mins, secs)
  }
  return "🎼 $trackCount | $dur"
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun <T> PinchZoomMediaGrid(
  items: List<MediaCategoryCardItem<T>>,
  zoomLevel: ListZoomLevel,
  showTitlesOnly: Boolean,
  azScrollEnabled: Boolean,
  fallbackIcon: ImageVector,
  accentColor: Color,
  onZoomChange: (ListZoomLevel) -> Unit,
  onClickItem: (T) -> Unit,
  hasActiveMiniPlayer: Boolean = false,
  headerContent: (@Composable () -> Unit)? = null,
  floatingActionsContent: (@Composable () -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val scope = rememberCoroutineScope()
  var anchorIndex by rememberSaveable { mutableIntStateOf(0) }
  var anchorOffset by rememberSaveable { mutableIntStateOf(0) }
  var currentGridState by remember { mutableStateOf<LazyGridState?>(null) }

  val letterToIndex = remember(items, headerContent != null) {
    val headerOffset = if (headerContent != null) 1 else 0
    val map = HashMap<String, Int>(30)
    items.forEachIndexed { idx, item ->
      val first = item.title.trim().firstOrNull()?.uppercaseChar() ?: '#'
      val key = when {
        first in '0'..'9' -> "0"
        first in 'A'..'Z' -> first.toString()
        else -> "#"
      }
      map.putIfAbsent(key, idx + headerOffset)
    }
    map
  }

  val showFloatingPill = rememberFloatingBarVisible(currentGridState) && items.size > 5

  Box(modifier = modifier.fillMaxSize()) {
    ZoomMorphContent(
      zoomLevel = zoomLevel,
      onZoomStart = {
        currentGridState?.let {
          anchorIndex = it.firstVisibleItemIndex
          anchorOffset = 0
        }
      },
      onZoomChange = onZoomChange,
    ) { level, visibility ->
        val gridState = remember(level) { LazyGridState(anchorIndex, anchorOffset) }
        val isCurrent = level == zoomLevel
        LaunchedEffect(gridState, isCurrent) {
          if (isCurrent) {
            currentGridState = gridState
            snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
              .collect { (index, offset) -> anchorIndex = index; anchorOffset = offset }
          }
        }

        val isGrid = level == ListZoomLevel.GRID || level == ListZoomLevel.GRID_SMALL || level == ListZoomLevel.GRID_EXTRA_SMALL
        val rightPad = if (azScrollEnabled && items.size > 10) 24.dp else 8.dp

        LazyVerticalGrid(
          columns = GridCells.Fixed(level.columns),
          state = gridState,
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(
            start = if (isGrid || level == ListZoomLevel.GRID_ONE_LINE_SMALL) 10.dp else 6.dp,
            end = rightPad,
            top = 4.dp,
            bottom = 176.dp,
          ),
          horizontalArrangement = Arrangement.spacedBy(if (isGrid) 10.dp else 6.dp),
          verticalArrangement = Arrangement.spacedBy(if (isGrid) 12.dp else 2.dp),
        ) {
          if (headerContent != null) {
            item(key = "hero_header", span = { GridItemSpan(maxLineSpan) }) {
              headerContent()
            }
          }

          items(items, key = { it.key }) { item ->
            val routeMod = if (isCurrent) Modifier.routeCover(item.key) else Modifier
            val sharedMod = routeMod.then(
              Modifier.sharedBounds(
                sharedContentState = rememberSharedContentState(key = "cat_${item.key}"),
                animatedVisibilityScope = visibility,
                boundsTransform = { _, _ -> tween(ZOOM_MORPH_MS, easing = FastOutSlowInEasing) },
              ),
            )

            when (level) {
              ListZoomLevel.GRID,
              ListZoomLevel.GRID_SMALL,
              ListZoomLevel.GRID_EXTRA_SMALL -> CategoryGridTile(
                item = item,
                fallbackIcon = fallbackIcon,
                accentColor = accentColor,
                compact = level == ListZoomLevel.GRID_EXTRA_SMALL,
                showTitlesOnly = showTitlesOnly,
                artSharedModifier = sharedMod,
                onClick = { onClickItem(item.payload) },
              )
              ListZoomLevel.LIST -> CategoryRowTile(item, 68.dp, showTitlesOnly, fallbackIcon, accentColor, sharedMod) { onClickItem(item.payload) }
              ListZoomLevel.LIST_SMALL -> CategoryRowTile(item, 52.dp, showTitlesOnly, fallbackIcon, accentColor, sharedMod) { onClickItem(item.payload) }
              ListZoomLevel.LIST_COMPACT -> CategoryRowTile(item, 38.dp, showTitlesOnly, fallbackIcon, accentColor, sharedMod) { onClickItem(item.payload) }
              ListZoomLevel.LIST_NO_IMAGES -> CategoryTextTile(item, !showTitlesOnly, false, sharedMod) { onClickItem(item.payload) }
              ListZoomLevel.ONE_LINE -> CategoryTextTile(item, false, false, sharedMod) { onClickItem(item.payload) }
              ListZoomLevel.ONE_LINE_EXTRA_SMALL,
              ListZoomLevel.GRID_ONE_LINE_SMALL -> CategoryTextTile(item, false, true, sharedMod) { onClickItem(item.payload) }
            }
          }
        }
    }

    if (!azScrollEnabled && items.size > 12) {
      FastScrollbar(currentGridState, accentColor, Modifier.align(Alignment.CenterEnd))
    }

    AzFastScrollRail(
      enabled = azScrollEnabled && items.size > 10,
      accentColor = accentColor,
      onScrollToTop = { scope.launch { currentGridState?.animateScrollToItem(0) } },
      onSelectLetter = { letter ->
        val target = letterToIndex[letter] ?: return@AzFastScrollRail
        scope.launch { currentGridState?.scrollToItem(target) }
      },
      modifier = Modifier.align(Alignment.CenterEnd),
    )

    if (floatingActionsContent != null) {
      val dockClearance = if (hasActiveMiniPlayer) 174.dp else 76.dp
      AnimatedVisibility(
        visible = showFloatingPill,
        enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 2 },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 2 },
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .navigationBarsPadding()
          .padding(start = 24.dp, end = 24.dp, bottom = dockClearance),
      ) {
        floatingActionsContent()
      }
    }
  }
}

@Composable
private fun <T> CategoryGridTile(
  item: MediaCategoryCardItem<T>,
  fallbackIcon: ImageVector,
  accentColor: Color,
  compact: Boolean,
  showTitlesOnly: Boolean,
  artSharedModifier: Modifier,
  onClick: () -> Unit,
) {
  val shape = if (item.roundArt) CircleShape else RoundedCornerShape(14.dp)
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick),
    horizontalAlignment = if (item.roundArt) Alignment.CenterHorizontally else Alignment.Start,
  ) {
    Box(
      modifier = artSharedModifier
        .fillMaxWidth()
        .aspectRatio(1f)
        .clip(shape)
        .background(Color.White.copy(alpha = 0.08f)),
      contentAlignment = Alignment.Center,
    ) {
      if (item.artUri != null) {
        AsyncImage(model = item.artUri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
      } else {
        Icon(fallbackIcon, contentDescription = null, tint = accentColor.copy(alpha = 0.72f), modifier = Modifier.size(36.dp))
      }
    }
    Spacer(Modifier.height(5.dp))
    Text(
      text = item.title,
      style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
      color = Color.White,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (!compact && !showTitlesOnly) {
      val sub = item.subtitle.ifBlank { item.trailingMeta }
      if (sub.isNotBlank()) {
        Text(sub, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.62f), maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
  }
}

@Composable
private fun <T> CategoryRowTile(
  item: MediaCategoryCardItem<T>,
  artSize: Dp,
  showTitlesOnly: Boolean,
  fallbackIcon: ImageVector,
  accentColor: Color,
  artSharedModifier: Modifier,
  onClick: () -> Unit,
) {
  val shape = if (item.roundArt) CircleShape else RoundedCornerShape(11.dp)
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 8.dp, vertical = if (artSize >= 60.dp) 7.dp else 5.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = artSharedModifier
        .size(artSize)
        .clip(shape)
        .background(Color.White.copy(alpha = 0.08f)),
      contentAlignment = Alignment.Center,
    ) {
      if (item.artUri != null) {
        AsyncImage(model = item.artUri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
      } else {
        Icon(fallbackIcon, contentDescription = null, tint = accentColor, modifier = Modifier.size(artSize * 0.46f))
      }
    }
    Spacer(Modifier.width(14.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = item.title,
        fontSize = if (artSize >= 60.dp) 17.sp else 15.5.sp,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!showTitlesOnly && item.subtitle.isNotBlank()) {
        Text(item.subtitle, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.80f), maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    if (!showTitlesOnly && item.trailingMeta.isNotBlank()) {
      Spacer(Modifier.width(8.dp))
      Text(item.trailingMeta, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.54f), maxLines = 1)
    }
  }
}

@Composable
private fun <T> CategoryTextTile(
  item: MediaCategoryCardItem<T>,
  twoLine: Boolean,
  ultraDense: Boolean,
  sharedModifier: Modifier,
  onClick: () -> Unit,
) {
  Row(
    modifier = sharedModifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(8.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = if (ultraDense) 5.dp else 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = item.title,
        fontSize = if (ultraDense) 12.5.sp else 15.sp,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (twoLine && item.subtitle.isNotBlank()) {
        Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.68f), maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    if (item.trailingMeta.isNotBlank()) {
      Spacer(Modifier.width(6.dp))
      Text(item.trailingMeta, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.54f), maxLines = 1)
    }
  }
}
