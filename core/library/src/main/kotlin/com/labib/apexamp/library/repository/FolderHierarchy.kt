package com.labib.apexamp.library.repository

import com.labib.apexamp.library.db.FolderTrackSummary

data class FolderChildSummary(
  val fullPath: String,
  val displayName: String,
  val directTrackCount: Int,
  val totalTrackCount: Int,
)

object FolderHierarchy {
  /**
   * Computes immediate child folders under [currentPath] (use "" for root) from flat
   * DB [summaries], aggregating recursive track counts cleanly without N+1 queries.
   */
  fun listChildren(
    summaries: List<FolderTrackSummary>,
    currentPath: String,
  ): List<FolderChildSummary> {
    val normCurrent = normalize(currentPath)
    val directCounts = mutableMapOf<String, Int>()
    val recursiveCounts = mutableMapOf<String, Int>()

    for (summary in summaries) {
      val path = normalize(summary.folderPath)
      if (path.isEmpty()) continue

      val remainder = when {
        normCurrent.isEmpty() -> path
        path == normCurrent -> continue
        path.startsWith("$normCurrent/") -> path.removePrefix("$normCurrent/")
        else -> continue
      }

      val childSegment = remainder.substringBefore('/')
      if (childSegment.isEmpty()) continue
      val childFullPath = if (normCurrent.isEmpty()) childSegment else "$normCurrent/$childSegment"
      recursiveCounts[childFullPath] = (recursiveCounts[childFullPath] ?: 0) + summary.trackCount
      if (!remainder.contains('/')) {
        directCounts[childFullPath] = (directCounts[childFullPath] ?: 0) + summary.trackCount
      }
    }

    return recursiveCounts.entries
      .sortedBy { it.key.lowercase() }
      .map { (fullPath, total) ->
        FolderChildSummary(
          fullPath = fullPath,
          displayName = fullPath.substringAfterLast('/'),
          directTrackCount = directCounts[fullPath] ?: 0,
          totalTrackCount = total,
        )
      }
  }

  fun parentPath(path: String): String {
    val norm = normalize(path)
    val idx = norm.lastIndexOf('/')
    return if (idx <= 0) "" else norm.substring(0, idx)
  }

  fun breadcrumbs(path: String): List<Pair<String, String>> {
    val norm = normalize(path)
    if (norm.isEmpty()) return listOf("" to "Root")
    val result = mutableListOf("" to "Root")
    val parts = norm.split('/')
    var acc = ""
    for (p in parts) {
      acc = if (acc.isEmpty()) p else "$acc/$p"
      result += acc to p
    }
    return result
  }

  fun normalize(path: String): String =
    path.trim().replace('\\', '/').trim('/')
}
