package com.labib.apexamp.feature.library.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val RAIL_ITEMS = listOf("︽", "0") + ('A'..'Z').map { it.toString() } + listOf("#")

@Composable
fun AzFastScrollRail(
  enabled: Boolean,
  accentColor: Color,
  onSelectLetter: (String) -> Unit,
  onScrollToTop: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  if (!enabled) return
  val haptic = LocalHapticFeedback.current
  var activeLetter by remember { mutableStateOf<String?>(null) }
  var railHeightPx by remember { mutableIntStateOf(1) }

  fun dispatchAt(y: Float) {
    val idx = ((y / railHeightPx) * RAIL_ITEMS.size).toInt().coerceIn(0, RAIL_ITEMS.lastIndex)
    val item = RAIL_ITEMS[idx]
    if (item != activeLetter) {
      activeLetter = item
      haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
      if (item == "︽") onScrollToTop() else onSelectLetter(item)
    }
  }

  Box(modifier = modifier.fillMaxHeight()) {
    AnimatedVisibility(
      visible = activeLetter != null && activeLetter != "︽",
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.CenterEnd)
        .padding(end = 36.dp),
    ) {
      Box(
        modifier = Modifier
          .size(64.dp)
          .background(Color(0xE0181A22), RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = activeLetter.orEmpty(),
          fontSize = 30.sp,
          fontWeight = FontWeight.Bold,
          color = Color.White,
        )
      }
    }

    Column(
      modifier = Modifier
        .align(Alignment.CenterEnd)
        .width(22.dp)
        .fillMaxHeight()
        .padding(top = 6.dp, bottom = 148.dp)
        .onSizeChanged { railHeightPx = it.height.coerceAtLeast(1) }
        .pointerInput(Unit) {
          detectTapGestures { offset ->
            dispatchAt(offset.y)
            activeLetter = null
          }
        }
        .pointerInput(Unit) {
          detectVerticalDragGestures(
            onDragStart = { offset -> dispatchAt(offset.y) },
            onVerticalDrag = { change, _ ->
              change.consume()
              dispatchAt(change.position.y)
            },
            onDragEnd = { activeLetter = null },
            onDragCancel = { activeLetter = null },
          )
        },
      verticalArrangement = Arrangement.SpaceEvenly,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      RAIL_ITEMS.forEach { token ->
        val isSelected = token == activeLetter
        Text(
          text = token,
          style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 9.5.sp,
            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
          ),
          color = if (isSelected) accentColor else Color.White.copy(alpha = 0.56f),
        )
      }
    }
  }
}
