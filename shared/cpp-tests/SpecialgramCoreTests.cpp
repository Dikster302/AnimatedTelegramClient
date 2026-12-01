#include "SpecialgramCore.h"
#include "SpecialgramCoreC.h"

#include <cassert>
#include <string>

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

    return 0;
}
