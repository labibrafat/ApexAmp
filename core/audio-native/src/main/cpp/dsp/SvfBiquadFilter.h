#pragma once

#include "dsp/DspSnapshot.h"

namespace apexamp::dsp {

// Off-thread coefficient generator (uses std::tan / std::pow safely outside RT thread).
SvfBandParams computeSvfBandParams(
    FilterType type,
    double freqHz,
    double q,
    double gainDb,
    double sampleRateHz,
    bool enabled) noexcept;

class SvfBiquadFilter {
public:
    void prepare(double sampleRateHz) noexcept;
    void reset() noexcept;

    // Real-time stereo sample processing with 5 ms per-sample (g, k, m0, m1, m2) smoothing.
    void processFrame(double& left, double& right, const SvfBandParams& target) noexcept;

private:
    double sampleRateHz_ = 48000.0;
    double smoothAlpha_ = 0.004158;
    bool initialized_ = false;

    double gCur_ = 0.0;
    double kCur_ = 1.4142135623730951;
    double m0Cur_ = 1.0;
    double m1Cur_ = 0.0;
    double m2Cur_ = 0.0;

    double ic1eq_[2]{};
    double ic2eq_[2]{};
};

} // namespace apexamp::dsp
