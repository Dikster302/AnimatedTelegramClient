#include <jni.h>
#include "SpecialgramCoreC.h"

extern "C" JNIEXPORT jstring JNICALL
Java_com_dikster_specialgram_NativeCore_nativeSanitizeDiagnosticRequest(
        JNIEnv* env, jclass, jstring request) {
    const char* chars = request == nullptr ? nullptr : env->GetStringUTFChars(request, nullptr);
    const char* result = sg_sanitize_diagnostic_request(chars);
    if (chars != nullptr) env->ReleaseStringUTFChars(request, chars);
    return env->NewStringUTF(result == nullptr ? "UnknownRequest" : result);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_dikster_specialgram_NativeCore_nativeEncodeVideoShape(
        JNIEnv* env, jclass, jstring shape) {
    const char* chars = shape == nullptr ? nullptr : env->GetStringUTFChars(shape, nullptr);
    const char* result = sg_encode_video_shape(chars);
    if (chars != nullptr) env->ReleaseStringUTFChars(shape, chars);
    return env->NewStringUTF(result == nullptr ? "" : result);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_dikster_specialgram_NativeCore_nativeDecodeVideoShape(
        JNIEnv* env, jclass, jstring caption) {
    const char* chars = caption == nullptr ? nullptr : env->GetStringUTFChars(caption, nullptr);
    const char* result = sg_decode_video_shape(chars);
    if (chars != nullptr) env->ReleaseStringUTFChars(caption, chars);
    return env->NewStringUTF(result == nullptr ? "circle" : result);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_dikster_specialgram_NativeCore_nativeNormalizeVideoShape(
        JNIEnv* env, jclass, jstring shape) {
    const char* chars = shape == nullptr ? nullptr : env->GetStringUTFChars(shape, nullptr);
    const char* result = sg_normalize_video_shape(chars);
    if (chars != nullptr) env->ReleaseStringUTFChars(shape, chars);
    return env->NewStringUTF(result == nullptr ? "circle" : result);
}
