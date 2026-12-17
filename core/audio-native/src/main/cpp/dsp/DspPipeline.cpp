#include "dsp/DspPipeline.h"

#include <algorithm>
#include <cmath>

namespace apexamp::dsp {

void DspPipeline::prepare(double sampleRateHz) noexcept {
    sampleRateHz_ = std::clamp(sampleRateHz, 8000.0, 384000.0);
    smoothAlpha_ = 1.0 - std::exp(-1.0 / (0.005 * sampleRateHz_));

    const size_t rawDelay = static_cast<size_t>(std::lround(0.0015 * sampleRateHz_));
    delayFrames_ = std::clamp(rawDelay, size_t{1}, kMaxLookaheadFrames);
    releaseCoeff_ = 1.0 - std::exp(-1.0 / (0.050 * sampleRateHz_));

    for (auto& band : eqBands_) {
        band.prepare(sampleRateHz_);
    }
    reset();
    prepared_ = true;
}

void DspPipeline::reset() noexcept {
    for (auto& band : eqBands_) {
        band.reset();
    }
    lookaheadL_.fill(0.0);
    lookaheadR_.fill(0.0);
    delayWriteIdx_ = 0;

    dequeHead_ = 0;
    dequeTail_ = 0;
    sampleIndex_ = 0;
    heldGain_ = 1.0;

    gainRing_.fill(1.0);
    gainWriteIdx_ = 0;
    gainSum_ = static_cast<double>(delayFrames_);
    reSumCounter_ = 0;
}

void DspPipeline::process(float* interleavedStereo, size_t numFrames, const DspSnapshot& snapshot) noexcept {
    if (!interleavedStereo || numFrames == 0) {
        return;
    }
    if (!prepared_ || std::abs(snapshot.sampleRateHz - sampleRateHz_) > 0.5) {
        prepare(snapshot.sampleRateHz);
        lastResetGen_ = snapshot.resetGeneration;
        preampCur_ = snapshot.preampLinear;
        eqWetCur_ = snapshot.eqBypassed ? 0.0 : 1.0;
    } else if (snapshot.resetGeneration != lastResetGen_) {
        reset();
        lastResetGen_ = snapshot.resetGeneration;
    }

    const uint32_t activeBands = std::min(snapshot.bandCount, DspSnapshot::kMaxBands);
    const double targetPreamp = std::isfinite(snapshot.preampLinear)
        ? std::clamp(snapshot.preampLinear, 0.0, 8.0)
        : 1.0;
    const double targetEqWet = snapshot.eqBypassed ? 0.0 : 1.0;

    for (size_t i = 0; i < numFrames; ++i) {
        const double rawL = static_cast<double>(interleavedStereo[2 * i]);
        const double rawR = static_cast<double>(interleavedStereo[2 * i + 1]);
        const double safeL = std::isfinite(rawL) ? rawL : 0.0;
        const double safeR = std::isfinite(rawR) ? rawR : 0.0;

        preampCur_ += smoothAlpha_ * (targetPreamp - preampCur_);
        const double inL = safeL * preampCur_;
        const double inR = safeR * preampCur_;

        double wetL = inL;
        double wetR = inR;
        for (uint32_t b = 0; b < activeBands; ++b) {
            eqBands_[b].processFrame(wetL, wetR, snapshot.bands[b]);
        }

        eqWetCur_ += smoothAlpha_ * (targetEqWet - eqWetCur_);
        double sigL = inL + eqWetCur_ * (wetL - inL);
        double sigR = inR + eqWetCur_ * (wetR - inR);

        sigL = std::isfinite(sigL) ? sigL : 0.0;
        sigR = std::isfinite(sigR) ? sigR : 0.0;

        // Read sample exiting lookahead delay (frame n - D) and write incoming sample (frame n)
        const double delayedL = lookaheadL_[delayWriteIdx_];
        const double delayedR = lookaheadR_[delayWriteIdx_];
        lookaheadL_[delayWriteIdx_] = sigL;
        lookaheadR_[delayWriteIdx_] = sigR;
        delayWriteIdx_ = (delayWriteIdx_ + 1) % delayFrames_;

        // Stage 1: O(1) amortized monotonic deque tracking max peak in [n - D, n]
        const double peak = std::max(std::abs(sigL), std::abs(sigR));
        while (dequeHead_ != dequeTail_ &&
               maxDeque_[dequeHead_].index + delayFrames_ < sampleIndex_) {
            dequeHead_ = (dequeHead_ + 1) % kDequeCapacity;
        }
        while (dequeHead_ != dequeTail_) {
            const size_t backIdx = (dequeTail_ + kDequeCapacity - 1) % kDequeCapacity;
            if (maxDeque_[backIdx].peak <= peak) {
                dequeTail_ = backIdx;
            } else {
                break;
            }
        }
        maxDeque_[dequeTail_] = PeakEntry{sampleIndex_, peak};
        dequeTail_ = (dequeTail_ + 1) % kDequeCapacity;
        ++sampleIndex_;

        const double windowMax = maxDeque_[dequeHead_].peak;
        const double reqGain = (windowMax > kLimiterCeiling) ? (kLimiterCeiling / windowMax) : 1.0;
        if (reqGain < heldGain_) {
            heldGain_ = reqGain;
        } else {
            heldGain_ += releaseCoeff_ * (reqGain - heldGain_);
        }

        // Stage 2: D-sample boxcar FIR smoother over heldGain_
        const double retiringGain = gainRing_[gainWriteIdx_];
        gainRing_[gainWriteIdx_] = heldGain_;
        gainSum_ += heldGain_ - retiringGain;
        gainWriteIdx_ = (gainWriteIdx_ + 1) % delayFrames_;

        ++reSumCounter_;
        if (reSumCounter_ >= delayFrames_) {
            double exactSum = 0.0;
            for (size_t d = 0; d < delayFrames_; ++d) {
                exactSum += gainRing_[d];
            }
            gainSum_ = exactSum;
            reSumCounter_ = 0;
        }

        const double smoothGain = std::clamp(gainSum_ / static_cast<double>(delayFrames_), 0.0, 1.0);
        const double outL = delayedL * smoothGain;
        const double outR = delayedR * smoothGain;

        interleavedStereo[2 * i] = static_cast<float>(
            std::isfinite(outL) ? std::clamp(outL, -kLimiterCeiling, kLimiterCeiling) : 0.0);
        interleavedStereo[2 * i + 1] = static_cast<float>(
            std::isfinite(outR) ? std::clamp(outR, -kLimiterCeiling, kLimiterCeiling) : 0.0);
    }
}

} // namespace apexamp::dsp
