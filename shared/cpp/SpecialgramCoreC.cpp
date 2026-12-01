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
