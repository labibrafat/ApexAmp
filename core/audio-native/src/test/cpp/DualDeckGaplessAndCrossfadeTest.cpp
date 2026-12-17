#include "decoder/ArtworkExtractor.h"
#include "decoder/DrLibsDecoders.h"
#include "decoder/WaveformExtractor.h"
#include "engine/AudioEngine.h"

#include <atomic>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <fcntl.h>
#include <fstream>
#include <functional>
#include <gtest/gtest.h>
#include <string>
#include <thread>
#include <unistd.h>
#include <vector>

namespace {

constexpr double kPi = 3.14159265358979323846;

std::string writeFloat32StereoWav(
    const std::string& path,
    uint32_t sampleRate,
    uint32_t frames,
    const std::function<float(uint32_t frameIdx)>& gen) {
    std::ofstream out(path, std::ios::binary);
    const uint16_t channels = 2;
    const uint16_t bitsPerSample = 32;
    const uint32_t dataBytes = frames * channels * sizeof(float);
    const uint32_t riffSize = 36 + dataBytes;
    const uint32_t byteRate = sampleRate * channels * sizeof(float);
    const uint16_t blockAlign = channels * sizeof(float);

    out.write("RIFF", 4);
    out.write(reinterpret_cast<const char*>(&riffSize), 4);
    out.write("WAVE", 4);
    out.write("fmt ", 4);
    const uint32_t fmtSize = 16;
    const uint16_t audioFmt = 3; // IEEE float32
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
        const float s = gen(i);
        out.write(reinterpret_cast<const char*>(&s), sizeof(float));
        out.write(reinterpret_cast<const char*>(&s), sizeof(float));
    }
    return path;
}

TEST(DualDeckGaplessAndCrossfadeTest, GaplessSineChainingZeroDroppedFrames) {
    constexpr uint32_t kRate = 48000;
    constexpr uint32_t kFramesA = 4800;
    constexpr uint32_t kFramesB = 4800;
    constexpr double kFreq = 440.0;
    constexpr float kAmp = 0.25f;

    const std::string pathA = writeFloat32StereoWav("/tmp/apexamp_gapless_a.wav", kRate, kFramesA, [&](uint32_t i) {
        return static_cast<float>(kAmp * std::sin(2.0 * kPi * kFreq * static_cast<double>(i) / kRate));
    });
    const std::string pathB = writeFloat32StereoWav("/tmp/apexamp_gapless_b.wav", kRate, kFramesB, [&](uint32_t i) {
        return static_cast<float>(kAmp * std::sin(2.0 * kPi * kFreq * static_cast<double>(kFramesA + i) / kRate));
    });

    const int fdA = ::open(pathA.c_str(), O_RDONLY);
    const int fdB = ::open(pathB.c_str(), O_RDONLY);
    ASSERT_GE(fdA, 0);
    ASSERT_GE(fdB, 0);

    apexamp::engine::AudioEngine engine;
    engine.setCrossfadeMs(0);
    const auto metaA = engine.openFd(apexamp::decoder::ScopedFd(fdA), 0, 0, 101);
    ASSERT_TRUE(metaA.valid);
    const auto metaB = engine.preloadNextFd(apexamp::decoder::ScopedFd(fdB), 0, 0, 202);
    ASSERT_TRUE(metaB.valid);

    // Wait briefly so decode thread chains A -> B into SpscRingBuffer (capacity 16384 > 9600 frames)
    for (int w = 0; w < 50 && engine.pollTelemetry().nextDeckPreloaded; ++w) {
        std::this_thread::sleep_for(std::chrono::milliseconds(5));
    }

    engine.setRtCallbackActive(true);
    constexpr size_t kRenderFrames = 9600;
    std::vector<float> out(kRenderFrames * 2, 0.0f);
    std::vector<float> block(256 * 2, 0.0f);
    size_t written = 0;
    while (written < kRenderFrames) {
        const size_t n = std::min<size_t>(256, kRenderFrames - written);
        engine.renderAudio(block.data(), n);
        std::copy(block.begin(), block.begin() + n * 2, out.begin() + written * 2);
        written += n;
    }

    // Account for DspPipeline 1.5 ms (72-frame) lookahead delay; compare around track boundary (4800 + 72)
    constexpr size_t kLimiterDelay = 72;
    double maxErr = 0.0;
    for (size_t i = 4000; i < 6000; ++i) {
        const double expected = kAmp * std::sin(2.0 * kPi * kFreq * static_cast<double>(i - kLimiterDelay) / kRate);
        const double actual = out[i * 2];
        maxErr = std::max(maxErr, std::abs(expected - actual));
    }
    EXPECT_LT(maxErr, 1e-6);

    const auto telemetry = engine.pollTelemetry();
    EXPECT_EQ(telemetry.currentTrackToken, 202);
    EXPECT_FALSE(telemetry.nextDeckPreloaded);

    engine.setRtCallbackActive(false);
    engine.stopDecoding();
    std::remove(pathA.c_str());
    std::remove(pathB.c_str());
}

