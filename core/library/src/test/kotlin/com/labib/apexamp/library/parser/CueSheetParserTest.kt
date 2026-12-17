package com.labib.apexamp.library.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CueSheetParserTest {
  @Test
  fun parsesAlbumAndSubtrackIndices() {
    val cue = """
      REM GENRE Progressive Rock
      REM DATE 1979
      PERFORMER "Pink Floyd"
      TITLE "The Wall (Disc 1)"
      FILE "The Wall (Disc 1).flac" WAVE
        TRACK 01 AUDIO
          TITLE "In the Flesh?"
          INDEX 01 00:00:00
        TRACK 02 AUDIO
          TITLE "The Thin Ice"
          INDEX 00 03:18:25
          INDEX 01 03:20:00
        TRACK 03 AUDIO
          PERFORMER "Pink Floyd feat. Children"
          TITLE "Another Brick in the Wall, Pt. 1"
          INDEX 01 05:47:15
    """.trimIndent()

    val parsed = CueSheetParser.parse(cue)
    assertEquals("The Wall (Disc 1)", parsed.albumTitle)
    assertEquals("Pink Floyd", parsed.albumPerformer)
    assertEquals("Progressive Rock", parsed.genre)
    assertEquals(1979, parsed.year)
    assertEquals(3, parsed.tracks.size)

    assertEquals(0L, parsed.tracks[0].index01Frames75)
    assertEquals((3L * 60L + 20L) * 75L, parsed.tracks[0].endFrames75)

    assertEquals("Pink Floyd", parsed.tracks[1].performer)
    assertEquals((3L * 60L + 20L) * 75L, parsed.tracks[1].index01Frames75)
    assertEquals((5L * 60L + 47L) * 75L + 15L, parsed.tracks[1].endFrames75)

    assertEquals("Pink Floyd feat. Children", parsed.tracks[2].performer)
    assertNull(parsed.tracks[2].endFrames75)
  }

  @Test
  fun convertsFrames75ToSampleFramesAccurately() {
    // 1 second + 15/75s (= 0.2s) -> 1.2 * 44100 = 52920 frames
    assertEquals(52920L, CueSheetParser.frames75ToSampleFrame(75L + 15L, 44100))
    // 3m 20s at 48000 Hz -> 200 * 48000 = 9,600,000 frames
    assertEquals(9_600_000L, CueSheetParser.frames75ToSampleFrame(200L * 75L, 48000))
  }

  @Test
  fun rejectsDirectoryTraversalInCueFileLine() {
    val maliciousCue = """
      TITLE "Escape"
      FILE "../../secrets/audio.flac" WAVE
        TRACK 01 AUDIO
          TITLE "Bad"
          INDEX 01 00:00:00
      FILE "/etc/passwd" WAVE
        TRACK 02 AUDIO
          TITLE "Bad2"
          INDEX 01 00:00:00
      FILE "valid.flac" WAVE
        TRACK 03 AUDIO
          TITLE "Good"
          INDEX 01 00:00:00
    """.trimIndent()

    assertFalse(CueSheetParser.isSafeRelativeFileName("../valid.flac"))
    assertFalse(CueSheetParser.isSafeRelativeFileName("C:\\valid.flac"))
    assertTrue(CueSheetParser.isSafeRelativeFileName("01 - CDImage.flac"))

    val parsed = CueSheetParser.parse(maliciousCue)
    assertEquals(1, parsed.tracks.size)
    assertEquals("Good", parsed.tracks[0].title)
  }
}
