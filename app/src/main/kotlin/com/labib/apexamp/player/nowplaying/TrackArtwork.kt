package com.labib.apexamp.player.nowplaying

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.labib.apexamp.library.artwork.ArtworkRepository
import com.labib.apexamp.model.TrackItem

val LocalArtworkRepository = staticCompositionLocalOf<ArtworkRepository?> { null }

/**
 * Artwork for one specific track. The value is remembered per track, so a pager page or overlay
 * can never show the previous song's cover while the new one is still being resolved.
 */
@Composable
fun rememberTrackArtUri(item: TrackItem?): String? {
  val repository = LocalArtworkRepository.current
  val state = remember(item?.uriString, item?.albumArtUri) {
    mutableStateOf(item?.let { repository?.peekArtworkUri(it.uriString) ?: it.albumArtUri })
  }
  LaunchedEffect(item?.uriString, item?.albumArtUri) {
    if (item != null && repository != null) {
      state.value = repository.resolveArtworkUri(item.trackId, item.uriString, item.albumArtUri)
    }
  }
  return state.value
}
