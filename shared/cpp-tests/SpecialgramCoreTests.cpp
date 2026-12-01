#include "SpecialgramCore.h"
#include "SpecialgramCoreC.h"

#include <cassert>
#include <string>
#include <vector>
#include <cstdint>
#include <limits>

static std::vector<unsigned char> makeMetadataBox(const std::string& shape) {
    const std::string payload = "SPECIALGRAM_VIDEONOTE_SHAPE:" + shape + ";";
    const std::uint32_t size = static_cast<std::uint32_t>(24 + payload.size());
    std::vector<unsigned char> bytes;
    bytes.push_back(static_cast<unsigned char>((size >> 24) & 0xff));
    bytes.push_back(static_cast<unsigned char>((size >> 16) & 0xff));
    bytes.push_back(static_cast<unsigned char>((size >> 8) & 0xff));
    bytes.push_back(static_cast<unsigned char>(size & 0xff));
    bytes.insert(bytes.end(), {'u', 'u', 'i', 'd'});
    const unsigned char userType[16] = {
        0x53,0x50,0x47,0x52,0x41,0x4D,0x56,0x4E,
        0x4F,0x54,0x45,0x53,0x48,0x41,0x50,0x45
    };
    bytes.insert(bytes.end(), userType, userType + 16);
    bytes.insert(bytes.end(), payload.begin(), payload.end());
    return bytes;
}