TEST(DualDeckGaplessAndCrossfadeTest, EqualPowerCrossfadeSmoothAndConstantPower) {
    constexpr uint32_t kRate = 48000;
    constexpr uint32_t kFrames = 48000; // 1.0s (> SPSC ring capacity so crossfade region stays un-decoded until preload)

    const std::string pathA = writeFloat32StereoWav("/tmp/apexamp_xfade_a.wav", kRate, kFrames, [](uint32_t) {
        return 0.4f;
    });
    const std::string pathB = writeFloat32StereoWav("/tmp/apexamp_xfade_b.wav", kRate, kFrames, [](uint32_t) {
        return -0.4f;
    });

    const int fdA = ::open(pathA.c_str(), O_RDONLY);
    const int fdB = ::open(pathB.c_str(), O_RDONLY);
    ASSERT_GE(fdA, 0);
    ASSERT_GE(fdB, 0);

    apexamp::engine::AudioEngine engine;
    engine.setCrossfadeMs(200); // 9600 frames crossfade [38400, 48000)
    ASSERT_TRUE(engine.openFd(apexamp::decoder::ScopedFd(fdA), 0, 0, 1).valid);
    ASSERT_TRUE(engine.preloadNextFd(apexamp::decoder::ScopedFd(fdB), 0, 0, 2).valid);

    // Let decode thread prefill SPSC ring buffer before starting simulated RT pull
    std::this_thread::sleep_for(std::chrono::milliseconds(30));

    // Total output duration = (48000 - 9600) + 9600 + (48000 - 9600) = 86400 frames (+ 72 delay)
    engine.setRtCallbackActive(true);
    std::vector<float> out;
    out.reserve(90000 * 2);
    std::vector<float> block(256 * 2, 0.0f);
    for (int iter = 0; iter < 600 && out.size() < 86800 * 2; ++iter) {
        engine.renderAudio(block.data(), 256);
        out.insert(out.end(), block.begin(), block.end());
        std::this_thread::sleep_for(std::chrono::milliseconds(1));
    }

    ASSERT_GE(out.size(), 86500u * 2);
    constexpr size_t kDelay = 72;
    // Before crossfade (around frame 20000) should be pure +0.4f
    EXPECT_NEAR(out[(20000 + kDelay) * 2], 0.4f, 1e-4f);
    // Exact midpoint of crossfade (38400 + 4800 = 43200): cos(pi/4)*0.4 + sin(pi/4)*(-0.4) == ~0
    EXPECT_NEAR(out[(43200 + kDelay) * 2], 0.0f, 5e-3f);
    // After crossfade (around frame 60000) should be pure -0.4f
    EXPECT_NEAR(out[(60000 + kDelay) * 2], -0.4f, 1e-4f);
    // Zero samples should exceed +0.45f (equal power preserves boundedness)
    for (float s : out) {
        ASSERT_TRUE(std::isfinite(s));
        EXPECT_LE(std::abs(s), 0.45f);
    }
    EXPECT_EQ(engine.pollTelemetry().currentTrackToken, 2);

    engine.setRtCallbackActive(false);
    engine.stopDecoding();
    std::remove(pathA.c_str());
    std::remove(pathB.c_str());
}

