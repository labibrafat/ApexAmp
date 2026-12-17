#include "dsp/DspPipeline.h"
#include "dsp/DspSnapshot.h"
#include "dsp/SvfBiquadFilter.h"
#include "dsp/TripleBuffer.h"
#include "engine/SpscRingBuffer.h"

#include <atomic>
#include <cassert>
#include <cstdlib>
#include <iostream>
#include <new>
#include <vector>

namespace {
thread_local bool g_forbidAlloc = false;
std::atomic<int> g_violations{0};
} // namespace

void* operator new(std::size_t size) {
    if (g_forbidAlloc) {
        g_violations.fetch_add(1, std::memory_order_relaxed);
    }
    if (void* p = std::malloc(size == 0 ? 1 : size)) {
        return p;
    }
    throw std::bad_alloc();
}

void* operator new[](std::size_t size) {
    return ::operator new(size);
}

void operator delete(void* p) noexcept {
    std::free(p);
}

void operator delete[](void* p) noexcept {
    std::free(p);
}

void operator delete(void* p, std::size_t) noexcept {
    std::free(p);
}

void operator delete[](void* p, std::size_t) noexcept {
    std::free(p);
}

int main() {
    using namespace apexamp::dsp;
    using namespace apexamp::engine;

    TripleBuffer<DspSnapshot> tb;
    DspSnapshot snap;
    snap.sampleRateHz = 48000.0;
    snap.preampLinear = 1.2;
    snap.bands[0] = computeSvfBandParams(FilterType::Peak, 1000.0, 1.4, 3.0, 48000.0, true);
    tb.publish(snap);

    DspPipeline pipeline;
    pipeline.prepare(48000.0);

    SpscRingBuffer ring;
    std::vector<float> seed(512 * 2, 0.1f);
    ring.write(seed.data(), 512);

    std::vector<float> out(256 * 2, 0.0f);

    g_forbidAlloc = true;
    const DspSnapshot& latest = tb.acquireLatest();
    const size_t readFrames = ring.read(out.data(), 256);
    pipeline.process(out.data(), readFrames, latest);
    g_forbidAlloc = false;

    const int v = g_violations.load(std::memory_order_relaxed);
    if (v != 0 || readFrames != 256) {
        std::cerr << "RT zero-alloc check failed: violations=" << v << " readFrames=" << readFrames << "\n";
        return 1;
    }
    std::cout << "RT zero-alloc check PASSED (0 heap allocations)\n";
    return 0;
}
