package com.labib.apexamp.player.shell

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.labib.apexamp.ApexAmpApp
import com.labib.apexamp.feature.library.LibraryCategory
import com.labib.apexamp.feature.library.LibraryScreen
import com.labib.apexamp.feature.library.PlaybackOrigin
import com.labib.apexamp.library.db.TrackEntity
import com.labib.apexamp.media.ApexAmpMediaService
import com.labib.apexamp.media.AudioEngineController
import com.labib.apexamp.media.NativeEnginePlayer
import com.labib.apexamp.media.toTrackItem
import com.labib.apexamp.model.TrackItem
import com.labib.apexamp.player.eq.EqualizerScreen
import com.labib.apexamp.player.lyrics.LyricsScreen
import com.labib.apexamp.player.lyrics.ResolvedLyricsDisplay
import com.labib.apexamp.player.nowplaying.DynamicArtBackdrop
import com.labib.apexamp.player.nowplaying.LocalArtworkRepository
import com.labib.apexamp.player.nowplaying.NowPlayingScreen
import com.labib.apexamp.player.nowplaying.QueueBottomSheet
import com.labib.apexamp.player.nowplaying.SignalPathSheet
import com.labib.apexamp.player.nowplaying.rememberSmoothPositionMs
import com.labib.apexamp.player.nowplaying.rememberTrackArtUri
import com.labib.apexamp.ui.theme.ApexAmpSkin
import com.labib.apexamp.ui.theme.ApexAmpTheme
import com.labib.apexamp.ui.theme.ArtworkPalette
import com.labib.apexamp.ui.theme.ArtworkPaletteExtractor
import com.labib.apexamp.ui.theme.lerpPalette
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

