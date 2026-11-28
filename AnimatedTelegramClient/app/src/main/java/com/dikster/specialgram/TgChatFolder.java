package com.dikster.specialgram;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Telegram chat-folder metadata and the chat ids currently positioned in that folder. */
public final class TgChatFolder {
    private final int id;
    private final String title;
    private final Set<Long> chatIds;

    public TgChatFolder(int id, String title, Set<Long> chatIds) {
        this.id = id;
        this.title = title == null ? "" : title.trim();
        this.chatIds = Collections.unmodifiableSet(chatIds == null
                ? new HashSet<>() : new HashSet<>(chatIds));
    }
    public int getId() { return id; }
    public String getTitle() { return title; }
    public boolean containsChat(long chatId) { return chatIds.contains(chatId); }
    public TgChatFolder withChat(long chatId, boolean present) {
        Set<Long> next = new HashSet<>(chatIds);
        if (present) next.add(chatId); else next.remove(chatId);
        return new TgChatFolder(id, title, next);
    }
}
