#pragma once

#include "decoder/IDecoder.h"

#include <memory>

namespace apexamp::decoder {

// Sniffs magic bytes on the file descriptor (via pread) and creates a validated decoder
// for WAV, MP3, or FLAC. Returns nullptr if unsupported or malformed.
std::unique_ptr<IDecoder> openDecoderFromFd(ScopedFd fd);

// Probes audio stream parameters plus embedded Vorbis Comment / ID3 metadata tags
// without leaving the file descriptor open.
AudioFileProbe probeAudioFd(ScopedFd fd);

} // namespace apexamp::decoder
