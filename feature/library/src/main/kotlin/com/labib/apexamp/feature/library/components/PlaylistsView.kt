package com.labib.apexamp.feature.library.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.labib.apexamp.library.artwork.ArtworkRepository
import com.labib.apexamp.library.db.PlaylistSummary
import com.labib.apexamp.library.db.TrackEntity

@Composable
fun PlaylistsListView(
  playlists: List<PlaylistSummary>,
  selectedPlaylist: PlaylistSummary?,
  playlistTracks: List<TrackEntity>,
  artworkRepository: ArtworkRepository,
  accentColor: Color,
  onSelectPlaylist: (PlaylistSummary?) -> Unit,
  onNewPlaylistClick: () -> Unit,
  onImportM3uClick: () -> Unit,
  onExportPlaylist: (PlaylistSummary) -> Unit,
  onDeletePlaylist: (Long) -> Unit,
  onPlayQueue: (List<TrackEntity>, Int) -> Unit,
  onPlayNext: (TrackEntity) -> Unit,
  onAddToPlaylist: (TrackEntity) -> Unit,
) {
  if (selectedPlaylist != null) {
    DrillDownTrackList(
      title = selectedPlaylist.name,
      tracks = playlistTracks,
      artworkRepository = artworkRepository,
      accentColor = accentColor,
      onBack = { onSelectPlaylist(null) },
      onPlayQueue = onPlayQueue,
      onPlayNext = onPlayNext,
      onAddToPlaylist = onAddToPlaylist,
    )
    return
  }

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(onClick = onNewPlaylistClick) { Text("New Playlist") }
      OutlinedButton(onClick = onImportM3uClick) { Text("Import M3U8") }
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
      items(playlists, key = { it.id }) { pl ->
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelectPlaylist(pl) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = accentColor)
          Spacer(Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(pl.name, style = MaterialTheme.typography.bodyMedium)
            Text("${pl.trackCount} tracks", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          TextButton(onClick = { onExportPlaylist(pl) }) { Text("Export") }
          IconButton(onClick = { onDeletePlaylist(pl.id) }) {
            Icon(Icons.Rounded.Delete, contentDescription = "Delete Playlist")
          }
        }
        HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.05f))
      }
    }
  }
}

@Composable
fun CreatePlaylistDialog(
  name: String,
  onNameChange: (String) -> Unit,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Create Playlist") },
    text = {
      OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        label = { Text("Playlist Name") },
        singleLine = true,
      )
    },
    confirmButton = { TextButton(onClick = onConfirm) { Text("Create") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
fun AddToPlaylistDialog(
  playlists: List<PlaylistSummary>,
  onPickPlaylist: (Long) -> Unit,
  onNewPlaylist: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add to Playlist") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (playlists.isEmpty()) {
          Text("No playlists yet. Create one below.", style = MaterialTheme.typography.bodySmall)
        }
        playlists.forEach { pl ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onPickPlaylist(pl.id) }
              .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(pl.name, style = MaterialTheme.typography.bodyMedium)
            Text("${pl.trackCount}", style = MaterialTheme.typography.labelMedium)
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onNewPlaylist) { Text("New Playlist") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
