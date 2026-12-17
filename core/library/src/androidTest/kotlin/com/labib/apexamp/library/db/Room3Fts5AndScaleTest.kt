package com.labib.apexamp.library.db

import android.util.Log
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class Room3Fts5AndScaleTest {
  private lateinit var dbFile: File
  private lateinit var db: ApexAmpDatabase

  @Before
  fun setUp() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    dbFile = File(context.cacheDir, "apexamp_fts5_scale_test.db")
    if (dbFile.exists()) dbFile.delete()
    db = Room.databaseBuilder<ApexAmpDatabase>(
      context = context,
      name = dbFile.absolutePath,
    )
      .setDriver(BundledSQLiteDriver())
      .setQueryCoroutineContext(Dispatchers.IO)
      .build()
  }

  @After
  fun tearDown() {
    db.close()
    if (dbFile.exists()) dbFile.delete()
  }

  @Test
  fun fts5SearchAndWaveformCascadeWorkWithBundledSqliteDriver() = runBlocking {
    val trackDao = db.trackDao()
    val waveformDao = db.waveformDao()

    val insertedIds = trackDao.upsertTracks(
      listOf(
        TrackEntity(
          uri = "content://test/1",
          title = "Comfortably Numb",
          artist = "Pink Floyd",
          album = "The Wall",
          genre = "Progressive Rock",
          folderPath = "Music/Pink Floyd/The Wall",
          displayName = "19 - Comfortably Numb.flac",
          sampleRateHz = 96000,
          bitDepth = 24,
          channels = 2,
          codecName = "FLAC",
          isLossless = true,
        ),
        TrackEntity(
          uri = "content://test/2",
          title = "Touch",
          artist = "Daft Punk",
          album = "Random Access Memories",
          genre = "Electronic",
          folderPath = "Music/Daft Punk/RAM",
          displayName = "07 - Touch.flac",
          sampleRateHz = 88200,
          bitDepth = 24,
          channels = 2,
          codecName = "FLAC",
          isLossless = true,
        ),
      ),
    )
    val trackId = insertedIds.first()
    waveformDao.upsertWaveform(
      TrackWaveformEntity(
        trackId = trackId,
        peaks = byteArrayOf(10, 40, 120, -1),
        bucketCount = 4,
        updatedAtMs = 1234L,
      ),
    )
    assertEquals(1, waveformDao.countForTrack(trackId))

    val prefixHits = trackDao.searchTracksFts(FtsQuerySanitizer.sanitize("comfort floyd"))
    assertEquals(1, prefixHits.size)
    assertEquals("Comfortably Numb", prefixHits.first().title)

    val folderHits = trackDao.searchTracksFts(FtsQuerySanitizer.sanitize("RAM"))
    assertEquals(1, folderHits.size)
    assertEquals("Touch", folderHits.first().title)

    // Deleting parent track must cascade-delete its waveform row from track_waveforms
    trackDao.deleteByIds(listOf(trackId))
    assertEquals(0, waveformDao.countForTrack(trackId))
  }

  @Test
  fun synthetic50000TracksFts5SearchMeetsP95Under100Ms() = runBlocking {
    val trackDao = db.trackDao()
    val totalTracks = 50_000
    val batchSize = 1_000
    val artists = arrayOf("INTERWORLD", "Pink Floyd", "Daft Punk", "Sabrina Carpenter", "Boards of Canada")
    val genres = arrayOf("Phonk", "Progressive Rock", "Electronic", "Pop", "Ambient")

    for (start in 0 until totalTracks step batchSize) {
      val batch = ArrayList<TrackEntity>(batchSize)
      for (idx in start until (start + batchSize)) {
        val a = artists[idx % artists.size]
        val g = genres[idx % genres.size]
        batch += TrackEntity(
          uri = "content://scale/track/$idx",
          title = "Symphony Track ${idx.toString().padStart(5, '0')} Resonance",
          artist = "$a Ensemble ${idx % 120}",
          albumArtist = a,
          album = "ApexAmp Benchmark Collection Vol ${idx % 350}",
          genre = g,
          folderPath = "Music/$a/Collection_${idx % 350}",
          displayName = "track_$idx.flac",
          durationMs = 210_000L,
          sampleRateHz = 44100,
          bitDepth = 16,
          channels = 2,
          codecName = "FLAC",
          isLossless = true,
        )
      }
      trackDao.upsertTracks(batch)
    }

    // Warm up query plan once, then time 30 varied FTS5 queries
    trackDao.searchTracksFts(FtsQuerySanitizer.sanitize("Resonance"))

    val probes = listOf(
      "Pink Collection",
      "INTERWORLD",
      "Daft 0123",
      "Ambient Boards",
      "Sabrina Symphony",
      "Benchmark 250",
      "Progressive Resonance",
      "Ensemble 42",
      "Phonk",
      "Electronic RAM",
    )
    val latenciesMs = ArrayList<Double>(30)
    repeat(30) { iter ->
      val q = FtsQuerySanitizer.sanitize(probes[iter % probes.size])
      val t0 = System.nanoTime()
      val hits = trackDao.searchTracksFts(q, limit = 100)
      val dtMs = (System.nanoTime() - t0) / 1_000_000.0
      latenciesMs += dtMs
      if (iter % 10 != 9) {
        assertTrue("Expected hits for '$q'", hits.isNotEmpty())
      }
    }

    latenciesMs.sort()
    val p50 = latenciesMs[latenciesMs.size / 2]
    val p95Index = ((latenciesMs.size * 95) / 100).coerceAtMost(latenciesMs.lastIndex)
    val p95 = latenciesMs[p95Index]
    val max = latenciesMs.last()
    Log.i("Room3Fts5ScaleTest", "50,000-track FTS5 query latencies ms -> p50=$p50, p95=$p95, max=$max")

    assertTrue("Expected 50k-track FTS5 p95 < 100 ms, got $p95 ms (max=$max ms)", p95 < 100.0)
  }
}
