#define DR_WAV_IMPLEMENTATION
#define DR_MP3_IMPLEMENTATION
#define DR_FLAC_IMPLEMENTATION
#define DR_WAV_NO_STDIO
#define DR_MP3_NO_STDIO
#define DR_FLAC_NO_STDIO

#include "dr_flac.h"
#include "dr_mp3.h"
#include "dr_wav.h"

#include "decoder/DrLibsDecoders.h"

#include <algorithm>
#include <array>
#include <cctype>
#include <cerrno>
#include <cstdlib>
#include <cstring>
#include <string>
#include <string_view>
#include <sys/stat.h>
#include <unistd.h>
#include <vector>

namespace apexamp::decoder {
namespace {

constexpr uint32_t kMinSampleRate = 8000;
constexpr uint32_t kMaxSampleRate = 384000;
constexpr uint32_t kMaxChannels = 8;
constexpr size_t kReadScratchFrames = 4096;

struct FdStreamState {
    ScopedFd fd;
    int64_t cursor = 0;
    int64_t fileSize = 0;
    uint32_t parsedItunDelay = 0;
    uint32_t parsedItunPadding = 0;
    bool hasItunGapless = false;
    AudioFileProbe* probeTarget = nullptr;

    bool initSize() noexcept {
        struct stat st {};
        if (::fstat(fd.get(), &st) == 0 && st.st_size > 0) {
            fileSize = static_cast<int64_t>(st.st_size);
            return true;
        }
        const off_t endPos = ::lseek(fd.get(), 0, SEEK_END);
        if (endPos <= 0) {
            return false;
        }
        fileSize = static_cast<int64_t>(endPos);
        cursor = 0;
        return true;
    }

    size_t readAtCursor(void* dst, size_t bytesToRead) noexcept {
        if (!fd.valid() || !dst || bytesToRead == 0 || cursor >= fileSize) {
            return 0;
        }
        size_t totalRead = 0;
        auto* out = static_cast<uint8_t*>(dst);
        while (totalRead < bytesToRead) {
            const ssize_t n = ::pread(
                fd.get(),
                out + totalRead,
                bytesToRead - totalRead,
                static_cast<off_t>(cursor + static_cast<int64_t>(totalRead)));
            if (n > 0) {
                totalRead += static_cast<size_t>(n);
            } else if (n == 0) {
                break;
            } else if (errno != EINTR) {
                break;
            }
        }
        cursor += static_cast<int64_t>(totalRead);
        return totalRead;
    }

