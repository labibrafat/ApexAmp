package com.labib.apexamp.library.db

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Fts5
import androidx.room3.FtsOptions
import androidx.room3.Index
import androidx.room3.PrimaryKey

object TrackSourceType {
  const val FILE = 0
  const val CUE_SUBTRACK = 1
}

@Entity(
  tableName = "tracks",
  indices = [
    Index(value = ["uri", "cue_track_number"], unique = true),
    Index(value = ["folder_path"]),
    Index(value = ["album"]),
    Index(value = ["artist"]),
    Index(value = ["album_artist"]),
    Index(value = ["genre"]),
    Index(value = ["date_added_ms"]),
  ],
)
data class TrackEntity(
  @PrimaryKey(autoGenerate = true)
  val id: Long = 0L,
  val uri: String,
  @ColumnInfo(name = "source_type")
  val sourceType: Int = TrackSourceType.FILE,
  @ColumnInfo(name = "cue_sheet_uri")
  val cueSheetUri: String? = null,
  @ColumnInfo(name = "cue_track_number")
  val cueTrackNumber: Int = 0,
  @ColumnInfo(name = "start_frame")
  val startFrame: Long = 0L,
  @ColumnInfo(name = "end_frame")
  val endFrame: Long = 0L,
  val title: String,
  val artist: String,
  @ColumnInfo(name = "album_artist")
  val albumArtist: String = "",
  val album: String = "",
  val genre: String = "",
  val year: Int = 0,
  @ColumnInfo(name = "track_number")
  val trackNumber: Int = 0,
  @ColumnInfo(name = "disc_number")
  val discNumber: Int = 0,
  @ColumnInfo(name = "duration_ms")
  val durationMs: Long = 0L,
  @ColumnInfo(name = "folder_path")
  val folderPath: String = "",
  @ColumnInfo(name = "display_name")
  val displayName: String = "",
  @ColumnInfo(name = "file_size_bytes")
  val fileSizeBytes: Long = 0L,
  @ColumnInfo(name = "last_modified_ms")
  val lastModifiedMs: Long = 0L,
  @ColumnInfo(name = "sample_rate_hz")
  val sampleRateHz: Int = 0,
  @ColumnInfo(name = "bit_depth")
  val bitDepth: Int = 0,
  val channels: Int = 0,
  @ColumnInfo(name = "codec_name")
  val codecName: String = "",
  @ColumnInfo(name = "is_lossless")
  val isLossless: Boolean = false,
  @ColumnInfo(name = "album_art_uri")
  val albumArtUri: String? = null,
  @ColumnInfo(name = "replay_gain_track_db")
  val replayGainTrackDb: Float? = null,
  @ColumnInfo(name = "replay_gain_album_db")
  val replayGainAlbumDb: Float? = null,
  @ColumnInfo(name = "date_added_ms")
  val dateAddedMs: Long = 0L,
  @ColumnInfo(name = "play_count")
  val playCount: Int = 0,
  @ColumnInfo(name = "last_played_ms")
  val lastPlayedMs: Long = 0L,
  val rating: Int = 0,
)

@Entity(tableName = "tracks_fts")
@Fts5(
  contentEntity = TrackEntity::class,
  tokenizer = FtsOptions.TOKENIZER_UNICODE61,
)
data class TrackFtsEntity(
  val title: String,
  val artist: String,
  @ColumnInfo(name = "album_artist")
  val albumArtist: String,
  val album: String,
  val genre: String,
  @ColumnInfo(name = "folder_path")
  val folderPath: String,
  @ColumnInfo(name = "display_name")
  val displayName: String,
)
