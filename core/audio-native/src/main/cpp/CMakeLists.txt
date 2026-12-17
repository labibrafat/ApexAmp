cmake_minimum_required(VERSION 3.22.1)
project(apexamp_native LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

add_library(apexamp_dsp_core STATIC
    dsp/SvfBiquadFilter.cpp
    dsp/DspPipeline.cpp
    decoder/DrLibsDecoders.cpp
    decoder/ArtworkExtractor.cpp
    decoder/WaveformExtractor.cpp
    engine/AudioEngine.cpp
)

target_include_directories(apexamp_dsp_core
    PUBLIC
        ${CMAKE_CURRENT_SOURCE_DIR}
    SYSTEM PUBLIC
        ${CMAKE_CURRENT_SOURCE_DIR}/third_party/dr_libs
)

# IEEE-754 compliant optimization flags (strictly NO global -ffast-math)
target_compile_options(apexamp_dsp_core PRIVATE
    -O3
    -Wall
    -Wextra
    -Werror=return-type
)

if(ANDROID)
    find_package(oboe REQUIRED CONFIG)
    find_library(log-lib log)

    add_library(apexamp_native SHARED
        output/OboeNormalDspSink.cpp
        jni/NativeAudioBridge.cpp
    )

    target_compile_options(apexamp_native PRIVATE
        -O3
        -Wall
        -Wextra
        -Werror=return-type
    )

    target_link_libraries(apexamp_native PRIVATE
        apexamp_dsp_core
        oboe::oboe
        ${log-lib}
    )
endif()