    bool seekFrom(int64_t offset, int origin) noexcept {
        int64_t next = cursor;
        if (origin == 0) { // SEEK_SET
            next = offset;
        } else if (origin == 1) { // SEEK_CUR
            next = cursor + offset;
        } else if (origin == 2) { // SEEK_END
            next = fileSize + offset;
        } else {
            return false;
        }
        if (next < 0 || next > fileSize) {
            return false;
        }
        cursor = next;
        return true;
    }
};

std::string trimAscii(std::string_view sv) {
    size_t start = 0;
    while (start < sv.size() && (sv[start] == ' ' || sv[start] == '\t' || sv[start] == '\r' || sv[start] == '\n' || sv[start] == '\0')) {
        ++start;
    }
    size_t end = sv.size();
    while (end > start && (sv[end - 1] == ' ' || sv[end - 1] == '\t' || sv[end - 1] == '\r' || sv[end - 1] == '\n' || sv[end - 1] == '\0')) {
        --end;
    }
    return std::string(sv.substr(start, end - start));
}

bool equalsIgnoreCase(std::string_view a, std::string_view b) noexcept {
    if (a.size() != b.size()) {
        return false;
    }
    for (size_t i = 0; i < a.size(); ++i) {
        if (std::toupper(static_cast<unsigned char>(a[i])) != std::toupper(static_cast<unsigned char>(b[i]))) {
            return false;
        }
    }
    return true;
}

int32_t parseLeadingInt(std::string_view sv) noexcept {
    const std::string trimmed = trimAscii(sv);
    if (trimmed.empty()) {
        return 0;
    }
    char* endPtr = nullptr;
    const long val = std::strtol(trimmed.c_str(), &endPtr, 10);
    if (endPtr == trimmed.c_str() || val < 0 || val > 999999) {
        return 0;
    }
    return static_cast<int32_t>(val);
}

bool parseReplayGainDb(std::string_view sv, float& outDb) noexcept {
    const std::string trimmed = trimAscii(sv);
    if (trimmed.empty()) {
        return false;
    }
    char* endPtr = nullptr;
    const float val = std::strtof(trimmed.c_str(), &endPtr);
    if (endPtr == trimmed.c_str()) {
        return false;
    }
    outDb = val;
    return true;
}

std::string decodeId3String(uint8_t encoding, const uint8_t* data, size_t len) {
    if (!data || len == 0) {
        return {};
    }
    if (encoding == 0) { // ISO-8859-1 -> UTF-8
        std::string out;
        out.reserve(len);
        for (size_t i = 0; i < len; ++i) {
            const uint8_t ch = data[i];
            if (ch == 0) break;
            if (ch < 0x80) {
                out.push_back(static_cast<char>(ch));
            } else {
                out.push_back(static_cast<char>(0xC0 | (ch >> 6)));
                out.push_back(static_cast<char>(0x80 | (ch & 0x3F)));
            }
        }
        return trimAscii(out);
    }
    if (encoding == 3) { // UTF-8
        return trimAscii(std::string_view(reinterpret_cast<const char*>(data), len));
    }
    if (encoding == 1 || encoding == 2) { // UTF-16
        bool littleEndian = (encoding == 1);
        size_t offset = 0;
        if (encoding == 1 && len >= 2) {
            if (data[0] == 0xFF && data[1] == 0xFE) {
                littleEndian = true;
                offset = 2;
            } else if (data[0] == 0xFE && data[1] == 0xFF) {
                littleEndian = false;
                offset = 2;
            }
        }
        std::string out;
        out.reserve(len);
        for (size_t i = offset; i + 1 < len; i += 2) {
            const uint16_t unit = littleEndian
                ? static_cast<uint16_t>(data[i] | (data[i + 1] << 8))
                : static_cast<uint16_t>((data[i] << 8) | data[i + 1]);
            if (unit == 0) break;
            if (unit < 0x80) {
                out.push_back(static_cast<char>(unit));
            } else if (unit < 0x800) {
                out.push_back(static_cast<char>(0xC0 | (unit >> 6)));
                out.push_back(static_cast<char>(0x80 | (unit & 0x3F)));
            } else {
                out.push_back(static_cast<char>(0xE0 | (unit >> 12)));
                out.push_back(static_cast<char>(0x80 | ((unit >> 6) & 0x3F)));
                out.push_back(static_cast<char>(0x80 | (unit & 0x3F)));
            }
        }
        return trimAscii(out);
    }
    return {};
}

bool tryParseItunSmpb(const std::string& commText, uint32_t& outDelay, uint32_t& outPadding) noexcept {
    // Expected format: "<flags8> <delayHex8> <paddingHex8> <totalFramesHex16> ..."
    const char* p = commText.c_str();
    char* end = nullptr;
    (void)std::strtoull(p, &end, 16); // reserved 8 hex digits
    if (end == p) return false;
    const unsigned long long delayVal = std::strtoull(end, &end, 16);
    if (!end) return false;
    const unsigned long long padVal = std::strtoull(end, &end, 16);
    if (delayVal <= 16384 && padVal <= 16384 && (delayVal > 0 || padVal > 0)) {
        outDelay = static_cast<uint32_t>(delayVal);
        outPadding = static_cast<uint32_t>(padVal);
        return true;
    }
    return false;
}

void parseId3v2Metadata(FdStreamState* state, const uint8_t* raw, size_t size) {
    if (!state || !raw || size < 10) {
        return;
    }
    if (std::memcmp(raw, "ID3", 3) != 0) {
        return;
    }
    const uint8_t major = raw[3];
    const uint8_t flags = raw[5];
    if (major < 3 || major > 4) {
        return;
    }

    size_t pos = 10;
    if ((flags & 0x40) != 0 && pos + 4 <= size) {
        uint32_t extSize = 0;
        if (major == 4) {
            extSize = ((raw[pos] & 0x7Fu) << 21) | ((raw[pos + 1] & 0x7Fu) << 14) |
                      ((raw[pos + 2] & 0x7Fu) << 7) | (raw[pos + 3] & 0x7Fu);
        } else {
            extSize = (raw[pos] << 24) | (raw[pos + 1] << 16) | (raw[pos + 2] << 8) | raw[pos + 3];
            pos += 4;
        }
        if (extSize <= size - pos) {
            pos += extSize;
        } else {
            return;
        }
    }

    while (pos + 10 <= size) {
        if (raw[pos] == 0) {
            break; // Padding reached
        }
        const char frameId[5] = {
            static_cast<char>(raw[pos]),
            static_cast<char>(raw[pos + 1]),
            static_cast<char>(raw[pos + 2]),
            static_cast<char>(raw[pos + 3]),
            '\0',
        };
        const uint32_t frameSize = (major == 4)
            ? (((raw[pos + 4] & 0x7Fu) << 21) | ((raw[pos + 5] & 0x7Fu) << 14) |
               ((raw[pos + 6] & 0x7Fu) << 7) | (raw[pos + 7] & 0x7Fu))
            : ((static_cast<uint32_t>(raw[pos + 4]) << 24) | (static_cast<uint32_t>(raw[pos + 5]) << 16) |
               (static_cast<uint32_t>(raw[pos + 6]) << 8) | static_cast<uint32_t>(raw[pos + 7]));
        pos += 10;
        if (frameSize == 0 || frameSize > size - pos) {
            break;
        }
        const uint8_t* payload = raw + pos;
        pos += frameSize;

        if (std::strcmp(frameId, "COMM") == 0 && frameSize >= 5) {
            const uint8_t enc = payload[0];
            // Skip encoding (1) + 3-byte lang (3), then short description up to NUL, then comment text.
            size_t i = 4;
            const bool twoByteNul = (enc == 1 || enc == 2);
            if (twoByteNul) {
                while (i + 1 < frameSize && !(payload[i] == 0 && payload[i + 1] == 0)) {
                    i += 2;
                }
                const std::string desc = decodeId3String(enc, payload + 4, i - 4);
                i += (i + 1 < frameSize) ? 2 : 0;
                if (desc == "iTunSMPB" && i < frameSize) {
                    const std::string text = decodeId3String(enc, payload + i, frameSize - i);
                    uint32_t d = 0, p = 0;
                    if (tryParseItunSmpb(text, d, p)) {
                        state->parsedItunDelay = d;
                        state->parsedItunPadding = p;
                        state->hasItunGapless = true;
                    }
                }
            } else {
                while (i < frameSize && payload[i] != 0) {
                    ++i;
                }
                const std::string desc = decodeId3String(enc, payload + 4, i - 4);
                i += (i < frameSize) ? 1 : 0;
                if (desc == "iTunSMPB" && i < frameSize) {
                    const std::string text = decodeId3String(enc, payload + i, frameSize - i);
                    uint32_t d = 0, p = 0;
                    if (tryParseItunSmpb(text, d, p)) {
                        state->parsedItunDelay = d;
                        state->parsedItunPadding = p;
                        state->hasItunGapless = true;
                    }
                }
            }
        } else if (state->probeTarget && frameSize >= 2 && frameId[0] == 'T' && std::strcmp(frameId, "TXXX") != 0) {
            const std::string text = decodeId3String(payload[0], payload + 1, frameSize - 1);
            if (!text.empty()) {
                if (std::strcmp(frameId, "TIT2") == 0) state->probeTarget->title = text;
                else if (std::strcmp(frameId, "TPE1") == 0) state->probeTarget->artist = text;
                else if (std::strcmp(frameId, "TPE2") == 0) state->probeTarget->albumArtist = text;
                else if (std::strcmp(frameId, "TALB") == 0) state->probeTarget->album = text;
                else if (std::strcmp(frameId, "TCON") == 0) state->probeTarget->genre = text;
                else if (std::strcmp(frameId, "TYER") == 0 || std::strcmp(frameId, "TDRC") == 0) {
                    if (state->probeTarget->year == 0) state->probeTarget->year = parseLeadingInt(text);
                } else if (std::strcmp(frameId, "TRCK") == 0) {
                    state->probeTarget->trackNumber = parseLeadingInt(text);
                } else if (std::strcmp(frameId, "TPOS") == 0) {
                    state->probeTarget->discNumber = parseLeadingInt(text);
                }
            }
        }
    }
}

void onMp3Meta(void* pUserData, const drmp3_metadata* pMetadata) {
    if (!pUserData || !pMetadata) {
        return;
    }
    auto* state = static_cast<FdStreamState*>(pUserData);
    if (pMetadata->type == DRMP3_METADATA_TYPE_ID3V2) {
        parseId3v2Metadata(state, static_cast<const uint8_t*>(pMetadata->pRawData), pMetadata->rawDataSize);
    } else if (pMetadata->type == DRMP3_METADATA_TYPE_ID3V1 && state->probeTarget &&
               pMetadata->rawDataSize >= 128 && pMetadata->pRawData) {
        const auto* tag = static_cast<const uint8_t*>(pMetadata->pRawData);
        if (std::memcmp(tag, "TAG", 3) == 0) {
            if (state->probeTarget->title.empty()) {
                state->probeTarget->title = trimAscii(std::string_view(reinterpret_cast<const char*>(tag + 3), 30));
            }
            if (state->probeTarget->artist.empty()) {
                state->probeTarget->artist = trimAscii(std::string_view(reinterpret_cast<const char*>(tag + 33), 30));
            }
            if (state->probeTarget->album.empty()) {
                state->probeTarget->album = trimAscii(std::string_view(reinterpret_cast<const char*>(tag + 63), 30));
            }
            if (state->probeTarget->year == 0) {
                state->probeTarget->year = parseLeadingInt(std::string_view(reinterpret_cast<const char*>(tag + 93), 4));
            }
        }
    }
}

void onFlacMeta(void* pUserData, drflac_metadata* pMetadata) {
    if (!pUserData || !pMetadata) {
        return;
    }
    auto* probe = static_cast<AudioFileProbe*>(pUserData);
    if (pMetadata->type != DRFLAC_METADATA_BLOCK_TYPE_VORBIS_COMMENT) {
        return;
    }
    drflac_vorbis_comment_iterator iter;
    drflac_init_vorbis_comment_iterator(
        &iter,
        pMetadata->data.vorbis_comment.commentCount,
        pMetadata->data.vorbis_comment.pComments);
    drflac_uint32 commentLen = 0;
    const char* comment = nullptr;
    while ((comment = drflac_next_vorbis_comment(&iter, &commentLen)) != nullptr) {
        const std::string_view sv(comment, commentLen);
        const size_t eq = sv.find('=');
        if (eq == std::string_view::npos || eq == 0 || eq + 1 >= sv.size()) {
            continue;
        }
        const std::string_view key = sv.substr(0, eq);
        const std::string val = trimAscii(sv.substr(eq + 1));
        if (val.empty()) {
            continue;
        }
        if (equalsIgnoreCase(key, "TITLE")) probe->title = val;
        else if (equalsIgnoreCase(key, "ARTIST")) probe->artist = val;
        else if (equalsIgnoreCase(key, "ALBUMARTIST") || equalsIgnoreCase(key, "ALBUM ARTIST")) probe->albumArtist = val;
        else if (equalsIgnoreCase(key, "ALBUM")) probe->album = val;
        else if (equalsIgnoreCase(key, "GENRE")) probe->genre = val;
        else if (equalsIgnoreCase(key, "DATE") || equalsIgnoreCase(key, "YEAR")) {
            if (probe->year == 0) probe->year = parseLeadingInt(val);
        } else if (equalsIgnoreCase(key, "TRACKNUMBER")) {
            probe->trackNumber = parseLeadingInt(val);
        } else if (equalsIgnoreCase(key, "DISCNUMBER")) {
            probe->discNumber = parseLeadingInt(val);
        } else if (equalsIgnoreCase(key, "REPLAYGAIN_TRACK_GAIN")) {
            probe->hasReplayGainTrack = parseReplayGainDb(val, probe->replayGainTrackDb);
        } else if (equalsIgnoreCase(key, "REPLAYGAIN_ALBUM_GAIN")) {
            probe->hasReplayGainAlbum = parseReplayGainDb(val, probe->replayGainAlbumDb);
        }
    }
}

void normalizeToStereo(const float* src, uint32_t channels, size_t frames, float* dstStereo) noexcept {
    if (channels == 2) {
        std::memcpy(dstStereo, src, frames * 2 * sizeof(float));
        return;
    }
    if (channels == 1) {
        for (size_t i = 0; i < frames; ++i) {
            const float s = src[i];
            dstStereo[2 * i] = s;
            dstStereo[2 * i + 1] = s;
        }
        return;
    }
    // ITU-R BS.775 downmix for 3..8 channels
    constexpr double kInvSqrt2 = 0.7071067811865475;
    constexpr double kScale = 1.0 / (1.0 + kInvSqrt2 + kInvSqrt2);
    for (size_t i = 0; i < frames; ++i) {
        const float* frame = src + i * channels;
        const double l = frame[0];
        const double r = (channels >= 2) ? frame[1] : frame[0];
        const double c = (channels >= 3) ? frame[2] : 0.0;
        const double ls = (channels >= 5) ? frame[4] : 0.0;
        const double rs = (channels >= 6) ? frame[5] : 0.0;
        const double bl = (channels >= 7) ? frame[6] : 0.0;
        const double br = (channels >= 8) ? frame[7] : 0.0;
        dstStereo[2 * i] = static_cast<float>((l + kInvSqrt2 * c + kInvSqrt2 * (ls + bl)) * kScale);
        dstStereo[2 * i + 1] = static_cast<float>((r + kInvSqrt2 * c + kInvSqrt2 * (rs + br)) * kScale);
    }
}

bool validAudioMeta(uint32_t sampleRate, uint32_t channels) noexcept {
    return sampleRate >= kMinSampleRate && sampleRate <= kMaxSampleRate &&
           channels >= 1 && channels <= kMaxChannels;
}

class DrWavDecoder final : public IDecoder {
public:
    ~DrWavDecoder() override { closeInternal(); }

