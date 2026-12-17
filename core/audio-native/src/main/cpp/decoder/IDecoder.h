#pragma once

#include <cstddef>
#include <cstdint>
#include <string>
#include <unistd.h>
#include <utility>

namespace apexamp::decoder {

class ScopedFd {
public:
    ScopedFd() noexcept = default;
    explicit ScopedFd(int fd) noexcept : fd_(fd) {}
    ~ScopedFd() noexcept { reset(); }

    ScopedFd(const ScopedFd&) = delete;
    ScopedFd& operator=(const ScopedFd&) = delete;

    ScopedFd(ScopedFd&& other) noexcept : fd_(std::exchange(other.fd_, -1)) {}
    ScopedFd& operator=(ScopedFd&& other) noexcept {
        if (this != &other) {
            reset(std::exchange(other.fd_, -1));
        }
        return *this;
    }

    int get() const noexcept { return fd_; }
    bool valid() const noexcept { return fd_ >= 0; }

    void reset(int newFd = -1) noexcept {
        if (fd_ >= 0) {
            ::close(fd_);
        }
        fd_ = newFd;
    }

private:
    int fd_ = -1;
};

enum class RawPcmFormat : int32_t {
    None = 0,
    Int16LE = 1,
    Int24PackedLE = 2,
    Int24In32MsbLE = 3,
    Int32LE = 4,
};

struct DecodedTrackInfo {
    uint32_t sampleRateHz = 0;
    uint32_t channels = 0;
    uint32_t nativeBitDepth = 0;
    int64_t totalFrames = 0;
    bool isLossless = false;
    std::string codecName;
};

struct AudioFileProbe {
    bool valid = false;
    uint32_t sampleRateHz = 0;
    uint32_t channels = 0;
    uint32_t nativeBitDepth = 0;
    int64_t totalFrames = 0;
    int64_t durationMs = 0;
    bool isLossless = false;
    std::string codecName;
    std::string title;
    std::string artist;
    std::string albumArtist;
    std::string album;
    std::string genre;
    int32_t year = 0;
    int32_t trackNumber = 0;
    int32_t discNumber = 0;
    float replayGainTrackDb = 0.0f;
    float replayGainAlbumDb = 0.0f;
    bool hasReplayGainTrack = false;
    bool hasReplayGainAlbum = false;
};

class IDecoder {
public:
    virtual ~IDecoder() = default;

    // Takes ownership of fd; closes it deterministically on failure or destruction.
    virtual bool openFromFd(ScopedFd fd) = 0;

    // Decodes up to `frames` interleaved stereo float32 frames (normalized from 1..8 ch).
    // Returns number of frames produced (0 on EOF or error).
    virtual size_t readFloat32(float* outStereo, size_t frames) = 0;

    // Reserved for M3 Bit-Perfect integer pass-through; returns raw integer PCM bytes.
    // Compressed/lossy codecs must return 0 and set outFormat = RawPcmFormat::None.
    virtual size_t readRawPcm(uint8_t* outBytes, size_t maxBytes, RawPcmFormat& outFormat) = 0;

    virtual bool seekToFrame(int64_t frame) = 0;
    virtual int64_t totalFrames() const noexcept = 0;
    virtual uint32_t sampleRate() const noexcept = 0;
    virtual uint32_t channels() const noexcept = 0;
    virtual uint32_t nativeBitDepth() const noexcept = 0;
    virtual bool isLossless() const noexcept = 0;
    virtual const char* codecName() const noexcept = 0;
};

} // namespace apexamp::decoder
