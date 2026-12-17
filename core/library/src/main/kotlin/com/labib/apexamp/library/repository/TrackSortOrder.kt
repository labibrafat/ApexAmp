package com.labib.apexamp.library.repository

import com.labib.apexamp.library.db.TrackEntity

enum class TrackSortOrder(val label: String, val subtitle: String? = null) {
  TRACK_NUM("By track #"),
  DISC_AND_TRACK("By disc and track #"),
  TITLE("By title"),
  FILENAME("By filename"),
  PATH("By path"),
  ARTIST("By artist"),
  ALBUM("By album"),
  YEAR("By year"),
  YEAR_ALBUM("By year/album"),
  DATE_ADDED("By date added to Library"),
  DATE_MODIFIED("By date added/modified", "Filesystem date/time"),
  RATING("By rating"),
  DURATION("By duration"),
  QUALITY("By audio quality"),
  LAST_PLAYED("By time last played"),
  PLAY_COUNT("By play count"),
  SHUFFLE_ORDER("By shuffle order"),
}

fun List<TrackEntity>.sortedByOrder(order: TrackSortOrder, reverse: Boolean = false): List<TrackEntity> {
  val base = when (order) {
    TrackSortOrder.TRACK_NUM -> sortedWith(compareBy({ it.trackNumber }, { it.title.lowercase() }))
    TrackSortOrder.DISC_AND_TRACK -> sortedWith(compareBy({ it.discNumber }, { it.trackNumber }, { it.title.lowercase() }))
    TrackSortOrder.TITLE -> sortedBy { it.title.lowercase() }
    TrackSortOrder.FILENAME -> sortedBy { it.displayName.lowercase() }
    TrackSortOrder.PATH -> sortedWith(compareBy({ it.folderPath.lowercase() }, { it.displayName.lowercase() }))
    TrackSortOrder.ARTIST -> sortedWith(compareBy({ it.artist.lowercase() }, { it.album.lowercase() }, { it.trackNumber }, { it.title.lowercase() }))
    TrackSortOrder.ALBUM -> sortedWith(compareBy({ it.album.lowercase() }, { it.discNumber }, { it.trackNumber }, { it.title.lowercase() }))
    TrackSortOrder.YEAR -> sortedWith(compareByDescending<TrackEntity> { it.year }.thenBy { it.title.lowercase() })
    TrackSortOrder.YEAR_ALBUM -> sortedWith(
      compareByDescending<TrackEntity> { it.year }
        .thenBy { it.album.lowercase() }
        .thenBy { it.discNumber }
        .thenBy { it.trackNumber },
    )
    TrackSortOrder.DATE_ADDED -> sortedByDescending { it.dateAddedMs }
    TrackSortOrder.DATE_MODIFIED -> sortedByDescending { it.lastModifiedMs }
    TrackSortOrder.RATING -> sortedWith(compareByDescending<TrackEntity> { it.rating }.thenBy { it.title.lowercase() })
    TrackSortOrder.DURATION -> sortedByDescending { it.durationMs }
    TrackSortOrder.QUALITY -> sortedWith(
      compareByDescending<TrackEntity> { it.isLossless }
        .thenByDescending { it.bitDepth }
        .thenByDescending { it.sampleRateHz }
        .thenBy { it.title.lowercase() },
    )
    TrackSortOrder.LAST_PLAYED -> sortedWith(compareByDescending<TrackEntity> { it.lastPlayedMs }.thenBy { it.title.lowercase() })
    TrackSortOrder.PLAY_COUNT -> sortedWith(compareByDescending<TrackEntity> { it.playCount }.thenBy { it.title.lowercase() })
    TrackSortOrder.SHUFFLE_ORDER -> sortedBy { (it.id * 2654435761L) xor (it.title.hashCode().toLong() shl 16) }
  }
  return if (reverse) base.asReversed() else base
}