    bool openFromFd(ScopedFd fd) override {
        closeInternal();
        stream_.fd = std::move(fd);
        stream_.cursor = 0;
        if (!stream_.initSize()) {
            return false;
        }
        if (!drwav_init(&wav_, onRead, onSeek, onTell, &stream_, nullptr)) {
            stream_.fd.reset();
            return false;
        }
        opened_ = true;
        if (!validAudioMeta(wav_.sampleRate, wav_.channels)) {
            closeInternal();
            return false;
        }
        scratch_.resize(kReadScratchFrames * wav_.channels);
        return true;
    }

    size_t readFloat32(float* outStereo, size_t frames) override {
        if (!opened_ || !outStereo || frames == 0) {
            return 0;
        }
        const size_t chunk = std::min(frames, kReadScratchFrames);
        const drwav_uint64 got = drwav_read_pcm_frames_f32(&wav_, chunk, scratch_.data());
        if (got == 0) {
            return 0;
        }
        normalizeToStereo(scratch_.data(), wav_.channels, static_cast<size_t>(got), outStereo);
        return static_cast<size_t>(got);
    }

    size_t readRawPcm(uint8_t*, size_t, RawPcmFormat& outFormat) override {
        outFormat = RawPcmFormat::None;
        return 0;
    }

    bool seekToFrame(int64_t frame) override {
        if (!opened_ || frame < 0) {
            return false;
        }
        return drwav_seek_to_pcm_frame(&wav_, static_cast<drwav_uint64>(frame)) == DRWAV_TRUE;
    }

