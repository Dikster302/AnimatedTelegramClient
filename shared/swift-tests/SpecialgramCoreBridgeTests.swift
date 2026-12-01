import Foundation
import XCTest
@testable import SpecialgramSwift

final class SpecialgramCoreBridgeTests: XCTestCase {
    func testStoryRetryAfterParsing() {
        XCTAssertEqual(SpecialgramCoreBridge.storyRetryAfterMs("retry after 200", fallbackMs: 60000), 200000)
        XCTAssertEqual(SpecialgramCoreBridge.storyRetryAfterMs("FLOOD_WAIT_15", fallbackMs: 60000), 15000)
        XCTAssertEqual(SpecialgramCoreBridge.storyRetryAfterMs("retry after\n12", fallbackMs: 60000), 12000)
        XCTAssertEqual(SpecialgramCoreBridge.storyRetryAfterMs("retry after12", fallbackMs: 60000), 60000)
        XCTAssertEqual(SpecialgramCoreBridge.storyRetryAfterMs("retry after12 then FLOOD_WAIT_3", fallbackMs: 60000), 3000)
        XCTAssertEqual(SpecialgramCoreBridge.storyRetryAfterMs("FLOOD_WAIT_x then retry after 4", fallbackMs: 60000), 4000)
        XCTAssertEqual(SpecialgramCoreBridge.storyRetryAfterMs("no retry", fallbackMs: 60000), 60000)
    }

    func testSharedMessageOrdering() {
        XCTAssertEqual(SpecialgramCoreBridge.compareMessageOrder(
            firstDate: 100, firstId: 10, secondDate: 101, secondId: 1), -1)
        XCTAssertEqual(SpecialgramCoreBridge.compareMessageOrder(
            firstDate: 100, firstId: 10, secondDate: 100, secondId: 20), -1)
        XCTAssertEqual(SpecialgramCoreBridge.compareMessageOrder(
            firstDate: 100, firstId: -1, secondDate: 100, secondId: 10), 1)
        XCTAssertEqual(SpecialgramCoreBridge.compareMessageOrder(
            firstDate: 100, firstId: -1, secondDate: 100, secondId: -2), 0)
    }

    func testSharedStoryOrdering() {
        XCTAssertEqual(SpecialgramCoreBridge.compareStoryOrder(
            firstDate: 100, firstStoryId: 1, secondDate: 101, secondStoryId: 1), -1)
        XCTAssertEqual(SpecialgramCoreBridge.compareStoryOrder(
            firstDate: 100, firstStoryId: 2, secondDate: 100, secondStoryId: 1), 1)
        XCTAssertEqual(SpecialgramCoreBridge.compareStoryGroupOrder(
            firstUnread: true, firstLatestDate: 10, firstChatId: 5,
            secondUnread: false, secondLatestDate: 99, secondChatId: 1), -1)
        XCTAssertEqual(SpecialgramCoreBridge.compareStoryGroupOrder(
            firstUnread: false, firstLatestDate: 10, firstChatId: 5,
            secondUnread: false, secondLatestDate: 10, secondChatId: 6), -1)
    }

    func testSharedUserStatusLabels() {
        XCTAssertEqual(SpecialgramCoreBridge.userStatusLabel(0), "в сети")
        XCTAssertEqual(SpecialgramCoreBridge.userStatusLabel(1), "был(а) недавно")
        XCTAssertEqual(SpecialgramCoreBridge.userStatusLabel(2), "был(а) на этой неделе")
        XCTAssertEqual(SpecialgramCoreBridge.userStatusLabel(3), "был(а) в этом месяце")
        XCTAssertEqual(SpecialgramCoreBridge.userStatusLabel(4), "давно не был(а) в сети")
    }

    func testVideoShapesRoundTrip() {
        let shapes = ["circle", "square", "rounded", "heart", "star", "hexagon"]
        for shape in shapes {
            let encoded = SpecialgramCoreBridge.encodeVideoShape(shape)
            XCTAssertEqual(SpecialgramCoreBridge.decodeVideoShape(encoded), shape)
        }
    }

    func testVideoShapeNormalization() {
        let shapes = ["circle", "square", "rounded", "heart", "star", "hexagon"]
        for shape in shapes {
            XCTAssertEqual(SpecialgramCoreBridge.normalizeVideoShape(shape), shape)
        }
        XCTAssertEqual(SpecialgramCoreBridge.normalizeVideoShape("rect"), "circle")
    }

    func testMP4VideoShapeMetadataDecoding() {
        let userType: [UInt8] = [
            0x53,0x50,0x47,0x52,0x41,0x4D,0x56,0x4E,
            0x4F,0x54,0x45,0x53,0x48,0x41,0x50,0x45
        ]
        for shape in ["square", "rounded", "heart", "star", "hexagon"] {
            let payload = Array("SPECIALGRAM_VIDEONOTE_SHAPE:\(shape);".utf8)
            let boxSize = UInt32(24 + payload.count).bigEndian
            var data = Data()
            withUnsafeBytes(of: boxSize) { data.append(contentsOf: $0) }
            data.append(contentsOf: Array("uuid".utf8))
            data.append(contentsOf: userType)
            data.append(contentsOf: payload)
            XCTAssertEqual(SpecialgramCoreBridge.decodeVideoShapeMetadata(data), shape)
            let sharedEncoded = SpecialgramCoreBridge.encodeVideoShapeMetadata(shape)
            XCTAssertEqual(SpecialgramCoreBridge.decodeVideoShapeMetadata(sharedEncoded), shape)
        }
        XCTAssertEqual(SpecialgramCoreBridge.decodeVideoShapeMetadata(Data()), "circle")
    }

    func testUnknownVideoShapeFallsBackToCircle() {
        let encoded = SpecialgramCoreBridge.encodeVideoShape("unknown")
        XCTAssertEqual(SpecialgramCoreBridge.decodeVideoShape(encoded), "circle")
        XCTAssertEqual(SpecialgramCoreBridge.decodeVideoShape("plain caption"), "circle")
    }

    func testDiagnosticRequestIsSanitized() {
        XCTAssertEqual(
            SpecialgramCoreBridge.sanitizeDiagnosticRequest("Get_Chat-123"),
            "Get_Chat123"
        )
    }
}