int main() {
    using specialgram::decodeVideoShape;
    using specialgram::encodeVideoShape;
    using specialgram::sanitizeDiagnosticRequest;

    assert(sanitizeDiagnosticRequest("Get_Chat-123") == "Get_Chat123");
    assert(sanitizeDiagnosticRequest("") == "UnknownRequest");
    assert(sanitizeDiagnosticRequest(std::string(80, 'a')).size() == 64);

    const char* shapes[] = {"circle", "square", "rounded", "heart", "star", "hexagon"};
    for (const char* shape : shapes) {
        const std::string encoded = encodeVideoShape(shape);
        assert(decodeVideoShape(encoded) == shape);
        assert(decodeVideoShape("caption:" + encoded + ":tail") == shape);
    }

    assert(decodeVideoShape(encodeVideoShape("not-a-shape")) == "circle");
    assert(decodeVideoShape("ordinary caption") == "circle");
    assert(decodeVideoShape("\xE2\x81\xA3\xE2\x80\x8B\xE2\x81\xA3") == "circle");

    // Exercise the stable C ABI and copy its thread-local return value immediately.
    const std::string cEncoded = sg_encode_video_shape("heart");
    assert(std::string(sg_decode_video_shape(cEncoded.c_str())) == "heart");
    assert(std::string(sg_sanitize_diagnostic_request("Send-Message")) == "SendMessage");
    assert(std::string(sg_decode_video_shape(nullptr)) == "circle");
    assert(std::string(sg_decode_video_shape(sg_encode_video_shape(nullptr))) == "circle");
    assert(sanitizeDiagnosticRequest("123") == "123");
    assert(specialgram::storyRetryAfterMs("Too Many Requests: retry after 200", 60000) == 200000);
    assert(specialgram::storyRetryAfterMs("FLOOD_WAIT_15", 60000) == 15000);
    assert(specialgram::storyRetryAfterMs("Too Many Requests: RETRY AFTER\t12", 60000) == 12000);
    assert(specialgram::storyRetryAfterMs("retry after\n12", 60000) == 12000);
    assert(specialgram::storyRetryAfterMs("retry after\r\n12", 60000) == 12000);
    assert(specialgram::storyRetryAfterMs("retry after12", 60000) == 60000);
    assert(specialgram::storyRetryAfterMs("retry after12 then FLOOD_WAIT_3", 60000) == 3000);
    assert(specialgram::storyRetryAfterMs("FLOOD_WAIT_x then retry after 4", 60000) == 4000);
    assert(specialgram::storyRetryAfterMs("flood_wait_0", 60000) == 0);
    assert(specialgram::storyRetryAfterMs("no retry information", 60000) == 60000);
    assert(specialgram::storyRetryAfterMs("retry after 999999999999999999999999", 60000) == std::numeric_limits<std::uint64_t>::max());
    assert(sg_story_retry_after_ms("retry after 2", 60000) == 2000);
    assert(sg_story_retry_after_ms(nullptr, 60000) == 60000);
    assert(specialgram::compareMessageOrder(100, 10, 101, 1) == -1);
    assert(specialgram::compareMessageOrder(101, 1, 100, 10) == 1);
    assert(specialgram::compareMessageOrder(100, 10, 100, 20) == -1);
    assert(specialgram::compareMessageOrder(100, 20, 100, 10) == 1);
    assert(specialgram::compareMessageOrder(100, 10, 100, 10) == 0);
    assert(specialgram::compareMessageOrder(100, 10, 100, -1) == -1);
    assert(specialgram::compareMessageOrder(100, -1, 100, 10) == 1);
    assert(specialgram::compareMessageOrder(100, -2, 100, -1) == 0);
    assert(sg_compare_message_order(100, 10, 100, 20) == -1);
    assert(specialgram::compareStoryOrder(100, 1, 101, 1) == -1);
    assert(specialgram::compareStoryOrder(101, 1, 100, 1) == 1);
    assert(specialgram::compareStoryOrder(100, 1, 100, 2) == -1);
    assert(specialgram::compareStoryOrder(100, 2, 100, 1) == 1);
    assert(specialgram::compareStoryOrder(100, 2, 100, 2) == 0);
    assert(specialgram::compareStoryGroupOrder(true, 10, 5, false, 99, 1) == -1);
    assert(specialgram::compareStoryGroupOrder(false, 99, 1, false, 10, 5) == -1);
    assert(specialgram::compareStoryGroupOrder(false, 10, 5, false, 10, 6) == -1);
    assert(specialgram::compareStoryGroupOrder(false, 10, 6, false, 10, 5) == 1);
    assert(specialgram::compareStoryGroupOrder(false, 10, 5, false, 10, 5) == 0);
    assert(sg_compare_story_order(100, 1, 100, 2) == -1);
    assert(sg_compare_story_group_order(1, 10, 5, 0, 99, 1) == -1);
    assert(specialgram::userStatusLabel(0) == "в сети");
    assert(specialgram::userStatusLabel(1) == "был(а) недавно");
    assert(specialgram::userStatusLabel(2) == "был(а) на этой неделе");
    assert(specialgram::userStatusLabel(3) == "был(а) в этом месяце");
    assert(specialgram::userStatusLabel(4) == "давно не был(а) в сети");
    assert(std::string(sg_user_status_label(0)) == "в сети");
    assert(std::string(sg_user_status_label(99)) == "давно не был(а) в сети");
    assert(specialgram::normalizeVideoShape("circle") == "circle");
    assert(specialgram::normalizeVideoShape("square") == "square");
    assert(specialgram::normalizeVideoShape("rounded") == "rounded");
    assert(specialgram::normalizeVideoShape("heart") == "heart");
    assert(specialgram::normalizeVideoShape("star") == "star");
    assert(specialgram::normalizeVideoShape("hexagon") == "hexagon");
    assert(specialgram::normalizeVideoShape("rect") == "circle");
    assert(specialgram::normalizeVideoShape("") == "circle");
    assert(std::string(sg_normalize_video_shape("heart")) == "heart");
    assert(std::string(sg_normalize_video_shape(nullptr)) == "circle");

    const char* metadataShapes[] = {"square", "rounded", "heart", "star", "hexagon"};
    for (const char* shape : metadataShapes) {
        const auto box = specialgram::encodeVideoShapeMetadata(shape);
        assert(!box.empty());
        assert(specialgram::decodeVideoShapeMetadata(box.data(), box.size()) == shape);
        const size_t required = sg_encode_video_shape_metadata(shape, nullptr, 0);
        assert(required == box.size());
        std::vector<unsigned char> cBox(required);
        assert(sg_encode_video_shape_metadata(shape, cBox.data(), cBox.size()) == required);
        assert(cBox == box);
        std::vector<unsigned char> mp4Tail = {0, 0, 0, 8, 'f', 't', 'y', 'p'};
        mp4Tail.insert(mp4Tail.end(), box.begin(), box.end());
        assert(specialgram::decodeVideoShapeMetadata(mp4Tail.data(), mp4Tail.size()) == shape);
        assert(std::string(sg_decode_video_shape_metadata(mp4Tail.data(), mp4Tail.size())) == shape);
    }
    assert(specialgram::encodeVideoShapeMetadata("circle").empty());
    assert(specialgram::encodeVideoShapeMetadata("triangle").empty());
    assert(sg_encode_video_shape_metadata("circle", nullptr, 0) == 0);
    std::vector<unsigned char> tooSmall(4, 0x7f);
    const size_t requiredSize = sg_encode_video_shape_metadata("heart", tooSmall.data(), tooSmall.size());
    assert(requiredSize > tooSmall.size());
    assert(tooSmall[0] == 0x7f && tooSmall[3] == 0x7f);
    const auto circleBox = makeMetadataBox("circle");
    assert(specialgram::decodeVideoShapeMetadata(circleBox.data(), circleBox.size()) == "circle");
    assert(specialgram::decodeVideoShapeMetadata(nullptr, 0) == "circle");
    assert(specialgram::decodeVideoShapeMetadata(circleBox.data(), 12) == "circle");

    auto badSize = makeMetadataBox("heart");
    badSize[3]--;
    assert(specialgram::decodeVideoShapeMetadata(badSize.data(), badSize.size()) == "circle");
    auto badType = makeMetadataBox("heart");
    badType[4] = 'm';
    assert(specialgram::decodeVideoShapeMetadata(badType.data(), badType.size()) == "circle");
    auto badUserType = makeMetadataBox("heart");
    badUserType[8] ^= 0x01;
    assert(specialgram::decodeVideoShapeMetadata(
            badUserType.data(), badUserType.size()) == "circle");
    auto badMarker = makeMetadataBox("heart");
    badMarker[24] = 'X';
    assert(specialgram::decodeVideoShapeMetadata(
            badMarker.data(), badMarker.size()) == "circle");
    auto badDelimiter = makeMetadataBox("heart");
    badDelimiter.back() = '!';
    assert(specialgram::decodeVideoShapeMetadata(
            badDelimiter.data(), badDelimiter.size()) == "circle");
    auto badShape = makeMetadataBox("triangle");
    assert(specialgram::decodeVideoShapeMetadata(badShape.data(), badShape.size()) == "circle");
    auto trailingGarbage = makeMetadataBox("heart");
    trailingGarbage.push_back(0);
    assert(specialgram::decodeVideoShapeMetadata(
            trailingGarbage.data(), trailingGarbage.size()) == "circle");
    auto metadataOutsideScanWindow = makeMetadataBox("heart");
    metadataOutsideScanWindow.insert(metadataOutsideScanWindow.end(), 4097, 0);
    assert(specialgram::decodeVideoShapeMetadata(
            metadataOutsideScanWindow.data(), metadataOutsideScanWindow.size()) == "circle");

    return 0;
}
