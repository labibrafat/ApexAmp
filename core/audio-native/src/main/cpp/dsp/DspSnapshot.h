#pragma once

#include <array>
#include <cstdint>
#include <type_traits>

namespace apexamp::dsp {

enum class FilterType : int32_t {
    Peak = 0,
    LowShelf = 1,
    HighShelf = 2,
    LowPass = 3,
    HighPass = 4,
};

struct SvfBandParams {
    bool enabled = false;
    double g = 0.0;
    double k = 1.4142135623730951;
    double m0 = 1.0;
    double m1 = 0.0;
    double m2 = 0.0;
};

struct DspSnapshot {
    static constexpr uint32_t kMaxBands = 10;

    double sampleRateHz = 48000.0;
    double preampLinear = 1.0;
    bool eqBypassed = false;
    uint32_t bandCount = kMaxBands;
    uint64_t resetGeneration = 0;
    std::array<SvfBandParams, kMaxBands> bands{};
};

static_assert(std::is_trivially_copyable_v<SvfBandParams>, "SvfBandParams must be trivially copyable");
static_assert(std::is_trivially_copyable_v<DspSnapshot>, "DspSnapshot must be trivially copyable");

} // namespace apexamp::dsp
