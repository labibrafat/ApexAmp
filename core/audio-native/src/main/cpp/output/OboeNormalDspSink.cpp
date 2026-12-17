#include "output/OboeNormalDspSink.h"

#include <algorithm>
#include <chrono>

namespace apexamp::output {

OboeNormalDspSink::OboeNormalDspSink(engine::AudioEngine& engine)
    : engine_(engine) {
    recoveryThread_ = std::thread(&OboeNormalDspSink::recoveryLoop, this);
}

OboeNormalDspSink::~OboeNormalDspSink() {
    close();
    {
        std::lock_guard<std::mutex> lock(recoveryMutex_);
        shuttingDown_ = true;
    }
    recoveryCv_.notify_all();
    if (recoveryThread_.joinable()) {
        recoveryThread_.join();
    }
}

bool OboeNormalDspSink::start(uint32_t preferredSampleRateHz) {
    std::lock_guard<std::mutex> lock(streamMutex_);
    const uint32_t targetRate = (preferredSampleRateHz >= 8000) ? preferredSampleRateHz : 48000;
    shouldBePlaying_ = true;

    if (stream_ && requestedSampleRateHz_ == targetRate) {
        const auto state = stream_->getState();
        if (state == oboe::StreamState::Started || state == oboe::StreamState::Starting) {
            return true;
        }
        if (state == oboe::StreamState::Paused || state == oboe::StreamState::Stopped ||
            state == oboe::StreamState::Open) {
            engine_.setRtCallbackActive(true);
            if (stream_->requestStart() == oboe::Result::OK) {
                return true;
            }
            engine_.setRtCallbackActive(false);
        }
    }

    stopAndCloseLocked();
    return openAndStartLocked(targetRate);
}

void OboeNormalDspSink::pause() {
    std::lock_guard<std::mutex> lock(streamMutex_);
    shouldBePlaying_ = false;
    if (stream_) {
        stream_->requestStop();
    }
    engine_.setRtCallbackActive(false);
}

void OboeNormalDspSink::close() {
    std::lock_guard<std::mutex> lock(streamMutex_);
    shouldBePlaying_ = false;
    stopAndCloseLocked();
}

void OboeNormalDspSink::refreshTelemetry() {
    std::unique_lock<std::mutex> lock(streamMutex_, std::try_to_lock);
    if (!lock.owns_lock() || !stream_) {
        return;
    }
    const uint32_t rate = static_cast<uint32_t>(std::max(0, stream_->getSampleRate()));
    const int32_t sharing = (stream_->getSharingMode() == oboe::SharingMode::Exclusive) ? 1 : 2;
    int32_t xruns = 0;
    if (stream_->isXRunCountSupported()) {
        const auto res = stream_->getXRunCount();
        if (res == oboe::Result::OK) {
            xruns = res.value();
        }
    }
    engine_.updateSinkTelemetry(rate, sharing, xruns);
}

bool OboeNormalDspSink::openAndStartLocked(uint32_t sampleRateHz) {
    requestedSampleRateHz_ = sampleRateHz;

    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
        ->setUsage(oboe::Usage::Media)
        ->setContentType(oboe::ContentType::Music)
        ->setFormat(oboe::AudioFormat::Float)
        ->setChannelCount(oboe::ChannelCount::Stereo)
        ->setSampleRate(static_cast<int32_t>(sampleRateHz))
        ->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::High)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(oboe::SharingMode::Exclusive)
        ->setDataCallback(this)
        ->setErrorCallback(this);

    const oboe::Result openResult = builder.openStream(stream_);
    if (openResult != oboe::Result::OK || !stream_) {
        stream_.reset();
        return false;
    }

    const int32_t burst = std::max(1, stream_->getFramesPerBurst());
    const int32_t cap = std::max(burst, stream_->getBufferCapacityInFrames());
    const int32_t desired = std::clamp(burst * 2, std::min(1024, cap), cap);
    stream_->setBufferSizeInFrames(desired);

    const uint32_t actualRate = static_cast<uint32_t>(std::max(8000, stream_->getSampleRate()));
    const int32_t sharing = (stream_->getSharingMode() == oboe::SharingMode::Exclusive) ? 1 : 2;
    engine_.setOutputSampleRate(static_cast<double>(actualRate));
    engine_.updateSinkTelemetry(actualRate, sharing, 0);

    engine_.setRtCallbackActive(true);
    const oboe::Result startResult = stream_->requestStart();
    if (startResult != oboe::Result::OK) {
        engine_.setRtCallbackActive(false);
        stream_->close();
        stream_.reset();
        return false;
    }
    return true;
}

void OboeNormalDspSink::stopAndCloseLocked() {
    if (stream_) {
        stream_->requestStop();
        engine_.setRtCallbackActive(false);
        stream_->close();
        stream_.reset();
    } else {
        engine_.setRtCallbackActive(false);
    }
}

oboe::DataCallbackResult OboeNormalDspSink::onAudioReady(
    oboe::AudioStream*,
    void* audioData,
    int32_t numFrames) {
    if (numFrames > 0) {
        engine_.renderAudio(static_cast<float*>(audioData), static_cast<size_t>(numFrames));
    }
    return oboe::DataCallbackResult::Continue;
}

void OboeNormalDspSink::onErrorAfterClose(oboe::AudioStream*, oboe::Result) {
    engine_.setRtCallbackActive(false);
    {
        std::lock_guard<std::mutex> lock(recoveryMutex_);
        if (!shuttingDown_) {
            recoveryPending_ = true;
        }
    }
    recoveryCv_.notify_one();
}

void OboeNormalDspSink::recoveryLoop() {
    constexpr int kBackoffMs[3] = {100, 250, 500};
    while (true) {
        {
            std::unique_lock<std::mutex> lock(recoveryMutex_);
            recoveryCv_.wait(lock, [this] { return shuttingDown_ || recoveryPending_; });
            if (shuttingDown_) {
                break;
            }
            recoveryPending_ = false;
        }

        for (int attempt = 0; attempt < 3; ++attempt) {
            std::this_thread::sleep_for(std::chrono::milliseconds(kBackoffMs[attempt]));
            {
                std::lock_guard<std::mutex> recLock(recoveryMutex_);
                if (shuttingDown_) {
                    return;
                }
            }
            std::lock_guard<std::mutex> streamLock(streamMutex_);
            if (!shouldBePlaying_) {
                break;
            }
            stopAndCloseLocked();
            if (openAndStartLocked(requestedSampleRateHz_)) {
                break;
            }
        }
    }
}

} // namespace apexamp::output