    int64_t totalFrames() const noexcept override {
        return opened_ ? static_cast<int64_t>(wav_.totalPCMFrameCount) : 0;
    }
    uint32_t sampleRate() const noexcept override { return opened_ ? wav_.sampleRate : 0; }
    uint32_t channels() const noexcept override { return opened_ ? wav_.channels : 0; }
    uint32_t nativeBitDepth() const noexcept override { return opened_ ? wav_.bitsPerSample : 0; }
    bool isLossless() const noexcept override { return true; }
    const char* codecName() const noexcept override { return "WAV"; }

private:
    static size_t onRead(void* pUserData, void* pBufferOut, size_t bytesToRead) {
        return static_cast<FdStreamState*>(pUserData)->readAtCursor(pBufferOut, bytesToRead);
    }
    static drwav_bool32 onSeek(void* pUserData, int offset, drwav_seek_origin origin) {
        const int stdOrigin = (origin == DRWAV_SEEK_SET) ? 0 : (origin == DRWAV_SEEK_CUR ? 1 : 2);
        return static_cast<FdStreamState*>(pUserData)->seekFrom(offset, stdOrigin) ? DRWAV_TRUE : DRWAV_FALSE;
    }
    static drwav_bool32 onTell(void* pUserData, drwav_int64* pCursor) {
        if (!pCursor) {
            return DRWAV_FALSE;
        }
        *pCursor = static_cast<FdStreamState*>(pUserData)->cursor;
        return DRWAV_TRUE;
    }

