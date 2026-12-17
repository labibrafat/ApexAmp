package com.labib.apexamp.feature.library.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labib.apexamp.library.prefs.ListZoomLevel
import com.labib.apexamp.library.repository.TrackSortOrder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortOptionsSheet(
  listTitle: String,
  currentSort: TrackSortOrder,
  reverseOrder: Boolean,
  showTitlesOnly: Boolean,
  currentZoom: ListZoomLevel,
  accentColor: Color,
  onSelectSort: (TrackSortOrder) -> Unit,
  onToggleReverse: (Boolean) -> Unit,
  onToggleTitlesOnly: (Boolean) -> Unit,
  onSelectZoom: (ListZoomLevel) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF141720),
    contentColor = Color.White,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "List Options: $listTitle",
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
          color = Color.White,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDismiss) {
          Text("Close", color = Color.White)
        }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .height(480.dp)
          .verticalScroll(rememberScrollState()),
      ) {
        Text(
          text = "Sort",
          style = MaterialTheme.typography.labelLarge,
          color = accentColor,
          modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
        )

        TrackSortOrder.entries.forEach { order ->
          val selected = order == currentSort
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onSelectSort(order) }
              .padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(
              selected = selected,
              onClick = { onSelectSort(order) },
              colors = RadioButtonDefaults.colors(selectedColor = accentColor, unselectedColor = Color.White.copy(alpha = 0.6f)),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = order.label,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
                color = Color.White,
              )
              if (order.subtitle != null) {
                Text(
                  text = order.subtitle!!,
                  style = MaterialTheme.typography.bodySmall,
                  color = Color.White.copy(alpha = 0.58f),
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggleReverse(!reverseOrder) }
            .padding(vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(
            checked = reverseOrder,
            onCheckedChange = onToggleReverse,
            colors = CheckboxDefaults.colors(checkedColor = accentColor, checkmarkColor = Color.Black),
          )
          Text("Reverse", style = MaterialTheme.typography.bodyLarge, color = Color.White)
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 6.dp))

        Text(
          text = "Layout",
          style = MaterialTheme.typography.labelLarge,
          color = accentColor,
          modifier = Modifier.padding(bottom = 4.dp),
        )

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggleTitlesOnly(!showTitlesOnly) }
            .padding(vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(
            checked = showTitlesOnly,
            onCheckedChange = onToggleTitlesOnly,
            colors = CheckboxDefaults.colors(checkedColor = accentColor, checkmarkColor = Color.Black),
          )
          Text("Show titles only", style = MaterialTheme.typography.bodyLarge, color = Color.White)
        }

        Spacer(Modifier.height(6.dp))
        Text(
          text = "View As • Pinch-to-zoom for zooming",
          style = MaterialTheme.typography.labelLarge,
          color = accentColor,
          modifier = Modifier.padding(bottom = 6.dp),
        )

        val rows = ListZoomLevel.entries.chunked(2)
        rows.forEach { pair ->
          Row(modifier = Modifier.fillMaxWidth()) {
            pair.forEach { level ->
              Row(
                modifier = Modifier
                  .weight(1f)
                  .clickable { onSelectZoom(level) }
                  .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                RadioButton(
                  selected = level == currentZoom,
                  onClick = { onSelectZoom(level) },
                  colors = RadioButtonDefaults.colors(selectedColor = accentColor, unselectedColor = Color.White.copy(alpha = 0.6f)),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                  text = level.label,
                  style = MaterialTheme.typography.bodyMedium,
                  color = Color.White,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
          }
        }
        Spacer(Modifier.height(20.dp))
      }
    }
  }
}
