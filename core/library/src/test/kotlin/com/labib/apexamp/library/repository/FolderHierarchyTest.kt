package com.labib.apexamp.library.repository

import com.labib.apexamp.library.db.FolderTrackSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class FolderHierarchyTest {
  @Test
  fun aggregatesNestedFoldersAndBreadcrumbs() {
    val summaries = listOf(
      FolderTrackSummary("Music/Pink Floyd/The Wall", 26),
      FolderTrackSummary("Music/Pink Floyd/Animals", 5),
      FolderTrackSummary("Music/Loose", 3),
    )

    val rootChildren = FolderHierarchy.listChildren(summaries, "")
    assertEquals(1, rootChildren.size)
    assertEquals("Music", rootChildren[0].displayName)
    assertEquals(0, rootChildren[0].directTrackCount)
    assertEquals(34, rootChildren[0].totalTrackCount)

    val musicChildren = FolderHierarchy.listChildren(summaries, "Music")
    assertEquals(2, musicChildren.size)
    assertEquals("Loose", musicChildren[0].displayName)
    assertEquals(3, musicChildren[0].directTrackCount)
    assertEquals("Pink Floyd", musicChildren[1].displayName)
    assertEquals(31, musicChildren[1].totalTrackCount)

    val pfChildren = FolderHierarchy.listChildren(summaries, "Music/Pink Floyd")
    assertEquals(2, pfChildren.size)
    assertEquals("Animals", pfChildren[0].displayName)
    assertEquals(5, pfChildren[0].totalTrackCount)
    assertEquals("The Wall", pfChildren[1].displayName)
    assertEquals(26, pfChildren[1].totalTrackCount)

    val crumbs = FolderHierarchy.breadcrumbs("Music/Pink Floyd/The Wall")
    assertEquals(4, crumbs.size)
    assertEquals("" to "Root", crumbs[0])
    assertEquals("Music/Pink Floyd/The Wall" to "The Wall", crumbs[3])
  }
}