@Composable
fun ApexAmpShellScreen(modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val app = remember(context) { context.applicationContext as ApexAmpApp }
  val scope = rememberCoroutineScope()
  val focusManager = LocalFocusManager.current

  val uiPrefs by app.uiPrefs.state.collectAsStateWithLifecycle()
  val signalPath by AudioEngineController.signalPath.collectAsStateWithLifecycle()
  val eqBands by AudioEngineController.bands.collectAsStateWithLifecycle()
  val preampDb by AudioEngineController.preampDb.collectAsStateWithLifecycle()
  val eqBypassed by AudioEngineController.eqBypassed.collectAsStateWithLifecycle()
  val crossfadeMs by AudioEngineController.crossfadeMs.collectAsStateWithLifecycle()
  val queue by AudioEngineController.queue.collectAsStateWithLifecycle()
  val playbackOrigin by AudioEngineController.playbackOrigin.collectAsStateWithLifecycle()

  var controller by remember { mutableStateOf<MediaController?>(null) }
  var isPlaying by remember { mutableStateOf(false) }
  var currentIndex by remember { mutableIntStateOf(-1) }
  var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
  var shuffleEnabled by remember { mutableStateOf(false) }
  var anchorPosMs by remember { mutableLongStateOf(0L) }
  var durationMs by remember { mutableLongStateOf(0L) }

  var destination by rememberSaveable {
    mutableStateOf(if (uiPrefs.startAtLibrary) ApexDestination.LIBRARY else ApexDestination.PLAYER)
  }
  // What sits underneath Now Playing. It stays alive while the player is open.
  var baseDestination by rememberSaveable { mutableStateOf(ApexDestination.LIBRARY) }
  var searchFocusToken by rememberSaveable { mutableIntStateOf(0) }
  var navigateToOriginToken by rememberSaveable { mutableIntStateOf(0) }
  var selectedBandIndex by rememberSaveable { mutableIntStateOf(0) }
  val skin = if (uiPrefs.amoledSkin) ApexAmpSkin.AMOLED else ApexAmpSkin.OBSIDIAN

  var showMenuSheet by remember { mutableStateOf(false) }
  var showQueueSheet by remember { mutableStateOf(false) }
  var showSignalPathSheet by remember { mutableStateOf(false) }
  var waveformPeaks by remember { mutableStateOf<ByteArray?>(null) }
  var activeArtworkUri by remember { mutableStateOf<String?>(null) }
  var basePalette by remember { mutableStateOf(ArtworkPalette()) }
  val paletteCache = remember { LruCache<String, ArtworkPalette>(36) }
  var dragBasePage by remember { mutableIntStateOf(0) }
  var dragOffsetFrac by remember { mutableFloatStateOf(0f) }

  // Cover morph endpoints. Only read in layer/derived blocks, so moving them never recomposes.
  var nowPlayingCoverRect by remember { mutableStateOf<Rect?>(null) }
  var activeRowThumbRect by remember { mutableStateOf<Rect?>(null) }
  var miniPlayerThumbRect by remember { mutableStateOf<Rect?>(null) }
  var morphToMini by remember { mutableStateOf(false) }
  var containerHeightPx by remember { mutableIntStateOf(1) }
  var isDraggingPlayer by remember { mutableStateOf(false) }

  // 1 = Now Playing fully open, 0 = the screen underneath.
  val playerProgress = remember {
    val start = if (destination == ApexDestination.PLAYER || destination == ApexDestination.LYRICS) 1f else 0f
    Animatable(start).apply { updateBounds(0f, 1f) }
  }
  val playerVisible by remember { derivedStateOf { playerProgress.value > 0.001f } }
  val playerMostlyOpen by remember { derivedStateOf { playerProgress.value > 0.5f } }
  val dimForList by remember { derivedStateOf { playerProgress.value < 0.65f } }
  val morphing by remember { derivedStateOf { playerProgress.value > 0.004f && playerProgress.value < 0.996f } }
  val morphReady by remember {
    derivedStateOf { nowPlayingCoverRect != null && (activeRowThumbRect != null || miniPlayerThumbRect != null) }
  }
  val lyricsFrac = animateFloatAsState(
    targetValue = if (destination == ApexDestination.LYRICS) 1f else 0f,
    animationSpec = tween(240, easing = FastOutSlowInEasing),
    label = "lyricsFrac",
  )
  val eqFrac = animateFloatAsState(
    targetValue = if (baseDestination == ApexDestination.EQ) 1f else 0f,
    animationSpec = tween(220, easing = FastOutSlowInEasing),
    label = "eqFrac",
  )
  val eqVisible by remember { derivedStateOf { eqFrac.value > 0.01f } }

  var resolvedLyrics by remember {
    mutableStateOf(ResolvedLyricsDisplay("idle", null, null, null))
  }

  fun goTo(target: ApexDestination, velocity: Float = 0f, toRow: Boolean = false) {
    morphToMini = !toRow
    if (target == ApexDestination.LIBRARY || target == ApexDestination.SEARCH || target == ApexDestination.EQ) {
      baseDestination = target
    }
    if (target != ApexDestination.SEARCH) focusManager.clearFocus()
    destination = target
    val end = if (target == ApexDestination.PLAYER || target == ApexDestination.LYRICS) 1f else 0f
    scope.launch {
      playerProgress.animateTo(end, spring(stiffness = 380f, visibilityThreshold = 0.001f), velocity)
    }
  }

  BackHandler(enabled = destination != ApexDestination.PLAYER) {
    goTo(ApexDestination.PLAYER)
  }

  val notifPermLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) { /* Playback proceeds either way */ }

  DisposableEffect(context) {
    val token = SessionToken(context, ComponentName(context, ApexAmpMediaService::class.java))
    val future = MediaController.Builder(context, token).buildAsync()
    val listener = object : Player.Listener {
      override fun onEvents(player: Player, events: Player.Events) {
        isPlaying = player.isPlaying
        currentIndex = player.currentMediaItemIndex
        repeatMode = player.repeatMode
        shuffleEnabled = player.shuffleModeEnabled
        durationMs = player.duration.coerceAtLeast(0L)
        anchorPosMs = player.currentPosition.coerceAtLeast(0L)
      }
    }
    future.addListener(
      {
        runCatching { future.get() }.getOrNull()?.let { mc ->
          mc.addListener(listener)
          controller = mc
          isPlaying = mc.isPlaying
          currentIndex = mc.currentMediaItemIndex
          repeatMode = mc.repeatMode
          shuffleEnabled = mc.shuffleModeEnabled
          durationMs = mc.duration.coerceAtLeast(0L)
          anchorPosMs = mc.currentPosition.coerceAtLeast(0L)
        }
      },
      ContextCompat.getMainExecutor(context),
    )
    onDispose {
      controller?.removeListener(listener)
      controller = null
      MediaController.releaseFuture(future)
    }
  }

  val activeTrack = queue.getOrNull(currentIndex)
  val trackKey = activeTrack?.let { "${it.uriString}_${it.cueTrackNumber}" } ?: "idle"
  val smoothPositionState = rememberSmoothPositionMs(
    controller = controller,
    isPlaying = isPlaying,
    anchorPosMs = anchorPosMs,
    durationMs = durationMs,
    trackKey = trackKey,
  )

  LaunchedEffect(currentIndex, queue.size, activeTrack?.uriString) {
    if (activeTrack == null) {
      activeArtworkUri = null
      basePalette = ArtworkPalette()
      return@LaunchedEffect
    }
    activeArtworkUri = app.artworkRepository.peekArtworkUri(activeTrack.uriString) ?: activeTrack.albumArtUri
    val artUri = app.artworkRepository.resolveArtworkUri(
      trackId = activeTrack.trackId,
      uriString = activeTrack.uriString,
      existingArtUri = activeTrack.albumArtUri,
    )
    activeArtworkUri = artUri
    val key = "${activeTrack.uriString}_${activeTrack.cueTrackNumber}"
    val pal = paletteCache.get(key) ?: ArtworkPaletteExtractor.extract(context, artUri).also {
      paletteCache.put(key, it)
    }
    basePalette = pal

    for (neighborIdx in listOf(currentIndex - 1, currentIndex + 1)) {
      val neighbor = queue.getOrNull(neighborIdx) ?: continue
      val nKey = "${neighbor.uriString}_${neighbor.cueTrackNumber}"
      if (paletteCache.get(nKey) == null) {
        val nArt = app.artworkRepository.resolveArtworkUri(neighbor.trackId, neighbor.uriString, neighbor.albumArtUri)
        paletteCache.put(nKey, ArtworkPaletteExtractor.extract(context, nArt))
      }
    }
  }

  LaunchedEffect(activeTrack?.trackId, activeTrack?.uriString, activeArtworkUri, destination == ApexDestination.LYRICS) {
    if (activeTrack == null) {
      resolvedLyrics = ResolvedLyricsDisplay("idle", null, null, null)
      return@LaunchedEffect
    }
    if (destination == ApexDestination.LYRICS) {
      val parsed = app.lyricsRepository.loadLyrics(activeTrack.trackId, activeTrack.uriString)
      resolvedLyrics = ResolvedLyricsDisplay(
        trackKey = trackKey,
        track = activeTrack,
        artworkUri = activeArtworkUri ?: activeTrack.albumArtUri,
        lyrics = parsed,
      )
    }
  }

  LaunchedEffect(activeTrack?.trackId, activeTrack?.uriString, activeTrack?.startFrame) {
    if (activeTrack == null) {
      waveformPeaks = null
      return@LaunchedEffect
    }
    app.waveformRepository.observeOrExtract(
      trackId = activeTrack.trackId,
      uriString = activeTrack.uriString,
      startFrame = activeTrack.startFrame,
      endFrame = activeTrack.endFrame,
      bucketCount = 256,
    ).collect { waveformPeaks = it }
  }

  fun playWithPermissionCheck(action: () -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
      PackageManager.PERMISSION_GRANTED
    ) {
      notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    action()
  }

  fun startTrackQueue(items: List<TrackItem>, startIdx: Int, origin: PlaybackOrigin, openPlayer: Boolean = false) {
    if (items.isEmpty()) return
    val safeIdx = startIdx.coerceIn(0, items.lastIndex)
    AudioEngineController.setQueue(items, origin)
    val mc = controller ?: return
    // Set now, so the player never shows the track that used to be at the old index.
    currentIndex = safeIdx
    val mediaItems = items.map(NativeEnginePlayer::toMediaItem)
    playWithPermissionCheck {
      mc.setMediaItems(mediaItems, safeIdx, 0L)
      mc.prepare()
      mc.play()
    }
    if (openPlayer) goTo(ApexDestination.PLAYER, toRow = true)
    val chosen = items[safeIdx]
    if (chosen.trackId > 0L) scope.launch { app.libraryRepository.recordTrackPlayed(chosen.trackId) }
  }

  val openFilesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
    if (uris.isEmpty()) return@rememberLauncherForActivityResult
    scope.launch {
      val items = withContext(Dispatchers.IO) {
        uris.map { uri ->
          runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
          AudioEngineController.extractSafMetadata(context, uri)
        }
      }
      startTrackQueue(items, 0, PlaybackOrigin(category = LibraryCategory.ALL_SONGS))
      showQueueSheet = false
    }
  }

  val openFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
    if (treeUri != null) {
      scope.launch {
        runCatching { context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        app.libraryRepository.addMusicFolderAndScan(treeUri)
        val uris = withContext(Dispatchers.IO) { queryAudioTreeUris(context, treeUri) }
        if (uris.isNotEmpty() && queue.isEmpty()) {
          val items = withContext(Dispatchers.IO) { uris.take(50).map { AudioEngineController.extractSafMetadata(context, it) } }
          startTrackQueue(items, 0, PlaybackOrigin(category = LibraryCategory.FOLDERS))
        }
        showQueueSheet = false
      }
    }
  }

  /** Where the cover lands: the playing row if it is on screen, otherwise the mini player. */
  fun morphTarget(): Rect? {
    val row = activeRowThumbRect
    val rowUsable = !morphToMini && baseDestination == ApexDestination.LIBRARY &&
      row != null && row.bottom > 0f && row.top < containerHeightPx
    return if (rowUsable) row else miniPlayerThumbRect ?: row
  }

  val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
  val playerBottomPad = navBarInset + 64.dp
  val miniDockBottomPad = navBarInset + if (queue.isNotEmpty()) 148.dp else 64.dp

  CompositionLocalProvider(LocalArtworkRepository provides app.artworkRepository) {
    ApexAmpTheme(skin = skin, accentColor = basePalette.accent) {
      Box(
        modifier = modifier
          .fillMaxSize()
          .onSizeChanged { containerHeightPx = it.height.coerceAtLeast(1) },
      ) {
        ShellBackdrop(
          artworkUri = activeArtworkUri,
          basePalette = basePalette,
          queue = queue,
          paletteCache = paletteCache,
          dragBasePage = { dragBasePage },
          dragOffset = { dragOffsetFrac },
          followDrag = destination == ApexDestination.PLAYER,
          skin = skin,
          dimForList = destination != ApexDestination.PLAYER && dimForList,
        )

        // Library: composed once and kept, so it never reloads or loses its place.
        Box(
          modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
              alpha = (1f - playerProgress.value * 1.4f).coerceIn(0f, 1f) * (1f - eqFrac.value)
            },
        ) {
          LibraryScreen(
            repository = app.libraryRepository,
            artworkRepository = app.artworkRepository,
            uiPrefs = uiPrefs,
            onSetListZoom = { k, z -> app.uiPrefs.setListZoom(k, z) },
            onSetListSort = { k, s -> app.uiPrefs.setListSort(k, s) },
            onSetListReverse = { k, r -> app.uiPrefs.setListReverse(k, r) },
            onSetListTitlesOnly = { k, t -> app.uiPrefs.setListTitlesOnly(k, t) },
            accentColor = basePalette.accent,
            activeTrackId = activeTrack?.trackId ?: -1L,
            playbackOrigin = playbackOrigin,
            navigateToOriginToken = navigateToOriginToken,
            onActiveThumbPositioned = { activeRowThumbRect = it },
            searchMode = baseDestination == ApexDestination.SEARCH,
            searchFocusToken = searchFocusToken,
            backEnabled = destination == ApexDestination.LIBRARY,
            onPlayQueue = { entities: List<TrackEntity>, startIdx: Int, origin: PlaybackOrigin ->
              startTrackQueue(entities.map { it.toTrackItem() }, startIdx, origin, openPlayer = true)
            },
            onPlayNext = { entity: TrackEntity ->
              val track = entity.toTrackItem()
              val mc = controller
              if (mc == null || queue.isEmpty()) {
                startTrackQueue(listOf(track), 0, PlaybackOrigin(category = LibraryCategory.ALL_SONGS))
              } else {
                val pos = AudioEngineController.insertNextInQueue(track, currentIndex)
                mc.addMediaItem(pos, NativeEnginePlayer.toMediaItem(track))
              }
            },
          )
        }

        if (baseDestination == ApexDestination.EQ || eqVisible) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .graphicsLayer {
                alpha = (1f - playerProgress.value * 1.4f).coerceIn(0f, 1f) * eqFrac.value
                translationY = (1f - eqFrac.value) * 24.dp.toPx()
              }
              .blockTouchesBelow(),
          ) {
            EqualizerScreen(
              bands = eqBands,
              selectedBandIndex = selectedBandIndex,
              preampDb = preampDb,
              eqBypassed = eqBypassed,
              crossfadeMs = crossfadeMs,
              accentColor = basePalette.accent,
              bottomContentPadding = miniDockBottomPad,
              onSelectBand = { selectedBandIndex = it },
              onPreampChange = { AudioEngineController.updatePreampDb(it) },
              onBypassToggle = { AudioEngineController.setEqBypassed(it) },
              onBandUpdate = { idx, t, f, q, g, en -> AudioEngineController.updateBand(idx, t, f, q, g, en) },
              onCrossfadeChangeMs = { AudioEngineController.setCrossfadeMs(it) },
              onResetEq = { AudioEngineController.resetEq() },
            )
          }
        }

        // Now Playing slides over the library; one value drives the whole move.
        if (playerVisible || isDraggingPlayer) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .blockTouchesBelow(),
          ) {
            NowPlayingScreen(
              queue = queue,
              activeArtworkUri = activeArtworkUri,
              originBadge = playbackOrigin.displayBadge(),
              palette = basePalette,
              queueIndex = currentIndex,
              isPlaying = isPlaying,
              shuffleEnabled = shuffleEnabled,
              repeatMode = repeatMode,
              positionProvider = { smoothPositionState.value },
              durationMs = durationMs,
              waveformPeaks = waveformPeaks,
              signalPath = signalPath,
              crossfadeMs = crossfadeMs,
              blendedCover = uiPrefs.blendedCover,
              scrollingWaveform = uiPrefs.scrollingWaveform,
              proButtons = uiPrefs.proButtons,
              hideCoverForMorph = morphing && morphReady,
              onCoverPositioned = { nowPlayingCoverRect = it },
              bottomContentPadding = playerBottomPad,
              modifier = Modifier.graphicsLayer {
                alpha = ((playerProgress.value - 0.2f) / 0.7f).coerceIn(0f, 1f) * (1f - lyricsFrac.value)
              },
              controlsShift = { (1f - playerProgress.value) * containerHeightPx * 0.18f },
              onSelectIndex = { idx ->
                playWithPermissionCheck { controller?.seekTo(idx, 0L); controller?.play() }
              },
              onPageDragFraction = { base, frac ->
                dragBasePage = base
                dragOffsetFrac = frac
              },
              onVerticalCollapseDelta = { dy ->
                if (!isDraggingPlayer) {
                  // Put the source list underneath before it becomes visible.
                  isDraggingPlayer = true
                  morphToMini = false
                  baseDestination = ApexDestination.LIBRARY
                  navigateToOriginToken += 1
                }
                val travel = containerHeightPx * 0.55f
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                  playerProgress.snapTo(playerProgress.value - dy / travel)
                }
              },
              onVerticalCollapseEnd = { velocityY ->
                isDraggingPlayer = false
                val travel = containerHeightPx * 0.55f
                val collapse = velocityY > 900f || (playerProgress.value < 0.7f && velocityY > -900f)
                goTo(
                  target = if (collapse) ApexDestination.LIBRARY else ApexDestination.PLAYER,
                  velocity = -velocityY / travel,
                  toRow = true,
                )
              },
              onOpenLyrics = { goTo(ApexDestination.LYRICS) },
              onOpenQueue = { showQueueSheet = true },
              onOpenSignalPath = { showSignalPathSheet = true },
              onCycleCrossfade = {
                val next = when (crossfadeMs) {
                  0 -> 1000; 1000 -> 3000; 3000 -> 5000; 5000 -> 8000; else -> 0
                }
                AudioEngineController.setCrossfadeMs(next)
              },
              onTapCoverToLibrary = {
                navigateToOriginToken += 1
                goTo(ApexDestination.LIBRARY, toRow = true)
              },
              onSeekMs = { ms -> controller?.seekTo(ms); anchorPosMs = ms },
              onPrev = { controller?.seekToPreviousMediaItem() },
              onTogglePlay = {
                val mc = controller ?: return@NowPlayingScreen
                if (mc.isPlaying) mc.pause() else playWithPermissionCheck { mc.play() }
              },
              onNext = { controller?.seekToNextMediaItem() },
              onToggleShuffle = { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } },
              onCycleRepeat = {
                val next = when (repeatMode) {
                  Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                  Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                  else -> Player.REPEAT_MODE_OFF
                }
                controller?.repeatMode = next
              },
            )
          }
        }

        if (morphing) {
          SharedCoverMorphOverlay(
            artworkUri = rememberTrackArtUri(activeTrack),
            accentColor = basePalette.accent,
            startCoverRect = nowPlayingCoverRect,
            targetThumbRect = { morphTarget() },
            progress = { 1f - playerProgress.value },
            startCorner = if (uiPrefs.blendedCover) 0.dp else 22.dp,
            endCorner = 12.dp,
          )
        }

        AnimatedVisibility(
          visible = destination == ApexDestination.LYRICS,
          enter = slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 6 } + fadeIn(tween(240)),
          exit = slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { it / 6 } + fadeOut(tween(200)),
        ) {
          Box(modifier = Modifier.fillMaxSize().blockTouchesBelow()) {
            LyricsScreen(
              display = resolvedLyrics,
              positionProvider = { smoothPositionState.value },
              fontScale = uiPrefs.lyricsFontScale,
              accentColor = basePalette.accent,
              bottomContentPadding = miniDockBottomPad,
              onFontScaleChange = { app.uiPrefs.setLyricsFontScale(it) },
              onSeekToMs = { ms -> controller?.seekTo(ms); anchorPosMs = ms },
              onClose = { goTo(ApexDestination.PLAYER) },
            )
          }
        }

        // Unified Single-Card Floating Bottom Dock (overlays scrolling content!)
        UnifiedBottomDock(
          showMiniPlayer = destination != ApexDestination.PLAYER || !playerMostlyOpen,
          queue = queue,
          currentIndex = currentIndex,
          activeArtworkUri = activeArtworkUri,
          isPlaying = isPlaying,
          positionProvider = { smoothPositionState.value },
          durationMs = durationMs,
          seekbarEnabled = uiPrefs.miniPlayerSeekbarEnabled,
          activeDestination = destination,
          menuOpen = showMenuSheet,
          accentColor = basePalette.accent,
          onMiniThumbPositioned = { miniPlayerThumbRect = it },
          onExpandPlayer = { goTo(ApexDestination.PLAYER) },
          onLongPressNavigateToOrigin = {
            showMenuSheet = false
            showQueueSheet = false
            showSignalPathSheet = false
            navigateToOriginToken += 1
            goTo(ApexDestination.LIBRARY, toRow = true)
          },
          onTogglePlay = {
            val mc = controller ?: return@UnifiedBottomDock
            if (mc.isPlaying) mc.pause() else playWithPermissionCheck { mc.play() }
          },
          onSelectIndex = { idx ->
            playWithPermissionCheck { controller?.seekTo(idx, 0L); controller?.play() }
          },
          onSeekMs = { ms -> controller?.seekTo(ms); anchorPosMs = ms },
          onSelectLibrary = {
            goTo(if (destination == ApexDestination.LIBRARY) ApexDestination.PLAYER else ApexDestination.LIBRARY)
          },
          onSelectEq = {
            goTo(if (destination == ApexDestination.EQ) ApexDestination.PLAYER else ApexDestination.EQ)
          },
          onSelectSearch = {
            goTo(ApexDestination.SEARCH)
            searchFocusToken += 1
          },
          onToggleMenu = { showMenuSheet = !showMenuSheet },
          modifier = Modifier.align(Alignment.BottomCenter),
        )

        if (showMenuSheet) {
          SettingsMenuSheet(
            prefs = uiPrefs,
            accentColor = basePalette.accent,
            onToggleAzScroll = { app.uiPrefs.setAzScrollEnabled(it) },
            onToggleBlendedCover = { app.uiPrefs.setBlendedCover(it) },
            onToggleScrollingWaveform = { app.uiPrefs.setScrollingWaveform(it) },
            onToggleProButtons = { app.uiPrefs.setProButtons(it) },
            onToggleMiniPlayerSeekbar = { app.uiPrefs.setMiniPlayerSeekbarEnabled(it) },
            onToggleAmoledSkin = { app.uiPrefs.setAmoledSkin(it) },
            onToggleStartAtLibrary = { app.uiPrefs.setStartAtLibrary(it) },
            onOpenSignalPath = { showSignalPathSheet = true },
            onOpenQueue = { showQueueSheet = true },
            onDismiss = { showMenuSheet = false },
          )
        }

        if (showSignalPathSheet) {
          SignalPathSheet(
            report = signalPath,
            accentColor = basePalette.accent,
            onDismiss = { showSignalPathSheet = false },
          )
        }

        if (showQueueSheet) {
          QueueBottomSheet(
            queue = queue,
            currentIndex = currentIndex,
            accentColor = basePalette.accent,
            onSelectTrack = { idx ->
              showQueueSheet = false
              playWithPermissionCheck { controller?.seekTo(idx, 0L); controller?.play() }
            },
            onPickFiles = { openFilesLauncher.launch(arrayOf("audio/*")) },
            onPickFolder = { openFolderLauncher.launch(null) },
            onDismiss = { showQueueSheet = false },
          )
        }
      }
    }
  }
}

