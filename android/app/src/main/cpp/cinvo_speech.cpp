#include <jni.h>
#include <string>
#include <vector>
#include "whisper.h"

extern "C" JNIEXPORT jlong JNICALL
Java_id_zevo_cinvo_WhisperNative_open(JNIEnv *env, jobject, jstring path) {
    const char *p = env->GetStringUTFChars(path, nullptr);
    if (!p) return 0;
    auto params = whisper_context_default_params();
    params.use_gpu = false;
    auto *ctx = whisper_init_from_file_with_params(p, params);
    env->ReleaseStringUTFChars(path, p);
    return reinterpret_cast<jlong>(ctx);
}
extern "C" JNIEXPORT void JNICALL
Java_id_zevo_cinvo_WhisperNative_close(JNIEnv *, jobject, jlong ptr) {
    if (ptr) whisper_free(reinterpret_cast<whisper_context *>(ptr));
}
extern "C" JNIEXPORT jobjectArray JNICALL
Java_id_zevo_cinvo_WhisperNative_transcribe(JNIEnv *env, jobject, jlong ptr, jfloatArray samples, jstring language) {
    if (!ptr || !samples || !language) return nullptr;
    auto *ctx = reinterpret_cast<whisper_context *>(ptr);
    const char *lang = env->GetStringUTFChars(language, nullptr);
    if (!lang) return nullptr;
    auto *pcm = env->GetFloatArrayElements(samples, nullptr);
    if (!pcm) { env->ReleaseStringUTFChars(language, lang); return nullptr; }
    auto params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = 2;
    params.print_realtime = false;
    params.print_progress = false;
    params.print_timestamps = false;
    params.print_special = false;
    params.translate = false;
    params.no_context = true;
    params.language = lang;
    params.detect_language = false;
    int result = whisper_full(ctx, params, pcm, env->GetArrayLength(samples));
    env->ReleaseFloatArrayElements(samples, pcm, JNI_ABORT);
    env->ReleaseStringUTFChars(language, lang);
    if (result != 0) return nullptr;
    const char *detected = whisper_lang_str(whisper_full_lang_id(ctx));
    jclass stringClass = env->FindClass("java/lang/String");
    int count = whisper_full_n_segments(ctx);
    auto arr = env->NewObjectArray(1 + count * 3, stringClass, nullptr);
    auto set = [&](int i, const std::string &value) {
        jstring item = env->NewStringUTF(value.c_str());
        env->SetObjectArrayElement(arr, i, item);
        env->DeleteLocalRef(item);
    };
    set(0, detected ? detected : "");
    for (int i = 0; i < count; ++i) {
        set(1 + i * 3, std::to_string(whisper_full_get_segment_t0(ctx, i) * 10));
        set(2 + i * 3, std::to_string(whisper_full_get_segment_t1(ctx, i) * 10));
        const char *text = whisper_full_get_segment_text(ctx, i);
        set(3 + i * 3, text ? text : "");
    }
    return arr;
}
