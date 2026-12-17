package com.labib.apexamp.library.db

object FtsQuerySanitizer {
  private val tokenRegex = Regex("[\\p{L}\\p{N}]+")

  /**
   * Sanitizes arbitrary user search text into a safe FTS5 prefix MATCH expression.
   * Strips quotes, FTS boolean operators, and punctuation that would throw sqlite MATCH syntax errors.
   */
  fun sanitize(rawInput: String): String {
    val tokens = tokenRegex.findAll(rawInput.trim())
      .map { it.value.trim().lowercase() }
      .filter { it.isNotEmpty() }
      .take(8)
      .toList()
    if (tokens.isEmpty()) return ""
    return tokens.joinToString(separator = " ") { token -> "\"$token\"*" }
  }
}