    void closeInternal() noexcept {
        if (opened_) {
            drwav_uninit(&wav_);
            opened_ = false;
        }
        stream_.fd.reset();
    }

    FdStreamState stream_{};
    drwav wav_{};
    bool opened_ = false;
    std::vector<float> scratch_;
};

class DrFlacDecoder final : public IDecoder {
public:
    ~DrFlacDecoder() override { closeInternal(); }

    bool openFromFd(ScopedFd fd) override {
        closeInternal();
        stream_.fd = std::move(fd);
        stream_.cursor = 0;
        if (!stream_.initSize()) {
            return false;
        }
        flac_ = drflac_open(onRead, onSeek, onTell, &stream_, nullptr);
        if (!flac_) {
            stream_.fd.reset();
            return false;
        }
        if (!validAudioMeta(flac_->sampleRate, flac_->channels)) {
            closeInternal();
            return false;
        }
        scratch_.resize(kReadScratchFrames * flac_->channels);
        return true;
    }

    size_t readFloat32(float* outStereo, size_t frames) override {
        if (!flac_ || !outStereo || frames == 0) {
            return 0;
        }
        const size_t chunk = std::min(frames, kReadScratchFrames);
        const drflac_uint64 got = drflac_read_pcm_frames_f32(flac_, chunk, scratch_.data());
        if (got == 0) {
            return 0;
        }
        normalizeToStereo(scratch_.data(), flac_->channels, static_cast<size_t>(got), outStereo);
        return static_cast<size_t>(got);
    }

    size_t readRawPcm(uint8_t*, size_t, RawPcmFormat& outFormat) override {
        outFormat = RawPcmFormat::None;
        return 0;
    }

    bool seekToFrame(int64_t frame) override {
        if (!flac_ || frame < 0) {
            return false;
        }
        return drflac_seek_to_pcm_frame(flac_, static_cast<drflac_uint64>(frame)) == DRFLAC_TRUE;
    }

