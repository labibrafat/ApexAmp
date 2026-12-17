#include "engine/AudioEngine.h"

#include "dsp/ScopedDenormalFtZGuard.h"
#include "dsp/SvfBiquadFilter.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstring>
#include <vector>

namespace apexamp::engine {

namespace {
constexpr double kPi = 3.14159265358979323846;
} // namespace

AudioEngine::AudioEngine() {
    publishShadowLocked();
    decodeThread_ = std::thread(&AudioEngine::decodeLoop, this);
}

AudioEngine::~AudioEngine() {
    {
        std::lock_guard<std::mutex> lock(cmdMutex_);
        quitDecodeThread_ = true;
    }
    cmdCv_.notify_all();
    if (decodeThread_.joinable()) {
        decodeThread_.join();
    }
}

TrackMetadata AudioEngine::buildDeckFromFd(
    decoder::ScopedFd fd,
    int64_t startFrame,
    int64_t endFrame,
    int64_t trackToken,
    DeckState& outDeck) {
    outDeck.clear();
    auto dec = decoder::openDecoderFromFd(std::move(fd));
    if (!dec) {
        return {};
    }
    const int64_t fileTotal = dec->totalFrames();
    const int64_t clampedStart = std::max<int64_t>(0, startFrame);
    int64_t clampedEnd = (endFrame > 0) ? endFrame : 0;
    if (clampedEnd > 0 && fileTotal > 0) {
        clampedEnd = std::min(clampedEnd, fileTotal);
    }
    if (clampedEnd > 0 && clampedEnd <= clampedStart) {
        return {};
    }
    if (clampedStart > 0 && !dec->seekToFrame(clampedStart)) {
        return {};
    }

    outDeck.decoder = std::move(dec);
    outDeck.startFrame = clampedStart;
    outDeck.endFrame = clampedEnd;
    outDeck.decodedRelFrames = 0;
    outDeck.trackToken = trackToken;

    TrackMetadata meta;
    meta.valid = true;
    meta.sampleRateHz = outDeck.decoder->sampleRate();
    meta.channels = outDeck.decoder->channels();
    meta.nativeBitDepth = outDeck.decoder->nativeBitDepth();
    meta.totalFrames = outDeck.effectiveTotalFrames();
    meta.isLossless = outDeck.decoder->isLossless();
    meta.codecName = outDeck.decoder->codecName();
    outDeck.meta = meta;
    return meta;
}

void AudioEngine::applyStoppedTelemetry(int64_t displayRelFrame, const DeckState* activeSnapshot) noexcept {
    if (activeSnapshot && activeSnapshot->meta.valid) {
        activeTrackToken_.store(activeSnapshot->trackToken, std::memory_order_release);
        sourceSampleRateHz_.store(activeSnapshot->meta.sampleRateHz, std::memory_order_release);
        sourceChannels_.store(activeSnapshot->meta.channels, std::memory_order_release);
        sourceBitDepth_.store(activeSnapshot->meta.nativeBitDepth, std::memory_order_release);
        totalFrames_.store(activeSnapshot->meta.totalFrames, std::memory_order_release);
    } else {
        activeTrackToken_.store(0, std::memory_order_release);
        sourceSampleRateHz_.store(0, std::memory_order_release);
        sourceChannels_.store(0, std::memory_order_release);
        sourceBitDepth_.store(0, std::memory_order_release);
        totalFrames_.store(0, std::memory_order_release);
    }
    trackStartRingPos_.store(0, std::memory_order_release);
    trackStartRelFrame_.store(displayRelFrame, std::memory_order_release);
    currentRingReadPos_.store(0, std::memory_order_release);
}

void AudioEngine::pushMarkerForDeck(uint64_t ringPos, const DeckState& deck, int64_t relFrame) noexcept {
    StreamMarker m{};
    m.ringPos = ringPos;
    m.trackToken = deck.trackToken;
    m.trackStartRelFrame = relFrame;
    m.totalFrames = deck.meta.totalFrames;
    m.sampleRateHz = deck.meta.sampleRateHz;
    m.channels = deck.meta.channels;
    m.bitDepth = deck.meta.nativeBitDepth;
    markerQueue_.push(m);
}

TrackMetadata AudioEngine::openFd(
    decoder::ScopedFd fd,
    int64_t startFrame,
    int64_t endFrame,
    int64_t trackToken) {
    DeckState newDeck;
    const TrackMetadata meta = buildDeckFromFd(std::move(fd), startFrame, endFrame, trackToken, newDeck);
    if (!meta.valid) {
        return {};
    }

    {
        std::lock_guard<std::mutex> swapLock(decoderSwapMutex_);
        nextDeck_.clear();
        nextDeckPreloaded_.store(false, std::memory_order_release);
        crossfading_ = false;
        xfadeTotalFrames_ = 0;
        xfadeDoneFrames_ = 0;
        decoderEof_.store(false, std::memory_order_release);
        reachedEof_.store(false, std::memory_order_release);

        flushRingSafe(0, &newDeck);
        activeDeck_ = std::move(newDeck);
        if (rtCallbackActive_.load(std::memory_order_acquire)) {
            pushMarkerForDeck(ring_.writePos(), activeDeck_, 0);
        }
    }

    {
        std::lock_guard<std::mutex> lock(controlMutex_);
        dspSampleRateHz_ = static_cast<double>(meta.sampleRateHz);
        controlShadow_.resetGeneration += 1;
        publishShadowLocked();
    }
    cmdCv_.notify_all();
    return meta;
}

TrackMetadata AudioEngine::preloadNextFd(
    decoder::ScopedFd fd,
    int64_t startFrame,
    int64_t endFrame,
    int64_t trackToken) {
    DeckState candidate;
    const TrackMetadata meta = buildDeckFromFd(std::move(fd), startFrame, endFrame, trackToken, candidate);
    if (!meta.valid) {
        return {};
    }

    {
        std::lock_guard<std::mutex> swapLock(decoderSwapMutex_);
        nextDeck_ = std::move(candidate);
        nextDeckPreloaded_.store(true, std::memory_order_release);
        decoderEof_.store(false, std::memory_order_release);
    }
    cmdCv_.notify_all();
    return meta;
}

void AudioEngine::clearNextTrack() {
    {
        std::lock_guard<std::mutex> swapLock(decoderSwapMutex_);
        nextDeck_.clear();
        nextDeckPreloaded_.store(false, std::memory_order_release);
    }
}

void AudioEngine::setCrossfadeMs(int32_t crossfadeMs) noexcept {
    crossfadeMs_.store(std::clamp(crossfadeMs, 0, 10000), std::memory_order_release);
}

void AudioEngine::seekToFrame(int64_t frameIndex) {
    const int64_t total = totalFrames_.load(std::memory_order_acquire);
    const int64_t clamped = (total > 0)
        ? std::clamp(frameIndex, int64_t{0}, total)
        : std::max<int64_t>(0, frameIndex);
    {
        std::lock_guard<std::mutex> lock(cmdMutex_);
        cmdQueue_.push_back(DecodeCommand{CommandType::Seek, clamped});
    }
    cmdCv_.notify_all();
}

void AudioEngine::stopDecoding() {
    {
        std::lock_guard<std::mutex> lock(cmdMutex_);
        cmdQueue_.push_back(DecodeCommand{CommandType::Close, 0});
    }
    cmdCv_.notify_all();
}

void AudioEngine::updateDsp(
    double preampDb,
    bool eqBypassed,
    const int32_t* bandTypes,
    const float* freqsHz,
    const float* qs,
    const float* gainsDb,
    const bool* enabled,
    uint32_t count) {
    std::lock_guard<std::mutex> lock(controlMutex_);
    preampDb_ = std::clamp(preampDb, -15.0, 15.0);
    eqBypassed_ = eqBypassed;

    const uint32_t clampedCount = std::min(count, dsp::DspSnapshot::kMaxBands);
    for (uint32_t i = 0; i < clampedCount; ++i) {
        const int32_t rawType = bandTypes ? bandTypes[i] : 0;
        const auto type = (rawType >= 0 && rawType <= 4)
            ? static_cast<dsp::FilterType>(rawType)
            : dsp::FilterType::Peak;
        bandSettings_[i] = BandSetting{
            type,
            freqsHz ? static_cast<double>(freqsHz[i]) : 1000.0,
            qs ? static_cast<double>(qs[i]) : 0.707,
            gainsDb ? static_cast<double>(gainsDb[i]) : 0.0,
            enabled ? enabled[i] : false,
        };
    }
    publishShadowLocked();
}

void AudioEngine::setOutputSampleRate(double outputSampleRateHz) {
    std::lock_guard<std::mutex> lock(controlMutex_);
    const double clamped = std::clamp(outputSampleRateHz, 8000.0, 384000.0);
    if (std::abs(clamped - dspSampleRateHz_) > 0.5) {
        dspSampleRateHz_ = clamped;
        controlShadow_.resetGeneration += 1;
        publishShadowLocked();
    }
}

void AudioEngine::setDuckGain(float targetDuckGain) noexcept {
    duckGainTarget_.store(std::clamp(targetDuckGain, 0.0f, 1.0f), std::memory_order_release);
}

void AudioEngine::setRtCallbackActive(bool active) noexcept {
    rtCallbackActive_.store(active, std::memory_order_release);
}

void AudioEngine::publishShadowLocked() {
    controlShadow_.sampleRateHz = dspSampleRateHz_;
    controlShadow_.preampLinear = std::pow(10.0, preampDb_ / 20.0);
    controlShadow_.eqBypassed = eqBypassed_;
    controlShadow_.bandCount = dsp::DspSnapshot::kMaxBands;
    for (uint32_t i = 0; i < dsp::DspSnapshot::kMaxBands; ++i) {
        const auto& b = bandSettings_[i];
        controlShadow_.bands[i] = dsp::computeSvfBandParams(
            b.type, b.freqHz, b.q, b.gainDb, dspSampleRateHz_, b.enabled);
    }
    dspTripleBuffer_.publish(controlShadow_);
}

void AudioEngine::flushRingSafe(int64_t displayRelFrame, const DeckState* activeSnapshot) {
    if (rtCallbackActive_.load(std::memory_order_acquire)) {
        const uint64_t seq = requestedFlushSeq_.fetch_add(1, std::memory_order_acq_rel) + 1;
        flushing_.store(true, std::memory_order_release);
        const auto deadline = std::chrono::steady_clock::now() + std::chrono::milliseconds(100);
        while (rtCallbackActive_.load(std::memory_order_acquire) &&
               ackedFlushSeq_.load(std::memory_order_acquire) < seq &&
               std::chrono::steady_clock::now() < deadline) {
            std::this_thread::sleep_for(std::chrono::milliseconds(1));
        }
        if (!rtCallbackActive_.load(std::memory_order_acquire)) {
            ring_.resetWhenStopped();
            markerQueue_.resetWhenStopped();
            pipeline_.reset();
            applyStoppedTelemetry(displayRelFrame, activeSnapshot);
        } else {
            // Update immediate track atomics while RT thread will receive authoritative StreamMarker
            if (activeSnapshot && activeSnapshot->meta.valid) {
                activeTrackToken_.store(activeSnapshot->trackToken, std::memory_order_release);
                sourceSampleRateHz_.store(activeSnapshot->meta.sampleRateHz, std::memory_order_release);
                sourceChannels_.store(activeSnapshot->meta.channels, std::memory_order_release);
                sourceBitDepth_.store(activeSnapshot->meta.nativeBitDepth, std::memory_order_release);
                totalFrames_.store(activeSnapshot->meta.totalFrames, std::memory_order_release);
            } else {
                activeTrackToken_.store(0, std::memory_order_release);
                sourceSampleRateHz_.store(0, std::memory_order_release);
                sourceChannels_.store(0, std::memory_order_release);
                sourceBitDepth_.store(0, std::memory_order_release);
                totalFrames_.store(0, std::memory_order_release);
            }
            trackStartRelFrame_.store(displayRelFrame, std::memory_order_release);
            trackStartRingPos_.store(ring_.writePos(), std::memory_order_release);
            currentRingReadPos_.store(ring_.writePos(), std::memory_order_release);
        }
        flushing_.store(false, std::memory_order_release);
    } else {
        ring_.resetWhenStopped();
        markerQueue_.resetWhenStopped();
        pipeline_.reset();
        applyStoppedTelemetry(displayRelFrame, activeSnapshot);
    }
    fadeInPending_.store(true, std::memory_order_release);
}

void AudioEngine::decodeLoop() {
    constexpr size_t kDecodeChunk = 1024;
    std::vector<float> activeBuf(kDecodeChunk * 2, 0.0f);
    std::vector<float> nextBuf(kDecodeChunk * 2, 0.0f);

    while (true) {
        DecodeCommand cmd{};
        bool hasCmd = false;
        {
            std::unique_lock<std::mutex> lock(cmdMutex_);
            if (quitDecodeThread_) {
                break;
            }
            if (!cmdQueue_.empty()) {
                cmd = cmdQueue_.front();
                cmdQueue_.pop_front();
                hasCmd = true;
            }
        }

        if (hasCmd) {
            std::lock_guard<std::mutex> swapLock(decoderSwapMutex_);
            if (cmd.type == CommandType::Close) {
                crossfading_ = false;
                xfadeTotalFrames_ = 0;
                xfadeDoneFrames_ = 0;
                activeDeck_.clear();
                nextDeck_.clear();
                nextDeckPreloaded_.store(false, std::memory_order_release);
                decoderEof_.store(false, std::memory_order_release);
                reachedEof_.store(false, std::memory_order_release);
                flushRingSafe(0, nullptr);
            } else if (cmd.type == CommandType::Seek && activeDeck_.decoder) {
                crossfading_ = false;
                xfadeTotalFrames_ = 0;
                xfadeDoneFrames_ = 0;
                if (activeDeck_.seekRelative(cmd.frame)) {
                    decoderEof_.store(false, std::memory_order_release);
                    reachedEof_.store(false, std::memory_order_release);
                    flushRingSafe(activeDeck_.decodedRelFrames, &activeDeck_);
                    if (rtCallbackActive_.load(std::memory_order_acquire)) {
                        pushMarkerForDeck(ring_.writePos(), activeDeck_, activeDeck_.decodedRelFrames);
                    }
                }
            }
            continue;
        }

        bool didWork = false;
        {
            std::lock_guard<std::mutex> swapLock(decoderSwapMutex_);
            if (activeDeck_.decoder &&
                !decoderEof_.load(std::memory_order_acquire) &&
                !flushing_.load(std::memory_order_acquire) &&
                ring_.availableWrite() >= kDecodeChunk) {

                const int32_t xfadeMs = crossfadeMs_.load(std::memory_order_acquire);
                const bool canChainNext = nextDeck_.decoder &&
                    (nextDeck_.meta.sampleRateHz == activeDeck_.meta.sampleRateHz);

                // Check whether equal-power crossfade should start now
                if (!crossfading_ && xfadeMs > 0 && canChainNext) {
                    const uint32_t fs = activeDeck_.meta.sampleRateHz;
                    const int64_t desiredXfade = (static_cast<int64_t>(xfadeMs) * fs) / 1000LL;
                    const int64_t activeTotal = activeDeck_.effectiveTotalFrames();
                    const int64_t nextTotal = nextDeck_.effectiveTotalFrames();
                    const int64_t activeRem = activeDeck_.remainingFrames();
                    const int64_t capXfade = (activeTotal > 0 && nextTotal > 0)
                        ? std::min({desiredXfade, activeTotal / 2, nextTotal / 2})
                        : 0;
                    if (capXfade > 0 && activeRem > 0 && activeRem <= capXfade) {
                        crossfading_ = true;
                        xfadeTotalFrames_ = std::min(capXfade, activeRem);
                        xfadeDoneFrames_ = 0;
                    }
                }

                if (crossfading_ && canChainNext) {
                    const int64_t xfadeLeft = std::max<int64_t>(0, xfadeTotalFrames_ - xfadeDoneFrames_);
                    const size_t chunk = std::min<size_t>(kDecodeChunk, static_cast<size_t>(std::max<int64_t>(1, xfadeLeft)));
                    const size_t aGot = activeDeck_.readBounded(activeBuf.data(), chunk);
                    const size_t bGot = (aGot > 0) ? nextDeck_.readBounded(nextBuf.data(), aGot) : 0;

                    for (size_t i = 0; i < aGot; ++i) {
                        const double t = (static_cast<double>(xfadeDoneFrames_ + static_cast<int64_t>(i)) + 0.5) /
                                         static_cast<double>(std::max<int64_t>(1, xfadeTotalFrames_));
                        const double angle = 0.5 * kPi * std::clamp(t, 0.0, 1.0);
                        const float gOut = static_cast<float>(std::cos(angle));
                        const float gIn = static_cast<float>(std::sin(angle));
                        const float bL = (i < bGot) ? nextBuf[2 * i] : 0.0f;
                        const float bR = (i < bGot) ? nextBuf[2 * i + 1] : 0.0f;
                        activeBuf[2 * i] = activeBuf[2 * i] * gOut + bL * gIn;
                        activeBuf[2 * i + 1] = activeBuf[2 * i + 1] * gOut + bR * gIn;
                    }

                    if (aGot > 0) {
                        ring_.write(activeBuf.data(), aGot);
                        xfadeDoneFrames_ += static_cast<int64_t>(aGot);
                        didWork = true;
                    }

                    if (aGot == 0 || xfadeDoneFrames_ >= xfadeTotalFrames_ || activeDeck_.remainingFrames() == 0) {
                        const uint64_t switchRingPos = ring_.writePos();
                        const int64_t nextRelOffset = nextDeck_.decodedRelFrames;
                        activeDeck_ = std::move(nextDeck_);
                        nextDeckPreloaded_.store(false, std::memory_order_release);
                        crossfading_ = false;
                        xfadeTotalFrames_ = 0;
                        xfadeDoneFrames_ = 0;
                        pushMarkerForDeck(switchRingPos, activeDeck_, nextRelOffset);
                    }
                } else {
                    size_t maxToRead = kDecodeChunk;
                    // Align cleanly to crossfade entry boundary when approaching tail
                    if (xfadeMs > 0 && canChainNext) {
                        const uint32_t fs = activeDeck_.meta.sampleRateHz;
                        const int64_t desiredXfade = (static_cast<int64_t>(xfadeMs) * fs) / 1000LL;
                        const int64_t activeTotal = activeDeck_.effectiveTotalFrames();
                        const int64_t nextTotal = nextDeck_.effectiveTotalFrames();
                        const int64_t activeRem = activeDeck_.remainingFrames();
                        const int64_t capXfade = (activeTotal > 0 && nextTotal > 0)
                            ? std::min({desiredXfade, activeTotal / 2, nextTotal / 2})
                            : 0;
                        if (capXfade > 0 && activeRem > capXfade) {
                            maxToRead = std::min<size_t>(maxToRead, static_cast<size_t>(activeRem - capXfade));
                        }
                    }

                    const size_t got = activeDeck_.readBounded(activeBuf.data(), maxToRead);
                    if (got > 0) {
                        ring_.write(activeBuf.data(), got);
                        didWork = true;
                    }

                    const bool hitBoundedEnd = (activeDeck_.endFrame > 0 && activeDeck_.remainingFrames() == 0);
                    if (got < maxToRead || hitBoundedEnd) {
                        if (canChainNext) {
                            const uint64_t switchRingPos = ring_.writePos();
                            activeDeck_ = std::move(nextDeck_);
                            nextDeckPreloaded_.store(false, std::memory_order_release);
                            pushMarkerForDeck(switchRingPos, activeDeck_, 0);
                            // Top up remainder of chunk in same cycle for zero-sample-gap chaining
                            if (got < kDecodeChunk) {
                                const size_t fill = activeDeck_.readBounded(
                                    nextBuf.data(), kDecodeChunk - got);
                                if (fill > 0) {
                                    ring_.write(nextBuf.data(), fill);
                                }
                            }
                            didWork = true;
                        } else if (got == 0 || hitBoundedEnd) {
                            decoderEof_.store(true, std::memory_order_release);
                        }
                    }
                }
            }
        }

        if (!didWork) {
            std::unique_lock<std::mutex> lock(cmdMutex_);
            if (!quitDecodeThread_ && cmdQueue_.empty()) {
                cmdCv_.wait_for(lock, std::chrono::milliseconds(5));
            }
        }
    }
}

void AudioEngine::renderAudio(float* outStereo, size_t numFrames) noexcept {
    if (!outStereo || numFrames == 0) {
        return;
    }

    dsp::ScopedDenormalFtZGuard ftzGuard;
    const dsp::DspSnapshot& snap = dspTripleBuffer_.acquireLatest();

    if (flushing_.load(std::memory_order_acquire)) {
        ring_.consumerDiscardAll();
        markerQueue_.consumerDiscardAll();
        pipeline_.reset();
        const uint64_t rPos = ring_.readPos();
        trackStartRingPos_.store(rPos, std::memory_order_release);
        currentRingReadPos_.store(rPos, std::memory_order_release);
        std::memset(outStereo, 0, numFrames * 2 * sizeof(float));
        ackedFlushSeq_.store(requestedFlushSeq_.load(std::memory_order_acquire), std::memory_order_release);
        fadeInPending_.store(true, std::memory_order_release);
        return;
    }

    const size_t got = ring_.read(outStereo, numFrames);
    if (got < numFrames) {
        std::memset(outStereo + got * 2, 0, (numFrames - got) * 2 * sizeof(float));
    }

    const uint64_t rAfter = ring_.readPos();
    currentRingReadPos_.store(rAfter, std::memory_order_release);

    StreamMarker marker{};
    while (markerQueue_.peek(marker) && marker.ringPos <= rAfter) {
        markerQueue_.consumeOne();
        activeTrackToken_.store(marker.trackToken, std::memory_order_release);
        sourceSampleRateHz_.store(marker.sampleRateHz, std::memory_order_release);
        sourceChannels_.store(marker.channels, std::memory_order_release);
        sourceBitDepth_.store(marker.bitDepth, std::memory_order_release);
        totalFrames_.store(marker.totalFrames, std::memory_order_release);
        trackStartRingPos_.store(marker.ringPos, std::memory_order_release);
        trackStartRelFrame_.store(marker.trackStartRelFrame, std::memory_order_release);
    }

    if (got == 0 && decoderEof_.load(std::memory_order_acquire)) {
        reachedEof_.store(true, std::memory_order_release);
    }

    if (got > 0 && fadeInPending_.exchange(false, std::memory_order_acq_rel)) {
        fadeInSamplesRemaining_ = std::min<size_t>(256, static_cast<size_t>(0.005 * snap.sampleRateHz));
    }

    pipeline_.process(outStereo, numFrames, snap);

    const float targetDuck = duckGainTarget_.load(std::memory_order_acquire);
    const float duckAlpha = 1.0f - std::exp(-1.0f / static_cast<float>(0.015 * snap.sampleRateHz));
    const size_t totalFadeIn = std::max<size_t>(1, static_cast<size_t>(0.005 * snap.sampleRateHz));

    for (size_t i = 0; i < numFrames; ++i) {
        duckGainCur_ += duckAlpha * (targetDuck - duckGainCur_);
        float g = duckGainCur_;
        if (fadeInSamplesRemaining_ > 0) {
            const float progress = 1.0f - static_cast<float>(fadeInSamplesRemaining_) / static_cast<float>(totalFadeIn);
            g *= std::clamp(progress, 0.0f, 1.0f);
            --fadeInSamplesRemaining_;
        }
        outStereo[2 * i] *= g;
        outStereo[2 * i + 1] *= g;
    }
}

void AudioEngine::updateSinkTelemetry(uint32_t outputSampleRateHz, int32_t sharingMode, int32_t xruns) noexcept {
    outputSampleRateHz_.store(outputSampleRateHz, std::memory_order_release);
    actualSharingMode_.store(sharingMode, std::memory_order_release);
    xrunCount_.store(xruns, std::memory_order_release);
}

EngineTelemetry AudioEngine::pollTelemetry() const noexcept {
    EngineTelemetry t;
    const uint32_t srcRate = sourceSampleRateHz_.load(std::memory_order_acquire);
    const uint64_t rCur = currentRingReadPos_.load(std::memory_order_acquire);
    const uint64_t rStart = trackStartRingPos_.load(std::memory_order_acquire);
    const int64_t baseRel = trackStartRelFrame_.load(std::memory_order_acquire);
    const int64_t frames = baseRel + ((rCur >= rStart) ? static_cast<int64_t>(rCur - rStart) : 0);
    const int64_t total = totalFrames_.load(std::memory_order_acquire);
    const int64_t clampedFrames = (total > 0) ? std::min(frames, total) : frames;

    t.sourceSampleRateHz = srcRate;
    t.sourceChannels = sourceChannels_.load(std::memory_order_acquire);
    t.sourceBitDepth = sourceBitDepth_.load(std::memory_order_acquire);
    t.positionMs = (srcRate > 0) ? (clampedFrames * 1000LL) / static_cast<int64_t>(srcRate) : 0;
    t.durationMs = (srcRate > 0) ? (total * 1000LL) / static_cast<int64_t>(srcRate) : 0;
    t.reachedEof = reachedEof_.load(std::memory_order_acquire);
    t.outputSampleRateHz = outputSampleRateHz_.load(std::memory_order_acquire);
    t.actualSharingMode = actualSharingMode_.load(std::memory_order_acquire);
    t.xrunCount = xrunCount_.load(std::memory_order_acquire);
    t.currentTrackToken = activeTrackToken_.load(std::memory_order_acquire);
    t.nextDeckPreloaded = nextDeckPreloaded_.load(std::memory_order_acquire);
    t.crossfadeMs = crossfadeMs_.load(std::memory_order_acquire);
    return t;
}

} // namespace apexamp::engine
