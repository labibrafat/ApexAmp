#include "dsp/SvfBiquadFilter.h"

#include <algorithm>
#include <cmath>
#include <complex>
#include <gtest/gtest.h>
#include <numbers>

namespace {

using namespace apexamp::dsp;

double analyticalMagnitudeDb(const SvfBandParams& p, double freqHz, double sampleRateHz) {
    const double omega = 2.0 * std::numbers::pi * freqHz / sampleRateHz;
    const double tanHalf = std::tan(0.5 * omega);
    const std::complex<double> u(0.0, tanHalf / p.g);
    const std::complex<double> denom = 1.0 + p.k * u + u * u;
    const std::complex<double> h = p.m0 + p.m1 * (u / denom) + p.m2 * (1.0 / denom);
    return 20.0 * std::log10(std::max(std::abs(h), 1e-12));
}

double measureSvfMagnitudeDb(
    FilterType type,
    double centerHz,
    double q,
    double gainDb,
    double exactTestFreqHz,
    size_t measureFrames,
    double fs) {
    const SvfBandParams params = computeSvfBandParams(type, centerHz, q, gainDb, fs, true);
    SvfBiquadFilter filter;
    filter.prepare(fs);

    // Warm up past 5 ms coefficient smoothing and filter transient decay
    constexpr size_t kSettleFrames = 24000;
    const double omega = 2.0 * std::numbers::pi * exactTestFreqHz / fs;

    double goertzelCosSum = 0.0;
    double goertzelSinSum = 0.0;

    for (size_t i = 0; i < kSettleFrames + measureFrames; ++i) {
        const double x = std::sin(omega * static_cast<double>(i));
        double l = x;
        double r = x;
        filter.processFrame(l, r, params);
        if (i >= kSettleFrames) {
            goertzelCosSum += l * std::cos(omega * static_cast<double>(i));
            goertzelSinSum += l * std::sin(omega * static_cast<double>(i));
        }
    }

    const double outAmp = std::hypot(goertzelCosSum, goertzelSinSum) * (2.0 / static_cast<double>(measureFrames));
    return 20.0 * std::log10(std::max(outAmp, 1e-12));
}

TEST(SvfFilterTest, DiscreteBilinearSweepMatchesAnalyticalWithinTolerance) {
    constexpr double kFs = 48000.0;
    constexpr size_t kMeasureFrames = 24000; // 0.5 s => bin spacing 2.0 Hz (20..20000 Hz bins are exact integer cycles)
    constexpr double kTestFreqs[] = {
        20.0, 32.0, 62.0, 126.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 12000.0, 16000.0, 19500.0, 20000.0
    };

    struct Case {
        FilterType type;
        double fc;
        double q;
        double gain;
    };
    const Case cases[] = {
        {FilterType::Peak, 1000.0, 1.41, 6.0},
        {FilterType::Peak, 250.0, 2.0, -9.0},
        {FilterType::LowShelf, 120.0, 0.707, 5.5},
        {FilterType::HighShelf, 6000.0, 0.707, -4.5},
        {FilterType::LowPass, 3500.0, 0.707, 0.0},
        {FilterType::HighPass, 180.0, 0.707, 0.0},
    };

    for (const auto& c : cases) {
        const SvfBandParams params = computeSvfBandParams(c.type, c.fc, c.q, c.gain, kFs, true);
        for (double tf : kTestFreqs) {
            const double expectedDb = analyticalMagnitudeDb(params, tf, kFs);
            if (expectedDb < -50.0) {
                continue;
            }
            const double measuredDb = measureSvfMagnitudeDb(c.type, c.fc, c.q, c.gain, tf, kMeasureFrames, kFs);
            EXPECT_NEAR(measuredDb, expectedDb, 0.05)
                << "type=" << static_cast<int>(c.type) << " fc=" << c.fc << " testFreq=" << tf;
        }
    }
}

} // namespace
