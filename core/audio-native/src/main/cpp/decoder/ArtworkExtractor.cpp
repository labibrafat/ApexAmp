#define DR_FLAC_NO_STDIO
#include "dr_flac.h"

#include "decoder/ArtworkExtractor.h"

#include <algorithm>
#include <array>
#include <cerrno>
#include <cstring>
#include <sys/stat.h>
#include <unistd.h>

namespace apexamp::decoder {
namespace {

constexpr size_t kMaxArtworkBytes = 8 * 1024 * 1024; // 8 MiB sanity cap

struct ArtFdStream {
    ScopedFd fd;
    int64_t cursor = 0;
    int64_t fileSize = 0;
    std::vector<uint8_t> bestPicture;
    uint32_t bestPriority = 0; // 2 = Front Cover (type 3), 1 = any other valid picture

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
        size_t total = 0;
        auto* out = static_cast<uint8_t*>(dst);
        while (total < bytesToRead) {
            const ssize_t n = ::pread(
                fd.get(),
                out + total,
                bytesToRead - total,
                static_cast<off_t>(cursor + static_cast<int64_t>(total)));
            if (n > 0) {
                total += static_cast<size_t>(n);
            } else if (n == 0) {
                break;
            } else if (errno != EINTR) {
                break;
            }
        }
        cursor += static_cast<int64_t>(total);
        return total;
    }

    bool seekFrom(int64_t offset, int origin) noexcept {
        int64_t next = cursor;
        if (origin == 0) next = offset;
        else if (origin == 1) next = cursor + offset;
        else if (origin == 2) next = fileSize + offset;
        else return false;
        if (next < 0 || next > fileSize) return false;
        cursor = next;
        return true;
    }
};

void onFlacArtworkMeta(void* pUserData, drflac_metadata* pMetadata) {
    if (!pUserData || !pMetadata) return;
    if (pMetadata->type != DRFLAC_METADATA_BLOCK_TYPE_PICTURE) return;

    const auto& pic = pMetadata->data.picture;
    if (!pic.pPictureData || pic.pictureDataSize == 0 || pic.pictureDataSize > kMaxArtworkBytes) {
        return;
    }

    auto* ctx = static_cast<ArtFdStream*>(pUserData);
    const uint32_t priority = (pic.type == 3) ? 2u : 1u;
    if (priority > ctx->bestPriority) {
        ctx->bestPriority = priority;
        ctx->bestPicture.assign(pic.pPictureData, pic.pPictureData + pic.pictureDataSize);
    }
}

} // namespace

std::vector<uint8_t> extractEmbeddedArtwork(ScopedFd fd) {
    if (!fd.valid()) {
        return {};
    }
    std::array<uint8_t, 4> magic{};
    if (::pread(fd.get(), magic.data(), magic.size(), 0) < 4 ||
        std::memcmp(magic.data(), "fLaC", 4) != 0) {
        return {};
    }

    ArtFdStream stream;
    stream.fd = std::move(fd);
    if (!stream.initSize()) {
        return {};
    }

    auto onRead = [](void* u, void* out, size_t n) -> size_t {
        return static_cast<ArtFdStream*>(u)->readAtCursor(out, n);
    };
    auto onSeek = [](void* u, int off, drflac_seek_origin origin) -> drflac_bool32 {
        const int o = (origin == DRFLAC_SEEK_SET) ? 0 : (origin == DRFLAC_SEEK_CUR ? 1 : 2);
        return static_cast<ArtFdStream*>(u)->seekFrom(off, o) ? DRFLAC_TRUE : DRFLAC_FALSE;
    };
    auto onTell = [](void* u, drflac_int64* pCur) -> drflac_bool32 {
        if (!pCur) return DRFLAC_FALSE;
        *pCur = static_cast<ArtFdStream*>(u)->cursor;
        return DRFLAC_TRUE;
    };

    drflac* flac = drflac_open_with_metadata(onRead, onSeek, onTell, onFlacArtworkMeta, &stream, nullptr);
    if (flac) {
        drflac_close(flac);
    }
    return std::move(stream.bestPicture);
}

} // namespace apexamp::decoder
