package com.labib.apexamp.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqDefaultsTest {
  @Test
  fun defaultM1Bands_hasTenStandardCenterFrequencies() {
    val bands = EqBandConfig.defaultM1Bands()
    assertEquals(10, bands.size)
    assertEquals(31f, bands.first().freqHz, 0.01f)
    assertEquals(16000f, bands.last().freqHz, 0.01f)
    assertTrue(bands.all { it.gainDb == 0f && it.enabled && it.type == EqFilterType.PEAK })
  }
}
