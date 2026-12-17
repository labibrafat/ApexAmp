package com.labib.apexamp.feature.library.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.labib.apexamp.library.artwork.ArtworkRepository
import com.labib.apexamp.library.db.MusicFolderEntity
import com.labib.apexamp.library.db.PlaylistSummary
import com.labib.apexamp.library.db.TrackEntity
import com.labib.apexamp.library.prefs.ListZoomLevel
import com.labib.apexamp.library.repository.TrackSortOrder

@Composable
fun LibraryDialogsHost(
  actionSheetTrack: TrackEntity?,
  showSortSheet: Boolean,
  sortSheetTitle: String,
  activeSort: TrackSortOrder,
  activeReverse: Boolean,
  activeTitlesOnly: Boolean,
  activeZoom: ListZoomLevel,
  showFoldersDialog: Boolean,
  folders: List<MusicFolderEntity>,
  showNewPlaylistDialog: Boolean,
  newPlaylistName: String,
  pendingPlaylistTrack: TrackEntity?,
  playlists: List<PlaylistSummary>,
  artworkRepository: ArtworkRepository,
  accentColor: Color,
  onPlayNext: (TrackEntity) -> Unit,
  onOpenAlbum: (String) -> Unit,
  onOpenArtist: (String) -> Unit,
  onOpenFolder: (String) -> Unit,
  onDismissActionSheet: () -> Unit,
  onSetPendingPlaylistTrack: (TrackEntity?) -> Unit,
  onSelectSort: (TrackSortOrder) -> Unit,
  onToggleReverse: (Boolean) -> Unit,
  onToggleTitlesOnly: (Boolean) -> Unit,
  onSelectZoom: (ListZoomLevel) -> Unit,
  onDismissSortSheet: () -> Unit,
  onToggleFolder: (String, Boolean) -> Unit,
  onRemoveFolder: (String) -> Unit,
  onAddFolderClick: () -> Unit,
  onScanNow: () -> Unit,
  onDismissFoldersDialog: () -> Unit,
  onNewPlaylistNameChange: (String) -> Unit,
  onConfirmNewPlaylist: () -> Unit,
  onDismissNewPlaylistDialog: () -> Unit,
  onPickPlaylistForTrack: (Long, Long) -> Unit,
  onOpenNewPlaylistFromPicker: () -> Unit,
) {
  actionSheetTrack?.let { trk ->
    TrackActionsSheet(
      track = trk,
      artworkRepository = artworkRepository,
      accentColor = accentColor,
      onPlayNext = { onPlayNext(trk) },
      onAddToPlaylist = { onSetPendingPlaylistTrack(trk) },
      onOpenAlbum = { if (trk.album.isNotBlank()) onOpenAlbum(trk.album) },
      onOpenArtist = { if (trk.artist.isNotBlank()) onOpenArtist(trk.artist) },
      onOpenFolder = { if (trk.folderPath.isNotBlank()) onOpenFolder(trk.folderPath) },
      onDismiss = onDismissActionSheet,
    )
  }

  if (showSortSheet) {
    SortOptionsSheet(
      listTitle = sortSheetTitle,
      currentSort = activeSort,
      reverseOrder = activeReverse,
      showTitlesOnly = activeTitlesOnly,
      currentZoom = activeZoom,
      accentColor = accentColor,
      onSelectSort = onSelectSort,
      onToggleReverse = onToggleReverse,
      onToggleTitlesOnly = onToggleTitlesOnly,
      onSelectZoom = onSelectZoom,
      onDismiss = onDismissSortSheet,
    )
  }

  if (showFoldersDialog) {
    MusicFoldersDialog(
      folders = folders,
      onToggleFolder = onToggleFolder,
      onRemoveFolder = onRemoveFolder,
      onAddFolderClick = onAddFolderClick,
      onScanNow = onScanNow,
      onDismiss = onDismissFoldersDialog,
    )
  }

  if (showNewPlaylistDialog) {
    CreatePlaylistDialog(
      name = newPlaylistName,
      onNameChange = onNewPlaylistNameChange,
      onConfirm = onConfirmNewPlaylist,
      onDismiss = onDismissNewPlaylistDialog,
    )
  }

  pendingPlaylistTrack?.let { target ->
    AddToPlaylistDialog(
      playlists = playlists,
      onPickPlaylist = { plId -> onPickPlaylistForTrack(plId, target.id) },
      onNewPlaylist = onOpenNewPlaylistFromPicker,
      onDismiss = { onSetPendingPlaylistTrack(null) },
    )
  }
}
