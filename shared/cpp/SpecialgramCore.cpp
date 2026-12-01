#include "SpecialgramCore.h"

namespace specialgram {

std::string sanitizeDiagnosticRequest(const std::string& request) {
    std::string safe;
    safe.reserve(64);
    for (unsigned char value : request) {
        if (safe.size() >= 64) break;
        if ((value >= 'a' && value <= 'z') || (value >= 'A' && value <= 'Z') ||
            (value >= '0' && value <= '9') || value == '_') {
            safe.push_back(static_cast<char>(value));
        }
    }
    return safe.empty() ? "UnknownRequest" : safe;
}

std::string encodeVideoShape(const std::string& shape) {
    static const char* names[] = {"circle", "square", "rounded", "heart", "star", "hexagon"};
    int index = 0;
    for (int i = 0; i < 6; ++i) {
        if (shape == names[i]) {
            index = i;
            break;
        }
    }

    std::string result = "\xE2\x81\xA3";
    for (int bit = 2; bit >= 0; --bit) {
        result += ((index >> bit) & 1) != 0 ? "\xE2\x80\x8C" : "\xE2\x80\x8B";
    }
    result += "\xE2\x81\xA3";
    return result;
}

std::string decodeVideoShape(const std::string& caption) {
    const std::string separator = "\xE2\x81\xA3";
    const std::string one = "\xE2\x80\x8C";
    const std::string zero = "\xE2\x80\x8B";
    const std::size_t start = caption.find(separator);
    if (start == std::string::npos) return "circle";

    const std::size_t content = start + separator.size();
    const std::size_t end = caption.find(separator, content);
    // Exactly three zero-width Unicode code points are part of the v1 shape contract.
    if (end == std::string::npos || end - content != 9) return "circle";

    int index = 0;
    for (int bit = 0; bit < 3; ++bit) {
        const std::size_t offset = content + static_cast<std::size_t>(bit) * 3;
        const std::string encodedBit = caption.substr(offset, 3);
        if (encodedBit == one) index = (index << 1) | 1;
        else if (encodedBit == zero) index <<= 1;
        else return "circle";
    }

    static const char* names[] = {"circle", "square", "rounded", "heart", "star", "hexagon"};
    return index < 6 ? names[index] : "circle";
}
 
std::string normalizeVideoShape(const std::string& shape) {
    if (shape == "square" || shape == "rounded" || shape == "heart" ||
        shape == "star" || shape == "hexagon") {
        return shape;
    }
    return "circle";
}

}  // namespace specialgram
