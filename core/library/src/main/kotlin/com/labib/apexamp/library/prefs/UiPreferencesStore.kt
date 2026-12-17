package com.labib.apexamp.library.prefs

import android.content.Context
import com.labib.apexamp.library.repository.TrackSortOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class ListZoomLevel(val columns: Int, val label: String) {
  GRID(2, "Grid"),
  GRID_SMALL(3, "Grid - small"),
  GRID_EXTRA_SMALL(4, "Grid - extra small"),
  LIST(1, "List"),
  LIST_SMALL(1, "List - small"),
  LIST_COMPACT(1, "List - compact"),
  LIST_NO_IMAGES(1, "List - no images"),
  ONE_LINE(1, "1 line"),
  ONE_LINE_EXTRA_SMALL(1, "1 line extra small"),
  GRID_ONE_LINE_SMALL(2, "Grid - 1 line small"),
  ;

  fun zoomIn(): ListZoomLevel = entries[(ordinal - 1).coerceAtLeast(0)]
  fun zoomOut(): ListZoomLevel = entries[(ordinal + 1).coerceAtMost(entries.lastIndex)]
}

data class ApexUiPrefs(
  val azScrollEnabled: Boolean = true,
  val blendedCover: Boolean = true,
  val scrollingWaveform: Boolean = true,
  val proButtons: Boolean = false,
  val miniPlayerSeekbarEnabled: Boolean = true,
  val startAtLibrary: Boolean = false,
  val amoledSkin: Boolean = false,
  val lyricsFontScale: Float = 1.0f,
  val listZoomByKey: Map<String, ListZoomLevel> = emptyMap(),
  val listSortByKey: Map<String, TrackSortOrder> = emptyMap(),
  val listReverseByKey: Map<String, Boolean> = emptyMap(),
  val listTitlesOnlyByKey: Map<String, Boolean> = emptyMap(),
) {
  fun zoomFor(listKey: String, default: ListZoomLevel = ListZoomLevel.LIST_SMALL): ListZoomLevel =
    listZoomByKey[listKey] ?: default

  fun sortFor(listKey: String, default: TrackSortOrder = TrackSortOrder.TITLE): TrackSortOrder =
    listSortByKey[listKey] ?: default

  fun reverseFor(listKey: String, default: Boolean = false): Boolean =
    listReverseByKey[listKey] ?: default

  fun titlesOnlyFor(listKey: String, default: Boolean = false): Boolean =
    listTitlesOnlyByKey[listKey] ?: default
}

