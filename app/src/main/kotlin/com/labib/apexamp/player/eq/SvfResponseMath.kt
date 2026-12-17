package com.labib.apexamp.player.eq

import com.labib.apexamp.model.EqBandConfig
import com.labib.apexamp.model.EqFilterType
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tan

object SvfResponseMath {
  /**
   * Evaluates discrete Cytomic TPT SVF magnitude response in dB at [freqHz]
   * matching C++ SvfBiquadFilter::computeSvfBandParams() at [sampleRateHz].
   */
  fun evalBandDb(band: EqBandConfig, freqHz: Double, sampleRateHz: Double = 48000.0): Double {
    if (!band.enabled || sampleRateHz <= 0.0 || freqHz <= 0.0) return 0.0
    val fs = sampleRateHz.coerceIn(8000.0, 384000.0)
    val fc = band.freqHz.toDouble().coerceIn(10.0, 0.48 * fs)
    val q = band.q.toDouble().coerceIn(0.1, 24.0)
    val gain = band.gainDb.toDouble().coerceIn(-24.0, 24.0)
    val a = 10.0.pow(gain / 40.0)
    val g0 = tan(PI * fc / fs)

    val g: Double
    val k: Double
    val m0: Double
    val m1: Double
    val m2: Double
    when (band.type) {
      EqFilterType.PEAK -> {
        g = g0; k = 1.0 / (q * a); m0 = 1.0; m1 = k * (a * a - 1.0); m2 = 0.0
      }
      EqFilterType.LOW_SHELF -> {
        g = g0 / sqrt(a); k = 1.0 / q; m0 = 1.0; m1 = k * (a - 1.0); m2 = a * a - 1.0
      }
      EqFilterType.HIGH_SHELF -> {
        g = g0 * sqrt(a); k = 1.0 / q; m0 = a * a; m1 = k * (1.0 - a) * a; m2 = 1.0 - a * a
      }
      EqFilterType.LOW_PASS -> {
        g = g0; k = 1.0 / q; m0 = 0.0; m1 = 0.0; m2 = 1.0
      }
      EqFilterType.HIGH_PASS -> {
        g = g0; k = 1.0 / q; m0 = 1.0; m1 = -k; m2 = -1.0
      }
    }

    val f = freqHz.coerceIn(10.0, 0.495 * fs)
    val w = tan(PI * f / fs) / g // s = j * w
    val denomReal = 1.0 - w * w
    val denomImag = k * w
    val numReal = m0 * denomReal + m2
    val numImag = (m0 * k + m1) * w

    val magNum = hypot(numReal, numImag)
    val magDen = hypot(denomReal, denomImag).coerceAtLeast(1e-12)
    return 20.0 * log10((magNum / magDen).coerceAtLeast(1e-6))
  }

  fun evalCombinedResponseDb(
    bands: List<EqBandConfig>,
    freqHz: Double,
    preampDb: Float = 0f,
    eqBypassed: Boolean = false,
    sampleRateHz: Double = 48000.0,
  ): Double {
    var total = preampDb.toDouble()
    if (!eqBypassed) {
      for (b in bands) {
        total += evalBandDb(b, freqHz, sampleRateHz)
      }
    }
    return total
  }
}