/** Blends the backdrop between covers while swiping, recomposing only itself. */
@Composable
private fun ShellBackdrop(
  artworkUri: String?,
  basePalette: ArtworkPalette,
  queue: List<TrackItem>,
  paletteCache: LruCache<String, ArtworkPalette>,
  dragBasePage: () -> Int,
  dragOffset: () -> Float,
  followDrag: Boolean,
  skin: ApexAmpSkin,
  dimForList: Boolean,
) {
  val offset = dragOffset()
  val palette = if (!followDrag || abs(offset) < 0.01f || queue.isEmpty()) {
    basePalette
  } else {
    val page = dragBasePage()
    val from = queue.getOrNull(page)
    val to = queue.getOrNull(if (offset > 0f) page + 1 else page - 1)
    val fromPalette = from?.let { paletteCache.get("${it.uriString}_${it.cueTrackNumber}") } ?: basePalette
    val toPalette = to?.let { paletteCache.get("${it.uriString}_${it.cueTrackNumber}") } ?: fromPalette
    lerpPalette(fromPalette, toPalette, abs(offset))
  }
  DynamicArtBackdrop(artworkUri = artworkUri, palette = palette, skin = skin, dimForList = dimForList)
}

/** A layer with its own pointer node stops touches reaching the layers underneath it. */
private fun Modifier.blockTouchesBelow(): Modifier = pointerInput(Unit) {
  awaitPointerEventScope { while (true) awaitPointerEvent() }
}

private fun queryAudioTreeUris(context: Context, treeUri: Uri): List<Uri> {
  val docId = DocumentsContract.getTreeDocumentId(treeUri)
  val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
  val projection = arrayOf(
    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
    DocumentsContract.Document.COLUMN_MIME_TYPE,
  )
  val out = mutableListOf<Uri>()
  context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
    val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
    val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
    val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
    while (cursor.moveToNext()) {
      val name = cursor.getString(nameCol).orEmpty().lowercase(Locale.US)
      val mime = cursor.getString(mimeCol).orEmpty().lowercase(Locale.US)
      if (mime.startsWith("audio/") || name.endsWith(".wav") || name.endsWith(".mp3") || name.endsWith(".flac")) {
        out += DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(idCol))
      }
    }
  }
  return out
}
