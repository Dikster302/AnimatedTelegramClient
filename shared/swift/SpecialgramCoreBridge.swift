import Foundation
import SpecialgramCore

/// Swift-facing API for the portable C++ core used by Specialgram clients.
public enum SpecialgramCoreBridge {
    public static func storyRetryAfterMs(_ message: String, fallbackMs: UInt64) -> UInt64 {
        message.withCString { value in
            UInt64(sg_story_retry_after_ms(value, fallbackMs))
        }
    }

    public static func compareMessageOrder(
        firstDate: Int32, firstId: Int64, secondDate: Int32, secondId: Int64
    ) -> Int32 {
        Int32(sg_compare_message_order(firstDate, firstId, secondDate, secondId))
    }

    public static func compareStoryOrder(
        firstDate: Int32, firstStoryId: Int32, secondDate: Int32, secondStoryId: Int32
    ) -> Int32 {
        Int32(sg_compare_story_order(firstDate, firstStoryId, secondDate, secondStoryId))
    }

    public static func compareStoryGroupOrder(
        firstUnread: Bool, firstLatestDate: Int32, firstChatId: Int64,
        secondUnread: Bool, secondLatestDate: Int32, secondChatId: Int64
    ) -> Int32 {
        Int32(sg_compare_story_group_order(
            firstUnread ? 1 : 0, firstLatestDate, firstChatId,
            secondUnread ? 1 : 0, secondLatestDate, secondChatId))
    }

    public static func userStatusLabel(_ category: Int32) -> String {
        let result = sg_user_status_label(category)
        guard let result else { return "давно не был(а) в сети" }
        return String(cString: result)
    }

    public static func sanitizeDiagnosticRequest(_ request: String) -> String {
        request.withCString { value in
            guard let result = sg_sanitize_diagnostic_request(value) else {
                return "UnknownRequest"
            }
            return String(cString: result)
        }
    }

    public static func encodeVideoShape(_ shape: String) -> String {
        shape.withCString { value in
            guard let result = sg_encode_video_shape(value) else { return "" }
            return String(cString: result)
        }
    }

    public static func normalizeVideoShape(_ shape: String) -> String {
        shape.withCString { value in
            guard let result = sg_normalize_video_shape(value) else { return "circle" }
            return String(cString: result)
        }
    }

    public static func encodeVideoShapeMetadata(_ shape: String) -> Data {
        shape.withCString { value in
            let required = sg_encode_video_shape_metadata(value, nil, 0)
            guard required > 0 else { return Data() }
            var bytes = [UInt8](repeating: 0, count: required)
            let written = bytes.withUnsafeMutableBufferPointer { buffer -> Int in
                guard let base = buffer.baseAddress else { return 0 }
                return sg_encode_video_shape_metadata(value, base, buffer.count)
            }
            guard written == required else { return Data() }
            return Data(bytes)
        }
    }

    public static func decodeVideoShapeMetadata(_ data: Data) -> String {
        data.withUnsafeBytes { rawBuffer in
            guard let bytes = rawBuffer.bindMemory(to: UInt8.self).baseAddress else {
                return "circle"
            }
            guard let result = sg_decode_video_shape_metadata(bytes, rawBuffer.count) else {
                return "circle"
            }
            return String(cString: result)
        }
    }

    public static func decodeVideoShape(_ caption: String) -> String {
        caption.withCString { value in
            guard let result = sg_decode_video_shape(value) else { return "circle" }
            return String(cString: result)
        }
    }
}
