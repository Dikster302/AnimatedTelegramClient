#pragma once
#include <cstddef>
#include <string>
#include <vector>
#include "SpecialgramCoreC.h"
namespace specialgram {
std::string sanitizeDiagnosticRequest(const std::string& request);
std::string encodeVideoShape(const std::string& shape);
std::string decodeVideoShape(const std::string& caption);
std::string normalizeVideoShape(const std::string& shape);
std::string decodeVideoShapeMetadata(const unsigned char* bytes, std::size_t size);
std::vector<unsigned char> encodeVideoShapeMetadata(const std::string& shape);
}  // namespace specialgram
