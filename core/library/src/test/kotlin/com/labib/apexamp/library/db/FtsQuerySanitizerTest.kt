package com.labib.apexamp.library.db

import org.junit.Assert.assertEquals
import org.junit.Test

class FtsQuerySanitizerTest {
  @Test
  fun sanitizesSpecialCharactersIntoPrefixMatchTokens() {
    assertEquals("", FtsQuerySanitizer.sanitize("   "))
    assertEquals("", FtsQuerySanitizer.sanitize("...\"***"))
    assertEquals("\"pink\"* \"floyd\"*", FtsQuerySanitizer.sanitize("Pink Floyd!"))
    assertEquals("\"dark\"* \"side\"* \"1973\"* \"not\"*", FtsQuerySanitizer.sanitize("dark-side (1973): NOT*"))
  }
}
