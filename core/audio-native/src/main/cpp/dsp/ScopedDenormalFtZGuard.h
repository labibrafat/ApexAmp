#pragma once

#include <cstdint>

#if defined(__x86_64__) || defined(__SSE3__)
#include <pmmintrin.h>
#include <xmmintrin.h>
#endif

namespace apexamp::dsp {

class ScopedDenormalFtZGuard {
public:
    ScopedDenormalFtZGuard() noexcept {
#if defined(__aarch64__)
        uint64_t fpcr = 0;
        asm volatile("mrs %0, fpcr" : "=r"(fpcr) :: "memory");
        saved_ = fpcr;
        const uint64_t next = fpcr | (1ULL << 24); // FPCR.FZ
        asm volatile("msr fpcr, %0" :: "r"(next) : "memory");
#elif defined(__x86_64__) || defined(__SSE3__)
        saved_ = _mm_getcsr();
        _MM_SET_FLUSH_ZERO_MODE(_MM_FLUSH_ZERO_ON);
        _MM_SET_DENORMALS_ZERO_MODE(_MM_DENORMALS_ZERO_ON);
#endif
    }

    ~ScopedDenormalFtZGuard() noexcept {
#if defined(__aarch64__)
        asm volatile("msr fpcr, %0" :: "r"(saved_) : "memory");
#elif defined(__x86_64__) || defined(__SSE3__)
        _mm_setcsr(saved_);
#endif
    }

    ScopedDenormalFtZGuard(const ScopedDenormalFtZGuard&) = delete;
    ScopedDenormalFtZGuard& operator=(const ScopedDenormalFtZGuard&) = delete;

private:
#if defined(__aarch64__)
    uint64_t saved_ = 0;
#elif defined(__x86_64__) || defined(__SSE3__)
    unsigned int saved_ = 0;
#endif
};

} // namespace apexamp::dsp
