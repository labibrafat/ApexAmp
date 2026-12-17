#pragma once

#include <array>
#include <atomic>
#include <cstdint>
#include <type_traits>

namespace apexamp::dsp {

template <typename T>
class TripleBuffer {
    static_assert(std::is_trivially_copyable_v<T>, "Snapshot must be trivially copyable");
    static_assert(std::atomic<uint8_t>::is_always_lock_free, "uint8_t atomic must be lock-free");

public:
    explicit TripleBuffer(const T& initialValue = T{}) noexcept {
        for (auto& slot : slots_) {
            slot.value = initialValue;
        }
        sharedState_.store(pack(1, false), std::memory_order_relaxed);
    }

    // Called ONLY by single Control/JNI thread (caller holds control mutex).
    void publish(const T& snapshot) noexcept {
        slots_[writeIdx_].value = snapshot;
        const uint8_t prev = sharedState_.exchange(pack(writeIdx_, true), std::memory_order_acq_rel);
        writeIdx_ = unpackIdx(prev);
    }

    // Called ONLY by single Real-Time Audio thread (wait-free, zero allocations).
    const T& acquireLatest() noexcept {
        const uint8_t cur = sharedState_.load(std::memory_order_relaxed);
        if (isDirty(cur)) {
            const uint8_t prev = sharedState_.exchange(pack(readIdx_, false), std::memory_order_acq_rel);
            readIdx_ = unpackIdx(prev);
        }
        return slots_[readIdx_].value;
    }

private:
    struct alignas(64) AlignedSlot {
        T value{};
    };

    static constexpr uint8_t kDirtyMask = 0x80;
    static constexpr uint8_t kIdxMask = 0x03;

    static constexpr uint8_t pack(uint8_t idx, bool dirty) noexcept {
        return static_cast<uint8_t>((idx & kIdxMask) | (dirty ? kDirtyMask : 0));
    }
    static constexpr uint8_t unpackIdx(uint8_t state) noexcept { return state & kIdxMask; }
    static constexpr bool isDirty(uint8_t state) noexcept { return (state & kDirtyMask) != 0; }

    std::array<AlignedSlot, 3> slots_{};
    alignas(64) std::atomic<uint8_t> sharedState_{1};
    alignas(64) uint8_t writeIdx_ = 0;
    alignas(64) uint8_t readIdx_ = 2;
};

} // namespace apexamp::dsp
