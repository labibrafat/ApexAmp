package com.labib.apexamp.feature.library

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import com.labib.apexamp.feature.library.components.LocalRouteShared
import com.labib.apexamp.feature.library.components.RouteShared
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.RecentActors
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labib.apexamp.feature.library.components.CategoryHeroHeader
import com.labib.apexamp.feature.library.components.FloatingCategoryActionsBar
import com.labib.apexamp.feature.library.components.FolderBrowserView
import com.labib.apexamp.feature.library.components.LibraryBackPill
import com.labib.apexamp.feature.library.components.LibraryDialogsHost
import com.labib.apexamp.feature.library.components.LibraryHomeView
import com.labib.apexamp.feature.library.components.LibraryTrackRow
import com.labib.apexamp.feature.library.components.MediaCategoryCardItem
import com.labib.apexamp.feature.library.components.PinchZoomMediaGrid
import com.labib.apexamp.feature.library.components.PinchZoomTrackCollection
import com.labib.apexamp.feature.library.components.PlaylistsListView
import com.labib.apexamp.feature.library.components.categoryMetaFor
import com.labib.apexamp.feature.library.components.formatCountAndDuration
import com.labib.apexamp.library.artwork.ArtworkRepository
import com.labib.apexamp.library.db.PlaylistSummary
import com.labib.apexamp.library.db.TrackEntity
import com.labib.apexamp.library.prefs.ApexUiPrefs
import com.labib.apexamp.library.prefs.ListZoomLevel
import com.labib.apexamp.library.repository.LibraryRepository
import com.labib.apexamp.library.repository.TrackSortOrder
import com.labib.apexamp.library.repository.sortedByOrder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class LibraryCategory(val label: String) {
  HOME("Library"),
  ALL_SONGS("All Songs"),
  FOLDERS("Folders"),
  ALBUMS("Albums"),
  ARTISTS("Artists"),
  ALBUM_ARTISTS("Album Artists"),
  GENRES("Genres"),
  YEARS("Years"),
  PLAYLISTS("Playlists"),
  MOST_PLAYED("Most Played"),
  RECENTLY_PLAYED("Recently Played"),
  RECENTLY_ADDED("Recently Added"),
  LONG("Long"),
}

/** One screen of the library: a category, or something opened inside it. */
private data class LibraryRoute(
  val category: LibraryCategory,
  val folderPath: String = "",
  val album: String? = null,
  val artist: String? = null,
  val albumArtist: String? = null,
  val genre: String? = null,
  val year: Int? = null,
  val playlist: PlaylistSummary? = null,
) {
  private val hasSelection: Boolean
    get() = album != null || artist != null || albumArtist != null || genre != null || year != null || playlist != null

  val key: String
    get() = when (category) {
      LibraryCategory.HOME -> "library_home"
      LibraryCategory.ALL_SONGS -> "all_songs"
      LibraryCategory.FOLDERS -> if (folderPath.isNotEmpty()) "folder:$folderPath" else "folders_root"
      LibraryCategory.ALBUMS -> album?.let { "album:$it" } ?: "albums_root"
      LibraryCategory.ARTISTS -> artist?.let { "artist:$it" } ?: "artists_root"
      LibraryCategory.ALBUM_ARTISTS -> albumArtist?.let { "album_artist:$it" } ?: "album_artists_root"
      LibraryCategory.GENRES -> genre?.let { "genre:$it" } ?: "genres_root"
      LibraryCategory.YEARS -> year?.let { "year:$it" } ?: "years_root"
      LibraryCategory.PLAYLISTS -> playlist?.let { "playlist:${it.id}" } ?: "playlists_root"
      LibraryCategory.RECENTLY_ADDED -> "recently_added"
      LibraryCategory.RECENTLY_PLAYED -> "recently_played"
      LibraryCategory.MOST_PLAYED -> "most_played"
      LibraryCategory.LONG -> "long_tracks"
    }

  val depth: Int
    get() = when {
      category == LibraryCategory.HOME -> 0
      category == LibraryCategory.FOLDERS && folderPath.isNotEmpty() -> 1 + folderPath.split('/').size
      hasSelection -> 2
      else -> 1
    }

  val parent: LibraryRoute
    get() = when {
      category == LibraryCategory.FOLDERS && folderPath.isNotEmpty() ->
        LibraryRoute(category, folderPath = folderPath.substringBeforeLast('/', ""))
      hasSelection -> LibraryRoute(category)
      else -> LibraryRoute(LibraryCategory.HOME)
    }
}

/** Keeps the last list a screen showed, so it does not blank out while animating away. */
private class Frozen(var tracks: List<TrackEntity> = emptyList())

