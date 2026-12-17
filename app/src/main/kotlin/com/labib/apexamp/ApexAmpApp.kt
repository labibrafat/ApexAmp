package com.labib.apexamp

import android.app.Application
import com.labib.apexamp.library.artwork.ArtworkRepository
import com.labib.apexamp.library.db.ApexAmpDatabase
import com.labib.apexamp.library.lyrics.LyricsRepository
import com.labib.apexamp.library.prefs.UiPreferencesStore
import com.labib.apexamp.library.repository.LibraryRepository
import com.labib.apexamp.library.scanner.LibraryScanner
import com.labib.apexamp.library.waveform.WaveformRepository

class ApexAmpApp : Application() {
  val database: ApexAmpDatabase by lazy { ApexAmpDatabase.create(this) }
  val scanner: LibraryScanner by lazy { LibraryScanner(applicationContext, database) }
  val libraryRepository: LibraryRepository by lazy {
    LibraryRepository(applicationContext, database, scanner)
  }
  val waveformRepository: WaveformRepository by lazy {
    WaveformRepository(applicationContext, database.waveformDao())
  }
  val artworkRepository: ArtworkRepository by lazy {
    ArtworkRepository(applicationContext, database.trackDao())
  }
  val lyricsRepository: LyricsRepository by lazy {
    LyricsRepository(applicationContext, database.lyricsDao())
  }
  val uiPrefs: UiPreferencesStore by lazy {
    UiPreferencesStore(applicationContext)
  }
}
