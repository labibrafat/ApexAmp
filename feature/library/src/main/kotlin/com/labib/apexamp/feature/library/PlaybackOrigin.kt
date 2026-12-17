package com.labib.apexamp.feature.library

import androidx.compose.runtime.Immutable
import java.util.Locale

@Immutable
data class PlaybackOrigin(
  val category: LibraryCategory = LibraryCategory.ALL_SONGS,
  val folderPath: String = "",
  val albumName: String? = null,
  val artistName: String? = null,
  val albumArtistName: String? = null,
  val genreName: String? = null,
  val year: Int? = null,
  val playlistId: Long? = null,
  val playlistName: String? = null,
  val searchQuery: String = "",
) {
  fun displayBadge(): String = when (category) {
    LibraryCategory.ALBUMS -> albumName?.uppercase(Locale.US) ?: "ALBUMS"
    LibraryCategory.ARTISTS -> artistName?.uppercase(Locale.US) ?: "ARTISTS"
    LibraryCategory.ALBUM_ARTISTS -> albumArtistName?.uppercase(Locale.US) ?: "ALBUM ARTISTS"
    LibraryCategory.GENRES -> genreName?.uppercase(Locale.US) ?: "GENRES"
    LibraryCategory.YEARS -> year?.toString() ?: "YEARS"
    LibraryCategory.FOLDERS -> folderPath.substringAfterLast('/').ifBlank { "FOLDERS" }.uppercase(Locale.US)
    LibraryCategory.PLAYLISTS -> playlistName?.uppercase(Locale.US) ?: "PLAYLISTS"
    else -> if (searchQuery.isNotBlank()) "SEARCH" else category.label.uppercase(Locale.US)
  }
}
