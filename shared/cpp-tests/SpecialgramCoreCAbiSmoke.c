#include "SpecialgramCoreC.h"

#include <assert.h>
#include <string.h>

int main(void) {
    assert(strcmp(sg_sanitize_diagnostic_request("Send-Message"), "SendMessage") == 0);
    assert(strcmp(sg_user_status_label(0), "в сети") == 0);
    assert(sg_story_retry_after_ms("retry after 7", 60000ULL) == 7000ULL);
    assert(sg_story_retry_after_ms("retry after\n7", 60000ULL) == 7000ULL);
    assert(sg_story_retry_after_ms("retry after7", 60000ULL) == 60000ULL);
    assert(sg_story_retry_after_ms("retry after7 FLOOD_WAIT_3", 60000ULL) == 3000ULL);
    assert(sg_compare_message_order(100, 10, 100, 20) == -1);
    assert(sg_compare_story_order(100, 1, 100, 2) == -1);
    assert(sg_compare_story_group_order(1, 10, 5, 0, 99, 1) == -1);
    assert(strcmp(sg_normalize_video_shape("heart"), "heart") == 0);
    assert(strcmp(sg_normalize_video_shape("unknown"), "circle") == 0);

    const char* encoded = sg_encode_video_shape("star");
    assert(encoded != NULL);
    assert(strcmp(sg_decode_video_shape(encoded), "star") == 0);

    unsigned char metadata[128];
    const size_t required = sg_encode_video_shape_metadata("hexagon", NULL, 0);
    assert(required > 0 && required <= sizeof(metadata));
    assert(sg_encode_video_shape_metadata("hexagon", metadata, sizeof(metadata)) == required);
    assert(strcmp(sg_decode_video_shape_metadata(metadata, required), "hexagon") == 0);
    assert(sg_encode_video_shape_metadata("circle", NULL, 0) == 0);
    return 0;
}
