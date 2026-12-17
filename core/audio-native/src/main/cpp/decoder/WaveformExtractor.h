#pragma once

#include "decoder/IDecoder.h"

#include <cstdint>
#include <vector>

namespace apexamp::decoder {

// Extracts quantized [0..255] visual waveform peak bars across [startFrame, endFrame).
// If endFrame <= 0, extracts through totalFrames() of the file. Returns empty on error.
std::vector<uint8_t> extractWaveformPeaks(
    ScopedFd fd,
    int64_t startFrame = 0,
    int64_t endFrame = 0,
    int32_t bucketCount = 256);

} // namespace apexamp::decoder
