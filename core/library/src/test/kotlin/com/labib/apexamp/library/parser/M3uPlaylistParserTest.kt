package com.labib.apexamp.library.parser

import com.labib.apexamp.library.db.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uPlaylistParserTest {
  @Test
  fun parsesExtM3uAndRejectsPathTraversal() {
    val m3u = """
      #EXTM3U
      #EXTINF:245,Daft Punk - Instant Crush
      Daft Punk\Random Access Memories\05 - Instant Crush.flac
      #EXTINF:120,Bad Traversal
      ../../../etc/shadow.mp3
      #EXTINF:100,Absolute Path
      /sdcard/evil.mp3
      #EXTINF:180,Content URI
      content://com.android.externalstorage.documents/tree/primary%3AMusic/document/123
    """.trimIndent()

    val entries = M3uPlaylistParser.parse(m3u)
    assertEquals(2, entries.size)
    assertEquals(
      "Daft Punk/Random Access Memories/05 - Instant Crush.flac",
      entries[0].normalizedRelativePath,
    )
    assertEquals(245, entries[0].extInfSeconds)
    assertEquals("Daft Punk - Instant Crush", entries[0].extInfTitle)
    assertTrue(entries[1].isUri)
  }

  @Test
  fun sanitizeRelativePathRejectsEscapes() {
    assertNull(M3uPlaylistParser.sanitizeRelativePath("../../foo.flac"))
    assertNull(M3uPlaylistParser.sanitizeRelativePath("C:\\Music\\track.mp3"))
    assertEquals("Sub/Track.flac", M3uPlaylistParser.sanitizeRelativePath("./Sub/Nested/../Track.flac"))
  }

  @Test
  fun exportsAndRoundTripsValidExtM3u() {
    val tracks = listOf(
      TrackEntity(
        id = 1L,
        uri = "content://media/external/audio/media/42",
        title = "Rapture",
        artist = "INTERWORLD",
        durationMs = 164_000L,
      ),
    )
    val exported = M3uPlaylistExporter.export(tracks)
    assertTrue(exported.startsWith("#EXTM3U\n"))
    val reparsed = M3uPlaylistParser.parse(exported)
    assertEquals(1, reparsed.size)
    assertEquals("content://media/external/audio/media/42", reparsed[0].rawLocation)
    assertEquals(164, reparsed[0].extInfSeconds)
    assertEquals("INTERWORLD - Rapture", reparsed[0].extInfTitle)
  }
}
