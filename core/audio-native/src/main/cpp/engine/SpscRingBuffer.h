#pragma once

#include <algorithm>
#include <array>
#include <atomic>
#include <cstddef>
#include <cstdint>
#include <cstring>

namespace apexamp::engine {

// Lock-free single-producer single-consumer ring buffer for stereo interleaved float32 frames.
class SpscRingBuffer {
public:
    static constexpr size_t kCapacityFrames = 16384; // power of two
    static constexpr size_t kMask = kCapacityFrames - 1;
    static_assert((kCapacityFrames & kMask) == 0, "Capacity must be power of two");

    size_t availableRead() const noexcept {
        const uint64_t w = writeCursor_.load(std::memory_order_acquire);
        const uint64_t r = readCursor_.load(std::memory_order_relaxed);
        return static_cast<size_t>(w - r);
    }

    size_t availableWrite() const noexcept {
        const uint64_t r = readCursor_.load(std::memory_order_acquire);
        const uint64_t w = writeCursor_.load(std::memory_order_relaxed);
        return kCapacityFrames - static_cast<size_t>(w - r);
    }

    uint64_t writePos() const noexcept {
        return writeCursor_.load(std::memory_order_acquire);
    }

    uint64_t readPos() const noexcept {
        return readCursor_.load(std::memory_order_acquire);
    }

    // Producer-only (decode thread)
    size_t write(const float* stereoFrames, size_t frameCount) noexcept {
        const uint64_t r = readCursor_.load(std::memory_order_acquire);
        const uint64_t w = writeCursor_.load(std::memory_order_relaxed);
        const size_t freeFrames = kCapacityFrames - static_cast<size_t>(w - r);
        const size_t toWrite = std::min(frameCount, freeFrames);
        if (toWrite == 0) {
            return 0;
        }
        const size_t start = static_cast<size_t>(w & kMask);
        const size_t firstPart = std::min(toWrite, kCapacityFrames - start);
        std::memcpy(&buffer_[start * 2], stereoFrames, firstPart * 2 * sizeof(float));
        const size_t secondPart = toWrite - firstPart;
        if (secondPart > 0) {
            std::memcpy(buffer_.data(), stereoFrames + firstPart * 2, secondPart * 2 * sizeof(float));
        }
        writeCursor_.store(w + toWrite, std::memory_order_release);
        return toWrite;
    }

    // Consumer-only (RT audio thread)
    size_t read(float* outStereoFrames, size_t frameCount) noexcept {
        const uint64_t w = writeCursor_.load(std::memory_order_acquire);
        const uint64_t r = readCursor_.load(std::memory_order_relaxed);
        const size_t avail = static_cast<size_t>(w - r);
        const size_t toRead = std::min(frameCount, avail);
        if (toRead == 0) {
            return 0;
        }
        const size_t start = static_cast<size_t>(r & kMask);
        const size_t firstPart = std::min(toRead, kCapacityFrames - start);
        std::memcpy(outStereoFrames, &buffer_[start * 2], firstPart * 2 * sizeof(float));
        const size_t secondPart = toRead - firstPart;
        if (secondPart > 0) {
            std::memcpy(outStereoFrames + firstPart * 2, buffer_.data(), secondPart * 2 * sizeof(float));
        }
        readCursor_.store(r + toRead, std::memory_order_release);
        return toRead;
    }

    // Consumer-only flush during active RT stream epoch sync.
    void consumerDiscardAll() noexcept {
        const uint64_t w = writeCursor_.load(std::memory_order_acquire);
        readCursor_.store(w, std::memory_order_release);
    }

    // Only valid while RT audio callback is completely stopped (happens-before established).
    void resetWhenStopped() noexcept {
        readCursor_.store(0, std::memory_order_relaxed);
        writeCursor_.store(0, std::memory_order_relaxed);
    }

private:
    alignas(64) std::atomic<uint64_t> writeCursor_{0};
    alignas(64) std::atomic<uint64_t> readCursor_{0};
    alignas(64) std::array<float, kCapacityFrames * 2> buffer_{};
};

} // namespace apexamp::engine
