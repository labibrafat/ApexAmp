package com.labib.apexamp.library.db

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
  tableName = "track_waveforms",
  foreignKeys = [
    ForeignKey(
      entity = TrackEntity::class,
      parentColumns = ["id"],
      childColumns = ["track_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
)
data class TrackWaveformEntity(
  @PrimaryKey
  @ColumnInfo(name = "track_id")
  val trackId: Long,
  @ColumnInfo(typeAffinity = ColumnInfo.BLOB)
  val peaks: ByteArray,
  @ColumnInfo(name = "bucket_count")
  val bucketCount: Int,
  @ColumnInfo(name = "updated_at_ms")
  val updatedAtMs: Long,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is TrackWaveformEntity) return false
    return trackId == other.trackId &&
      bucketCount == other.bucketCount &&
      updatedAtMs == other.updatedAtMs &&
      peaks.contentEquals(other.peaks)
  }

  override fun hashCode(): Int {
    var result = trackId.hashCode()
    result = 31 * result + peaks.contentHashCode()
    result = 31 * result + bucketCount
    result = 31 * result + updatedAtMs.hashCode()
    return result
  }
}

@Entity(
  tableName = "track_lyrics",
  foreignKeys = [
    ForeignKey(
      entity = TrackEntity::class,
      parentColumns = ["id"],
      childColumns = ["track_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
)
data class TrackLyricsEntity(
  @PrimaryKey
  @ColumnInfo(name = "track_id")
  val trackId: Long,
  @ColumnInfo(name = "raw_lyrics")
  val rawLyrics: String,
  val source: String,
  @ColumnInfo(name = "lrc_uri")
  val lrcUri: String? = null,
  @ColumnInfo(name = "updated_at_ms")
  val updatedAtMs: Long,
)

@Entity(tableName = "music_folders")
data class MusicFolderEntity(
  @PrimaryKey
  @ColumnInfo(name = "tree_uri")
  val treeUri: String,
  @ColumnInfo(name = "display_name")
  val displayName: String,
  val enabled: Boolean = true,
  @ColumnInfo(name = "last_scanned_ms")
  val lastScannedMs: Long = 0L,
  @ColumnInfo(name = "track_count")
  val trackCount: Int = 0,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
  @PrimaryKey(autoGenerate = true)
  val id: Long = 0L,
  val name: String,
  @ColumnInfo(name = "source_uri")
  val sourceUri: String? = null,
  @ColumnInfo(name = "created_at_ms")
  val createdAtMs: Long = 0L,
  @ColumnInfo(name = "updated_at_ms")
  val updatedAtMs: Long = 0L,
)

@Entity(
  tableName = "playlist_tracks",
  primaryKeys = ["playlist_id", "position"],
  foreignKeys = [
    ForeignKey(
      entity = PlaylistEntity::class,
      parentColumns = ["id"],
      childColumns = ["playlist_id"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = TrackEntity::class,
      parentColumns = ["id"],
      childColumns = ["track_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["track_id"]),
    Index(value = ["playlist_id"]),
  ],
)
data class PlaylistTrackEntity(
  @ColumnInfo(name = "playlist_id")
  val playlistId: Long,
  val position: Int,
  @ColumnInfo(name = "track_id")
  val trackId: Long,
)
