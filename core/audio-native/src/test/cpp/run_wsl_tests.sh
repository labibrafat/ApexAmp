#!/usr/bin/env bash
set -euo pipefail

CPP_MAIN="/mnt/d/ApexAmp/core/audio-native/src/main/cpp"
CPP_TEST="/mnt/d/ApexAmp/core/audio-native/src/test/cpp"
GTEST_DIR="/tmp/apexamp-gtest-1.15.2"
BUILD_ROOT="/tmp/apexamp-native-tests"

if [ ! -d "$GTEST_DIR" ]; then
  git clone --depth 1 --branch v1.15.2 https://github.com/google/googletest.git "$GTEST_DIR"
fi

mkdir -p "$BUILD_ROOT/asan" "$BUILD_ROOT/tsan"

compile_suite() {
  local mode="$1"
  local flags="$2"
  local out_dir="$BUILD_ROOT/$mode"

  if [ ! -f "$out_dir/gtest-all.o" ]; then
    g++ -std=c++20 -O2 -g $flags -I"$GTEST_DIR/googletest/include" -I"$GTEST_DIR/googletest" \
      -c "$GTEST_DIR/googletest/src/gtest-all.cc" -o "$out_dir/gtest-all.o"
    g++ -std=c++20 -O2 -g $flags -I"$GTEST_DIR/googletest/include" -I"$GTEST_DIR/googletest" \
      -c "$GTEST_DIR/googletest/src/gtest_main.cc" -o "$out_dir/gtest_main.o"
  fi
  if [ ! -f "$out_dir/DrLibsDecoders.o" ] || [ "$CPP_MAIN/decoder/DrLibsDecoders.cpp" -nt "$out_dir/DrLibsDecoders.o" ]; then
    g++ -std=c++20 -O2 -g -Wall -Wextra -Werror=return-type $flags \
      -I"$CPP_MAIN" -isystem "$CPP_MAIN/third_party/dr_libs" \
      -c "$CPP_MAIN/decoder/DrLibsDecoders.cpp" -o "$out_dir/DrLibsDecoders.o"
  fi

  g++ -std=c++20 -O2 -g -Wall -Wextra -Werror=return-type $flags \
    -I"$CPP_MAIN" -isystem "$CPP_MAIN/third_party/dr_libs" \
    -I"$GTEST_DIR/googletest/include" -I"$GTEST_DIR/googletest" \
    "$CPP_MAIN/dsp/SvfBiquadFilter.cpp" \
    "$CPP_MAIN/dsp/DspPipeline.cpp" \
    "$CPP_MAIN/decoder/ArtworkExtractor.cpp" \
    "$CPP_MAIN/decoder/WaveformExtractor.cpp" \
    "$CPP_MAIN/engine/AudioEngine.cpp" \
    "$CPP_TEST/SvfFilterTest.cpp" \
    "$CPP_TEST/LimiterAndDspTest.cpp" \
    "$CPP_TEST/TripleBufferConcurrencyTest.cpp" \
    "$CPP_TEST/DecoderAndEngineTest.cpp" \
    "$CPP_TEST/DualDeckGaplessAndCrossfadeTest.cpp" \
    "$out_dir/DrLibsDecoders.o" \
    "$out_dir/gtest-all.o" \
    "$out_dir/gtest_main.o" \
    -pthread -o "$out_dir/runner"
  "$out_dir/runner"
}

echo "=== 1/3 ASan + UBSan Suite ==="
compile_suite "asan" "-fsanitize=address,undefined -fno-omit-frame-pointer"

echo "=== 2/3 TSan Suite ==="
compile_suite "tsan" "-fsanitize=thread -fno-omit-frame-pointer"

echo "=== 3/3 RT Zero-Allocation Suite ==="
g++ -std=c++20 -O2 -g -Wall -Wextra -Werror=return-type \
  -I"$CPP_MAIN" -isystem "$CPP_MAIN/third_party/dr_libs" \
  "$CPP_MAIN/dsp/SvfBiquadFilter.cpp" \
  "$CPP_MAIN/dsp/DspPipeline.cpp" \
  "$CPP_TEST/RtZeroAllocTest.cpp" \
  -o "$BUILD_ROOT/zero_alloc_tests"
"$BUILD_ROOT/zero_alloc_tests"
