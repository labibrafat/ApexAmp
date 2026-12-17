#include "dsp/DspSnapshot.h"
#include "dsp/TripleBuffer.h"

#include <atomic>
#include <gtest/gtest.h>
#include <thread>

namespace {

struct TestPayload {
    uint64_t seq = 1;
    uint64_t mirror = 1;
    double preamp = 1.0;
};

TEST(TripleBufferConcurrencyTest, OneMillionUpdatesZeroTearingOrStaleReversion) {
    apexamp::dsp::TripleBuffer<TestPayload> tb(TestPayload{1, 1, 1.0});
    std::atomic<bool> done{false};
    uint64_t lastSeenSeq = 0;

    std::thread consumer([&]() {
        while (!done.load(std::memory_order_acquire)) {
            const TestPayload& snap = tb.acquireLatest();
            ASSERT_EQ(snap.seq, snap.mirror);
            ASSERT_GE(snap.seq, lastSeenSeq);
            ASSERT_DOUBLE_EQ(snap.preamp, static_cast<double>(snap.seq));
            lastSeenSeq = snap.seq;
        }
        const TestPayload& finalSnap = tb.acquireLatest();
        ASSERT_EQ(finalSnap.seq, finalSnap.mirror);
        ASSERT_GE(finalSnap.seq, lastSeenSeq);
    });

    TestPayload shadow{1, 1, 1.0};
    for (uint64_t i = 2; i <= 1000001; ++i) {
        shadow.seq = i;
        shadow.mirror = i;
        shadow.preamp = static_cast<double>(i);
        tb.publish(shadow);
    }
    done.store(true, std::memory_order_release);
    consumer.join();

    const TestPayload& endSnap = tb.acquireLatest();
    EXPECT_EQ(endSnap.seq, 1000001ULL);
}

} // namespace
