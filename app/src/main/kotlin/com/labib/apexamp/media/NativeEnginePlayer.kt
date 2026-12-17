package com.labib.apexamp.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.labib.apexamp.model.TrackItem
import com.labib.apexamp.nativebridge.TelemetryOut
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

@OptIn(UnstableApi::class)
class NativeEnginePlayer(
  looper: Looper,
  private val appContext: Context,
) : SimpleBasePlayer(looper) {

  private val handler = Handler(looper)
  private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val telemetryScratch = TelemetryOut()
  private val tokenGen = AtomicLong(1L)

  private var playlistItems: MutableList<MediaItemData> = mutableListOf()
  private var currentIndex: Int = C.INDEX_UNSET
  private var playbackState: Int = STATE_IDLE
  private var playWhenReadyFlag: Boolean = false
  private var repeatModeState: Int = REPEAT_MODE_OFF
  private var shuffleModeFlag: Boolean = false
  private var positionMs: Long = 0L
  private var durationMs: Long = C.TIME_UNSET
  private var openedUriString: String? = null
  private var openedFrameKey: Long = -1L
  private var activeTrackToken: Long = 0L
  private var preloadedTrackToken: Long = 0L
  private var preloadedNextIndex: Int = C.INDEX_UNSET
  private var hasAudioFocus = false
  private var noisyReceiverRegistered = false

  private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
    handler.post {
      when (focusChange) {
        AudioManager.AUDIOFOCUS_LOSS,
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
          hasAudioFocus = false
          if (playWhenReadyFlag) {
            setPlaybackActive(false)
          }
        }
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
          AudioEngineController.setDuckGain(0.25f)
        }
        AudioManager.AUDIOFOCUS_GAIN -> {
          hasAudioFocus = true
          AudioEngineController.setDuckGain(1.0f)
        }
      }
    }
  }

  private val audioFocusRequest: AudioFocusRequest =
    AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .build(),
      )
      .setOnAudioFocusChangeListener(focusChangeListener, handler)
      .build()

  private val noisyReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
      if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
        handler.post {
          if (playWhenReadyFlag) {
            setPlaybackActive(false)
          }
        }
      }
    }
  }

  private val telemetryTicker = object : Runnable {
    override fun run() {
      if (!playWhenReadyFlag || playbackState != STATE_READY) {
        return
      }
      val t = AudioEngineController.pollTelemetry(telemetryScratch)
      positionMs = t.positionMs
      if (t.durationMs > 0) {
        durationMs = t.durationMs
      }

      if (preloadedTrackToken != 0L &&
        t.currentTrackToken == preloadedTrackToken &&
        preloadedNextIndex in playlistItems.indices
      ) {
        currentIndex = preloadedNextIndex
        activeTrackToken = preloadedTrackToken
        preloadedTrackToken = 0L
        preloadedNextIndex = C.INDEX_UNSET
        val newItem = playlistItems[currentIndex].mediaItem
        openedUriString = newItem.localConfiguration?.uri?.toString()
        openedFrameKey = newItem.mediaMetadata.extras?.getLong(EXTRA_START_FRAME, 0L) ?: 0L
        preloadFollowingTrack()
        invalidateState()
        handler.postDelayed(this, 100L)
        return
      }

      if (t.reachedEof) {
        handleEndOfTrack()
      } else {
        invalidateState()
        handler.postDelayed(this, 100L)
      }
    }
  }

  override fun getState(): State {
    val commands = Player.Commands.Builder()
      .addAll(
        COMMAND_PLAY_PAUSE,
        COMMAND_PREPARE,
        COMMAND_STOP,
        COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
        COMMAND_SEEK_TO_MEDIA_ITEM,
        COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
        COMMAND_SET_MEDIA_ITEM,
        COMMAND_CHANGE_MEDIA_ITEMS,
        COMMAND_SET_REPEAT_MODE,
        COMMAND_SET_SHUFFLE_MODE,
        COMMAND_GET_CURRENT_MEDIA_ITEM,
        COMMAND_GET_TIMELINE,
        COMMAND_GET_METADATA,
        COMMAND_RELEASE,
      )
      .build()

    val currentItemDurationUs =
      if (durationMs > 0 && durationMs != C.TIME_UNSET) durationMs * 1000L else C.TIME_UNSET

    val updatedPlaylist = playlistItems.mapIndexed { idx, item ->
      if (idx == currentIndex && currentItemDurationUs != C.TIME_UNSET) {
        item.buildUpon().setDurationUs(currentItemDurationUs).build()
      } else {
        item
      }
    }

    return State.Builder()
      .setAvailableCommands(commands)
      .setPlaylist(updatedPlaylist)
      .setCurrentMediaItemIndex(if (updatedPlaylist.isEmpty()) C.INDEX_UNSET else currentIndex.coerceIn(0, updatedPlaylist.lastIndex))
      .setPlaybackState(playbackState)
      .setPlayWhenReady(playWhenReadyFlag, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
      .setRepeatMode(repeatModeState)
      .setShuffleModeEnabled(shuffleModeFlag)
      .setContentPositionMs(positionMs)
      .build()
  }

  override fun handleSetMediaItems(
    mediaItems: List<MediaItem>,
    startIndex: Int,
    startPositionMs: Long,
  ): ListenableFuture<*> {
    playlistItems = mediaItems.mapIndexed { idx, item ->
      MediaItemData.Builder(item.mediaId.ifEmpty { "track_$idx" })
        .setMediaItem(item)
        .setMediaMetadata(item.mediaMetadata)
        .build()
    }.toMutableList()

    currentIndex = if (playlistItems.isEmpty()) C.INDEX_UNSET else startIndex.coerceIn(0, playlistItems.lastIndex)
    positionMs = if (startPositionMs == C.TIME_UNSET) 0L else startPositionMs.coerceAtLeast(0L)
    openedUriString = null
    openedFrameKey = -1L

    if (currentIndex != C.INDEX_UNSET) {
      openCurrentTrackIfNeeded()
      if (positionMs > 0L) {
        AudioEngineController.seekToMs(positionMs)
      }
      preloadFollowingTrack()
    } else {
      AudioEngineController.clearNextTrack()
      AudioEngineController.stop()
      playbackState = STATE_IDLE
    }
    return Futures.immediateVoidFuture()
  }

  override fun handleAddMediaItems(index: Int, mediaItems: List<MediaItem>): ListenableFuture<*> {
    val safeIndex = index.coerceIn(0, playlistItems.size)
    val additions = mediaItems.mapIndexed { offset, item ->
      MediaItemData.Builder(item.mediaId.ifEmpty { "track_${safeIndex}_$offset" })
        .setMediaItem(item)
        .setMediaMetadata(item.mediaMetadata)
        .build()
    }
    playlistItems.addAll(safeIndex, additions)
    if (currentIndex != C.INDEX_UNSET && safeIndex <= currentIndex) {
      currentIndex += additions.size
    }
    preloadFollowingTrack()
    return Futures.immediateVoidFuture()
  }

  override fun handlePrepare(): ListenableFuture<*> {
    if (currentIndex != C.INDEX_UNSET) {
      openCurrentTrackIfNeeded()
      preloadFollowingTrack()
    }
    return Futures.immediateVoidFuture()
  }

  override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
    setPlaybackActive(playWhenReady)
    return Futures.immediateVoidFuture()
  }

  override fun handleSeek(
    mediaItemIndex: Int,
    positionMs: Long,
    seekCommand: Int,
  ): ListenableFuture<*> {
    if (playlistItems.isEmpty()) {
      return Futures.immediateVoidFuture()
    }
    val targetIdx = if (mediaItemIndex == C.INDEX_UNSET) currentIndex else mediaItemIndex.coerceIn(0, playlistItems.lastIndex)
    val clampedPos = if (positionMs == C.TIME_UNSET) 0L else positionMs.coerceAtLeast(0L)

    if (targetIdx != currentIndex || openedUriString == null) {
      currentIndex = targetIdx
      openedUriString = null
      openedFrameKey = -1L
      openCurrentTrackIfNeeded()
      preloadFollowingTrack()
    }
    this.positionMs = clampedPos
    AudioEngineController.seekToMs(clampedPos)
    if (playbackState == STATE_ENDED) {
      playbackState = STATE_READY
    }
    if (playWhenReadyFlag) {
      AudioEngineController.play()
      startTicker()
    }
    return Futures.immediateVoidFuture()
  }

  override fun handleStop(): ListenableFuture<*> {
    stopTicker()
    playWhenReadyFlag = false
    playbackState = STATE_IDLE
    positionMs = 0L
    openedUriString = null
    openedFrameKey = -1L
    preloadedTrackToken = 0L
    preloadedNextIndex = C.INDEX_UNSET
    AudioEngineController.clearNextTrack()
    AudioEngineController.stop()
    abandonFocus()
    return Futures.immediateVoidFuture()
  }

  override fun handleSetRepeatMode(repeatMode: Int): ListenableFuture<*> {
    repeatModeState = repeatMode
    preloadFollowingTrack()
    return Futures.immediateVoidFuture()
  }

  override fun handleSetShuffleModeEnabled(shuffleModeEnabled: Boolean): ListenableFuture<*> {
    shuffleModeFlag = shuffleModeEnabled
    preloadFollowingTrack()
    return Futures.immediateVoidFuture()
  }

  override fun handleRelease(): ListenableFuture<*> {
    stopTicker()
    unregisterNoisyReceiver()
    abandonFocus()
    AudioEngineController.clearNextTrack()
    AudioEngineController.stop()
    return Futures.immediateVoidFuture()
  }

  private fun setPlaybackActive(active: Boolean) {
    if (active) {
      if (currentIndex == C.INDEX_UNSET || playlistItems.isEmpty()) {
        playWhenReadyFlag = false
        return
      }
      if (!openCurrentTrackIfNeeded()) {
        playWhenReadyFlag = false
        return
      }
      if (!requestFocus()) {
        playWhenReadyFlag = false
        return
      }
      registerNoisyReceiver()
      AudioEngineController.setDuckGain(1.0f)
      if (AudioEngineController.play()) {
        playWhenReadyFlag = true
        playbackState = STATE_READY
        preloadFollowingTrack()
        startTicker()
      } else {
        playWhenReadyFlag = false
        abandonFocus()
      }
    } else {
      stopTicker()
      playWhenReadyFlag = false
      AudioEngineController.pause()
      abandonFocus()
      invalidateState()
    }
  }

  private fun openCurrentTrackIfNeeded(): Boolean {
    if (currentIndex !in playlistItems.indices) {
      playbackState = STATE_IDLE
      return false
    }
    val item = playlistItems[currentIndex].mediaItem
    val uri = item.localConfiguration?.uri ?: return false
    val uriStr = uri.toString()
    val extras = item.mediaMetadata.extras
    val startFrame = extras?.getLong(EXTRA_START_FRAME, 0L) ?: 0L
    val endFrame = extras?.getLong(EXTRA_END_FRAME, 0L) ?: 0L

    if (openedUriString == uriStr && openedFrameKey == startFrame && playbackState == STATE_READY) {
      return true
    }

    val token = tokenGen.getAndIncrement()
    val info = AudioEngineController.openTrackRange(appContext, uri, startFrame, endFrame, token)
    if (info == null) {
      playbackState = STATE_IDLE
      return false
    }
    activeTrackToken = token
    preloadedTrackToken = 0L
    preloadedNextIndex = C.INDEX_UNSET
    openedUriString = uriStr
    openedFrameKey = startFrame
    durationMs = if (info.sampleRateHz > 0) (info.totalFrames * 1000L) / info.sampleRateHz else C.TIME_UNSET
    playbackState = STATE_READY
    AudioEngineController.pollTelemetry(telemetryScratch)
    return true
  }

  private fun computeNextIndex(): Int {
    if (playlistItems.isEmpty() || currentIndex == C.INDEX_UNSET) return C.INDEX_UNSET
    if (repeatModeState == REPEAT_MODE_ONE) return currentIndex
    if (shuffleModeFlag && playlistItems.size > 1) {
      val candidates = playlistItems.indices.filter { it != currentIndex }
      return candidates[Random.nextInt(candidates.size)]
    }
    return when {
      currentIndex + 1 < playlistItems.size -> currentIndex + 1
      repeatModeState == REPEAT_MODE_ALL -> 0
      else -> C.INDEX_UNSET
    }
  }

  private fun preloadFollowingTrack() {
    val nextIdx = computeNextIndex()
    if (nextIdx !in playlistItems.indices) {
      preloadedTrackToken = 0L
      preloadedNextIndex = C.INDEX_UNSET
      AudioEngineController.clearNextTrack()
      return
    }
    val item = playlistItems[nextIdx].mediaItem
    val uri = item.localConfiguration?.uri ?: return
    val extras = item.mediaMetadata.extras
    val startFrame = extras?.getLong(EXTRA_START_FRAME, 0L) ?: 0L
    val endFrame = extras?.getLong(EXTRA_END_FRAME, 0L) ?: 0L
    val nextToken = tokenGen.getAndIncrement()

    val info = AudioEngineController.preloadNextTrackRange(appContext, uri, startFrame, endFrame, nextToken)
    if (info != null) {
      preloadedTrackToken = nextToken
      preloadedNextIndex = nextIdx
    } else {
      preloadedTrackToken = 0L
      preloadedNextIndex = C.INDEX_UNSET
    }
  }

  private fun handleEndOfTrack() {
    val nextIdx = computeNextIndex()
    if (nextIdx in playlistItems.indices) {
      if (nextIdx == currentIndex && repeatModeState == REPEAT_MODE_ONE) {
        positionMs = 0L
        AudioEngineController.seekToMs(0L)
        preloadFollowingTrack()
        invalidateState()
        handler.postDelayed(telemetryTicker, 100L)
      } else {
        currentIndex = nextIdx
        positionMs = 0L
        openedUriString = null
        openedFrameKey = -1L
        openCurrentTrackIfNeeded()
        AudioEngineController.play()
        preloadFollowingTrack()
        invalidateState()
        handler.postDelayed(telemetryTicker, 100L)
      }
    } else {
      stopTicker()
      playWhenReadyFlag = false
      playbackState = STATE_ENDED
      AudioEngineController.pause()
      abandonFocus()
      invalidateState()
    }
  }

  private fun requestFocus(): Boolean {
    if (hasAudioFocus) return true
    val res = audioManager.requestAudioFocus(audioFocusRequest)
    hasAudioFocus = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
    return hasAudioFocus
  }

  private fun abandonFocus() {
    if (hasAudioFocus) {
      audioManager.abandonAudioFocusRequest(audioFocusRequest)
      hasAudioFocus = false
    }
  }

  private fun registerNoisyReceiver() {
    if (!noisyReceiverRegistered) {
      ContextCompat.registerReceiver(
        appContext,
        noisyReceiver,
        IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
        ContextCompat.RECEIVER_NOT_EXPORTED,
      )
      noisyReceiverRegistered = true
    }
  }

  private fun unregisterNoisyReceiver() {
    if (noisyReceiverRegistered) {
      runCatching { appContext.unregisterReceiver(noisyReceiver) }
      noisyReceiverRegistered = false
    }
  }

  private fun startTicker() {
    handler.removeCallbacks(telemetryTicker)
    handler.postDelayed(telemetryTicker, 100L)
  }

  private fun stopTicker() {
    handler.removeCallbacks(telemetryTicker)
  }

  companion object {
    const val EXTRA_TRACK_ID = "apexamp.trackId"
    const val EXTRA_START_FRAME = "apexamp.startFrame"
    const val EXTRA_END_FRAME = "apexamp.endFrame"

    fun toMediaItem(track: TrackItem): MediaItem {
      val extras = Bundle().apply {
        putLong(EXTRA_TRACK_ID, track.trackId)
        putLong(EXTRA_START_FRAME, track.startFrame)
        putLong(EXTRA_END_FRAME, track.endFrame)
      }
      return MediaItem.Builder()
        .setMediaId("${track.trackId}:${track.uriString}:${track.cueTrackNumber}")
        .setUri(Uri.parse(track.uriString))
        .setMediaMetadata(
          MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(track.albumArtUri?.let(Uri::parse))
            .setExtras(extras)
            .build(),
        )
        .build()
    }
  }
}
