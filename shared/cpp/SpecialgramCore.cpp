#include "SpecialgramCore.h"

#include <cstdint>
#include <limits>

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


std::uint64_t storyRetryAfterMs(const std::string& message, std::uint64_t fallbackMs) {
    auto lower = [](unsigned char value) -> unsigned char {
        return value >= 'A' && value <= 'Z'
            ? static_cast<unsigned char>(value - 'A' + 'a') : value;
    };
    const std::string retryToken = "retry after";
    const std::string floodToken = "flood_wait_";
    std::size_t digits = std::string::npos;
    for (std::size_t i = 0; i < message.size(); ++i) {
        if (i + retryToken.size() <= message.size()) {
            bool match = true;
            for (std::size_t j = 0; j < retryToken.size(); ++j)
                if (lower(static_cast<unsigned char>(message[i + j])) != retryToken[j]) {
                    match = false; break;
                }
            if (match) {
                std::size_t candidate = i + retryToken.size();
                const std::size_t whitespaceStart = candidate;
                while (candidate < message.size() &&
                       (message[candidate] == ' ' || message[candidate] == '\t' ||
                        message[candidate] == '\n' || message[candidate] == '\r' ||
                        message[candidate] == '\f' || message[candidate] == '\v')) ++candidate;
                // Match Java's retry-after parser: whitespace and at least one digit are required.
                if (candidate > whitespaceStart && candidate < message.size() &&
                    message[candidate] >= '0' && message[candidate] <= '9') {
                    digits = candidate;
                    break;
                }
            }
        }
        if (i + floodToken.size() <= message.size()) {
            bool match = true;
            for (std::size_t j = 0; j < floodToken.size(); ++j)
                if (lower(static_cast<unsigned char>(message[i + j])) != floodToken[j]) {
                    match = false; break;
                }
            if (match) {
                const std::size_t candidate = i + floodToken.size();
                if (candidate < message.size() &&
                    message[candidate] >= '0' && message[candidate] <= '9') {
                    digits = candidate;
                    break;
                }
            }
        }
    }
    if (digits == std::string::npos || digits >= message.size() ||
        message[digits] < '0' || message[digits] > '9') return fallbackMs;
    std::uint64_t seconds = 0;
    const std::uint64_t maximum = std::numeric_limits<std::uint64_t>::max();
    for (std::size_t i = digits; i < message.size() &&
         message[i] >= '0' && message[i] <= '9'; ++i) {
        const unsigned int digit = static_cast<unsigned int>(message[i] - '0');
        if (seconds > (maximum - digit) / 10) return maximum;
        seconds = seconds * 10 + digit;
    }
    return seconds > maximum / 1000 ? maximum : seconds * 1000;
}

int compareMessageOrder(int firstDate, std::int64_t firstId,
                        int secondDate, std::int64_t secondId) {
    if (firstDate < secondDate) return -1;
    if (firstDate > secondDate) return 1;
    if (firstId > 0 && secondId > 0) {
        if (firstId < secondId) return -1;
        if (firstId > secondId) return 1;
        return 0;
    }
    if (firstId > 0) return -1;
    if (secondId > 0) return 1;
    return 0;
}

int compareStoryOrder(int firstDate, int firstStoryId, int secondDate, int secondStoryId) {
    if (firstDate < secondDate) return -1;
    if (firstDate > secondDate) return 1;
    if (firstStoryId < secondStoryId) return -1;
    if (firstStoryId > secondStoryId) return 1;
    return 0;
}

int compareStoryGroupOrder(bool firstUnread, int firstLatestDate, std::int64_t firstChatId,
                            bool secondUnread, int secondLatestDate, std::int64_t secondChatId) {
    if (firstUnread != secondUnread) return firstUnread ? -1 : 1;
    if (firstLatestDate > secondLatestDate) return -1;
    if (firstLatestDate < secondLatestDate) return 1;
    if (firstChatId < secondChatId) return -1;
    if (firstChatId > secondChatId) return 1;
    return 0;
}

