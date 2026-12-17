package com.labib.apexamp.library.repository

import com.labib.apexamp.library.db.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackSortOrderTest {
  private fun sample(
    id: Long,
    title: String,
    artist: String = "Artist",
    album: String = "Album",
    trackNumber: Int = 1,
    discNumber: Int = 1,
    year: Int = 2020,
    durationMs: Long = 180_000L,
    bitDepth: Int = 16,
    sampleRateHz: Int = 44100,
    playCount: Int = 0,
    rating: Int = 0,
    lastModifiedMs: Long = 100L,
    dateAddedMs: Long = 100L,
    lastPlayedMs: Long = 0L,
    folderPath: String = "/Music",
    displayName: String = "$title.flac",
  ) = TrackEntity(
    id = id,
    uri = "content://track/$id",
    title = title,
    artist = artist,
    album = album,
    trackNumber = trackNumber,
    discNumber = discNumber,
    year = year,
    durationMs = durationMs,
    bitDepth = bitDepth,
    sampleRateHz = sampleRateHz,
    isLossless = true,
    playCount = playCount,
    rating = rating,
    lastModifiedMs = lastModifiedMs,
    dateAddedMs = dateAddedMs,
    lastPlayedMs = lastPlayedMs,
    folderPath = folderPath,
    displayName = displayName,
  )

  @Test
  fun supportsAllSortOrdersAndReverse() {
    val a = sample(
      id = 1, title = "Alpha", artist = "Zed", album = "Beta", trackNumber = 3, discNumber = 1,
      year = 2021, durationMs = 120_000L, bitDepth = 16, sampleRateHz = 44100, playCount = 2,
      rating = 3, lastModifiedMs = 10L, dateAddedMs = 10L, lastPlayedMs = 50L,
      folderPath = "/Music/B", displayName = "c_alpha.flac",
    )
    val b = sample(
      id = 2, title = "Gamma", artist = "Amy", album = "Alpha", trackNumber = 1, discNumber = 2,
      year = 2024, durationMs = 360_000L, bitDepth = 24, sampleRateHz = 96000, playCount = 10,
      rating = 5, lastModifiedMs = 99L, dateAddedMs = 50L, lastPlayedMs = 200L,
      folderPath = "/Music/A", displayName = "a_gamma.flac",
    )
    val list = listOf(a, b)

    assertEquals(listOf(b.id, a.id), list.sortedByOrder(TrackSortOrder.TRACK_NUM).map { it.id })
    assertEquals(listOf(a.id, b.id), list.sortedByOrder(TrackSortOrder.DISC_AND_TRACK).map { it.id })
    assertEquals(listOf(a.id, b.id), list.sortedByOrder(TrackSortOrder.TITLE).map { it.id })
    assertEquals(listOf(b.id, a.id), list.sortedByOrder(TrackSortOrder.TITLE, reverse = true).map { it.id })
    assertEquals(listOf(b.id, a.id), list.sortedByOrder(TrackSortOrder.FILENAME).map { it.id })
    assertEquals(listOf(b.id, a.id), list.sortedByOrder(TrackSortOrder.PATH).map { it.id })
    assertEquals(listOf(b.id, a.id), list.sortedByOrder(TrackSortOrder.ARTIST).map { it.id })
    assertEquals(listOf(b.id, a.id), list.sortedByOrder(TrackSortOrder.ALBUM).map { it.id })
    assertEquals(listOf(b.id, a.id), list.sortedByOrder(TrackSortOrder.YEAR).map { it.id })
    assertEquals(listOf(b.id, a.id), list.sortedByOrder(TrackSortOrder.YEAR_ALBUM).map { it.id })
    assertEquals(listOf(b.id, a.id), list.sortedByOrder(TrackSortOrder.DATE_ADDED).map { it.id })
    assertEquals(listOf(b.id, a.id), list.sortedByOrder(TrackSortOrder.DATE_MODIFIED).map { it.id })
    assertEquals(listOf(b.id, a.id), list.sortedByOrder(TrackSortOrder.RATING).map { it.id })
    assertEquals(listOf(b.id, a.id), list.sortedByOrder(TrackSortOrder.DURATION).map { it.id })
    assertEquals(listOf(b.id, a.id), list.sortedByOrder(TrackSortOrder.QUALITY).map { it.id })
    assertEquals(listOf(b.id, a.id), list.sortedByOrder(TrackSortOrder.LAST_PLAYED).map { it.id })
    assertEquals(listOf(b.id, a.id), list.sortedByOrder(TrackSortOrder.PLAY_COUNT).map { it.id })

    val shuffled = list.sortedByOrder(TrackSortOrder.SHUFFLE_ORDER)
    assertEquals(2, shuffled.size)
    assertTrue(shuffled.map { it.id }.toSet() == setOf(1L, 2L))
  }
}
