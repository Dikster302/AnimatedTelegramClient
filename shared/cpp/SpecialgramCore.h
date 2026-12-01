#pragma once
#include <cstddef>
#include <string>
#include <cstdint>
#include <vector>
#include "SpecialgramCoreC.h"
namespace specialgram {
std::string sanitizeDiagnosticRequest(const std::string& request);
// Stable status categories: 0 online, 1 recently, 2 last week, 3 last month.
std::string userStatusLabel(int category);
std::uint64_t storyRetryAfterMs(const std::string& message, std::uint64_t fallbackMs);
// Returns -1, 0, or 1 for chronological order; positive IDs precede synthetic IDs on ties.
int compareMessageOrder(int firstDate, std::int64_t firstId, int secondDate, std::int64_t secondId);
int compareStoryOrder(int firstDate, int firstStoryId, int secondDate, int secondStoryId);
int compareStoryGroupOrder(bool firstUnread, int firstLatestDate, std::int64_t firstChatId,
                            bool secondUnread, int secondLatestDate, std::int64_t secondChatId);
std::string encodeVideoShape(const std::string& shape);
std::string decodeVideoShape(const std::string& caption);
std::string normalizeVideoShape(const std::string& shape);
std::string decodeVideoShapeMetadata(const unsigned char* bytes, std::size_t size);
std::vector<unsigned char> encodeVideoShapeMetadata(const std::string& shape);
}  // namespace specialgram