@Composable
private fun frozenUnless(live: Boolean, tracks: List<TrackEntity>): List<TrackEntity> {
  val holder = remember { Frozen() }
  if (live) holder.tracks = tracks
  return holder.tracks
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun LibraryScreen(
  repository: LibraryRepository,
  artworkRepository: ArtworkRepository,
  uiPrefs: ApexUiPrefs,
  onSetListZoom: (listKey: String, level: ListZoomLevel) -> Unit,
  onSetListSort: (listKey: String, order: TrackSortOrder) -> Unit,
  onSetListReverse: (listKey: String, reverse: Boolean) -> Unit,
  onSetListTitlesOnly: (listKey: String, titlesOnly: Boolean) -> Unit,
  onPlayQueue: (tracks: List<TrackEntity>, startIndex: Int, origin: PlaybackOrigin) -> Unit,
  onPlayNext: (track: TrackEntity) -> Unit,
  modifier: Modifier = Modifier,
  accentColor: Color = MaterialTheme.colorScheme.primary,
  activeTrackId: Long = -1L,
  playbackOrigin: PlaybackOrigin = PlaybackOrigin(),
  navigateToOriginToken: Int = 0,
  onActiveThumbPositioned: ((Rect) -> Unit)? = null,
  searchMode: Boolean = false,
  searchFocusToken: Int = 0,
  backEnabled: Boolean = false,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val searchFocusRequester = remember { FocusRequester() }

  val trackCount by repository.observeTrackCount().collectAsStateWithLifecycle(initialValue = 0)
  val folders by repository.observeFolders().collectAsStateWithLifecycle(initialValue = emptyList())
  val folderSummaries by repository.observeFolderSummaries().collectAsStateWithLifecycle(initialValue = emptyList())
  val albums by repository.observeAlbums().collectAsStateWithLifecycle(initialValue = emptyList())
  val artists by repository.observeArtists().collectAsStateWithLifecycle(initialValue = emptyList())
  val albumArtists by repository.observeAlbumArtists().collectAsStateWithLifecycle(initialValue = emptyList())
  val genres by repository.observeGenres().collectAsStateWithLifecycle(initialValue = emptyList())
  val years by repository.observeYears().collectAsStateWithLifecycle(initialValue = emptyList())
  val playlists by repository.observePlaylists().collectAsStateWithLifecycle(initialValue = emptyList())
  val scanProgress by repository.scanProgress.collectAsStateWithLifecycle()

  var selectedCategory by rememberSaveable { mutableStateOf(LibraryCategory.HOME) }
  var scrollToActiveToken by remember { mutableIntStateOf(0) }
  var inlineFilterVisible by remember { mutableStateOf(false) }
  var searchQuery by rememberSaveable { mutableStateOf("") }
  var searchResults by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }

  var allTracks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
  var recentAddedTracks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
  var recentPlayedTracks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
  var mostPlayedTracks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
  var longTracks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
  var currentFolderPath by rememberSaveable { mutableStateOf("") }
  var currentFolderTracks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
  var selectedAlbum by rememberSaveable { mutableStateOf<String?>(null) }
  var albumTracks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
  var selectedArtist by rememberSaveable { mutableStateOf<String?>(null) }
  var artistTracks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
  var selectedAlbumArtist by rememberSaveable { mutableStateOf<String?>(null) }
  var albumArtistTracks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
  var selectedGenre by rememberSaveable { mutableStateOf<String?>(null) }
  var genreTracks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
  var selectedYear by rememberSaveable { mutableStateOf<Int?>(null) }
  var yearTracks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
  var selectedPlaylist by remember { mutableStateOf<PlaylistSummary?>(null) }
  var playlistTracks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }

  var showFoldersDialog by remember { mutableStateOf(false) }
  var showSortSheet by remember { mutableStateOf(false) }
  var showHomeMenu by remember { mutableStateOf(false) }
  var showNewPlaylistDialog by remember { mutableStateOf(false) }
  var newPlaylistName by remember { mutableStateOf("") }
  var pendingPlaylistTrack by remember { mutableStateOf<TrackEntity?>(null) }
  var actionSheetTrack by remember { mutableStateOf<TrackEntity?>(null) }
  var exportTargetPlaylist by remember { mutableStateOf<PlaylistSummary?>(null) }

  var scrollArmed by remember { mutableStateOf(false) }
  var snapRoute by remember { mutableStateOf(false) }

  fun buildRoute(): LibraryRoute = LibraryRoute(
    category = selectedCategory,
    folderPath = if (selectedCategory == LibraryCategory.FOLDERS) currentFolderPath else "",
    album = selectedAlbum,
    artist = selectedArtist,
    albumArtist = selectedAlbumArtist,
    genre = selectedGenre,
    year = selectedYear,
    playlist = selectedPlaylist,
  )

  fun openCategory(category: LibraryCategory) {
    scrollArmed = false
    selectedCategory = category
    selectedAlbum = null; selectedArtist = null; selectedAlbumArtist = null
    selectedGenre = null; selectedYear = null; selectedPlaylist = null
  }
  fun openAlbum(name: String) { scrollArmed = false; selectedAlbum = name }
  fun openArtist(name: String) { scrollArmed = false; selectedArtist = name }
  fun openAlbumArtist(name: String) { scrollArmed = false; selectedAlbumArtist = name }
  fun openGenre(name: String) { scrollArmed = false; selectedGenre = name }
  fun openYear(value: Int) { scrollArmed = false; selectedYear = value }
  fun openPlaylist(playlist: PlaylistSummary) { scrollArmed = false; selectedPlaylist = playlist }
  fun openFolder(path: String) { scrollArmed = false; currentFolderTracks = emptyList(); currentFolderPath = path }

  // Restore exact PlaybackOrigin path when user long-presses Mini-Player or taps/drags cover!
  LaunchedEffect(navigateToOriginToken) {
    if (navigateToOriginToken > 0) {
      val before = buildRoute()
      inlineFilterVisible = false
      searchQuery = playbackOrigin.searchQuery
      selectedCategory = if (playbackOrigin.category == LibraryCategory.HOME) LibraryCategory.ALL_SONGS else playbackOrigin.category
      currentFolderPath = playbackOrigin.folderPath
      selectedAlbum = playbackOrigin.albumName
      selectedArtist = playbackOrigin.artistName
      selectedAlbumArtist = playbackOrigin.albumArtistName
      selectedGenre = playbackOrigin.genreName
      selectedYear = playbackOrigin.year
      selectedPlaylist = playbackOrigin.playlistId?.let { id -> playlists.firstOrNull { it.id == id } }
      scrollToActiveToken += 1
      scrollArmed = true
      if (buildRoute() != before) snapRoute = true
    }
  }

  val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
    if (uri != null) {
      runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
      scope.launch { repository.addMusicFolderAndScan(uri) }
    }
  }
  val m3uImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) {
      val name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Imported"
      scope.launch { repository.importM3u8FromUri(uri, name) }
    }
  }
  val m3uExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { dest ->
    val target = exportTargetPlaylist
    if (dest != null && target != null) scope.launch { repository.exportPlaylistToM3u8(target.id, dest) }
    exportTargetPlaylist = null
  }

  LaunchedEffect(searchFocusToken, searchMode, inlineFilterVisible) {
    if (searchMode || searchFocusToken > 0 || inlineFilterVisible) runCatching { searchFocusRequester.requestFocus() }
  }
  LaunchedEffect(searchQuery) {
    val q = searchQuery.trim()
    if (q.isEmpty()) searchResults = emptyList() else {
      delay(110)
      searchResults = repository.searchTracks(q, limit = 250)
    }
  }
  LaunchedEffect(selectedCategory, trackCount) {
    when (selectedCategory) {
      LibraryCategory.ALL_SONGS -> allTracks = repository.getAllTracksSnapshot(limit = 50000)
      LibraryCategory.RECENTLY_ADDED -> recentAddedTracks = repository.getRecentlyAdded(limit = 300)
      LibraryCategory.RECENTLY_PLAYED -> recentPlayedTracks = repository.getRecentlyPlayed(limit = 300)
      LibraryCategory.MOST_PLAYED -> mostPlayedTracks = repository.getMostPlayed(limit = 300)
      LibraryCategory.LONG -> longTracks = repository.getLongTracks(minDurationMs = 300_000L, limit = 500)
      else -> Unit
    }
  }
  LaunchedEffect(currentFolderPath, trackCount) {
    currentFolderTracks = if (currentFolderPath.isNotEmpty()) repository.getTracksByFolder(currentFolderPath) else emptyList()
  }
  LaunchedEffect(selectedAlbum, trackCount) { albumTracks = selectedAlbum?.let { repository.getTracksByAlbum(it) } ?: emptyList() }
  LaunchedEffect(selectedArtist, trackCount) { artistTracks = selectedArtist?.let { repository.getTracksByArtist(it) } ?: emptyList() }
  LaunchedEffect(selectedAlbumArtist, trackCount) { albumArtistTracks = selectedAlbumArtist?.let { repository.getTracksByAlbumArtist(it) } ?: emptyList() }
  LaunchedEffect(selectedGenre, trackCount) { genreTracks = selectedGenre?.let { repository.getTracksByGenre(it) } ?: emptyList() }
  LaunchedEffect(selectedYear, trackCount) { yearTracks = selectedYear?.let { repository.getTracksByYear(it) } ?: emptyList() }
  LaunchedEffect(selectedPlaylist, trackCount) { playlistTracks = selectedPlaylist?.let { repository.getPlaylistTracks(it.id) } ?: emptyList() }

  val liveRoute = buildRoute()
  val activeListKey = liveRoute.key
  val activeZoom = uiPrefs.zoomFor(activeListKey)
  val activeSort = uiPrefs.sortFor(
    activeListKey,
    default = when (selectedCategory) {
      LibraryCategory.RECENTLY_ADDED -> TrackSortOrder.DATE_ADDED
      LibraryCategory.RECENTLY_PLAYED -> TrackSortOrder.LAST_PLAYED
      LibraryCategory.MOST_PLAYED -> TrackSortOrder.PLAY_COUNT
      LibraryCategory.LONG -> TrackSortOrder.DURATION
      else -> TrackSortOrder.TITLE
    },
  )
  val activeReverse = uiPrefs.reverseFor(activeListKey)
  val activeTitlesOnly = uiPrefs.titlesOnlyFor(activeListKey)

  fun currentOrigin(): PlaybackOrigin = PlaybackOrigin(
    category = selectedCategory,
    folderPath = currentFolderPath,
    albumName = selectedAlbum,
    artistName = selectedArtist,
    albumArtistName = selectedAlbumArtist,
    genreName = selectedGenre,
    year = selectedYear,
    playlistId = selectedPlaylist?.id,
    playlistName = selectedPlaylist?.name,
    searchQuery = searchQuery,
  )

  val sortedAllTracks = remember(allTracks, activeSort, activeReverse) { allTracks.sortedByOrder(activeSort, activeReverse) }
  val sortedRecentAdded = remember(recentAddedTracks, activeSort, activeReverse) { recentAddedTracks.sortedByOrder(activeSort, activeReverse) }
  val sortedRecentPlayed = remember(recentPlayedTracks, activeSort, activeReverse) { recentPlayedTracks.sortedByOrder(activeSort, activeReverse) }
  val sortedMostPlayed = remember(mostPlayedTracks, activeSort, activeReverse) { mostPlayedTracks.sortedByOrder(activeSort, activeReverse) }
  val sortedLongTracks = remember(longTracks, activeSort, activeReverse) { longTracks.sortedByOrder(activeSort, activeReverse) }
  val sortedFolderTracks = remember(currentFolderTracks, activeSort, activeReverse) { currentFolderTracks.sortedByOrder(activeSort, activeReverse) }
  val sortedAlbumTracks = remember(albumTracks, activeSort, activeReverse) { albumTracks.sortedByOrder(activeSort, activeReverse) }
  val sortedArtistTracks = remember(artistTracks, activeSort, activeReverse) { artistTracks.sortedByOrder(activeSort, activeReverse) }
  val sortedAlbumArtistTracks = remember(albumArtistTracks, activeSort, activeReverse) { albumArtistTracks.sortedByOrder(activeSort, activeReverse) }
  val sortedGenreTracks = remember(genreTracks, activeSort, activeReverse) { genreTracks.sortedByOrder(activeSort, activeReverse) }
  val sortedYearTracks = remember(yearTracks, activeSort, activeReverse) { yearTracks.sortedByOrder(activeSort, activeReverse) }

  fun popOneLevelBack() {
    scrollArmed = false
    when {
      inlineFilterVisible -> { inlineFilterVisible = false; searchQuery = "" }
      selectedCategory == LibraryCategory.FOLDERS && currentFolderPath.isNotEmpty() -> {
        currentFolderTracks = emptyList()
        currentFolderPath = currentFolderPath.substringBeforeLast('/', "")
      }
      selectedAlbum != null -> selectedAlbum = null
      selectedArtist != null -> selectedArtist = null
      selectedAlbumArtist != null -> selectedAlbumArtist = null
      selectedGenre != null -> selectedGenre = null
      selectedYear != null -> selectedYear = null
      selectedPlaylist != null -> selectedPlaylist = null
      else -> selectedCategory = LibraryCategory.HOME
    }
  }

  var containerWidthPx by remember { mutableIntStateOf(1080) }
  val routeSeek = remember { SeekableTransitionState(liveRoute) }
  val routeStateHolder = rememberSaveableStateHolder()
  LaunchedEffect(liveRoute) {
    if (snapRoute) {
      snapRoute = false
      routeSeek.snapTo(liveRoute)
    } else if (routeSeek.currentState != liveRoute) {
      routeSeek.animateTo(liveRoute)
    } else if (routeSeek.targetState != liveRoute) {
      routeSeek.snapTo(liveRoute)
    }
  }
  val canSwipeBack = liveRoute.category != LibraryCategory.HOME && !searchMode &&
    !inlineFilterVisible && searchQuery.isBlank()

  BackHandler(enabled = backEnabled && liveRoute.category != LibraryCategory.HOME) { popOneLevelBack() }

  Box(
    modifier = modifier
      .fillMaxSize()
      .onSizeChanged { containerWidthPx = it.width.coerceAtLeast(1) }
      // Swipe back scrubs the real transition to the parent screen.
      .pointerInput(liveRoute, canSwipeBack) {
        if (!canSwipeBack) return@pointerInput
        val parent = liveRoute.parent
        val velocity = VelocityTracker()
        var travel = 0f
        fun settle(velocityX: Float) {
          val released = travel / containerWidthPx
          travel = 0f
          if (released <= 0f) {
            scope.launch { routeSeek.snapTo(liveRoute) }
            return
          }
          val commit = velocityX > 900f || (released > 0.35f && velocityX > -900f)
          scope.launch {
            if (commit) {
              routeSeek.animateTo(parent)
              popOneLevelBack()
            } else {
              animate(released, 0f, animationSpec = tween(180)) { value, _ ->
                this@launch.launch { routeSeek.seekTo(value.coerceIn(0f, 1f), parent) }
              }
              routeSeek.snapTo(liveRoute)
            }
          }
        }
        detectHorizontalDragGestures(
          onDragStart = { travel = 0f; velocity.resetTracking() },
          onHorizontalDrag = { change, dragAmount ->
            velocity.addPointerInputChange(change)
            val next = (travel + dragAmount).coerceIn(0f, containerWidthPx.toFloat())
            if (next > 0f || travel > 0f) {
              change.consume()
              travel = next
              val fraction = next / containerWidthPx
              scope.launch { routeSeek.seekTo(fraction, parent) }
            }
          },
          onDragEnd = { settle(velocity.calculateVelocity().x) },
          onDragCancel = { settle(0f) },
        )
      },
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding(),
    ) {
      if (searchMode || inlineFilterVisible || searchQuery.isNotBlank()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.weight(1f).focusRequester(searchFocusRequester),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            placeholder = { Text("Search $trackCount tracks...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = accentColor) },
            trailingIcon = {
              if (searchQuery.isNotEmpty() || inlineFilterVisible) {
                IconButton(onClick = { searchQuery = ""; inlineFilterVisible = false }) {
                  Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                }
              }
            },
          )
        }
        if (searchQuery.isNotBlank()) {
          LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 176.dp)) {
            itemsIndexed(searchResults, key = { _, t -> t.id }) { idx, track ->
              LibraryTrackRow(
                track = track,
                artworkRepository = artworkRepository,
                accentColor = accentColor,
                isActive = track.id == activeTrackId,
                onClick = {
                  onPlayQueue(searchResults, idx, PlaybackOrigin(category = LibraryCategory.ALL_SONGS, searchQuery = searchQuery))
                },
                onLongPress = { actionSheetTrack = track },
              )
            }
          }
          return@Column
        }
      }

      if (scanProgress.isScanning) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = accentColor)
          Text(
            "Scanning ${scanProgress.currentFolder} • ${scanProgress.indexedTracks} tracks",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.75f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      if (trackCount == 0 && folders.isEmpty() && !scanProgress.isScanning) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.LibraryMusic, contentDescription = null, modifier = Modifier.size(56.dp), tint = accentColor)
            Text("Add Music Folder to Build Library", style = MaterialTheme.typography.titleMedium, color = Color.White)
            Button(onClick = { folderPicker.launch(null) }) {
              Icon(Icons.Rounded.CreateNewFolder, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text("Select Folder")
            }
          }
        }
        return@Column
      }

      SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
      val routeTransition = rememberTransition(routeSeek, label = "libraryRoute")
      routeTransition.AnimatedContent(
        transitionSpec = {
          val change = if (targetState.depth > initialState.depth) {
            (fadeIn(tween(260)) + slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { it / 5 }) togetherWith
              (fadeOut(tween(200)) + scaleOut(tween(300), targetScale = 0.96f))
          } else {
            (fadeIn(tween(300, easing = LinearEasing)) + scaleIn(tween(300, easing = LinearEasing), initialScale = 0.95f)) togetherWith
              (slideOutHorizontally(tween(300, easing = LinearEasing)) { it } + fadeOut(tween(300, easing = LinearEasing), targetAlpha = 0.3f))
          }
          change.targetContentZIndex = targetState.depth.toFloat()
          change
        },
        contentKey = { it.key },
      ) { route ->
      val isLive = route.key == liveRoute.key
      val selectedCategory = route.category
      val currentFolderPath = route.folderPath
      val selectedAlbum = route.album
      val selectedArtist = route.artist
      val selectedAlbumArtist = route.albumArtist
      val selectedGenre = route.genre
      val selectedYear = route.year
      val selectedPlaylist = route.playlist
      val activeListKey = route.key
      val activeZoom = uiPrefs.zoomFor(route.key)
      val activeTitlesOnly = uiPrefs.titlesOnlyFor(route.key)
      val sortedAllTracks = frozenUnless(isLive, sortedAllTracks)
      val sortedRecentAdded = frozenUnless(isLive, sortedRecentAdded)
      val sortedRecentPlayed = frozenUnless(isLive, sortedRecentPlayed)
      val sortedMostPlayed = frozenUnless(isLive, sortedMostPlayed)
      val sortedLongTracks = frozenUnless(isLive, sortedLongTracks)
      val sortedFolderTracks = frozenUnless(isLive, sortedFolderTracks)
      val sortedAlbumTracks = frozenUnless(isLive, sortedAlbumTracks)
      val sortedArtistTracks = frozenUnless(isLive, sortedArtistTracks)
      val sortedAlbumArtistTracks = frozenUnless(isLive, sortedAlbumArtistTracks)
      val sortedGenreTracks = frozenUnless(isLive, sortedGenreTracks)
      val sortedYearTracks = frozenUnless(isLive, sortedYearTracks)
      val playlistTracks = frozenUnless(isLive, playlistTracks)
      CompositionLocalProvider(
        LocalRouteShared provides RouteShared(this@SharedTransitionLayout, this@AnimatedContent),
      ) {
      routeStateHolder.SaveableStateProvider(route.key) {
      Column(modifier = Modifier.fillMaxSize()) {
      val parentLabel = when {
        selectedAlbum != null -> "Albums"
        selectedArtist != null -> "Artists"
        selectedAlbumArtist != null -> "Album Artists"
        selectedGenre != null -> "Genres"
        selectedYear != null -> "Years"
        selectedPlaylist != null -> "Playlists"
        selectedCategory == LibraryCategory.FOLDERS && currentFolderPath.isNotEmpty() -> "Folders"
        else -> "Library"
      }
      val usesStaticBackPill = (selectedCategory == LibraryCategory.FOLDERS && (currentFolderPath.isEmpty() || sortedFolderTracks.isEmpty())) ||
        (selectedCategory == LibraryCategory.PLAYLISTS && selectedPlaylist == null)

      if (selectedCategory == LibraryCategory.HOME) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Library", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
          Box {
            Surface(
              shape = CircleShape,
              color = Color(0x4D12141A),
              border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
              modifier = Modifier.size(38.dp).clickable { showHomeMenu = true },
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Library Options", tint = Color.White, modifier = Modifier.size(20.dp))
              }
            }
            DropdownMenu(expanded = showHomeMenu, onDismissRequest = { showHomeMenu = false }, containerColor = Color(0xFF181B24)) {
              DropdownMenuItem(
                text = { Text("Select Folders", color = Color.White) },
                leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = Color.White) },
                onClick = { showHomeMenu = false; showFoldersDialog = true },
              )
              DropdownMenuItem(
                text = { Text("Rescan", color = Color.White) },
                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White) },
                onClick = { showHomeMenu = false; scope.launch { repository.rescanLibrary() } },
              )
            }
          }
        }
      } else if (usesStaticBackPill) {
        LibraryBackPill(
          label = parentLabel,
          onClick = { popOneLevelBack() },
          modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 4.dp),
        )
      }

      val coverKey = when {
        selectedAlbum != null -> "alb_$selectedAlbum"
        selectedArtist != null -> "art_$selectedArtist"
        selectedAlbumArtist != null -> "albart_$selectedAlbumArtist"
        selectedGenre != null -> "gen_$selectedGenre"
        selectedYear != null -> "yr_$selectedYear"
        else -> null
      }
      val coverArt = when {
        selectedAlbum != null -> albums.firstOrNull { it.album == selectedAlbum }?.albumArtUri
        selectedArtist != null -> artists.firstOrNull { it.artist == selectedArtist }?.albumArtUri
        selectedAlbumArtist != null -> albumArtists.firstOrNull { it.albumArtist == selectedAlbumArtist }?.albumArtUri
        selectedGenre != null -> genres.firstOrNull { it.genre == selectedGenre }?.albumArtUri
        selectedYear != null -> years.firstOrNull { it.year == selectedYear }?.albumArtUri
        else -> null
      }

      val heroTitle = when {
        selectedCategory == LibraryCategory.FOLDERS && currentFolderPath.isNotEmpty() -> currentFolderPath.substringAfterLast('/')
        selectedAlbum != null -> selectedAlbum!!
        selectedArtist != null -> selectedArtist!!
        selectedAlbumArtist != null -> selectedAlbumArtist!!
        selectedGenre != null -> selectedGenre!!
        selectedYear != null -> selectedYear.toString()
        selectedPlaylist != null -> selectedPlaylist!!.name
        else -> selectedCategory.label
      }
      val (badgeIcon, badgeColor) = categoryMetaFor(selectedCategory)

      @Composable
      fun buildHeroHeader(playableTracks: List<TrackEntity>) {
        CategoryHeroHeader(
          title = heroTitle,
          badgeIcon = badgeIcon,
          badgeColor = badgeColor,
          artUri = coverArt,
          coverKey = coverKey,
          roundArt = selectedArtist != null || selectedAlbumArtist != null,
          backLabel = parentLabel,
          onBack = { popOneLevelBack() },
          onShuffle = { if (playableTracks.isNotEmpty()) onPlayQueue(playableTracks.shuffled(), 0, currentOrigin()) },
          onPlay = { if (playableTracks.isNotEmpty()) onPlayQueue(playableTracks, 0, currentOrigin()) },
          onToggleFilter = { inlineFilterVisible = !inlineFilterVisible },
          onOpenFolders = { showFoldersDialog = true },
          onRescan = { scope.launch { repository.rescanLibrary() } },
          onOpenListOptions = { showSortSheet = true },
        )
      }

      @Composable
      fun buildFloatingBar(playableTracks: List<TrackEntity>) {
        FloatingCategoryActionsBar(
          onShuffle = { if (playableTracks.isNotEmpty()) onPlayQueue(playableTracks.shuffled(), 0, currentOrigin()) },
          onPlay = { if (playableTracks.isNotEmpty()) onPlayQueue(playableTracks, 0, currentOrigin()) },
          onToggleFilter = { inlineFilterVisible = !inlineFilterVisible },
          onOpenFolders = { showFoldersDialog = true },
          onRescan = { scope.launch { repository.rescanLibrary() } },
          onOpenListOptions = { showSortSheet = true },
        )
      }

      @Composable
      fun renderTrackList(tracks: List<TrackEntity>) {
        val origin = currentOrigin()
        PinchZoomTrackCollection(
          tracks = tracks,
          zoomLevel = activeZoom,
          showTitlesOnly = activeTitlesOnly,
          azScrollEnabled = uiPrefs.azScrollEnabled,
          artworkRepository = artworkRepository,
          accentColor = accentColor,
          activeTrackId = activeTrackId,
          scrollToActiveToken = if (isLive && scrollArmed) scrollToActiveToken else 0,
          onActiveThumbPositioned = if (isLive) onActiveThumbPositioned else null,
          headerContent = { buildHeroHeader(tracks) },
          floatingActionsContent = { buildFloatingBar(tracks) },
          onZoomChange = { onSetListZoom(activeListKey, it) },
          onOpenSortSheet = { showSortSheet = true },
          onPlayQueue = { list, idx -> onPlayQueue(list, idx, origin) },
          onLongPressTrack = { actionSheetTrack = it },
        )
      }

      when (selectedCategory) {
        LibraryCategory.HOME -> LibraryHomeView(
          zoomLevel = activeZoom,
          onZoomChange = { onSetListZoom(activeListKey, it) },
          onSelectCategory = { openCategory(it) },
        )
        LibraryCategory.ALL_SONGS -> renderTrackList(sortedAllTracks)
        LibraryCategory.RECENTLY_ADDED -> renderTrackList(sortedRecentAdded)
        LibraryCategory.RECENTLY_PLAYED -> renderTrackList(sortedRecentPlayed)
        LibraryCategory.MOST_PLAYED -> renderTrackList(sortedMostPlayed)
        LibraryCategory.LONG -> renderTrackList(sortedLongTracks)
        LibraryCategory.FOLDERS -> if (currentFolderPath.isNotEmpty() && sortedFolderTracks.isNotEmpty()) {
          renderTrackList(sortedFolderTracks)
        } else {
          FolderBrowserView(
            folderSummaries = folderSummaries,
            currentFolderPath = currentFolderPath,
            currentFolderTracks = sortedFolderTracks,
            artworkRepository = artworkRepository,
            accentColor = accentColor,
            onNavigateFolder = { openFolder(it) },
            onPlayQueue = { list, idx ->
              onPlayQueue(list, idx, PlaybackOrigin(category = LibraryCategory.FOLDERS, folderPath = currentFolderPath))
            },
            onPlayNext = onPlayNext,
            onAddToPlaylist = { pendingPlaylistTrack = it },
          )
        }
        LibraryCategory.ALBUMS -> if (selectedAlbum != null) {
          renderTrackList(sortedAlbumTracks)
        } else {
          val cards = remember(albums) {
            albums.map {
              val yr = if (it.year > 0) " | ${it.year}" else ""
              MediaCategoryCardItem(
                key = "alb_${it.album}",
                title = it.album,
                subtitle = it.artist,
                trailingMeta = "${formatCountAndDuration(it.trackCount, it.totalDurationMs)}$yr",
                artUri = it.albumArtUri,
                payload = it.album,
              )
            }
          }
          PinchZoomMediaGrid(
            items = cards,
            zoomLevel = activeZoom,
            showTitlesOnly = activeTitlesOnly,
            azScrollEnabled = uiPrefs.azScrollEnabled,
            fallbackIcon = Icons.Rounded.Album,
            accentColor = accentColor,
            hasActiveMiniPlayer = activeTrackId > 0L,
            headerContent = { buildHeroHeader(sortedAllTracks) },
            floatingActionsContent = { buildFloatingBar(sortedAllTracks) },
            onZoomChange = { onSetListZoom(activeListKey, it) },
            onClickItem = { openAlbum(it) },
          )
        }
        LibraryCategory.ARTISTS -> if (selectedArtist != null) {
          renderTrackList(sortedArtistTracks)
        } else {
          val cards = remember(artists) {
            artists.map {
              MediaCategoryCardItem(
                key = "art_${it.artist}",
                title = it.artist,
                subtitle = "${it.albumCount} albums",
                trailingMeta = formatCountAndDuration(it.trackCount, it.totalDurationMs),
                artUri = it.albumArtUri,
                roundArt = true,
                payload = it.artist,
              )
            }
          }
          PinchZoomMediaGrid(
            items = cards,
            zoomLevel = activeZoom,
            showTitlesOnly = activeTitlesOnly,
            azScrollEnabled = uiPrefs.azScrollEnabled,
            fallbackIcon = Icons.Rounded.Person,
            accentColor = accentColor,
            hasActiveMiniPlayer = activeTrackId > 0L,
            headerContent = { buildHeroHeader(sortedAllTracks) },
            floatingActionsContent = { buildFloatingBar(sortedAllTracks) },
            onZoomChange = { onSetListZoom(activeListKey, it) },
            onClickItem = { openArtist(it) },
          )
        }
        LibraryCategory.ALBUM_ARTISTS -> if (selectedAlbumArtist != null) {
          renderTrackList(sortedAlbumArtistTracks)
        } else {
          val cards = remember(albumArtists) {
            albumArtists.map {
              MediaCategoryCardItem(
                key = "albart_${it.albumArtist}",
                title = it.albumArtist,
                subtitle = "${it.albumCount} albums",
                trailingMeta = formatCountAndDuration(it.trackCount, it.totalDurationMs),
                artUri = it.albumArtUri,
                roundArt = true,
                payload = it.albumArtist,
              )
            }
          }
          PinchZoomMediaGrid(
            items = cards,
            zoomLevel = activeZoom,
            showTitlesOnly = activeTitlesOnly,
            azScrollEnabled = uiPrefs.azScrollEnabled,
            fallbackIcon = Icons.Rounded.RecentActors,
            accentColor = accentColor,
            hasActiveMiniPlayer = activeTrackId > 0L,
            headerContent = { buildHeroHeader(sortedAllTracks) },
            floatingActionsContent = { buildFloatingBar(sortedAllTracks) },
            onZoomChange = { onSetListZoom(activeListKey, it) },
            onClickItem = { openAlbumArtist(it) },
          )
        }
        LibraryCategory.GENRES -> if (selectedGenre != null) {
          renderTrackList(sortedGenreTracks)
        } else {
          val cards = remember(genres) {
            genres.map {
              MediaCategoryCardItem(
                key = "gen_${it.genre}",
                title = it.genre,
                trailingMeta = formatCountAndDuration(it.trackCount, it.totalDurationMs),
                artUri = it.albumArtUri,
                payload = it.genre,
              )
            }
          }
          PinchZoomMediaGrid(
            items = cards,
            zoomLevel = activeZoom,
            showTitlesOnly = activeTitlesOnly,
            azScrollEnabled = uiPrefs.azScrollEnabled,
            fallbackIcon = Icons.Rounded.Piano,
            accentColor = accentColor,
            hasActiveMiniPlayer = activeTrackId > 0L,
            headerContent = { buildHeroHeader(sortedAllTracks) },
            floatingActionsContent = { buildFloatingBar(sortedAllTracks) },
            onZoomChange = { onSetListZoom(activeListKey, it) },
            onClickItem = { openGenre(it) },
          )
        }
        LibraryCategory.YEARS -> if (selectedYear != null) {
          renderTrackList(sortedYearTracks)
        } else {
          val cards = remember(years) {
            years.map {
              MediaCategoryCardItem(
                key = "yr_${it.year}",
                title = it.year.toString(),
                trailingMeta = formatCountAndDuration(it.trackCount, it.totalDurationMs),
                artUri = it.albumArtUri,
                payload = it.year,
              )
            }
          }
          PinchZoomMediaGrid(
            items = cards,
            zoomLevel = activeZoom,
            showTitlesOnly = activeTitlesOnly,
            azScrollEnabled = uiPrefs.azScrollEnabled,
            fallbackIcon = Icons.Rounded.CalendarMonth,
            accentColor = accentColor,
            hasActiveMiniPlayer = activeTrackId > 0L,
            headerContent = { buildHeroHeader(sortedAllTracks) },
            floatingActionsContent = { buildFloatingBar(sortedAllTracks) },
            onZoomChange = { onSetListZoom(activeListKey, it) },
            onClickItem = { openYear(it) },
          )
        }
        LibraryCategory.PLAYLISTS -> if (selectedPlaylist != null) {
          renderTrackList(playlistTracks)
        } else {
          PlaylistsListView(
            playlists = playlists,
            selectedPlaylist = null,
            playlistTracks = emptyList(),
            artworkRepository = artworkRepository,
            accentColor = accentColor,
            onSelectPlaylist = { it?.let(::openPlaylist) },
            onNewPlaylistClick = { showNewPlaylistDialog = true },
            onImportM3uClick = { m3uImport.launch(arrayOf("audio/x-mpegurl", "audio/mpegurl", "*/*")) },
            onExportPlaylist = { pl -> exportTargetPlaylist = pl; m3uExport.launch("${pl.name}.m3u8") },
            onDeletePlaylist = { id -> scope.launch { repository.deletePlaylist(id) } },
            onPlayQueue = { list, idx ->
              onPlayQueue(list, idx, PlaybackOrigin(category = LibraryCategory.PLAYLISTS))
            },
            onPlayNext = onPlayNext,
            onAddToPlaylist = { pendingPlaylistTrack = it },
          )
        }
      }
      }
      }
      }
      }
      }
    }
  }

  LibraryDialogsHost(
    actionSheetTrack = actionSheetTrack,
    showSortSheet = showSortSheet,
    sortSheetTitle = when {
      selectedCategory == LibraryCategory.FOLDERS && currentFolderPath.isNotEmpty() -> currentFolderPath.substringAfterLast('/')
      selectedAlbum != null -> selectedAlbum!!
      selectedArtist != null -> selectedArtist!!
      selectedAlbumArtist != null -> selectedAlbumArtist!!
      selectedGenre != null -> selectedGenre!!
      selectedYear != null -> selectedYear.toString()
      else -> selectedCategory.label
    },
    activeSort = activeSort,
    activeReverse = activeReverse,
    activeTitlesOnly = activeTitlesOnly,
    activeZoom = activeZoom,
    showFoldersDialog = showFoldersDialog,
    folders = folders,
    showNewPlaylistDialog = showNewPlaylistDialog,
    newPlaylistName = newPlaylistName,
    pendingPlaylistTrack = pendingPlaylistTrack,
    playlists = playlists,
    artworkRepository = artworkRepository,
    accentColor = accentColor,
    onPlayNext = onPlayNext,
    onOpenAlbum = { selectedCategory = LibraryCategory.ALBUMS; selectedAlbum = it },
    onOpenArtist = { selectedCategory = LibraryCategory.ARTISTS; selectedArtist = it },
    onOpenFolder = { selectedCategory = LibraryCategory.FOLDERS; currentFolderPath = it },
    onDismissActionSheet = { actionSheetTrack = null },
    onSetPendingPlaylistTrack = { pendingPlaylistTrack = it },
    onSelectSort = { onSetListSort(activeListKey, it) },
    onToggleReverse = { onSetListReverse(activeListKey, it) },
    onToggleTitlesOnly = { onSetListTitlesOnly(activeListKey, it) },
    onSelectZoom = { onSetListZoom(activeListKey, it) },
    onDismissSortSheet = { showSortSheet = false },
    onToggleFolder = { uri, en -> scope.launch { repository.setFolderEnabled(uri, en) } },
    onRemoveFolder = { uri -> scope.launch { repository.removeFolder(uri) } },
    onAddFolderClick = { folderPicker.launch(null) },
    onScanNow = { showFoldersDialog = false; scope.launch { repository.rescanLibrary() } },
    onDismissFoldersDialog = { showFoldersDialog = false },
    onNewPlaylistNameChange = { newPlaylistName = it },
    onConfirmNewPlaylist = {
      val name = newPlaylistName; newPlaylistName = ""; showNewPlaylistDialog = false
      scope.launch { repository.createPlaylist(name) }
    },
    onDismissNewPlaylistDialog = { showNewPlaylistDialog = false },
    onPickPlaylistForTrack = { plId, trkId ->
      pendingPlaylistTrack = null
      scope.launch { repository.addTrackToPlaylist(plId, trkId) }
    },
    onOpenNewPlaylistFromPicker = { pendingPlaylistTrack = null; showNewPlaylistDialog = true },
  )
}
