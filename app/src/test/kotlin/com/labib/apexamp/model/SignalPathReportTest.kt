package com.labib.apexamp.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SignalPathReportTest {
  @Test
  fun defaultReport_isNormalDspIdle() {
    val report = SignalPathReport()
    assertEquals("Normal 64-bit DSP", report.activeMode)
    assertEquals("Oboe / AAudio", report.outputBackend)
    assertEquals("Idle", report.actualSharingMode)
    assertEquals(0, report.xrunCount)
  }
}
