#pragma once
#include <cstddef>
#include <string>
namespace specialgram {
std::string sanitizeDiagnosticRequest(const std::string& request);
std::string encodeVideoShape(const std::string& shape);
std::string decodeVideoShape(const std::string& caption);
std::string normalizeVideoShape(const std::string& shape);
std::string decodeVideoShapeMetadata(const unsigned char* bytes, std::size_t size);
}  // namespace specialgram
