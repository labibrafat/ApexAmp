#include "decoder/ArtworkExtractor.h"
#include "decoder/DrLibsDecoders.h"
#include "decoder/IDecoder.h"
#include "decoder/WaveformExtractor.h"
#include "engine/AudioEngine.h"
#include "output/OboeNormalDspSink.h"

#include <algorithm>
#include <jni.h>
#include <memory>
#include <string>
#include <vector>

namespace {

struct NativeContext {
    apexamp::engine::AudioEngine engine;
    apexamp::output::OboeNormalDspSink sink{engine};
    uint32_t lastTrackRateHz = 48000;
};

NativeContext* fromHandle(jlong handle) noexcept {
    return reinterpret_cast<NativeContext*>(handle);
}

jobject buildAudioTrackInfo(JNIEnv* env, const apexamp::engine::TrackMetadata& meta) {
    jclass cls = env->FindClass("com/labib/apexamp/nativebridge/AudioTrackInfo");
    if (!cls) {
        return nullptr;
    }
    jmethodID ctor = env->GetMethodID(cls, "<init>", "(IIIJZLjava/lang/String;)V");
    if (!ctor) {
        env->DeleteLocalRef(cls);
        return nullptr;
    }
    jstring codecStr = env->NewStringUTF(meta.codecName.c_str());
    jobject obj = env->NewObject(
        cls,
        ctor,
        static_cast<jint>(meta.sampleRateHz),
        static_cast<jint>(meta.channels),
        static_cast<jint>(meta.nativeBitDepth),
        static_cast<jlong>(meta.totalFrames),
        static_cast<jboolean>(meta.isLossless ? JNI_TRUE : JNI_FALSE),
        codecStr);
    env->DeleteLocalRef(codecStr);
    env->DeleteLocalRef(cls);
    return obj;
}

jstring safeNewUtf(JNIEnv* env, const std::string& s) {
    return env->NewStringUTF(s.c_str());
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativeCreate(JNIEnv*, jobject) {
    auto* ctx = new NativeContext();
    return reinterpret_cast<jlong>(ctx);
}

JNIEXPORT void JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativeDestroy(JNIEnv*, jobject, jlong handle) {
    auto* ctx = fromHandle(handle);
    if (!ctx) {
        return;
    }
    ctx->sink.close();
    ctx->engine.stopDecoding();
    delete ctx;
}

JNIEXPORT jobject JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativeOpenFd(
    JNIEnv* env,
    jobject,
    jlong handle,
    jint fd) {
    auto* ctx = fromHandle(handle);
    if (!ctx || fd < 0) {
        if (fd >= 0) ::close(fd);
        return nullptr;
    }

    const auto meta = ctx->engine.openFd(apexamp::decoder::ScopedFd(fd), 0, 0, 0);
    if (!meta.valid) {
        return nullptr;
    }
    ctx->lastTrackRateHz = meta.sampleRateHz;
    return buildAudioTrackInfo(env, meta);
}

JNIEXPORT jobject JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativeOpenFdRange(
    JNIEnv* env,
    jobject,
    jlong handle,
    jint fd,
    jlong startFrame,
    jlong endFrame,
    jlong trackToken) {
    auto* ctx = fromHandle(handle);
    if (!ctx || fd < 0) {
        if (fd >= 0) ::close(fd);
        return nullptr;
    }

    const auto meta = ctx->engine.openFd(
        apexamp::decoder::ScopedFd(fd),
        static_cast<int64_t>(startFrame),
        static_cast<int64_t>(endFrame),
        static_cast<int64_t>(trackToken));
    if (!meta.valid) {
        return nullptr;
    }
    ctx->lastTrackRateHz = meta.sampleRateHz;
    return buildAudioTrackInfo(env, meta);
}

JNIEXPORT jobject JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativePreloadNextFd(
    JNIEnv* env,
    jobject,
    jlong handle,
    jint fd,
    jlong startFrame,
    jlong endFrame,
    jlong trackToken) {
    auto* ctx = fromHandle(handle);
    if (!ctx || fd < 0) {
        if (fd >= 0) ::close(fd);
        return nullptr;
    }

    const auto meta = ctx->engine.preloadNextFd(
        apexamp::decoder::ScopedFd(fd),
        static_cast<int64_t>(startFrame),
        static_cast<int64_t>(endFrame),
        static_cast<int64_t>(trackToken));
    if (!meta.valid) {
        return nullptr;
    }
    return buildAudioTrackInfo(env, meta);
}

JNIEXPORT void JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativeClearNextTrack(JNIEnv*, jobject, jlong handle) {
    auto* ctx = fromHandle(handle);
    if (ctx) {
        ctx->engine.clearNextTrack();
    }
}

JNIEXPORT void JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativeSetCrossfadeMs(
    JNIEnv*,
    jobject,
    jlong handle,
    jint crossfadeMs) {
    auto* ctx = fromHandle(handle);
    if (ctx) {
        ctx->engine.setCrossfadeMs(static_cast<int32_t>(crossfadeMs));
    }
}

JNIEXPORT jbyteArray JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativeExtractWaveform(
    JNIEnv* env,
    jobject,
    jint fd,
    jlong startFrame,
    jlong endFrame,
    jint bucketCount) {
    if (fd < 0) {
        return nullptr;
    }
    const std::vector<uint8_t> peaks = apexamp::decoder::extractWaveformPeaks(
        apexamp::decoder::ScopedFd(fd),
        static_cast<int64_t>(startFrame),
        static_cast<int64_t>(endFrame),
        static_cast<int32_t>(bucketCount));
    if (peaks.empty()) {
        return nullptr;
    }
    jbyteArray out = env->NewByteArray(static_cast<jsize>(peaks.size()));
    if (!out) {
        return nullptr;
    }
    env->SetByteArrayRegion(
        out,
        0,
        static_cast<jsize>(peaks.size()),
        reinterpret_cast<const jbyte*>(peaks.data()));
    return out;
}

JNIEXPORT jbyteArray JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativeExtractArtwork(
    JNIEnv* env,
    jobject,
    jint fd) {
    if (fd < 0) {
        return nullptr;
    }
    const std::vector<uint8_t> art = apexamp::decoder::extractEmbeddedArtwork(
        apexamp::decoder::ScopedFd(fd));
    if (art.empty()) {
        return nullptr;
    }
    jbyteArray out = env->NewByteArray(static_cast<jsize>(art.size()));
    if (!out) {
        return nullptr;
    }
    env->SetByteArrayRegion(
        out,
        0,
        static_cast<jsize>(art.size()),
        reinterpret_cast<const jbyte*>(art.data()));
    return out;
}

JNIEXPORT jobject JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativeProbeFile(
    JNIEnv* env,
    jobject,
    jint fd) {
    if (fd < 0) {
        return nullptr;
    }
    const auto probe = apexamp::decoder::probeAudioFd(apexamp::decoder::ScopedFd(fd));
    if (!probe.valid) {
        return nullptr;
    }

    jclass cls = env->FindClass("com/labib/apexamp/nativebridge/AudioFileProbeResult");
    if (!cls) {
        return nullptr;
    }
    jmethodID ctor = env->GetMethodID(
        cls,
        "<init>",
        "(IIIJJZLjava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;IIIFFZZ)V");
    if (!ctor) {
        env->DeleteLocalRef(cls);
        return nullptr;
    }

    jstring jCodec = safeNewUtf(env, probe.codecName);
    jstring jTitle = safeNewUtf(env, probe.title);
    jstring jArtist = safeNewUtf(env, probe.artist);
    jstring jAlbumArtist = safeNewUtf(env, probe.albumArtist);
    jstring jAlbum = safeNewUtf(env, probe.album);
    jstring jGenre = safeNewUtf(env, probe.genre);

    jobject obj = env->NewObject(
        cls,
        ctor,
        static_cast<jint>(probe.sampleRateHz),
        static_cast<jint>(probe.channels),
        static_cast<jint>(probe.nativeBitDepth),
        static_cast<jlong>(probe.totalFrames),
        static_cast<jlong>(probe.durationMs),
        static_cast<jboolean>(probe.isLossless ? JNI_TRUE : JNI_FALSE),
        jCodec,
        jTitle,
        jArtist,
        jAlbumArtist,
        jAlbum,
        jGenre,
        static_cast<jint>(probe.year),
        static_cast<jint>(probe.trackNumber),
        static_cast<jint>(probe.discNumber),
        static_cast<jfloat>(probe.replayGainTrackDb),
        static_cast<jfloat>(probe.replayGainAlbumDb),
        static_cast<jboolean>(probe.hasReplayGainTrack ? JNI_TRUE : JNI_FALSE),
        static_cast<jboolean>(probe.hasReplayGainAlbum ? JNI_TRUE : JNI_FALSE));

    env->DeleteLocalRef(jCodec);
    env->DeleteLocalRef(jTitle);
    env->DeleteLocalRef(jArtist);
    env->DeleteLocalRef(jAlbumArtist);
    env->DeleteLocalRef(jAlbum);
    env->DeleteLocalRef(jGenre);
    env->DeleteLocalRef(cls);
    return obj;
}

JNIEXPORT jboolean JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativePlay(JNIEnv*, jobject, jlong handle) {
    auto* ctx = fromHandle(handle);
    if (!ctx) {
        return JNI_FALSE;
    }
    return ctx->sink.start(ctx->lastTrackRateHz) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativePause(JNIEnv*, jobject, jlong handle) {
    auto* ctx = fromHandle(handle);
    if (ctx) {
        ctx->sink.pause();
    }
}

JNIEXPORT void JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativeStop(JNIEnv*, jobject, jlong handle) {
    auto* ctx = fromHandle(handle);
    if (ctx) {
        ctx->sink.close();
        ctx->engine.stopDecoding();
    }
}

JNIEXPORT void JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativeSeekToFrame(
    JNIEnv*,
    jobject,
    jlong handle,
    jlong frameIndex) {
    auto* ctx = fromHandle(handle);
    if (ctx) {
        ctx->engine.seekToFrame(static_cast<int64_t>(frameIndex));
    }
}

JNIEXPORT void JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativeUpdateDspSnapshot(
    JNIEnv* env,
    jobject,
    jlong handle,
    jfloat preampDb,
    jboolean eqBypassed,
    jintArray bandTypes,
    jfloatArray freqsHz,
    jfloatArray qs,
    jfloatArray gainsDb,
    jbooleanArray enabled) {
    auto* ctx = fromHandle(handle);
    if (!ctx || !bandTypes || !freqsHz || !qs || !gainsDb || !enabled) {
        return;
    }

    const jsize count = env->GetArrayLength(bandTypes);
    if (count <= 0) {
        return;
    }
    const uint32_t uCount = static_cast<uint32_t>(count);
    std::vector<int32_t> typesVec(uCount);
    std::vector<float> freqsVec(uCount);
    std::vector<float> qsVec(uCount);
    std::vector<float> gainsVec(uCount);
    std::vector<jboolean> enabledRaw(uCount);

    env->GetIntArrayRegion(bandTypes, 0, count, typesVec.data());
    env->GetFloatArrayRegion(freqsHz, 0, count, freqsVec.data());
    env->GetFloatArrayRegion(qs, 0, count, qsVec.data());
    env->GetFloatArrayRegion(gainsDb, 0, count, gainsVec.data());
    env->GetBooleanArrayRegion(enabled, 0, count, enabledRaw.data());

    bool enabledBool[10]{};
    const uint32_t maxCopy = std::min<uint32_t>(uCount, 10);
    for (uint32_t i = 0; i < maxCopy; ++i) {
        enabledBool[i] = (enabledRaw[i] == JNI_TRUE);
    }

    ctx->engine.updateDsp(
        static_cast<double>(preampDb),
        eqBypassed == JNI_TRUE,
        typesVec.data(),
        freqsVec.data(),
        qsVec.data(),
        gainsVec.data(),
        enabledBool,
        maxCopy);
}

JNIEXPORT void JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativeSetDuckGain(
    JNIEnv*,
    jobject,
    jlong handle,
    jfloat targetDuckGain) {
    auto* ctx = fromHandle(handle);
    if (ctx) {
        ctx->engine.setDuckGain(static_cast<float>(targetDuckGain));
    }
}

JNIEXPORT void JNICALL
Java_com_labib_apexamp_nativebridge_NativeAudioBridge_nativePollTelemetry(
    JNIEnv* env,
    jobject,
    jlong handle,
    jobject outTelemetry) {
    auto* ctx = fromHandle(handle);
    if (!ctx || !outTelemetry) {
        return;
    }
    ctx->sink.refreshTelemetry();
    const auto t = ctx->engine.pollTelemetry();

    jclass cls = env->GetObjectClass(outTelemetry);
    if (!cls) {
        return;
    }
    env->SetLongField(outTelemetry, env->GetFieldID(cls, "positionMs", "J"), static_cast<jlong>(t.positionMs));
    env->SetLongField(outTelemetry, env->GetFieldID(cls, "durationMs", "J"), static_cast<jlong>(t.durationMs));
    env->SetBooleanField(outTelemetry, env->GetFieldID(cls, "reachedEof", "Z"), t.reachedEof ? JNI_TRUE : JNI_FALSE);
    env->SetIntField(outTelemetry, env->GetFieldID(cls, "sourceSampleRateHz", "I"), static_cast<jint>(t.sourceSampleRateHz));
    env->SetIntField(outTelemetry, env->GetFieldID(cls, "sourceChannels", "I"), static_cast<jint>(t.sourceChannels));
    env->SetIntField(outTelemetry, env->GetFieldID(cls, "sourceBitDepth", "I"), static_cast<jint>(t.sourceBitDepth));
    env->SetIntField(outTelemetry, env->GetFieldID(cls, "outputSampleRateHz", "I"), static_cast<jint>(t.outputSampleRateHz));
    env->SetIntField(outTelemetry, env->GetFieldID(cls, "actualSharingMode", "I"), static_cast<jint>(t.actualSharingMode));
    env->SetIntField(outTelemetry, env->GetFieldID(cls, "xrunCount", "I"), static_cast<jint>(t.xrunCount));
    env->SetLongField(outTelemetry, env->GetFieldID(cls, "currentTrackToken", "J"), static_cast<jlong>(t.currentTrackToken));
    env->SetBooleanField(outTelemetry, env->GetFieldID(cls, "nextDeckPreloaded", "Z"), t.nextDeckPreloaded ? JNI_TRUE : JNI_FALSE);
    env->SetIntField(outTelemetry, env->GetFieldID(cls, "crossfadeMs", "I"), static_cast<jint>(t.crossfadeMs));
    env->DeleteLocalRef(cls);
}

} // extern "C"