std::string userStatusLabel(int category) {
    switch (category) {
        case 0: return "в сети";
        case 1: return "был(а) недавно";
        case 2: return "был(а) на этой неделе";
        case 3: return "был(а) в этом месяце";
        default: return "давно не был(а) в сети";
    }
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

 
std::vector<unsigned char> encodeVideoShapeMetadata(const std::string& requestedShape) {
    const std::string shape = normalizeVideoShape(requestedShape);
    if (shape == "circle") return {};

    static const unsigned char userType[16] = {
        0x53, 0x50, 0x47, 0x52, 0x41, 0x4D, 0x56, 0x4E,
        0x4F, 0x54, 0x45, 0x53, 0x48, 0x41, 0x50, 0x45
    };
    const std::string payload = "SPECIALGRAM_VIDEONOTE_SHAPE:" + shape + ";";
    const std::uint32_t boxSize = static_cast<std::uint32_t>(24 + payload.size());
    std::vector<unsigned char> result;
    result.reserve(boxSize);
    result.push_back(static_cast<unsigned char>((boxSize >> 24) & 0xff));
    result.push_back(static_cast<unsigned char>((boxSize >> 16) & 0xff));
    result.push_back(static_cast<unsigned char>((boxSize >> 8) & 0xff));
    result.push_back(static_cast<unsigned char>(boxSize & 0xff));
    result.insert(result.end(), {'u', 'u', 'i', 'd'});
    result.insert(result.end(), userType, userType + 16);
    result.insert(result.end(), payload.begin(), payload.end());
    return result;
}

std::string decodeVideoShapeMetadata(const unsigned char* bytes, std::size_t size) {
    // The writer appends one ISO BMFF UUID box as the final top-level box.
    // Accept only a complete, correctly sized box with our 16-byte user type.
    static const unsigned char userType[16] = {
        0x53, 0x50, 0x47, 0x52, 0x41, 0x4D, 0x56, 0x4E,
        0x4F, 0x54, 0x45, 0x53, 0x48, 0x41, 0x50, 0x45
    };
    static const char marker[] = "SPECIALGRAM_VIDEONOTE_SHAPE:";
    constexpr std::size_t markerLength = sizeof(marker) - 1;
    if (bytes == nullptr || size < 24 + markerLength + 2) return "circle";

    const std::size_t minOffset = size > 4096 ? size - 4096 : 0;
    for (std::size_t offset = size - 24;; --offset) {
        const std::size_t remaining = size - offset;
        const std::uint32_t boxSize =
            (static_cast<std::uint32_t>(bytes[offset]) << 24) |
            (static_cast<std::uint32_t>(bytes[offset + 1]) << 16) |
            (static_cast<std::uint32_t>(bytes[offset + 2]) << 8) |
            static_cast<std::uint32_t>(bytes[offset + 3]);
        if (boxSize == remaining && bytes[offset + 4] == 'u' &&
            bytes[offset + 5] == 'u' && bytes[offset + 6] == 'i' &&
            bytes[offset + 7] == 'd') {
            bool matches = true;
            for (std::size_t i = 0; i < 16; ++i) {
                if (bytes[offset + 8 + i] != userType[i]) {
                    matches = false;
                    break;
                }
            }
            const std::size_t payloadOffset = offset + 24;
            const std::size_t payloadSize = remaining - 24;
            if (matches && payloadSize > markerLength + 1 &&
                std::string(reinterpret_cast<const char*>(bytes + payloadOffset),
                            markerLength) == marker &&
                bytes[size - 1] == ';') {
                const std::size_t shapeLength = payloadSize - markerLength - 1;
                if (shapeLength <= 16) {
                    const std::string shape(
                        reinterpret_cast<const char*>(bytes + payloadOffset + markerLength),
                        shapeLength);
                    return normalizeVideoShape(shape);
                }
            }
        }
        if (offset == minOffset) break;
    }
    return "circle";
}

}  // namespace specialgram
