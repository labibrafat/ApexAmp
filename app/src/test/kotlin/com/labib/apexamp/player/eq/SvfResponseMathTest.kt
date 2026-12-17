package com.labib.apexamp.player.eq

import com.labib.apexamp.model.EqBandConfig
import com.labib.apexamp.model.EqFilterType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SvfResponseMathTest {
  @Test
  fun peakFilterHitsExactCenterGainAndBypassZerosEq() {
    val peak = EqBandConfig(
      index = 5,
      type = EqFilterType.PEAK,
      freqHz = 1000f,
      q = 2.0f,
      gainDb = 6.0f,
      enabled = true,
    )
    assertEquals(6.0, SvfResponseMath.evalBandDb(peak, 1000.0, 48000.0), 0.05)
    assertTrue(SvfResponseMath.evalBandDb(peak, 100.0, 48000.0) < 0.2)

    val bypassed = SvfResponseMath.evalCombinedResponseDb(
      bands = listOf(peak),
      freqHz = 1000.0,
      preampDb = -2.0f,
      eqBypassed = true,
    )
    assertEquals(-2.0, bypassed, 1e-6)
  }

  @Test
  fun lowShelfBoostsBassAndLeavesHighsFlat() {
    val shelf = EqBandConfig(
      index = 0,
      type = EqFilterType.LOW_SHELF,
      freqHz = 80f,
      q = 0.707f,
      gainDb = 9.0f,
      enabled = true,
    )
    assertTrue(SvfResponseMath.evalBandDb(shelf, 20.0, 48000.0) > 8.5)
    assertEquals(0.0, SvfResponseMath.evalBandDb(shelf, 16000.0, 48000.0), 0.1)
  }
}
