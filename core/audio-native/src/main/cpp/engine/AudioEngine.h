#pragma once

#include "decoder/DrLibsDecoders.h"
#include "dsp/DspPipeline.h"
#include "dsp/DspSnapshot.h"
#include "dsp/TripleBuffer.h"
#include "engine/SpscRingBuffer.h"

#include <array>
#include <atomic>
#include <condition_variable>
#include <cstddef>
#include <cstdint>
#include <deque>
#include <memory>
#include <mutex>
#include <string>
#include <thread>

namespace apexamp::engine {

struct TrackMetadata {
    bool valid = false;
    uint32_t sampleRateHz = 0;
    uint32_t channels = 0;
    uint32_t nativeBitDepth = 0;
    int64_t totalFrames = 0;
    bool isLossless = false;
    std::string codecName;
};

struct EngineTelemetry {
    int64_t positionMs = 0;
    int64_t durationMs = 0;
    bool reachedEof = false;
    uint32_t sourceSampleRateHz = 0;
    uint32_t sourceChannels = 0;
    uint32_t sourceBitDepth = 0;
    uint32_t outputSampleRateHz = 0;
    int32_t actualSharingMode = 0; // 0=Unknown, 1=Exclusive, 2=Shared
    int32_t xrunCount = 0;
    int64_t currentTrackToken = 0;
    bool nextDeckPreloaded = false;
    int32_t crossfadeMs = 0;
};

class AudioEngine {
public:
    AudioEngine();
    ~AudioEngine();

    AudioEngine(const AudioEngine&) = delete;
    AudioEngine& operator=(const AudioEngine&) = delete;

    // Control-thread APIs
    TrackMetadata openFd(
        decoder::ScopedFd fd,
        int64_t startFrame = 0,
        int64_t endFrame = 0,
        int64_t trackToken = 0);

    TrackMetadata preloadNextFd(
        decoder::ScopedFd fd,
        int64_t startFrame = 0,
        int64_t endFrame = 0,
        int64_t trackToken = 0);

    void clearNextTrack();
    void setCrossfadeMs(int32_t crossfadeMs) noexcept;
    void seekToFrame(int64_t frameIndex);
    void stopDecoding();

    void updateDsp(
        double preampDb,
        bool eqBypassed,
        const int32_t* bandTypes,
        const float* freqsHz,
        const float* qs,
        const float* gainsDb,
        const bool* enabled,
        uint32_t count);

    void setOutputSampleRate(double outputSampleRateHz);
    void setDuckGain(float targetDuckGain) noexcept;
    void setRtCallbackActive(bool active) noexcept;

    // Real-time audio callback (wait-free, lock-free, zero allocations)
    void renderAudio(float* outStereo, size_t numFrames) noexcept;

    // Telemetry updates from output sink & polling from Kotlin
    void updateSinkTelemetry(uint32_t outputSampleRateHz, int32_t sharingMode, int32_t xruns) noexcept;
    EngineTelemetry pollTelemetry() const noexcept;

private:
    struct DeckState {
        std::unique_ptr<decoder::IDecoder> decoder;
        int64_t startFrame = 0;
        int64_t endFrame = 0; // exclusive; <= 0 means full decoder->totalFrames()
        int64_t decodedRelFrames = 0;
        int64_t trackToken = 0;
        TrackMetadata meta{};

        int64_t effectiveTotalFrames() const noexcept {
            if (!decoder) {
                return 0;
            }
            const int64_t fileTotal = decoder->totalFrames();
            const int64_t effectiveEnd = (endFrame > 0)
                ? ((fileTotal > 0) ? std::min(endFrame, fileTotal) : endFrame)
                : fileTotal;
            return (effectiveEnd > startFrame) ? (effectiveEnd - startFrame) : 0;
        }

        int64_t remainingFrames() const noexcept {
            const int64_t total = effectiveTotalFrames();
            if (total <= 0) {
                return 0;
            }
            return std::max<int64_t>(0, total - decodedRelFrames);
        }

        size_t readBounded(float* outStereo, size_t maxFrames) {
            if (!decoder || maxFrames == 0) {
                return 0;
            }
            size_t toRead = maxFrames;
            if (endFrame > 0) {
                const int64_t rem = remainingFrames();
                if (rem <= 0) {
                    return 0;
                }
                toRead = std::min<size_t>(toRead, static_cast<size_t>(rem));
            }
            const size_t got = decoder->readFloat32(outStereo, toRead);
            decodedRelFrames += static_cast<int64_t>(got);
            return got;
        }

        bool seekRelative(int64_t relFrame) {
            if (!decoder) {
                return false;
            }
            const int64_t total = effectiveTotalFrames();
            const int64_t clampedRel = (total > 0)
                ? std::clamp<int64_t>(relFrame, 0, total)
                : std::max<int64_t>(0, relFrame);
            if (!decoder->seekToFrame(startFrame + clampedRel)) {
                return false;
            }
            decodedRelFrames = clampedRel;
            return true;
        }

        void clear() noexcept {
            decoder.reset();
            startFrame = 0;
            endFrame = 0;
            decodedRelFrames = 0;
            trackToken = 0;
            meta = TrackMetadata{};
        }
    };

    struct StreamMarker {
        uint64_t ringPos = 0;
        int64_t trackToken = 0;
        int64_t trackStartRelFrame = 0;
        int64_t totalFrames = 0;
        uint32_t sampleRateHz = 0;
        uint32_t channels = 0;
        uint32_t bitDepth = 0;
    };

