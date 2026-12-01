package com.dikster.specialgram;

/** JNI boundary for code shared by Android now and iOS later. */
public final class NativeCore {
    private static final boolean AVAILABLE;
    static {
        boolean loaded;
        try { System.loadLibrary("specialgram_core"); loaded = true; }
        catch (UnsatisfiedLinkError error) { loaded = false; }
        AVAILABLE = loaded;
    }
    private NativeCore() { }
    private static native String nativeSanitizeDiagnosticRequest(String request);
    private static native String nativeUserStatusLabel(int category);
    private static native long nativeStoryRetryAfterMs(String message, long fallbackMs);
    private static native int nativeCompareMessageOrder(int firstDate, long firstId, int secondDate, long secondId);
    private static native int nativeCompareStoryOrder(int firstDate, int firstStoryId, int secondDate, int secondStoryId);
    private static native int nativeCompareStoryGroupOrder(boolean firstUnread, int firstLatestDate, long firstChatId, boolean secondUnread, int secondLatestDate, long secondChatId);
    private static native String nativeEncodeVideoShape(String shape);
    private static native String nativeDecodeVideoShape(String caption);
    private static native String nativeNormalizeVideoShape(String shape);
    private static native byte[] nativeEncodeVideoShapeMetadata(String shape);
    private static native String nativeDecodeVideoShapeMetadata(byte[] metadata);

