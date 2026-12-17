package com.labib.apexamp.feature.library.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.labib.apexamp.library.artwork.ArtworkRepository
import com.labib.apexamp.library.db.AlbumSummary
import com.labib.apexamp.library.db.TrackEntity

@Composable
fun AlbumsGridView(
  albums: List<AlbumSummary>,
  selectedAlbum: String?,
  albumTracks: List<TrackEntity>,
  artworkRepository: ArtworkRepository,
  accentColor: Color,
  onSelectAlbum: (String?) -> Unit,
  onPlayQueue: (List<TrackEntity>, Int) -> Unit,
  onPlayNext: (TrackEntity) -> Unit,
  onAddToPlaylist: (TrackEntity) -> Unit,
) {
  if (selectedAlbum != null) {
    DrillDownTrackList(
      title = selectedAlbum,
      tracks = albumTracks,
      artworkRepository = artworkRepository,
      accentColor = accentColor,
      onBack = { onSelectAlbum(null) },
      onPlayQueue = onPlayQueue,
      onPlayNext = onPlayNext,
      onAddToPlaylist = onAddToPlaylist,
    )
    return
  }

  var columns by rememberSaveable { mutableIntStateOf(2) }
  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 2.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        "${albums.size} Albums",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      IconButton(onClick = { columns = if (columns == 2) 3 else 2 }, modifier = Modifier.size(32.dp)) {
        Icon(Icons.Rounded.GridView, contentDescription = "Toggle grid density", tint = accentColor, modifier = Modifier.size(18.dp))
      }
    }

    LazyVerticalGrid(
      columns = GridCells.Fixed(columns),
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      items(albums, key = { it.album }) { album ->
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clickable { onSelectAlbum(album.album) },
          shape = RoundedCornerShape(14.dp),
          color = Color.White.copy(alpha = 0.06f),
          border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.10f)),
        ) {
          Box(modifier = Modifier.fillMaxSize()) {
            if (album.albumArtUri != null) {
              AsyncImage(
                model = album.albumArtUri,
                contentDescription = album.album,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
            } else {
              Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Album, contentDescription = null, tint = accentColor.copy(alpha = 0.55f), modifier = Modifier.size(48.dp))
              }
            }
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                  Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f)),
                  ),
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
              Column {
                Text(
                  album.album,
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                  color = Color.White,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  "${album.artist} • ${album.trackCount}",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White.copy(alpha = 0.72f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }
}