    int64_t totalFrames() const noexcept override {
        return flac_ ? static_cast<int64_t>(flac_->totalPCMFrameCount) : 0;
    }
    uint32_t sampleRate() const noexcept override { return flac_ ? flac_->sampleRate : 0; }
    uint32_t channels() const noexcept override { return flac_ ? flac_->channels : 0; }
    uint32_t nativeBitDepth() const noexcept override { return flac_ ? flac_->bitsPerSample : 0; }
    bool isLossless() const noexcept override { return true; }
    const char* codecName() const noexcept override { return "FLAC"; }

private:
    static size_t onRead(void* pUserData, void* pBufferOut, size_t bytesToRead) {
        return static_cast<FdStreamState*>(pUserData)->readAtCursor(pBufferOut, bytesToRead);
    }
    static drflac_bool32 onSeek(void* pUserData, int offset, drflac_seek_origin origin) {
        const int stdOrigin = (origin == DRFLAC_SEEK_SET) ? 0 : (origin == DRFLAC_SEEK_CUR ? 1 : 2);
        return static_cast<FdStreamState*>(pUserData)->seekFrom(offset, stdOrigin) ? DRFLAC_TRUE : DRFLAC_FALSE;
    }
    static drflac_bool32 onTell(void* pUserData, drflac_int64* pCursor) {
        if (!pCursor) {
            return DRFLAC_FALSE;
        }
        *pCursor = static_cast<FdStreamState*>(pUserData)->cursor;
        return DRFLAC_TRUE;
    }

    void closeInternal() noexcept {
        if (flac_) {
            drflac_close(flac_);
            flac_ = nullptr;
        }
        stream_.fd.reset();
    }

    FdStreamState stream_{};
    drflac* flac_ = nullptr;
    std::vector<float> scratch_;
};

class DrMp3Decoder final : public IDecoder {
public:
    ~DrMp3Decoder() override { closeInternal(); }

    bool openFromFd(ScopedFd fd) override {
        closeInternal();
        stream_.fd = std::move(fd);
        stream_.cursor = 0;
        stream_.hasItunGapless = false;
        stream_.parsedItunDelay = 0;
        stream_.parsedItunPadding = 0;
        stream_.probeTarget = nullptr;
        if (!stream_.initSize()) {
            return false;
        }
        if (!drmp3_init(&mp3_, onRead, onSeek, onTell, onMp3Meta, &stream_, nullptr)) {
            stream_.fd.reset();
            return false;
        }
        opened_ = true;
        if (!validAudioMeta(mp3_.sampleRate, mp3_.channels)) {
            closeInternal();
            return false;
        }
        if (mp3_.delayInPCMFrames == 0 && mp3_.paddingInPCMFrames == 0 && stream_.hasItunGapless) {
            mp3_.delayInPCMFrames = stream_.parsedItunDelay;
            mp3_.paddingInPCMFrames = stream_.parsedItunPadding;
        }
        totalFrames_ = static_cast<int64_t>(drmp3_get_pcm_frame_count(&mp3_));
        const uint64_t trim = static_cast<uint64_t>(mp3_.delayInPCMFrames) +
                              static_cast<uint64_t>(mp3_.paddingInPCMFrames);
        if (totalFrames_ > 0 && static_cast<uint64_t>(totalFrames_) > trim) {
            totalFrames_ -= static_cast<int64_t>(trim);
        }
        scratch_.resize(kReadScratchFrames * mp3_.channels);
        return true;
    }

    size_t readFloat32(float* outStereo, size_t frames) override {
        if (!opened_ || !outStereo || frames == 0) {
            return 0;
        }
        const size_t chunk = std::min(frames, kReadScratchFrames);
        const drmp3_uint64 got = drmp3_read_pcm_frames_f32(&mp3_, chunk, scratch_.data());
        if (got == 0) {
            return 0;
        }
        normalizeToStereo(scratch_.data(), mp3_.channels, static_cast<size_t>(got), outStereo);
        return static_cast<size_t>(got);
    }

    size_t readRawPcm(uint8_t*, size_t, RawPcmFormat& outFormat) override {
        outFormat = RawPcmFormat::None;
        return 0;
    }

    bool seekToFrame(int64_t frame) override {
        if (!opened_ || frame < 0) {
            return false;
        }
        return drmp3_seek_to_pcm_frame(&mp3_, static_cast<drmp3_uint64>(frame)) == DRMP3_TRUE;
    }

