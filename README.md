# ApexAmp

An Android audio player built with **Kotlin**, **Jetpack Compose**, and a custom **C++ / Oboe** native DSP engine, focused on smooth playback and tactile audio controls.

> **Status:** Active work in progress. Screenshots and an initial preview APK will be added once the core UI pass is wrapped up.

## Highlights

- **Now Playing UI:** Swipeable album artwork, dynamic artwork-tinted backdrop, and slide-up queue sheet.
- **Equalizer & Signal Path:** Fader bank, rotary controls, live frequency-response curve, and a signal-path visualizer.
- **Synced Lyrics:** Dedicated lyrics view synced with playback state.
- **Custom Native Audio Engine:** Low-latency Oboe output with gapless dual-deck playback, crossfade, state-variable biquad EQ filters, and lock-free parameter updates.
- **Background Playback:** Media service integration for system controls and uninterrupted listening.

## Architecture

ApexAmp is organized as a multi-module Gradle (Kotlin DSL) project:

```text
ApexAmp/
├── app/                 # Jetpack Compose UI (nowplaying, eq, lyrics, shell, theme) & Media service
├── core/audio-native/   # C++ / JNI audio engine (Oboe sink, dr_libs FLAC/MP3/WAV decoders,
│                        #   SVF biquad DSP pipeline, SPSC ring buffer, triple-buffer state)
├── core/library/        # Local music library indexing, metadata, and persistence schemas
└── feature/library/     # Library browsing UI feature module
```

The native engine includes standalone C++ tests in `core/audio-native/src/test/cpp/` covering zero-allocation real-time paths (`RtZeroAllocTest`), dual-deck gapless/crossfade transitions, SVF filter response, limiter DSP, and triple-buffer concurrency.

## Tech Stack

- **UI & App:** Kotlin, Jetpack Compose, Material 3
- **Native Audio:** C++, JNI, Google Oboe, `dr_libs` (`dr_flac`, `dr_mp3`, `dr_wav`), CMake
- **Build:** Gradle (Kotlin DSL), multi-module setup

## Building from Source

1. Open the project in **Android Studio** (with Android NDK & CMake installed for `:core:audio-native`).
2. Run the `app` configuration, or build a debug APK from the terminal:

```bash
./gradlew assembleDebug
```

## License

Released under the [MIT License](LICENSE).