package com.dikster.specialgram;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Telegram folder metadata and each chat's authoritative position within that folder. */
public final class TgChatFolder {
    public static final class ChatPosition {
        private final boolean pinned;
        private final long order;

        public ChatPosition(boolean pinned, long order) {
            this.pinned = pinned;
            this.order = order;
        }

        public boolean isPinned() { return pinned; }
        public long getOrder() { return order; }
    }

    private final int id;
    private final String title;
    private final Map<Long, ChatPosition> positions;

    /** Compatibility constructor for callers that only know folder membership. */
    public TgChatFolder(int id, String title, Set<Long> chatIds) {
        this(id, title, unorderedPositions(chatIds));
    }

    public TgChatFolder(int id, String title, Map<Long, ChatPosition> positions) {
        this.id = id;
        this.title = title == null ? "" : title.trim();
        this.positions = Collections.unmodifiableMap(positions == null
                ? new HashMap<>() : new HashMap<>(positions));
    }

    public int getId() { return id; }
    public String getTitle() { return title; }
    public boolean containsChat(long chatId) { return positions.containsKey(chatId); }

    public long getChatOrder(long chatId) {
        ChatPosition position = positions.get(chatId);
        return position == null ? 0L : position.getOrder();
    }

    public boolean isChatPinned(long chatId) {
        ChatPosition position = positions.get(chatId);
        return position != null && position.isPinned();
    }

    public TgChatFolder withPosition(long chatId, boolean present, boolean pinned, long order) {
        Map<Long, ChatPosition> next = new HashMap<>(positions);
        if (present) next.put(chatId, new ChatPosition(pinned, order));
        else next.remove(chatId);
        return new TgChatFolder(id, title, next);
    }

    public TgChatFolder withChat(long chatId, boolean present) {
        if (!present) return withPosition(chatId, false, false, 0L);
        if (containsChat(chatId)) return this;
        return withPosition(chatId, true, false, 0L);
    }

    private static Map<Long, ChatPosition> unorderedPositions(Set<Long> ids) {
        Map<Long, ChatPosition> result = new HashMap<>();
        if (ids != null) for (Long chatId : ids) {
            if (chatId != null) result.put(chatId, new ChatPosition(false, 0L));
        }
        return result;
    }
}