    int64_t totalFrames() const noexcept override { return opened_ ? totalFrames_ : 0; }
    uint32_t sampleRate() const noexcept override { return opened_ ? mp3_.sampleRate : 0; }
    uint32_t channels() const noexcept override { return opened_ ? mp3_.channels : 0; }
    uint32_t nativeBitDepth() const noexcept override { return 0; }
    bool isLossless() const noexcept override { return false; }
    const char* codecName() const noexcept override { return "MP3"; }

private:
    static size_t onRead(void* pUserData, void* pBufferOut, size_t bytesToRead) {
        return static_cast<FdStreamState*>(pUserData)->readAtCursor(pBufferOut, bytesToRead);
    }
    static drmp3_bool32 onSeek(void* pUserData, int offset, drmp3_seek_origin origin) {
        const int stdOrigin = (origin == DRMP3_SEEK_SET) ? 0 : (origin == DRMP3_SEEK_CUR ? 1 : 2);
        return static_cast<FdStreamState*>(pUserData)->seekFrom(offset, stdOrigin) ? DRMP3_TRUE : DRMP3_FALSE;
    }
    static drmp3_bool32 onTell(void* pUserData, drmp3_int64* pCursor) {
        if (!pCursor) {
            return DRMP3_FALSE;
        }
        *pCursor = static_cast<FdStreamState*>(pUserData)->cursor;
        return DRMP3_TRUE;
    }

    void closeInternal() noexcept {
        if (opened_) {
            drmp3_uninit(&mp3_);
            opened_ = false;
        }
        stream_.fd.reset();
    }

