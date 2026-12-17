package com.labib.apexamp.library.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {
  @Test
  fun parsesStandardSyncedLrcAndBinarySearchesActiveLine() {
    val raw = """
      [ar:Test Artist]
      [ti:Test Song]
      [00:05.50]First line
      [00:12.25]Second line
      [01:02.000]Third line
    """.trimIndent()

    val parsed = LrcParser.parse(raw, source = "LRC")
    assertTrue(parsed.isSynced)
    assertEquals(3, parsed.lines.size)
    assertEquals(5_500L, parsed.lines[0].timeMs)
    assertEquals("First line", parsed.lines[0].text)
    assertEquals(12_250L, parsed.lines[1].timeMs)
    assertEquals(62_000L, parsed.lines[2].timeMs)

    assertEquals(-1, parsed.activeLineIndex(2_000L))
    assertEquals(0, parsed.activeLineIndex(5_500L))
    assertEquals(0, parsed.activeLineIndex(12_249L))
    assertEquals(1, parsed.activeLineIndex(12_250L))
    assertEquals(2, parsed.activeLineIndex(99_000L))
  }

  @Test
  fun parsesMultiTimestampAndEnhancedWordLrc() {
    val raw = """
      [00:10.00][00:30.00]<00:10.00>Hello <00:10.50>world
    """.trimIndent()

    val parsed = LrcParser.parse(raw)
    assertTrue(parsed.isSynced)
    assertEquals(2, parsed.lines.size)
    assertEquals(10_000L, parsed.lines[0].timeMs)
    assertEquals(30_000L, parsed.lines[1].timeMs)
    assertEquals("Hello world", parsed.lines[0].text)
    assertEquals(2, parsed.lines[0].words.size)
    assertEquals("Hello ", parsed.lines[0].words[0].text)
    assertEquals(10_500L, parsed.lines[0].words[1].timeMs)
  }

  @Test
  fun fallsBackToUnsyncedLinesWhenNoTimestamps() {
    val raw = "Line one\n\nLine two\nLine three"
    val parsed = LrcParser.parse(raw)
    assertFalse(parsed.isSynced)
    assertEquals(3, parsed.lines.size)
    assertEquals(-1L, parsed.lines[0].timeMs)
    assertEquals("Line two", parsed.lines[1].text)
  }
}
