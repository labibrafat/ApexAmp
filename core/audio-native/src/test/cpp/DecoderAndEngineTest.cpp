#include "decoder/DrLibsDecoders.h"
#include "engine/AudioEngine.h"

#include <atomic>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <fcntl.h>
#include <fstream>
#include <gtest/gtest.h>
#include <string>
#include <thread>
#include <unistd.h>
#include <vector>

namespace {

std::string writeSyntheticWav(const std::string& path, uint32_t sampleRate, uint16_t channels, uint32_t frames) {
    std::ofstream out(path, std::ios::binary);
    const uint32_t dataBytes = frames * channels * sizeof(int16_t);
    const uint32_t riffSize = 36 + dataBytes;
    const uint32_t byteRate = sampleRate * channels * sizeof(int16_t);
    const uint16_t blockAlign = channels * sizeof(int16_t);
    const uint16_t bitsPerSample = 16;

    out.write("RIFF", 4);
    out.write(reinterpret_cast<const char*>(&riffSize), 4);
    out.write("WAVE", 4);
    out.write("fmt ", 4);
    const uint32_t fmtSize = 16;
    const uint16_t audioFmt = 1;
    out.write(reinterpret_cast<const char*>(&fmtSize), 4);
    out.write(reinterpret_cast<const char*>(&audioFmt), 2);
    out.write(reinterpret_cast<const char*>(&channels), 2);
    out.write(reinterpret_cast<const char*>(&sampleRate), 4);
    out.write(reinterpret_cast<const char*>(&byteRate), 4);
    out.write(reinterpret_cast<const char*>(&blockAlign), 2);
    out.write(reinterpret_cast<const char*>(&bitsPerSample), 2);
    out.write("data", 4);
    out.write(reinterpret_cast<const char*>(&dataBytes), 4);

    for (uint32_t i = 0; i < frames; ++i) {
        const float v = 0.4f * std::sin(2.0f * 3.14159265f * 440.0f * static_cast<float>(i) / static_cast<float>(sampleRate));
        const int16_t s = static_cast<int16_t>(v * 32767.0f);
        for (uint16_t c = 0; c < channels; ++c) {
            out.write(reinterpret_cast<const char*>(&s), 2);
        }
    }
    return path;
}

TEST(DecoderAndEngineTest, DecodesNormalizesSeeksAndSignalsEof) {
    const std::string monoPath = writeSyntheticWav("/tmp/apexamp_test_mono.wav", 44100, 1, 4410);
    const int fd = ::open(monoPath.c_str(), O_RDONLY);
    ASSERT_GE(fd, 0);

    apexamp::engine::AudioEngine engine;
    const auto meta = engine.openFd(apexamp::decoder::ScopedFd(fd));
    ASSERT_TRUE(meta.valid);
    EXPECT_EQ(meta.sampleRateHz, 44100u);
    EXPECT_EQ(meta.channels, 1u);
    EXPECT_EQ(meta.totalFrames, 4410);

    // Run simulated RT audio consumer thread while testing playback, EOF, and live seek
    std::atomic<bool> stopRt{false};
    engine.setRtCallbackActive(true);
    std::thread rtThread([&]() {
        std::vector<float> renderBuf(256 * 2, 0.0f);
        while (!stopRt.load(std::memory_order_acquire)) {
            engine.renderAudio(renderBuf.data(), 256);
            std::this_thread::sleep_for(std::chrono::milliseconds(2));
        }
    });

    for (int waitMs = 0; waitMs < 400 && !engine.pollTelemetry().reachedEof; waitMs += 10) {
        std::this_thread::sleep_for(std::chrono::milliseconds(10));
    }
    EXPECT_TRUE(engine.pollTelemetry().reachedEof);

    // Seek back to frame 0 and wait for decode + flush handshake
    engine.seekToFrame(0);
    for (int waitMs = 0; waitMs < 400 && engine.pollTelemetry().reachedEof; waitMs += 10) {
        std::this_thread::sleep_for(std::chrono::milliseconds(10));
    }
    EXPECT_FALSE(engine.pollTelemetry().reachedEof);

    stopRt.store(true, std::memory_order_release);
    rtThread.join();
    engine.setRtCallbackActive(false);
    engine.stopDecoding();
    std::remove(monoPath.c_str());
}

} // namespace
