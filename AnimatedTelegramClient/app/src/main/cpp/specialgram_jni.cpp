#include <jni.h>
#include <cstddef>
#include <limits>
#include "SpecialgramCoreC.h"

extern "C" JNIEXPORT jstring JNICALL
Java_com_dikster_specialgram_NativeCore_nativeSanitizeDiagnosticRequest(
        JNIEnv* env, jclass, jstring request) {
    const char* chars = request == nullptr ? nullptr : env->GetStringUTFChars(request, nullptr);
    const char* result = sg_sanitize_diagnostic_request(chars);
    if (chars != nullptr) env->ReleaseStringUTFChars(request, chars);
    return env->NewStringUTF(result == nullptr ? "UnknownRequest" : result);
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_dikster_specialgram_NativeCore_nativeStoryRetryAfterMs(
        JNIEnv* env, jclass, jstring message, jlong fallbackMs) {
    const char* chars = message == nullptr ? nullptr : env->GetStringUTFChars(message, nullptr);
    const auto parsed = sg_story_retry_after_ms(
            chars, fallbackMs < 0 ? 0ULL : static_cast<unsigned long long>(fallbackMs));
    if (chars != nullptr) env->ReleaseStringUTFChars(message, chars);
    const auto maxValue = static_cast<unsigned long long>(std::numeric_limits<jlong>::max());
    return static_cast<jlong>(parsed > maxValue ? maxValue : parsed);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_dikster_specialgram_NativeCore_nativeCompareMessageOrder(
        JNIEnv*, jclass, jint firstDate, jlong firstId, jint secondDate, jlong secondId) {
    return static_cast<jint>(sg_compare_message_order(
            firstDate, static_cast<long long>(firstId),
            secondDate, static_cast<long long>(secondId)));
}

extern "C" JNIEXPORT jint JNICALL
Java_com_dikster_specialgram_NativeCore_nativeCompareStoryOrder(
        JNIEnv*, jclass, jint firstDate, jint firstStoryId,
        jint secondDate, jint secondStoryId) {
    return static_cast<jint>(sg_compare_story_order(
            firstDate, firstStoryId, secondDate, secondStoryId));
}

extern "C" JNIEXPORT jint JNICALL
Java_com_dikster_specialgram_NativeCore_nativeCompareStoryGroupOrder(
        JNIEnv*, jclass, jboolean firstUnread, jint firstLatestDate, jlong firstChatId,
        jboolean secondUnread, jint secondLatestDate, jlong secondChatId) {
    return static_cast<jint>(sg_compare_story_group_order(
            firstUnread ? 1 : 0, firstLatestDate, static_cast<long long>(firstChatId),
            secondUnread ? 1 : 0, secondLatestDate, static_cast<long long>(secondChatId)));
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_dikster_specialgram_NativeCore_nativeUserStatusLabel(
        JNIEnv* env, jclass, jint category) {
    const char* result = sg_user_status_label(static_cast<int>(category));
    return env->NewStringUTF(result == nullptr ? "давно не был(а) в сети" : result);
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

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_dikster_specialgram_NativeCore_nativeEncodeVideoShapeMetadata(
        JNIEnv* env, jclass, jstring shape) {
    const char* chars = shape == nullptr ? nullptr : env->GetStringUTFChars(shape, nullptr);
    const std::size_t required = sg_encode_video_shape_metadata(chars, nullptr, 0);
    if (required > static_cast<std::size_t>(std::numeric_limits<jsize>::max())) {
        if (chars != nullptr) env->ReleaseStringUTFChars(shape, chars);
        return nullptr;
    }
    jbyteArray result = env->NewByteArray(static_cast<jsize>(required));
    if (result == nullptr || required == 0) {
        if (chars != nullptr) env->ReleaseStringUTFChars(shape, chars);
        return result;
    }
    jbyte* output = env->GetByteArrayElements(result, nullptr);
    if (output == nullptr) {
        if (chars != nullptr) env->ReleaseStringUTFChars(shape, chars);
        return nullptr;
    }
    const std::size_t written = sg_encode_video_shape_metadata(
            chars, reinterpret_cast<unsigned char*>(output), required);
    env->ReleaseByteArrayElements(result, output, written == required ? 0 : JNI_ABORT);
    if (chars != nullptr) env->ReleaseStringUTFChars(shape, chars);
    return written == required ? result : nullptr;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_dikster_specialgram_NativeCore_nativeDecodeVideoShapeMetadata(
        JNIEnv* env, jclass, jbyteArray metadata) {
    if (metadata == nullptr) return env->NewStringUTF("circle");
    const jsize length = env->GetArrayLength(metadata);
    jbyte* bytes = env->GetByteArrayElements(metadata, nullptr);
    if (bytes == nullptr) return nullptr;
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
