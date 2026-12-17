package com.labib.apexamp.feature.library.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Floating list actions: shown while scrolling back up, gone again shortly after. */
@Composable
fun rememberFloatingBarVisible(state: LazyGridState?): Boolean {
  var visible by remember { mutableStateOf(false) }
  LaunchedEffect(state) {
    visible = false
    if (state == null) return@LaunchedEffect
    var lastIndex = state.firstVisibleItemIndex
    var lastOffset = state.firstVisibleItemScrollOffset
    snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
      .collect { (index, offset) ->
        val up = index < lastIndex || (index == lastIndex && offset < lastOffset - 4)
        val down = index > lastIndex || (index == lastIndex && offset > lastOffset + 4)
        if (index == 0) visible = false else if (up) visible = true else if (down) visible = false
        lastIndex = index
        lastOffset = offset
      }
  }
  LaunchedEffect(visible, state) {
    if (visible && state != null) {
      snapshotFlow { state.isScrollInProgress }.collectLatest { scrolling ->
        if (!scrolling) {
          delay(2500)
          visible = false
        }
      }
    }
  }
  return visible
}

/** Draggable scroll thumb, used when the A-Z rail is switched off. */
@Composable
fun FastScrollbar(
  state: LazyGridState?,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  if (state == null) return
  val scope = rememberCoroutineScope()
  var dragging by remember { mutableStateOf(false) }
  var recentlyScrolled by remember { mutableStateOf(false) }
  LaunchedEffect(state) {
    snapshotFlow { state.isScrollInProgress }.collectLatest { scrolling ->
      if (scrolling) {
        recentlyScrolled = true
      } else {
        delay(1200)
        recentlyScrolled = false
      }
    }
  }
  val alpha by animateFloatAsState(
    targetValue = if (dragging || recentlyScrolled) 1f else 0.35f,
    animationSpec = tween(180),
    label = "scrollbarAlpha",
  )

  fun jumpTo(y: Float, height: Int) {
    val total = state.layoutInfo.totalItemsCount
    if (total <= 0 || height <= 0) return
    val index = ((y / height).coerceIn(0f, 1f) * (total - 1)).toInt()
    scope.launch { state.scrollToItem(index) }
  }

  Box(
    modifier = modifier
      .width(28.dp)
      .fillMaxHeight()
      .padding(top = 8.dp, bottom = 156.dp)
      .pointerInput(state) {
        detectVerticalDragGestures(
          onDragStart = { dragging = true; jumpTo(it.y, size.height) },
          onVerticalDrag = { change, _ -> change.consume(); jumpTo(change.position.y, size.height) },
          onDragEnd = { dragging = false },
          onDragCancel = { dragging = false },
        )
      },
  ) {
    Canvas(modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }) {
      val info = state.layoutInfo
      val total = info.totalItemsCount
      val shown = info.visibleItemsInfo.size
      if (total <= shown) return@Canvas
      val thumbHeight = 44.dp.toPx()
      val thumbWidth = if (dragging) 7.dp.toPx() else 4.dp.toPx()
      val fraction = (state.firstVisibleItemIndex.toFloat() / (total - shown).toFloat()).coerceIn(0f, 1f)
      drawRoundRect(
        color = if (dragging) accentColor else Color.White.copy(alpha = 0.75f),
        topLeft = Offset(size.width - thumbWidth - 4.dp.toPx(), (size.height - thumbHeight) * fraction),
        size = Size(thumbWidth, thumbHeight),
        cornerRadius = CornerRadius(thumbWidth / 2f, thumbWidth / 2f),
      )
    }
  }
}
