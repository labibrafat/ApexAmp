#pragma once

#include "engine/AudioEngine.h"

#include <atomic>
#include <condition_variable>
#include <cstdint>
#include <memory>
#include <mutex>
#include <oboe/Oboe.h>
#include <thread>

namespace apexamp::output {

class OboeNormalDspSink final
    : public oboe::AudioStreamDataCallback,
      public oboe::AudioStreamErrorCallback {
public:
    explicit OboeNormalDspSink(engine::AudioEngine& engine);
    ~OboeNormalDspSink() override;

    OboeNormalDspSink(const OboeNormalDspSink&) = delete;
    OboeNormalDspSink& operator=(const OboeNormalDspSink&) = delete;

    bool start(uint32_t preferredSampleRateHz);
    void pause();
    void close();
    void refreshTelemetry();

    // oboe::AudioStreamDataCallback
    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream* audioStream,
        void* audioData,
        int32_t numFrames) override;

    // oboe::AudioStreamErrorCallback
    void onErrorAfterClose(oboe::AudioStream* audioStream, oboe::Result error) override;

private:
    bool openAndStartLocked(uint32_t sampleRateHz);
    void stopAndCloseLocked();
    void recoveryLoop();

    engine::AudioEngine& engine_;
    std::mutex streamMutex_;
    std::shared_ptr<oboe::AudioStream> stream_;
    uint32_t requestedSampleRateHz_ = 48000;
    bool shouldBePlaying_ = false;

    std::mutex recoveryMutex_;
    std::condition_variable recoveryCv_;
    bool recoveryPending_ = false;
    bool shuttingDown_ = false;
    std::thread recoveryThread_;
};

} // namespace apexamp::output
