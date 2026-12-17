package com.labib.apexamp.feature.library.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.labib.apexamp.library.artwork.ArtworkRepository
import com.labib.apexamp.library.db.TrackEntity
import com.labib.apexamp.library.prefs.ListZoomLevel
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class)
@Composable
fun PinchZoomTrackCollection(
  tracks: List<TrackEntity>,
  zoomLevel: ListZoomLevel,
  showTitlesOnly: Boolean,
  azScrollEnabled: Boolean,
  artworkRepository: ArtworkRepository,
  accentColor: Color,
  onZoomChange: (ListZoomLevel) -> Unit,
  onOpenSortSheet: () -> Unit,
  onPlayQueue: (List<TrackEntity>, Int) -> Unit,
  onLongPressTrack: (TrackEntity) -> Unit,
  headerContent: (@Composable () -> Unit)? = null,
  floatingActionsContent: (@Composable () -> Unit)? = null,
  activeTrackId: Long = -1L,
  scrollToActiveToken: Int = 0,
  onActiveThumbPositioned: ((Rect) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val scope = rememberCoroutineScope()
  var anchorIndex by rememberSaveable { mutableIntStateOf(0) }
  var anchorOffset by rememberSaveable { mutableIntStateOf(0) }
  var currentGridState by remember { mutableStateOf<LazyGridState?>(null) }
  var handledScrollToken by remember { mutableIntStateOf(0) }

  // Jump to the playing row once per "go to current list" request, not on every song change.
  LaunchedEffect(scrollToActiveToken, tracks, currentGridState) {
    if (scrollToActiveToken == 0) {
      handledScrollToken = 0
    } else if (scrollToActiveToken != handledScrollToken && activeTrackId > 0L && tracks.isNotEmpty()) {
      val grid = currentGridState ?: return@LaunchedEffect
      val idx = tracks.indexOfFirst { it.id == activeTrackId }
      if (idx >= 0) {
        val headerOffset = if (headerContent != null) 1 else 0
        val target = (idx + headerOffset - 2).coerceAtLeast(0)
        anchorIndex = target
        anchorOffset = 0
        grid.scrollToItem(target)
        handledScrollToken = scrollToActiveToken
      }
    }
  }

  val letterToIndex = remember(tracks, headerContent != null) {
    val headerOffset = if (headerContent != null) 1 else 0
    val map = HashMap<String, Int>(30)
    tracks.forEachIndexed { idx, track ->
      val first = track.title.trim().firstOrNull()?.uppercaseChar() ?: '#'
      val key = when {
        first in '0'..'9' -> "0"
        first in 'A'..'Z' -> first.toString()
        else -> "#"
      }
      map.putIfAbsent(key, idx + headerOffset)
    }
    map
  }

  val showFloatingPill = rememberFloatingBarVisible(currentGridState) && tracks.size > 5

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
        val rightPad = if (azScrollEnabled && tracks.size > 12) 24.dp else 8.dp

        LazyVerticalGrid(
          columns = GridCells.Fixed(level.columns),
          state = gridState,
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(
            start = if (isGrid || level == ListZoomLevel.GRID_ONE_LINE_SMALL) 10.dp else 4.dp,
            end = rightPad,
            top = 4.dp,
            bottom = 176.dp,
          ),
          horizontalArrangement = Arrangement.spacedBy(if (isGrid) 10.dp else 4.dp),
          verticalArrangement = Arrangement.spacedBy(if (isGrid) 12.dp else 2.dp),
        ) {
          if (headerContent != null) {
            item(key = "hero_header", span = { GridItemSpan(maxLineSpan) }) {
              headerContent()
            }
          }

          itemsIndexed(tracks, key = { _, t -> t.id }) { idx, track ->
            val isActive = activeTrackId > 0L && track.id == activeTrackId
            val sharedMod = Modifier.sharedBounds(
              sharedContentState = rememberSharedContentState(key = "trk_${track.id}"),
              animatedVisibilityScope = visibility,
              boundsTransform = { _, _ -> tween(ZOOM_MORPH_MS, easing = FastOutSlowInEasing) },
            )

            when (level) {
              ListZoomLevel.GRID,
              ListZoomLevel.GRID_SMALL,
              ListZoomLevel.GRID_EXTRA_SMALL -> TrackGridCard(
                track = track,
                artworkRepository = artworkRepository,
                accentColor = accentColor,
                compact = level == ListZoomLevel.GRID_EXTRA_SMALL,
                showTitlesOnly = showTitlesOnly,
                isActive = isActive,
                onActiveThumbPositioned = onActiveThumbPositioned,
                artSharedModifier = sharedMod,
                onClick = { onPlayQueue(tracks, idx) },
                onLongPress = { onLongPressTrack(track) },
              )
              ListZoomLevel.LIST -> LibraryTrackRow(
                track = track,
                artworkRepository = artworkRepository,
                accentColor = accentColor,
                artSize = 74.dp,
                showTitlesOnly = showTitlesOnly,
                isActive = isActive,
                onActiveThumbPositioned = onActiveThumbPositioned,
                artSharedModifier = sharedMod,
                onClick = { onPlayQueue(tracks, idx) },
                onLongPress = { onLongPressTrack(track) },
              )
              ListZoomLevel.LIST_SMALL -> LibraryTrackRow(
                track = track,
                artworkRepository = artworkRepository,
                accentColor = accentColor,
                artSize = 66.dp,
                showTitlesOnly = showTitlesOnly,
                isActive = isActive,
                onActiveThumbPositioned = onActiveThumbPositioned,
                artSharedModifier = sharedMod,
                onClick = { onPlayQueue(tracks, idx) },
                onLongPress = { onLongPressTrack(track) },
              )
              ListZoomLevel.LIST_COMPACT -> LibraryTrackRow(
                track = track,
                artworkRepository = artworkRepository,
                accentColor = accentColor,
                artSize = 40.dp,
                showTitlesOnly = showTitlesOnly,
                isActive = isActive,
                onActiveThumbPositioned = onActiveThumbPositioned,
                artSharedModifier = sharedMod,
                onClick = { onPlayQueue(tracks, idx) },
                onLongPress = { onLongPressTrack(track) },
              )
              ListZoomLevel.LIST_NO_IMAGES -> TextTrackRow(track, !showTitlesOnly, false, isActive, sharedMod, { onPlayQueue(tracks, idx) }, { onLongPressTrack(track) })
              ListZoomLevel.ONE_LINE -> TextTrackRow(track, false, false, isActive, sharedMod, { onPlayQueue(tracks, idx) }, { onLongPressTrack(track) })
              ListZoomLevel.ONE_LINE_EXTRA_SMALL,
              ListZoomLevel.GRID_ONE_LINE_SMALL -> TextTrackRow(track, false, true, isActive, sharedMod, { onPlayQueue(tracks, idx) }, { onLongPressTrack(track) })
            }
          }
        }
    }

    if (!azScrollEnabled && tracks.size > 12) {
      FastScrollbar(currentGridState, accentColor, Modifier.align(Alignment.CenterEnd))
    }

    AzFastScrollRail(
      enabled = azScrollEnabled && tracks.size > 12,
      accentColor = accentColor,
      onScrollToTop = { scope.launch { currentGridState?.animateScrollToItem(0) } },
      onSelectLetter = { letter ->
        val target = letterToIndex[letter] ?: return@AzFastScrollRail
        scope.launch { currentGridState?.scrollToItem(target) }
      },
      modifier = Modifier.align(Alignment.CenterEnd),
    )

    if (floatingActionsContent != null) {
      val dockClearance = if (activeTrackId > 0L) 174.dp else 76.dp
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackGridCard(
  track: TrackEntity,
  artworkRepository: ArtworkRepository,
  accentColor: Color,
  compact: Boolean,
  showTitlesOnly: Boolean,
  isActive: Boolean,
  onActiveThumbPositioned: ((Rect) -> Unit)?,
  artSharedModifier: Modifier,
  onClick: () -> Unit,
  onLongPress: () -> Unit,
) {
  var artUri by remember(track.id, track.albumArtUri) { mutableStateOf(track.albumArtUri) }
  LaunchedEffect(track.id) {
    if (artUri == null) artUri = artworkRepository.resolveArtworkUri(track.id, track.uri, track.albumArtUri)
  }
  val posMod = if (isActive && onActiveThumbPositioned != null) {
    Modifier.onGloballyPositioned { if (it.isAttached) onActiveThumbPositioned(it.boundsInRoot()) }
  } else Modifier

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .then(if (isActive) Modifier.background(Color.White.copy(alpha = 0.10f)).padding(4.dp) else Modifier)
      .combinedClickable(onClick = onClick, onLongClick = onLongPress),
  ) {
    Box(
      modifier = artSharedModifier
        .then(posMod)
        .fillMaxWidth()
        .aspectRatio(1f)
        .clip(RoundedCornerShape(12.dp))
        .background(Color.White.copy(alpha = 0.08f)),
      contentAlignment = Alignment.Center,
    ) {
      if (artUri != null) {
        AsyncImage(model = artUri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
      } else {
        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = accentColor.copy(alpha = 0.7f))
      }
    }
    Spacer(Modifier.height(5.dp))
    Text(
      text = track.title,
      style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
      color = Color.White,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (!compact && !showTitlesOnly) {
      Text(
        text = track.artist,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.68f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TextTrackRow(
  track: TrackEntity,
  twoLine: Boolean,
  ultraDense: Boolean,
  isActive: Boolean,
  sharedModifier: Modifier,
  onClick: () -> Unit,
  onLongPress: () -> Unit,
) {
  val sec = (track.durationMs / 1000L).coerceAtLeast(0L)
  val dur = String.format(Locale.US, "%d:%02d", sec / 60L, sec % 60L)
  Row(
    modifier = sharedModifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .then(if (isActive) Modifier.background(Color.White.copy(alpha = 0.10f)) else Modifier)
      .combinedClickable(onClick = onClick, onLongClick = onLongPress)
      .padding(horizontal = 10.dp, vertical = if (ultraDense) 5.dp else 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = track.title,
        fontSize = if (ultraDense) 12.5.sp else 15.sp,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (twoLine) {
        Text(
          text = if (track.album.isNotBlank()) "${track.artist} - ${track.album}" else track.artist,
          style = MaterialTheme.typography.bodySmall,
          color = Color.White.copy(alpha = 0.72f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    Spacer(Modifier.width(6.dp))
    Text("🎼 $dur", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.50f), maxLines = 1)
  }
}