    public static String sanitizeDiagnosticRequest(String request) {
        String value = request == null ? "" : request;
        if (AVAILABLE) {
            try {
                String sanitized = nativeSanitizeDiagnosticRequest(value);
                if (sanitized != null && !sanitized.isEmpty()) return sanitized;
            } catch (LinkageError ignored) { }
        }
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < value.length() && result.length() < 64; i++) {
            char c = value.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') ||
                    (c >= '0' && c <= '9') || c == '_') result.append(c);
        }
        return result.length() == 0 ? "UnknownRequest" : result.toString();
    }

    public static long storyRetryAfterMs(String message, long fallbackMs) {
        if (AVAILABLE) {
            try { return nativeStoryRetryAfterMs(message == null ? "" : message, fallbackMs); }
            catch (LinkageError ignored) { }
        }
        if (message == null) return fallbackMs;
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("(?:retry after\\s+|FLOOD_WAIT_)(\\d+)",
                        java.util.regex.Pattern.CASE_INSENSITIVE).matcher(message);
        if (!matcher.find()) return fallbackMs;
        try {
            long seconds = Long.parseLong(matcher.group(1));
            return seconds > Long.MAX_VALUE / 1000L ? Long.MAX_VALUE : seconds * 1000L;
        } catch (NumberFormatException ignored) {
            return Long.MAX_VALUE;
        }
    }

    public static int compareMessageOrder(int firstDate, long firstId, int secondDate, long secondId) {
        if (AVAILABLE) {
            try {
                return nativeCompareMessageOrder(firstDate, firstId, secondDate, secondId);
            } catch (LinkageError ignored) { }
        }
        int byDate = Integer.compare(firstDate, secondDate);
        if (byDate != 0) return byDate;
        if (firstId > 0L && secondId > 0L) return Long.compare(firstId, secondId);
        if (firstId > 0L) return -1;
        if (secondId > 0L) return 1;
        return 0;
    }

    public static int compareStoryOrder(int firstDate, int firstStoryId, int secondDate, int secondStoryId) {
        if (AVAILABLE) {
            try { return nativeCompareStoryOrder(firstDate, firstStoryId, secondDate, secondStoryId); }
            catch (LinkageError ignored) { }
        }
        int byDate = Integer.compare(firstDate, secondDate);
        return byDate != 0 ? byDate : Integer.compare(firstStoryId, secondStoryId);
    }

    public static int compareStoryGroupOrder(boolean firstUnread, int firstLatestDate, long firstChatId,
                                             boolean secondUnread, int secondLatestDate, long secondChatId) {
        if (AVAILABLE) {
            try {
                return nativeCompareStoryGroupOrder(firstUnread, firstLatestDate, firstChatId,
                        secondUnread, secondLatestDate, secondChatId);
            } catch (LinkageError ignored) { }
        }
        if (firstUnread != secondUnread) return firstUnread ? -1 : 1;
        int byLatest = Integer.compare(secondLatestDate, firstLatestDate);
        return byLatest != 0 ? byLatest : Long.compare(firstChatId, secondChatId);
    }

    /** Shared labels for stable TDLib presence categories (0..3). */
    public static String userStatusLabel(int category) {
        if (AVAILABLE) {
            try {
                String label = nativeUserStatusLabel(category);
                if (label != null && !label.isEmpty()) return label;
            } catch (LinkageError ignored) { }
        }
        switch (category) {
            case 0: return "в сети";
            case 1: return "был(а) недавно";
            case 2: return "был(а) на этой неделе";
            case 3: return "был(а) в этом месяце";
            default: return "давно не был(а) в сети";
        }
    }

    public static String encodeVideoShape(String shape) {
        String value = shape == null ? "circle" : shape;
        if (AVAILABLE) {
            try {
                String encoded = nativeEncodeVideoShape(value);
                if (encoded != null && !encoded.isEmpty()) return encoded;
            } catch (LinkageError ignored) { }
        }
        String[] names = {"circle", "square", "rounded", "heart", "star", "hexagon"};
        int index = 0;
        for (int i = 0; i < names.length; i++) if (names[i].equals(value)) index = i;
        String bits = String.format(java.util.Locale.ROOT, "%3s",
                Integer.toBinaryString(index)).replace(' ', '0');
        StringBuilder result = new StringBuilder("\u2063");
        for (int i = 0; i < bits.length(); i++)
            result.append(bits.charAt(i) == '1' ? '\u200c' : '\u200b');
        return result.append('\u2063').toString();
    }

    /** Returns one of the six supported Specialgram video-note shape identifiers. */
    public static String normalizeVideoShape(String shape) {
        String value = shape == null ? "" : shape;
        if (AVAILABLE) {
            try {
                String normalized = nativeNormalizeVideoShape(value);
                if (normalized != null && !normalized.isEmpty()) return normalized;
            } catch (LinkageError ignored) { }
        }
        if ("square".equals(value) || "rounded".equals(value) || "heart".equals(value)
                || "star".equals(value) || "hexagon".equals(value)) return value;
        return "circle";
    }

    /** Builds the canonical trailing MP4 UUID box; circle uses no extension box. */
    public static byte[] encodeVideoShapeMetadata(String shape) {
        String normalized = normalizeVideoShape(shape);
        if ("circle".equals(normalized)) return new byte[0];
        if (AVAILABLE) {
            try {
                byte[] encoded = nativeEncodeVideoShapeMetadata(normalized);
                if (encoded != null) return encoded;
            } catch (LinkageError ignored) { }
        }
        byte[] payload = ("SPECIALGRAM_VIDEONOTE_SHAPE:" + normalized + ";")
                .getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        java.nio.ByteBuffer box = java.nio.ByteBuffer.allocate(24 + payload.length);
        box.putInt(box.capacity());
        box.put(new byte[] {'u', 'u', 'i', 'd'});
        box.put(new byte[] {
                0x53,0x50,0x47,0x52,0x41,0x4D,0x56,0x4E,
                0x4F,0x54,0x45,0x53,0x48,0x41,0x50,0x45
        });
        box.put(payload);
        return box.array();
    }

    /** Decodes a trailing Specialgram UUID box from an MP4 tail buffer. */
    public static String decodeVideoShapeMetadata(byte[] metadata) {
        if (metadata == null || metadata.length < 24) return "circle";
        if (AVAILABLE) {
            try {
                String decoded = nativeDecodeVideoShapeMetadata(metadata);
                if (decoded != null && !decoded.isEmpty()) return decoded;
            } catch (LinkageError ignored) { }
        }
        final byte[] userType = new byte[] {
                0x53,0x50,0x47,0x52,0x41,0x4D,0x56,0x4E,
                0x4F,0x54,0x45,0x53,0x48,0x41,0x50,0x45
        };
        final byte[] marker = "SPECIALGRAM_VIDEONOTE_SHAPE:".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII);
        int minOffset = Math.max(0, metadata.length - 4096);
        for (int offset = metadata.length - 24; offset >= minOffset; offset--) {
            long boxSize = ((long)(metadata[offset] & 0xff) << 24)
                    | ((long)(metadata[offset + 1] & 0xff) << 16)
                    | ((long)(metadata[offset + 2] & 0xff) << 8)
                    | (long)(metadata[offset + 3] & 0xff);
            if (boxSize != metadata.length - offset || metadata[offset + 4] != 'u'
                    || metadata[offset + 5] != 'u' || metadata[offset + 6] != 'i'
                    || metadata[offset + 7] != 'd') continue;
            boolean matches = true;
            for (int i = 0; i < userType.length; i++)
                if (metadata[offset + 8 + i] != userType[i]) { matches = false; break; }
            int payload = offset + 24;
            if (!matches || metadata[metadata.length - 1] != ';'
                    || metadata.length - payload <= marker.length + 1) continue;
            boolean hasMarker = true;
            for (int i = 0; i < marker.length; i++)
                if (metadata[payload + i] != marker[i]) { hasMarker = false; break; }
            if (!hasMarker) continue;
            int shapeLength = metadata.length - payload - marker.length - 1;
            if (shapeLength > 16) continue;
            String shape = new String(metadata, payload + marker.length, shapeLength,
                    java.nio.charset.StandardCharsets.US_ASCII);
            return normalizeVideoShape(shape);
        }
        return "circle";
    }

    public static String decodeVideoShape(String caption) {
        String value = caption == null ? "" : caption;
        if (AVAILABLE) {
            try {
                String decoded = nativeDecodeVideoShape(value);
                if (decoded != null && !decoded.isEmpty()) return decoded;
            } catch (LinkageError ignored) { }
        }
        int start = value.indexOf('\u2063');
        int end = start < 0 ? -1 : value.indexOf('\u2063', start + 1);
        if (start < 0 || end < 0 || end - start != 4) return "circle";
        int index = 0;
        for (int i = start + 1; i < end; i++) {
            char c = value.charAt(i);
            if (c == '\u200c') index = (index << 1) | 1;
            else if (c == '\u200b') index <<= 1;
            else return "circle";
        }
        String[] names = {"circle", "square", "rounded", "heart", "star", "hexagon"};
        return index >= 0 && index < names.length ? names[index] : "circle";
    }
}
