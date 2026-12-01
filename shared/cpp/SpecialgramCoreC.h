#pragma once
#include <stddef.h>

#ifdef __cplusplus
extern "C" {
#endif

// Returned strings are owned by the core and remain valid until the next
// sg_* call on the same thread. Callers must copy them before another call.
const char* sg_sanitize_diagnostic_request(const char* request);
const char* sg_user_status_label(int category);
unsigned long long sg_story_retry_after_ms(const char* message, unsigned long long fallback_ms);
const char* sg_encode_video_shape(const char* shape);
const char* sg_decode_video_shape(const char* caption);
const char* sg_normalize_video_shape(const char* shape);
const char* sg_decode_video_shape_metadata(const unsigned char* bytes, size_t size);
size_t sg_encode_video_shape_metadata(const char* shape, unsigned char* output, size_t capacity);

#ifdef __cplusplus
}
#endif