TEST(DualDeckGaplessAndCrossfadeTest, CueSubTrackFrameWindowExactBoundaries) {
    constexpr uint32_t kRate = 48000;
    constexpr uint32_t kTotal = 10000;
    // First 5000 frames: 0.25f, second 5000 frames: -0.25f
    const std::string path = writeFloat32StereoWav("/tmp/apexamp_cue.wav", kRate, kTotal, [](uint32_t i) {
        return (i < 5000) ? 0.25f : -0.25f;
    });

    const int fd1 = ::open(path.c_str(), O_RDONLY);
    const int fd2 = ::open(path.c_str(), O_RDONLY);
    ASSERT_GE(fd1, 0);
    ASSERT_GE(fd2, 0);

    apexamp::engine::AudioEngine engine;
    const auto m1 = engine.openFd(apexamp::decoder::ScopedFd(fd1), 1000, 5000, 11);
    ASSERT_TRUE(m1.valid);
    EXPECT_EQ(m1.totalFrames, 4000);

    const auto m2 = engine.preloadNextFd(apexamp::decoder::ScopedFd(fd2), 5000, 9000, 22);
    ASSERT_TRUE(m2.valid);
    EXPECT_EQ(m2.totalFrames, 4000);

    for (int w = 0; w < 60 && engine.pollTelemetry().nextDeckPreloaded; ++w) {
        std::this_thread::sleep_for(std::chrono::milliseconds(5));
    }

    engine.setRtCallbackActive(true);
    std::vector<float> out(8200 * 2, 0.0f);
    std::vector<float> block(256 * 2, 0.0f);
    for (size_t off = 0; off < 8200; off += 256) {
        const size_t n = std::min<size_t>(256, 8200 - off);
        engine.renderAudio(block.data(), n);
        std::copy(block.begin(), block.begin() + n * 2, out.begin() + off * 2);
    }

    constexpr size_t kDelay = 72;
    EXPECT_NEAR(out[(3990 + kDelay) * 2], 0.25f, 1e-4f);
    EXPECT_NEAR(out[(4010 + kDelay) * 2], -0.25f, 1e-4f);
    EXPECT_EQ(engine.pollTelemetry().currentTrackToken, 22);

    engine.setRtCallbackActive(false);
    engine.stopDecoding();
    std::remove(path.c_str());
}

TEST(DualDeckGaplessAndCrossfadeTest, WaveformExtractorProducesNormalizedPeaks) {
    constexpr uint32_t kRate = 48000;
    constexpr uint32_t kTotal = 8192;
    const std::string path = writeFloat32StereoWav("/tmp/apexamp_wave.wav", kRate, kTotal, [](uint32_t i) {
        if (i < 4096) {
            return 0.125f; // quiet first half
        }
        return 0.5f; // 4x louder second half
    });

    const int fd = ::open(path.c_str(), O_RDONLY);
    ASSERT_GE(fd, 0);
    const std::vector<uint8_t> peaks = apexamp::decoder::extractWaveformPeaks(
        apexamp::decoder::ScopedFd(fd), 0, 0, 64);

    ASSERT_EQ(peaks.size(), 64u);
    EXPECT_LT(peaks[8], 75);
    EXPECT_GT(peaks[50], 240);

    // Invalid fd must safely return empty
    EXPECT_TRUE(apexamp::decoder::extractWaveformPeaks(apexamp::decoder::ScopedFd(-1), 0, 0, 64).empty());
    EXPECT_TRUE(apexamp::decoder::extractEmbeddedArtwork(apexamp::decoder::ScopedFd(-1)).empty());

    // Non-FLAC WAV file must return empty artwork cleanly without crashing
    const int nonFlacFd = ::open(path.c_str(), O_RDONLY);
    ASSERT_GE(nonFlacFd, 0);
    EXPECT_TRUE(apexamp::decoder::extractEmbeddedArtwork(apexamp::decoder::ScopedFd(nonFlacFd)).empty());

    std::remove(path.c_str());
}

} // namespace
