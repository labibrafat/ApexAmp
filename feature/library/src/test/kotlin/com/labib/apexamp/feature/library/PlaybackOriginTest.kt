package com.labib.apexamp.feature.library

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackOriginTest {
  @Test
  fun formatsOriginBadgesAndPreservesExactSubPath() {
    val allSongs = PlaybackOrigin(category = LibraryCategory.ALL_SONGS)
    assertEquals("ALL SONGS", allSongs.displayBadge())

    val album = PlaybackOrigin(category = LibraryCategory.ALBUMS, albumName = "After Hours")
    assertEquals("AFTER HOURS", album.displayBadge())
    assertEquals("After Hours", album.albumName)

    val folder = PlaybackOrigin(category = LibraryCategory.FOLDERS, folderPath = "SpotiFLAC/Synthwave")
    assertEquals("SYNTHWAVE", folder.displayBadge())

    val year = PlaybackOrigin(category = LibraryCategory.YEARS, year = 2025)
    assertEquals("2025", year.displayBadge())

    val playlist = PlaybackOrigin(category = LibraryCategory.PLAYLISTS, playlistId = 7L, playlistName = "Late Night")
    assertEquals("LATE NIGHT", playlist.displayBadge())
    assertEquals(7L, playlist.playlistId)
  }
}
