#include <jni.h>
#include <cstddef>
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
Java_com_dikster_specialgram_NativeCore_nativeDecodeVideoShapeMetadata(
        JNIEnv* env, jclass, jbyteArray metadata) {
    if (metadata == nullptr) return env->NewStringUTF("circle");
    const jsize length = env->GetArrayLength(metadata);
    jbyte* bytes = env->GetByteArrayElements(metadata, nullptr);
    if (bytes == nullptr) return env->NewStringUTF("circle");
    const char* decoded = sg_decode_video_shape_metadata(
            reinterpret_cast<const unsigned char*>(bytes),
            static_cast<std::size_t>(length));
    jstring result = env->NewStringUTF(decoded == nullptr ? "circle" : decoded);
    env->ReleaseByteArrayElements(metadata, bytes, JNI_ABORT);
    return result;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_dikster_specialgram_NativeCore_nativeNormalizeVideoShape(
        JNIEnv* env, jclass, jstring shape) {
    const char* chars = shape == nullptr ? nullptr : env->GetStringUTFChars(shape, nullptr);
    const char* result = sg_normalize_video_shape(chars);
    if (chars != nullptr) env->ReleaseStringUTFChars(shape, chars);
    return env->NewStringUTF(result == nullptr ? "circle" : result);
}