    FdStreamState stream_{};
    drmp3 mp3_{};
    bool opened_ = false;
    int64_t totalFrames_ = 0;
    std::vector<float> scratch_;
};

enum class SniffedCodec { Wav, Flac, Mp3, Unknown };

SniffedCodec sniffMagic(int fd) noexcept {
    std::array<uint8_t, 12> hdr{};
    const ssize_t n = ::pread(fd, hdr.data(), hdr.size(), 0);
    if (n >= 12 && std::memcmp(hdr.data(), "RIFF", 4) == 0 &&
        (std::memcmp(hdr.data() + 8, "WAVE", 4) == 0)) {
        return SniffedCodec::Wav;
    }
    if (n >= 4 && std::memcmp(hdr.data(), "fLaC", 4) == 0) {
        return SniffedCodec::Flac;
    }
    if (n >= 3 && std::memcmp(hdr.data(), "ID3", 3) == 0) {
        return SniffedCodec::Mp3;
    }
    if (n >= 2 && hdr[0] == 0xFF && (hdr[1] & 0xE0) == 0xE0) {
        return SniffedCodec::Mp3;
    }
    return SniffedCodec::Unknown;
}

template <typename DecoderT>
std::unique_ptr<IDecoder> tryOpenDup(int rawFd) {
    const int dupFd = ::dup(rawFd);
    if (dupFd < 0) {
        return nullptr;
    }
    auto dec = std::make_unique<DecoderT>();
    if (dec->openFromFd(ScopedFd(dupFd))) {
        return dec;
    }
    return nullptr;
}

} // namespace

std::unique_ptr<IDecoder> openDecoderFromFd(ScopedFd fd) {
    if (!fd.valid()) {
        return nullptr;
    }
    const SniffedCodec guess = sniffMagic(fd.get());
    if (guess == SniffedCodec::Wav) {
        auto d = std::make_unique<DrWavDecoder>();
        return d->openFromFd(std::move(fd)) ? std::move(d) : nullptr;
    }
    if (guess == SniffedCodec::Flac) {
        auto d = std::make_unique<DrFlacDecoder>();
        return d->openFromFd(std::move(fd)) ? std::move(d) : nullptr;
    }
    if (guess == SniffedCodec::Mp3) {
        auto d = std::make_unique<DrMp3Decoder>();
        return d->openFromFd(std::move(fd)) ? std::move(d) : nullptr;
    }

    // Fallback probe (e.g., RF64 or MP3 with leading junk before sync word)
    if (auto d = tryOpenDup<DrWavDecoder>(fd.get())) {
        return d;
    }
    if (auto d = tryOpenDup<DrFlacDecoder>(fd.get())) {
        return d;
    }
    if (auto d = tryOpenDup<DrMp3Decoder>(fd.get())) {
        return d;
    }
    return nullptr;
}

AudioFileProbe probeAudioFd(ScopedFd fd) {
    AudioFileProbe probe{};
    if (!fd.valid()) {
        return probe;
    }
    const SniffedCodec guess = sniffMagic(fd.get());
    if (guess == SniffedCodec::Flac) {
        struct FlacMetaCtx {
            FdStreamState stream;
            AudioFileProbe* probe = nullptr;
        } ctx;
        ctx.stream.fd = std::move(fd);
        ctx.probe = &probe;
        if (!ctx.stream.initSize()) {
            return probe;
        }
        auto flacRead = [](void* pUser, void* pOut, size_t bytes) -> size_t {
            return static_cast<FlacMetaCtx*>(pUser)->stream.readAtCursor(pOut, bytes);
        };
        auto flacSeek = [](void* pUser, int offset, drflac_seek_origin origin) -> drflac_bool32 {
            const int stdOrigin = (origin == DRFLAC_SEEK_SET) ? 0 : (origin == DRFLAC_SEEK_CUR ? 1 : 2);
            return static_cast<FlacMetaCtx*>(pUser)->stream.seekFrom(offset, stdOrigin) ? DRFLAC_TRUE : DRFLAC_FALSE;
        };
        auto flacTell = [](void* pUser, drflac_int64* pCursor) -> drflac_bool32 {
            if (!pCursor) return DRFLAC_FALSE;
            *pCursor = static_cast<FlacMetaCtx*>(pUser)->stream.cursor;
            return DRFLAC_TRUE;
        };
        auto flacMeta = [](void* pUser, drflac_metadata* pMeta) {
            onFlacMeta(static_cast<FlacMetaCtx*>(pUser)->probe, pMeta);
        };
        drflac* flac = drflac_open_with_metadata(flacRead, flacSeek, flacTell, flacMeta, &ctx, nullptr);
        if (flac) {
            if (validAudioMeta(flac->sampleRate, flac->channels)) {
                probe.valid = true;
                probe.sampleRateHz = flac->sampleRate;
                probe.channels = flac->channels;
                probe.nativeBitDepth = flac->bitsPerSample;
                probe.totalFrames = static_cast<int64_t>(flac->totalPCMFrameCount);
                probe.durationMs = (probe.sampleRateHz > 0)
                    ? (probe.totalFrames * 1000LL) / static_cast<int64_t>(probe.sampleRateHz)
                    : 0;
                probe.isLossless = true;
                probe.codecName = "FLAC";
            }
            drflac_close(flac);
        }
        return probe;
    }

    if (guess == SniffedCodec::Mp3) {
        FdStreamState stream;
        stream.fd = std::move(fd);
        stream.probeTarget = &probe;
        if (!stream.initSize()) {
            return probe;
        }
        auto mp3Read = [](void* pUser, void* pOut, size_t bytes) -> size_t {
            return static_cast<FdStreamState*>(pUser)->readAtCursor(pOut, bytes);
        };
        auto mp3Seek = [](void* pUser, int offset, drmp3_seek_origin origin) -> drmp3_bool32 {
            const int stdOrigin = (origin == DRMP3_SEEK_SET) ? 0 : (origin == DRMP3_SEEK_CUR ? 1 : 2);
            return static_cast<FdStreamState*>(pUser)->seekFrom(offset, stdOrigin) ? DRMP3_TRUE : DRMP3_FALSE;
        };
        auto mp3Tell = [](void* pUser, drmp3_int64* pCursor) -> drmp3_bool32 {
            if (!pCursor) return DRMP3_FALSE;
            *pCursor = static_cast<FdStreamState*>(pUser)->cursor;
            return DRMP3_TRUE;
        };
        drmp3 mp3{};
        if (drmp3_init(&mp3, mp3Read, mp3Seek, mp3Tell, onMp3Meta, &stream, nullptr)) {
            if (validAudioMeta(mp3.sampleRate, mp3.channels)) {
                if (mp3.delayInPCMFrames == 0 && mp3.paddingInPCMFrames == 0 && stream.hasItunGapless) {
                    mp3.delayInPCMFrames = stream.parsedItunDelay;
                    mp3.paddingInPCMFrames = stream.parsedItunPadding;
                }
                int64_t total = static_cast<int64_t>(drmp3_get_pcm_frame_count(&mp3));
                const uint64_t trim = static_cast<uint64_t>(mp3.delayInPCMFrames) +
                                      static_cast<uint64_t>(mp3.paddingInPCMFrames);
                if (total > 0 && static_cast<uint64_t>(total) > trim) {
                    total -= static_cast<int64_t>(trim);
                }
                probe.valid = true;
                probe.sampleRateHz = mp3.sampleRate;
                probe.channels = mp3.channels;
                probe.nativeBitDepth = 0;
                probe.totalFrames = total;
                probe.durationMs = (probe.sampleRateHz > 0)
                    ? (probe.totalFrames * 1000LL) / static_cast<int64_t>(probe.sampleRateHz)
                    : 0;
                probe.isLossless = false;
                probe.codecName = "MP3";
            }
            drmp3_uninit(&mp3);
        }
        return probe;
    }

    auto dec = openDecoderFromFd(std::move(fd));
    if (dec) {
        probe.valid = true;
        probe.sampleRateHz = dec->sampleRate();
        probe.channels = dec->channels();
        probe.nativeBitDepth = dec->nativeBitDepth();
        probe.totalFrames = dec->totalFrames();
        probe.durationMs = (probe.sampleRateHz > 0)
            ? (probe.totalFrames * 1000LL) / static_cast<int64_t>(probe.sampleRateHz)
            : 0;
        probe.isLossless = dec->isLossless();
        probe.codecName = dec->codecName();
    }
    return probe;
}

} // namespace apexamp::decoder
