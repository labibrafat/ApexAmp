#include "dsp/SvfBiquadFilter.h"

#include <algorithm>
#include <cmath>
#include <numbers>

namespace apexamp::dsp {

SvfBandParams computeSvfBandParams(
    FilterType type,
    double freqHz,
    double q,
    double gainDb,
    double sampleRateHz,
    bool enabled) noexcept {
    SvfBandParams out;
    out.enabled = enabled;
    if (!enabled || sampleRateHz <= 0.0) {
        return out;
    }

    const double fs = std::clamp(sampleRateHz, 8000.0, 384000.0);
    const double fc = std::clamp(freqHz, 10.0, 0.48 * fs);
    const double clampedQ = std::clamp(q, 0.1, 24.0);
    const double clampedGain = std::clamp(gainDb, -24.0, 24.0);
    const double A = std::pow(10.0, clampedGain / 40.0);
    const double g0 = std::tan(std::numbers::pi * fc / fs);

    switch (type) {
        case FilterType::Peak: {
            out.g = g0;
            out.k = 1.0 / (clampedQ * A);
            out.m0 = 1.0;
            out.m1 = out.k * (A * A - 1.0);
            out.m2 = 0.0;
            break;
        }
        case FilterType::LowShelf: {
            out.g = g0 / std::sqrt(A);
            out.k = 1.0 / clampedQ;
            out.m0 = 1.0;
            out.m1 = out.k * (A - 1.0);
            out.m2 = A * A - 1.0;
            break;
        }
        case FilterType::HighShelf: {
            out.g = g0 * std::sqrt(A);
            out.k = 1.0 / clampedQ;
            out.m0 = A * A;
            out.m1 = out.k * (1.0 - A) * A;
            out.m2 = 1.0 - A * A;
            break;
        }
        case FilterType::LowPass: {
            out.g = g0;
            out.k = 1.0 / clampedQ;
            out.m0 = 0.0;
            out.m1 = 0.0;
            out.m2 = 1.0;
            break;
        }
        case FilterType::HighPass: {
            out.g = g0;
            out.k = 1.0 / clampedQ;
            out.m0 = 1.0;
            out.m1 = -out.k;
            out.m2 = -1.0;
            break;
        }
    }
    return out;
}

void SvfBiquadFilter::prepare(double sampleRateHz) noexcept {
    sampleRateHz_ = std::clamp(sampleRateHz, 8000.0, 384000.0);
    smoothAlpha_ = 1.0 - std::exp(-1.0 / (0.005 * sampleRateHz_));
    reset();
}

void SvfBiquadFilter::reset() noexcept {
    ic1eq_[0] = ic1eq_[1] = 0.0;
    ic2eq_[0] = ic2eq_[1] = 0.0;
    initialized_ = false;
}

void SvfBiquadFilter::processFrame(double& left, double& right, const SvfBandParams& target) noexcept {
    const double tgtG = target.enabled ? target.g : 0.0;
    const double tgtK = target.enabled ? target.k : 1.4142135623730951;
    const double tgtM0 = target.enabled ? target.m0 : 1.0;
    const double tgtM1 = target.enabled ? target.m1 : 0.0;
    const double tgtM2 = target.enabled ? target.m2 : 0.0;

    if (!initialized_) {
        gCur_ = tgtG;
        kCur_ = tgtK;
        m0Cur_ = tgtM0;
        m1Cur_ = tgtM1;
        m2Cur_ = tgtM2;
        initialized_ = true;
    } else {
        gCur_ += smoothAlpha_ * (tgtG - gCur_);
        kCur_ += smoothAlpha_ * (tgtK - kCur_);
        m0Cur_ += smoothAlpha_ * (tgtM0 - m0Cur_);
        m1Cur_ += smoothAlpha_ * (tgtM1 - m1Cur_);
        m2Cur_ += smoothAlpha_ * (tgtM2 - m2Cur_);
    }

    const double a1 = 1.0 / (1.0 + gCur_ * (gCur_ + kCur_));
    const double a2 = gCur_ * a1;
    const double a3 = gCur_ * a2;

    double samples[2] = {left, right};
    for (int ch = 0; ch < 2; ++ch) {
        const double v0 = samples[ch];
        const double v3 = v0 - ic2eq_[ch];
        const double v1 = a1 * ic1eq_[ch] + a2 * v3;
        const double v2 = ic2eq_[ch] + a2 * ic1eq_[ch] + a3 * v3;
        ic1eq_[ch] = 2.0 * v1 - ic1eq_[ch];
        ic2eq_[ch] = 2.0 * v2 - ic2eq_[ch];
        samples[ch] = m0Cur_ * v0 + m1Cur_ * v1 + m2Cur_ * v2;
    }
    left = samples[0];
    right = samples[1];
}

} // namespace apexamp::dsp
