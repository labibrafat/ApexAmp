#pragma once

#include "decoder/IDecoder.h"

#include <cstdint>
#include <vector>

namespace apexamp::decoder {

// Extracts embedded cover artwork bytes (preferring FLAC PICTURE type 3 Front Cover)
// using pread/lseek on a duplicated/detached SAF file descriptor. Returns empty if none found.
std::vector<uint8_t> extractEmbeddedArtwork(ScopedFd fd);

} // namespace apexamp::decoder
