#include "SpecialgramCoreC.h"
#include "SpecialgramCore.h"

#include <string>

namespace {
thread_local std::string result;
}

extern "C" const char* sg_sanitize_diagnostic_request(const char* request) {
    try {
        result = specialgram::sanitizeDiagnosticRequest(request == nullptr ? "" : request);
    } catch (...) {
        result = "UnknownRequest";
    }
    return result.c_str();
}

extern "C" unsigned long long sg_story_retry_after_ms(
        const char* message, unsigned long long fallback_ms) {
    try {
        return static_cast<unsigned long long>(specialgram::storyRetryAfterMs(
            message == nullptr ? "" : message, static_cast<std::uint64_t>(fallback_ms)));
    } catch (...) {
        return fallback_ms;
    }
}

extern "C" int sg_compare_message_order(
        int first_date, long long first_id, int second_date, long long second_id) {
    return specialgram::compareMessageOrder(
        first_date, static_cast<std::int64_t>(first_id),
        second_date, static_cast<std::int64_t>(second_id));
}

extern "C" int sg_compare_story_order(
        int first_date, int first_story_id, int second_date, int second_story_id) {
    return specialgram::compareStoryOrder(
        first_date, first_story_id, second_date, second_story_id);
}

extern "C" int sg_compare_story_group_order(
        int first_unread, int first_latest_date, long long first_chat_id,
        int second_unread, int second_latest_date, long long second_chat_id) {
    return specialgram::compareStoryGroupOrder(
        first_unread != 0, first_latest_date, static_cast<std::int64_t>(first_chat_id),
        second_unread != 0, second_latest_date, static_cast<std::int64_t>(second_chat_id));
}

extern "C" const char* sg_user_status_label(int category) {
    try {
        result = specialgram::userStatusLabel(category);
    } catch (...) {
        result = "давно не был(а) в сети";
    }
    return result.c_str();
}

extern "C" const char* sg_encode_video_shape(const char* shape) {
    try {
        result = specialgram::encodeVideoShape(shape == nullptr ? "circle" : shape);
    } catch (...) {
        result.clear();
    }
    return result.c_str();
}

extern "C" const char* sg_decode_video_shape(const char* caption) {
    try {
        result = specialgram::decodeVideoShape(caption == nullptr ? "" : caption);
    } catch (...) {
        result = "circle";
    }
    return result.c_str();
}

extern "C" size_t sg_encode_video_shape_metadata(
        const char* shape, unsigned char* output, size_t capacity) {
    try {
        const std::vector<unsigned char> encoded =
            specialgram::encodeVideoShapeMetadata(shape == nullptr ? "" : shape);
        if (output != nullptr && capacity >= encoded.size()) {
            for (size_t i = 0; i < encoded.size(); ++i) output[i] = encoded[i];
        }
        return encoded.size();
    } catch (...) {
        return 0;
    }
}

extern "C" const char* sg_decode_video_shape_metadata(const unsigned char* bytes, size_t size) {
    try {
        result = specialgram::decodeVideoShapeMetadata(bytes, size);
    } catch (...) {
        result = "circle";
    }
    return result.c_str();
}

extern "C" const char* sg_normalize_video_shape(const char* shape) {
    try {
        result = specialgram::normalizeVideoShape(shape == nullptr ? "" : shape);
    } catch (...) {
        result = "circle";
    }
    return result.c_str();
}
