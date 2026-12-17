#pragma once

#include "dsp/DspSnapshot.h"
#include "dsp/SvfBiquadFilter.h"

#include <array>
#include <cstddef>
#include <cstdint>

namespace apexamp::dsp {

class DspPipeline {
public:
    static constexpr double kLimiterCeiling = 0.9660508789898134; // -0.3 dBFS
    static constexpr size_t kMaxLookaheadFrames = 512;
    static constexpr size_t kDequeCapacity = kMaxLookaheadFrames + 2;

    void prepare(double sampleRateHz) noexcept;
    void reset() noexcept;

    // Processes interleaved stereo float32 frames in-place using float64 filter/limiter math.
    // Strictly zero allocations and zero locks.
    void process(float* interleavedStereo, size_t numFrames, const DspSnapshot& snapshot) noexcept;

private:
    struct PeakEntry {
        uint64_t index = 0;
        double peak = 0.0;
    };

    double sampleRateHz_ = 48000.0;
    uint64_t lastResetGen_ = 0;
    bool prepared_ = false;

    double smoothAlpha_ = 0.004158;
    double preampCur_ = 1.0;
    double eqWetCur_ = 1.0;

    std::array<SvfBiquadFilter, DspSnapshot::kMaxBands> eqBands_{};

    // 2-stage O(1) sample-peak lookahead limiter (monotonic deque max-hold + boxcar FIR smoother)
    size_t delayFrames_ = 72;
    size_t delayWriteIdx_ = 0;
    std::array<double, kMaxLookaheadFrames> lookaheadL_{};
    std::array<double, kMaxLookaheadFrames> lookaheadR_{};

    std::array<PeakEntry, kDequeCapacity> maxDeque_{};
    size_t dequeHead_ = 0;
    size_t dequeTail_ = 0;
    uint64_t sampleIndex_ = 0;

    double heldGain_ = 1.0;
    double releaseCoeff_ = 0.0;

    std::array<double, kMaxLookaheadFrames> gainRing_{};
    size_t gainWriteIdx_ = 0;
    double gainSum_ = 72.0;
    size_t reSumCounter_ = 0;
};

} // namespace apexamp::dsp
