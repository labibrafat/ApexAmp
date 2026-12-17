package com.labib.apexamp.feature.library.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labib.apexamp.library.artwork.ArtworkRepository
import com.labib.apexamp.library.db.ArtistSummary
import com.labib.apexamp.library.db.GenreSummary
import com.labib.apexamp.library.db.TrackEntity

@Composable
fun DrillDownTrackList(
  title: String,
  tracks: List<TrackEntity>,
  artworkRepository: ArtworkRepository,
  accentColor: Color,
  onBack: () -> Unit,
  onPlayQueue: (List<TrackEntity>, Int) -> Unit,
  onPlayNext: (TrackEntity) -> Unit,
  onAddToPlaylist: (TrackEntity) -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = accentColor)
      }
      Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.weight(1f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Surface(
        shape = RoundedCornerShape(50),
        color = accentColor.copy(alpha = 0.16f),
        border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.45f)),
        modifier = Modifier
          .padding(end = 6.dp)
          .clickable { if (tracks.isNotEmpty()) onPlayQueue(tracks, 0) },
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Play All", style = MaterialTheme.typography.labelMedium, color = accentColor)
        }
      }
    }
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = 96.dp),
    ) {
      itemsIndexed(tracks, key = { _, t -> t.id }) { idx, track ->
        LibraryTrackRow(
          track = track,
          artworkRepository = artworkRepository,
          accentColor = accentColor,
          onClick = { onPlayQueue(tracks, idx) },
          onPlayNext = { onPlayNext(track) },
          onAddToPlaylist = { onAddToPlaylist(track) },
        )
      }
    }
  }
}

@Composable
fun ArtistsListView(
  artists: List<ArtistSummary>,
  selectedArtist: String?,
  artistTracks: List<TrackEntity>,
  artworkRepository: ArtworkRepository,
  accentColor: Color,
  onSelectArtist: (String?) -> Unit,
  onPlayQueue: (List<TrackEntity>, Int) -> Unit,
  onPlayNext: (TrackEntity) -> Unit,
  onAddToPlaylist: (TrackEntity) -> Unit,
) {
  if (selectedArtist != null) {
    DrillDownTrackList(
      title = selectedArtist,
      tracks = artistTracks,
      artworkRepository = artworkRepository,
      accentColor = accentColor,
      onBack = { onSelectArtist(null) },
      onPlayQueue = onPlayQueue,
      onPlayNext = onPlayNext,
      onAddToPlaylist = onAddToPlaylist,
    )
    return
  }

  LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
    items(artists, key = { it.artist }) { artist ->
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable { onSelectArtist(artist.artist) }
          .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Rounded.Person, contentDescription = null, tint = accentColor)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(artist.artist, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text("${artist.albumCount} albums • ${artist.trackCount} tracks", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
      HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.05f))
    }
  }
}

@Composable
fun GenresListView(
  genres: List<GenreSummary>,
  selectedGenre: String?,
  genreTracks: List<TrackEntity>,
  artworkRepository: ArtworkRepository,
  accentColor: Color,
  onSelectGenre: (String?) -> Unit,
  onPlayQueue: (List<TrackEntity>, Int) -> Unit,
  onPlayNext: (TrackEntity) -> Unit,
  onAddToPlaylist: (TrackEntity) -> Unit,
) {
  if (selectedGenre != null) {
    DrillDownTrackList(
      title = selectedGenre,
      tracks = genreTracks,
      artworkRepository = artworkRepository,
      accentColor = accentColor,
      onBack = { onSelectGenre(null) },
      onPlayQueue = onPlayQueue,
      onPlayNext = onPlayNext,
      onAddToPlaylist = onAddToPlaylist,
    )
    return
  }

  LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
    items(genres, key = { it.genre }) { g ->
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable { onSelectGenre(g.genre) }
          .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(g.genre, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
        Text("${g.trackCount} tracks", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.05f))
    }
  }
}
