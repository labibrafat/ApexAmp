#include "decoder/WaveformExtractor.h"
#include "decoder/DrLibsDecoders.h"

#include <algorithm>
#include <cmath>
#include <vector>

namespace apexamp::decoder {

std::vector<uint8_t> extractWaveformPeaks(
    ScopedFd fd,
    int64_t startFrame,
    int64_t endFrame,
    int32_t bucketCount) {
    auto dec = openDecoderFromFd(std::move(fd));
    if (!dec) {
        return {};
    }

    const int32_t buckets = std::clamp(bucketCount, 16, 1024);
    const int64_t fileTotal = dec->totalFrames();
    const int64_t clampedStart = std::max<int64_t>(0, startFrame);
    int64_t clampedEnd = (endFrame > 0) ? endFrame : fileTotal;
    if (fileTotal > 0) {
        clampedEnd = std::min(clampedEnd, fileTotal);
    }
    if (clampedEnd <= clampedStart) {
        return {};
    }
    if (clampedStart > 0 && !dec->seekToFrame(clampedStart)) {
        return {};
    }

    const int64_t spanFrames = clampedEnd - clampedStart;
    std::vector<float> peakPerBucket(static_cast<size_t>(buckets), 0.0f);
    std::vector<double> sumSqPerBucket(static_cast<size_t>(buckets), 0.0);
    std::vector<int64_t> countPerBucket(static_cast<size_t>(buckets), 0);

    constexpr size_t kChunkFrames = 4096;
    std::vector<float> pcm(kChunkFrames * 2, 0.0f);

    int64_t processed = 0;
    while (processed < spanFrames) {
        const size_t toRead = static_cast<size_t>(std::min<int64_t>(kChunkFrames, spanFrames - processed));
        const size_t got = dec->readFloat32(pcm.data(), toRead);
        if (got == 0) {
            break;
        }
        for (size_t i = 0; i < got; ++i) {
            const int64_t absIdx = processed + static_cast<int64_t>(i);
            const size_t bucket = std::min<size_t>(
                static_cast<size_t>(buckets - 1),
                static_cast<size_t>((absIdx * buckets) / spanFrames));
            const float l = pcm[2 * i];
            const float r = pcm[2 * i + 1];
            const float monoAbs = std::max(std::abs(l), std::abs(r));
            if (monoAbs > peakPerBucket[bucket]) {
                peakPerBucket[bucket] = monoAbs;
            }
            sumSqPerBucket[bucket] += 0.5 * (static_cast<double>(l) * l + static_cast<double>(r) * r);
            countPerBucket[bucket] += 1;
        }
        processed += static_cast<int64_t>(got);
    }

    if (processed == 0) {
        return {};
    }

    std::vector<float> blended(static_cast<size_t>(buckets), 0.0f);
    float globalMax = 0.0f;
    for (int32_t b = 0; b < buckets; ++b) {
        const size_t idx = static_cast<size_t>(b);
        const double rms = (countPerBucket[idx] > 0)
            ? std::sqrt(sumSqPerBucket[idx] / static_cast<double>(countPerBucket[idx]))
            : 0.0;
        const float val = 0.70f * peakPerBucket[idx] + 0.30f * static_cast<float>(rms);
        blended[idx] = val;
        if (val > globalMax) {
            globalMax = val;
        }
    }

    std::vector<uint8_t> out(static_cast<size_t>(buckets), 0);
    if (globalMax <= 1e-4f) {
        return out;
    }

    for (size_t b = 0; b < out.size(); ++b) {
        const float norm = std::clamp(blended[b] / globalMax, 0.0f, 1.0f);
        out[b] = static_cast<uint8_t>(std::lround(norm * 255.0f));
    }
    return out;
}

} // namespace apexamp::decoder
