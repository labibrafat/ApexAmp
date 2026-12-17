#include "dsp/DspPipeline.h"
#include "dsp/SvfBiquadFilter.h"

#include <cmath>
#include <gtest/gtest.h>
#include <limits>
#include <vector>

namespace {

using namespace apexamp::dsp;

TEST(LimiterAndDspTest, OverdriveAndNonFiniteInputsStayBoundedWithZeroNans) {
    DspPipeline pipeline;
    pipeline.prepare(48000.0);

    DspSnapshot snap;
    snap.sampleRateHz = 48000.0;
    snap.preampLinear = std::pow(10.0, 24.0 / 20.0); // +24 dB overdrive
    snap.eqBypassed = false;
    snap.bands[0] = computeSvfBandParams(FilterType::Peak, 1000.0, 1.0, 12.0, 48000.0, true);

    constexpr size_t kFrames = 2048;
    std::vector<float> buf(kFrames * 2, 0.0f);
    for (size_t i = 0; i < kFrames; ++i) {
        const float v = 0.8f * std::sin(2.0f * 3.14159265f * 440.0f * static_cast<float>(i) / 48000.0f);
        buf[2 * i] = v;
        buf[2 * i + 1] = -v;
    }
    // Inject NaN and +Inf spikes
    buf[200] = std::numeric_limits<float>::quiet_NaN();
    buf[201] = std::numeric_limits<float>::infinity();
    buf[500] = -std::numeric_limits<float>::infinity();

    pipeline.process(buf.data(), kFrames, snap);

    float maxAbs = 0.0f;
    for (float s : buf) {
        ASSERT_TRUE(std::isfinite(s));
        maxAbs = std::max(maxAbs, std::abs(s));
    }
    EXPECT_LE(maxAbs, static_cast<float>(DspPipeline::kLimiterCeiling) + 1e-6f);
    EXPECT_GT(maxAbs, 0.5f);
}

TEST(LimiterAndDspTest, UnityBypassPreservesAmplitudeWithinLookahead) {
    DspPipeline pipeline;
    pipeline.prepare(48000.0);

    DspSnapshot snap;
    snap.sampleRateHz = 48000.0;
    snap.preampLinear = 1.0;
    snap.eqBypassed = true;

    constexpr size_t kFrames = 1024;
    std::vector<float> buf(kFrames * 2, 0.0f);
    for (size_t i = 0; i < kFrames; ++i) {
        buf[2 * i] = 0.25f;
        buf[2 * i + 1] = -0.25f;
    }

    pipeline.process(buf.data(), kFrames, snap);
    // After 72-frame lookahead delay, output matches 0.25 / -0.25
    EXPECT_NEAR(buf[500 * 2], 0.25f, 1e-4f);
    EXPECT_NEAR(buf[500 * 2 + 1], -0.25f, 1e-4f);
}

TEST(LimiterAndDspTest, SingleSampleOverdriveImpulseSmoothlyAttenuatedWithoutHardClip) {
    DspPipeline pipeline;
    pipeline.prepare(48000.0);

    DspSnapshot snap;
    snap.sampleRateHz = 48000.0;
    snap.preampLinear = 1.0;
    snap.eqBypassed = true;

    constexpr size_t kFrames = 1024;
    constexpr size_t kImpulseIdx = 400;
    constexpr size_t kDelay = 72; // 1.5 ms at 48 kHz
    const float impulseAmp = static_cast<float>(std::pow(10.0, 24.0 / 20.0)); // +24 dB (~15.8489)

    std::vector<float> buf(kFrames * 2, 0.0f);
    for (size_t i = 0; i < kFrames; ++i) {
        buf[2 * i] = 0.1f;
        buf[2 * i + 1] = -0.1f;
    }
    buf[2 * kImpulseIdx] = impulseAmp;
    buf[2 * kImpulseIdx + 1] = -impulseAmp;

    pipeline.process(buf.data(), kFrames, snap);

    // 1) No sample exceeds -0.3 dBFS ceiling
    for (float s : buf) {
        ASSERT_TRUE(std::isfinite(s));
        EXPECT_LE(std::abs(s), static_cast<float>(DspPipeline::kLimiterCeiling) + 1e-6f);
    }

    // 2) Smooth pre-ramp attenuates the 0.1 bed BEFORE the impulse exits at kImpulseIdx + kDelay
    EXPECT_LT(buf[2 * (kImpulseIdx + 20)], buf[2 * (kImpulseIdx + 5)]);
    EXPECT_LT(buf[2 * (kImpulseIdx + 60)], buf[2 * (kImpulseIdx + 20)]);

    // 3) At exact impulse exit, peak is cleanly scaled down to ~kLimiterCeiling (not clipped or muted)
    const float impulseOut = buf[2 * (kImpulseIdx + kDelay)];
    EXPECT_LE(impulseOut, static_cast<float>(DspPipeline::kLimiterCeiling) + 1e-6f);
    EXPECT_GT(impulseOut, 0.90f);
}

} // namespace