class UiPreferencesStore(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val _state = MutableStateFlow(loadInitial())
  val state: StateFlow<ApexUiPrefs> = _state.asStateFlow()

  private fun loadInitial(): ApexUiPrefs {
    val zoomMap = mutableMapOf<String, ListZoomLevel>()
    val sortMap = mutableMapOf<String, TrackSortOrder>()
    val reverseMap = mutableMapOf<String, Boolean>()
    val titlesOnlyMap = mutableMapOf<String, Boolean>()

    for ((k, v) in prefs.all) {
      when {
        k.startsWith(ZOOM_PREFIX) && v is String -> {
          parseZoomFallback(v)?.let { zoomMap[k.removePrefix(ZOOM_PREFIX)] = it }
        }
        k.startsWith(SORT_PREFIX) && v is String -> {
          parseSortFallback(v)?.let { sortMap[k.removePrefix(SORT_PREFIX)] = it }
        }
        k.startsWith(REVERSE_PREFIX) && v is Boolean -> {
          reverseMap[k.removePrefix(REVERSE_PREFIX)] = v
        }
        k.startsWith(TITLES_PREFIX) && v is Boolean -> {
          titlesOnlyMap[k.removePrefix(TITLES_PREFIX)] = v
        }
      }
    }
    return ApexUiPrefs(
      azScrollEnabled = prefs.getBoolean("az_scroll", true),
      blendedCover = prefs.getBoolean("blended_cover", true),
      scrollingWaveform = prefs.getBoolean("scrolling_waveform", true),
      proButtons = prefs.getBoolean("pro_buttons", false),
      miniPlayerSeekbarEnabled = prefs.getBoolean("mini_seekbar", true),
      startAtLibrary = prefs.getBoolean("start_at_library", false),
      amoledSkin = prefs.getBoolean("amoled_skin", false),
      lyricsFontScale = prefs.getFloat("lyrics_font_scale", 1.0f).coerceIn(0.7f, 1.6f),
      listZoomByKey = zoomMap,
      listSortByKey = sortMap,
      listReverseByKey = reverseMap,
      listTitlesOnlyByKey = titlesOnlyMap,
    )
  }

  private fun parseZoomFallback(raw: String): ListZoomLevel? = runCatching {
    ListZoomLevel.valueOf(raw)
  }.getOrNull() ?: when (raw) {
    "GRID_2" -> ListZoomLevel.GRID
    "GRID_3" -> ListZoomLevel.GRID_SMALL
    "GRID_4" -> ListZoomLevel.GRID_EXTRA_SMALL
    "LIST_STANDARD" -> ListZoomLevel.LIST_SMALL
    "LIST_TEXT_ONLY" -> ListZoomLevel.ONE_LINE
    "GRID_TEXT_2" -> ListZoomLevel.GRID_ONE_LINE_SMALL
    else -> null
  }

  private fun parseSortFallback(raw: String): TrackSortOrder? = runCatching {
    TrackSortOrder.valueOf(raw)
  }.getOrNull() ?: when (raw) {
    "TITLE_ASC", "TITLE_DESC" -> TrackSortOrder.TITLE
    "ARTIST_ASC" -> TrackSortOrder.ARTIST
    "ALBUM_ASC" -> TrackSortOrder.ALBUM
    "DATE_ADDED_DESC" -> TrackSortOrder.DATE_ADDED
    "DURATION_DESC" -> TrackSortOrder.DURATION
    "QUALITY_DESC" -> TrackSortOrder.QUALITY
    "PLAY_COUNT_DESC" -> TrackSortOrder.PLAY_COUNT
    "TRACK_NUM_ASC" -> TrackSortOrder.TRACK_NUM
    else -> null
  }

  fun setAzScrollEnabled(enabled: Boolean) {
    prefs.edit().putBoolean("az_scroll", enabled).apply()
    _state.update { it.copy(azScrollEnabled = enabled) }
  }

  fun setBlendedCover(enabled: Boolean) {
    prefs.edit().putBoolean("blended_cover", enabled).apply()
    _state.update { it.copy(blendedCover = enabled) }
  }

  fun setScrollingWaveform(enabled: Boolean) {
    prefs.edit().putBoolean("scrolling_waveform", enabled).apply()
    _state.update { it.copy(scrollingWaveform = enabled) }
  }

  fun setProButtons(enabled: Boolean) {
    prefs.edit().putBoolean("pro_buttons", enabled).apply()
    _state.update { it.copy(proButtons = enabled) }
  }

  fun setMiniPlayerSeekbarEnabled(enabled: Boolean) {
    prefs.edit().putBoolean("mini_seekbar", enabled).apply()
    _state.update { it.copy(miniPlayerSeekbarEnabled = enabled) }
  }

  fun setStartAtLibrary(enabled: Boolean) {
    prefs.edit().putBoolean("start_at_library", enabled).apply()
    _state.update { it.copy(startAtLibrary = enabled) }
  }

  fun setAmoledSkin(enabled: Boolean) {
    prefs.edit().putBoolean("amoled_skin", enabled).apply()
    _state.update { it.copy(amoledSkin = enabled) }
  }

  fun setLyricsFontScale(scale: Float) {
    val clamped = scale.coerceIn(0.7f, 1.6f)
    prefs.edit().putFloat("lyrics_font_scale", clamped).apply()
    _state.update { it.copy(lyricsFontScale = clamped) }
  }

  fun setListZoom(listKey: String, level: ListZoomLevel) {
    prefs.edit().putString("$ZOOM_PREFIX$listKey", level.name).apply()
    _state.update { it.copy(listZoomByKey = it.listZoomByKey + (listKey to level)) }
  }

  fun setListSort(listKey: String, order: TrackSortOrder) {
    prefs.edit().putString("$SORT_PREFIX$listKey", order.name).apply()
    _state.update { it.copy(listSortByKey = it.listSortByKey + (listKey to order)) }
  }

  fun setListReverse(listKey: String, reverse: Boolean) {
    prefs.edit().putBoolean("$REVERSE_PREFIX$listKey", reverse).apply()
    _state.update { it.copy(listReverseByKey = it.listReverseByKey + (listKey to reverse)) }
  }

  fun setListTitlesOnly(listKey: String, titlesOnly: Boolean) {
    prefs.edit().putBoolean("$TITLES_PREFIX$listKey", titlesOnly).apply()
    _state.update { it.copy(listTitlesOnlyByKey = it.listTitlesOnlyByKey + (listKey to titlesOnly)) }
  }

  companion object {
    private const val PREFS_NAME = "apexamp_ui_prefs"
    private const val ZOOM_PREFIX = "zoom_"
    private const val SORT_PREFIX = "sort_"
    private const val REVERSE_PREFIX = "rev_"
    private const val TITLES_PREFIX = "titles_"
  }
}
