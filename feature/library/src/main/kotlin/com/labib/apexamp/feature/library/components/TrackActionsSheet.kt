package com.labib.apexamp.feature.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.labib.apexamp.feature.library.formatTimeMs
import com.labib.apexamp.library.artwork.ArtworkRepository
import com.labib.apexamp.library.db.TrackEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackActionsSheet(
  track: TrackEntity,
  artworkRepository: ArtworkRepository,
  accentColor: Color,
  onPlayNext: () -> Unit,
  onAddToPlaylist: () -> Unit,
  onOpenAlbum: () -> Unit,
  onOpenArtist: () -> Unit,
  onOpenFolder: () -> Unit,
  onDismiss: () -> Unit,
) {
  val artUri by produceState(initialValue = track.albumArtUri, track.id) {
    value = artworkRepository.resolveArtworkUri(track.id, track.uri, track.albumArtUri)
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF161821),
    contentColor = Color.White,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.08f)),
          contentAlignment = Alignment.Center,
        ) {
          if (artUri != null) {
            AsyncImage(model = artUri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
          } else {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = accentColor)
          }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(track.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
          val sub = if (track.album.isNotBlank()) "${track.artist} - ${track.album}" else track.artist
          Text(sub, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text("${formatTimeMs(track.durationMs)} | ${track.codecName.lowercase()}", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.55f))
        }
      }

      HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SheetActionCell(Icons.Rounded.PlayArrow, "Play Next", Modifier.weight(1f)) { onDismiss(); onPlayNext() }
        SheetActionCell(Icons.AutoMirrored.Rounded.PlaylistAdd, "Playlist", Modifier.weight(1f)) { onDismiss(); onAddToPlaylist() }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SheetActionCell(Icons.Rounded.ArtistIcon, "Artist", Modifier.weight(1f)) { onDismiss(); onOpenArtist() }
        SheetActionCell(Icons.Rounded.Album, "Album", Modifier.weight(1f)) { onDismiss(); onOpenAlbum() }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SheetActionCell(Icons.Rounded.Folder, "Folder", Modifier.weight(1f)) { onDismiss(); onOpenFolder() }
        Spacer(Modifier.weight(1f))
      }
      Spacer(Modifier.height(14.dp))
    }
  }
}

private val Icons.Rounded.ArtistIcon: ImageVector
  get() = Icons.Rounded.Person

@Composable
private fun SheetActionCell(
  icon: ImageVector,
  label: String,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  Row(
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 11.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(21.dp))
    Spacer(Modifier.width(10.dp))
    Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = Color.White)
  }
}