    class MarkerQueue {
    public:
        static constexpr size_t kCap = 32;
        static constexpr size_t kMask = kCap - 1;

        bool push(const StreamMarker& m) noexcept {
            const uint64_t h = head_.load(std::memory_order_acquire);
            const uint64_t t = tail_.load(std::memory_order_relaxed);
            if ((t - h) >= kCap) {
                return false;
            }
            items_[t & kMask] = m;
            tail_.store(t + 1, std::memory_order_release);
            return true;
        }

        bool peek(StreamMarker& out) const noexcept {
            const uint64_t t = tail_.load(std::memory_order_acquire);
            const uint64_t h = head_.load(std::memory_order_relaxed);
            if (h >= t) {
                return false;
            }
            out = items_[h & kMask];
            return true;
        }

        void consumeOne() noexcept {
            const uint64_t h = head_.load(std::memory_order_relaxed);
            head_.store(h + 1, std::memory_order_release);
        }

        void consumerDiscardAll() noexcept {
            const uint64_t t = tail_.load(std::memory_order_acquire);
            head_.store(t, std::memory_order_release);
        }

        void resetWhenStopped() noexcept {
            head_.store(0, std::memory_order_relaxed);
            tail_.store(0, std::memory_order_relaxed);
        }

    private:
        alignas(64) std::atomic<uint64_t> tail_{0};
        alignas(64) std::atomic<uint64_t> head_{0};
        std::array<StreamMarker, kCap> items_{};
    };

    enum class CommandType { Seek, Close };
    struct DecodeCommand {
        CommandType type = CommandType::Close;
        int64_t frame = 0;
    };

    static TrackMetadata buildDeckFromFd(
        decoder::ScopedFd fd,
        int64_t startFrame,
        int64_t endFrame,
        int64_t trackToken,
        DeckState& outDeck);

    void decodeLoop();
    void flushRingSafe(int64_t displayRelFrame, const DeckState* activeSnapshot);
    void applyStoppedTelemetry(int64_t displayRelFrame, const DeckState* activeSnapshot) noexcept;
    void publishShadowLocked();
    void pushMarkerForDeck(uint64_t ringPos, const DeckState& deck, int64_t relFrame) noexcept;

    mutable std::mutex controlMutex_;
    dsp::DspSnapshot controlShadow_{};
    dsp::TripleBuffer<dsp::DspSnapshot> dspTripleBuffer_{};

    struct BandSetting {
        dsp::FilterType type = dsp::FilterType::Peak;
        double freqHz = 1000.0;
        double q = 0.707;
        double gainDb = 0.0;
        bool enabled = false;
    };
    std::array<BandSetting, dsp::DspSnapshot::kMaxBands> bandSettings_{};
    double preampDb_ = 0.0;
    bool eqBypassed_ = false;
    double dspSampleRateHz_ = 48000.0;

    // Decoder & ring buffer ownership
    std::mutex decoderSwapMutex_;
    DeckState activeDeck_{};
    DeckState nextDeck_{};
    bool crossfading_ = false;
    int64_t xfadeTotalFrames_ = 0;
    int64_t xfadeDoneFrames_ = 0;

    std::mutex cmdMutex_;
    std::condition_variable cmdCv_;
    std::deque<DecodeCommand> cmdQueue_;
    bool quitDecodeThread_ = false;
    std::thread decodeThread_;

    SpscRingBuffer ring_;
    MarkerQueue markerQueue_;
    dsp::DspPipeline pipeline_;

    // Track metadata atomics
    alignas(64) std::atomic<int64_t> activeTrackToken_{0};
    alignas(64) std::atomic<uint32_t> sourceSampleRateHz_{0};
    alignas(64) std::atomic<uint32_t> sourceChannels_{0};
    alignas(64) std::atomic<uint32_t> sourceBitDepth_{0};
    alignas(64) std::atomic<int64_t> totalFrames_{0};
    alignas(64) std::atomic<bool> nextDeckPreloaded_{false};
    alignas(64) std::atomic<int32_t> crossfadeMs_{0};

    // Position & marker tracking atomics (written by RT callback when active, or under stopped flush)
    alignas(64) std::atomic<uint64_t> trackStartRingPos_{0};
    alignas(64) std::atomic<int64_t> trackStartRelFrame_{0};
    alignas(64) std::atomic<uint64_t> currentRingReadPos_{0};

    // Flush & RT state atomics (separated cache lines)
    alignas(64) std::atomic<bool> rtCallbackActive_{false};
    alignas(64) std::atomic<bool> flushing_{false};
    alignas(64) std::atomic<uint64_t> requestedFlushSeq_{0};
    alignas(64) std::atomic<uint64_t> ackedFlushSeq_{0};
    alignas(64) std::atomic<bool> decoderEof_{false};
    alignas(64) std::atomic<bool> reachedEof_{false};
    alignas(64) std::atomic<float> duckGainTarget_{1.0f};
    alignas(64) std::atomic<uint32_t> outputSampleRateHz_{48000};
    alignas(64) std::atomic<int32_t> actualSharingMode_{0};
    alignas(64) std::atomic<int32_t> xrunCount_{0};

    // RT-only local state
    float duckGainCur_ = 1.0f;
    alignas(64) std::atomic<bool> fadeInPending_{false};
    size_t fadeInSamplesRemaining_ = 0;
};

} // namespace apexamp::engine
