package com.dikster.specialgram;

/** Host-JVM smoke tests for the Java fallback used when the JNI library is unavailable. */
public final class NativeCoreFallbackSmoke {
    private NativeCoreFallbackSmoke() { }

    public static void main(String[] args) {
        check("SendMessage".equals(NativeCore.sanitizeDiagnosticRequest("Send-Message")),
                "diagnostic sanitization");
        check("UnknownRequest".equals(NativeCore.sanitizeDiagnosticRequest("")),
                "empty diagnostic request");

        check(NativeCore.storyRetryAfterMs("retry after 7", 60_000L) == 7_000L,
                "retry-after seconds");
        check(NativeCore.storyRetryAfterMs("retry after\\n12", 60_000L) == 12_000L,
                "retry-after newline");
        check(NativeCore.storyRetryAfterMs("retry after12", 60_000L) == 60_000L,
                "retry-after requires whitespace");
        check(NativeCore.storyRetryAfterMs(
                "retry after12 then FLOOD_WAIT_3", 60_000L) == 3_000L,
                "malformed retry token before valid flood wait");
        check(NativeCore.storyRetryAfterMs(
                "FLOOD_WAIT_x then retry after 4", 60_000L) == 4_000L,
                "malformed flood token before valid retry-after");
        check(NativeCore.storyRetryAfterMs(
                "retry after 999999999999999999999999", 60_000L) == Long.MAX_VALUE,
                "retry-after overflow");
        check(NativeCore.storyRetryAfterMs("no limit", 60_000L) == 60_000L,
                "retry fallback");

        check(NativeCore.compareMessageOrder(100, 10, 100, 20) < 0,
                "message server id ordering");
        check(NativeCore.compareMessageOrder(100, 10, 100, -1) < 0,
                "server id before local id");
        check(NativeCore.compareMessageOrder(100, -2, 100, -1) == 0,
                "stable local message ordering");
        check(NativeCore.compareStoryOrder(100, 1, 100, 2) < 0,
                "story ordering");
        check(NativeCore.compareStoryGroupOrder(true, 10, 5, false, 99, 1) < 0,
                "unread story group priority");
        check(NativeCore.compareStoryGroupOrder(false, 99, 1, false, 10, 5) < 0,
                "latest story group priority");

        check("в сети".equals(NativeCore.userStatusLabel(0)), "online status label");
        check("был(а) недавно".equals(NativeCore.userStatusLabel(1)), "recent status label");
        check("давно не был(а) в сети".equals(NativeCore.userStatusLabel(99)),
                "unknown status label");

        String[] shapes = {"circle", "square", "rounded", "heart", "star", "hexagon"};
        for (String shape : shapes) {
            String encoded = NativeCore.encodeVideoShape(shape);
            check(shape.equals(NativeCore.decodeVideoShape("caption" + encoded + "tail")),
                    "legacy video shape codec: " + shape);
            byte[] metadata = NativeCore.encodeVideoShapeMetadata(shape);
            check(shape.equals(NativeCore.decodeVideoShapeMetadata(metadata)),
                    "MP4 metadata codec: " + shape);
        }
        check("circle".equals(NativeCore.normalizeVideoShape("unsupported")),
                "unknown video shape normalization");
        check(NativeCore.encodeVideoShapeMetadata("circle").length == 0,
                "ordinary circle has no extension metadata");
        check("circle".equals(NativeCore.decodeVideoShapeMetadata(new byte[] {1, 2, 3})),
                "malformed MP4 metadata fallback");

        System.out.println("Specialgram Java fallback smoke tests passed");
    }

    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError("Failed: " + name);
    }
}
