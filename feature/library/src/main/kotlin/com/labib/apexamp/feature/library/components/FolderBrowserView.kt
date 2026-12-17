package com.labib.apexamp.feature.library.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labib.apexamp.library.artwork.ArtworkRepository
import com.labib.apexamp.library.db.FolderTrackSummary
import com.labib.apexamp.library.db.TrackEntity
import com.labib.apexamp.library.repository.FolderHierarchy

@Composable
fun FolderBrowserView(
  folderSummaries: List<FolderTrackSummary>,
  currentFolderPath: String,
  currentFolderTracks: List<TrackEntity>,
  artworkRepository: ArtworkRepository,
  accentColor: Color,
  onNavigateFolder: (String) -> Unit,
  onPlayQueue: (List<TrackEntity>, Int) -> Unit,
  onPlayNext: (TrackEntity) -> Unit,
  onAddToPlaylist: (TrackEntity) -> Unit,
) {
  val childFolders = remember(folderSummaries, currentFolderPath) {
    FolderHierarchy.listChildren(folderSummaries, currentFolderPath)
  }
  val breadcrumbs = remember(currentFolderPath) {
    FolderHierarchy.breadcrumbs(currentFolderPath)
  }

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 10.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      if (currentFolderPath.isNotEmpty()) {
        IconButton(
          onClick = { onNavigateFolder(FolderHierarchy.parentPath(currentFolderPath)) },
          modifier = Modifier.size(32.dp),
        ) {
          Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Up", tint = accentColor)
        }
      }
      breadcrumbs.forEachIndexed { idx, (path, label) ->
        TextButton(
          onClick = { onNavigateFolder(path) },
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        ) {
          Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (idx == breadcrumbs.lastIndex) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (idx < breadcrumbs.lastIndex) {
          Text("/", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
        }
      }
    }

    if (currentFolderTracks.isNotEmpty()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          "${currentFolderTracks.size} tracks",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
          shape = RoundedCornerShape(50),
          color = accentColor.copy(alpha = 0.16f),
          border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.45f)),
          modifier = Modifier.clickable { onPlayQueue(currentFolderTracks, 0) },
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Play Folder", style = MaterialTheme.typography.labelMedium, color = accentColor)
          }
        }
      }
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = 96.dp),
    ) {
      items(childFolders, key = { "dir:${it.fullPath}" }) { child ->
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onNavigateFolder(child.fullPath) }
            .padding(horizontal = 14.dp, vertical = 11.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            modifier = Modifier.size(44.dp),
            shape = RoundedCornerShape(10.dp),
            color = accentColor.copy(alpha = 0.12f),
          ) {
            Icon(
              Icons.Rounded.Folder,
              contentDescription = null,
              tint = accentColor,
              modifier = Modifier.padding(10.dp),
            )
          }
          Spacer(Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              child.displayName,
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              "${child.totalTrackCount} tracks",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.05f))
      }

      itemsIndexed(currentFolderTracks, key = { _, t -> "trk:${t.id}" }) { idx, track ->
        LibraryTrackRow(
          track = track,
          artworkRepository = artworkRepository,
          accentColor = accentColor,
          onClick = { onPlayQueue(currentFolderTracks, idx) },
          onPlayNext = { onPlayNext(track) },
          onAddToPlaylist = { onAddToPlaylist(track) },
        )
      }
    }
  }
}
