package com.labib.apexamp.player.nowplaying

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labib.apexamp.feature.library.formatTimeMs
import com.labib.apexamp.model.TrackItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
  queue: List<TrackItem>,
  currentIndex: Int,
  accentColor: Color,
  onSelectTrack: (Int) -> Unit,
  onPickFiles: () -> Unit,
  onPickFolder: () -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF12161F),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Up Next (${queue.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = onPickFiles) { Text("Files") }
          OutlinedButton(onClick = onPickFolder) { Text("Folder") }
        }
      }
      Spacer(Modifier.height(8.dp))
      if (queue.isEmpty()) {
        Text(
          "Queue is empty. Add music from Library or tap Files/Folder.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(vertical = 24.dp),
        )
      } else {
        LazyColumn(modifier = Modifier.fillMaxWidth().height(380.dp)) {
          itemsIndexed(queue, key = { idx, t -> "${idx}_${t.uriString}_${t.cueTrackNumber}" }) { idx, item ->
            val active = idx == currentIndex
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelectTrack(idx) }
                .padding(vertical = 10.dp, horizontal = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = item.title,
                  style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                  ),
                  color = if (active) accentColor else MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = item.artist,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Text(
                text = formatTimeMs(item.durationMs),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.05f))
          }
        }
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}
