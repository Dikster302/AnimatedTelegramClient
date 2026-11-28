package com.dikster.specialgram;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Search, folder filtering and ordering for the Telegram-style chat list. */
public final class TdChatListFilter {
    private TdChatListFilter() { }

    public static List<TgChat> filter(List<TgChat> chats, String query,
                                     boolean newestFirst, boolean unreadOnly, String folder) {
        return filter(chats, query, newestFirst, unreadOnly, folder, java.util.Collections.emptyList());
    }

    public static List<TgChat> filter(List<TgChat> chats, String query,
                                     boolean newestFirst, boolean unreadOnly, String folder,
                                     List<TgChatFolder> folders) {
        String needle = query == null ? "" : query.toLowerCase(Locale.ROOT);
        String selected = folder == null ? "Все чаты" : folder;
        List<TgChat> result = new ArrayList<>();
        if (chats == null) return result;
        for (TgChat chat : chats) {
            if (chat == null) continue;
            String title = chat.getTitle() == null ? "" : chat.getTitle();
            String preview = chat.getPreview() == null ? "" : chat.getPreview();
            if (!title.toLowerCase(Locale.ROOT).contains(needle)
                    && !preview.toLowerCase(Locale.ROOT).contains(needle)) continue;
            if (unreadOnly && chat.getUnreadCount() <= 0) continue;
            boolean archived = chat.getArchived();
            String kind = chat.getKind() == null ? "" : chat.getKind().trim().toLowerCase(Locale.ROOT);
            boolean isPrivate = kind.contains("лич") || kind.contains("секрет")
                    || kind.contains("private") || kind.contains("secret");
            boolean isChannel = kind.contains("канал") || kind.contains("channel");
            boolean isGroup = kind.contains("груп") || kind.contains("group")
                    || kind.contains("супергруп") || kind.contains("supergroup");
            boolean matches;
            if ("Все".equals(selected) || "Все чаты".equals(selected)) {
                matches = !archived;
            } else if ("Личные".equals(selected)) {
                matches = !archived && isPrivate;
            } else if ("Группы".equals(selected)) {
                matches = !archived && isGroup;
            } else if ("Каналы".equals(selected)) {
                matches = !archived && isChannel;
            } else if ("Архив".equals(selected)) {
                matches = archived;
            } else {
                matches = false;
                if (folders != null) for (TgChatFolder item : folders) {
                    if (item != null && selected.equals(item.getTitle())) {
                        matches = item.containsChat(chat.getId()) && !archived;
                        break;
                    }
                }
            }
            if (matches) result.add(chat);
        }
        Comparator<TgChat> comparator = Comparator.comparing(TgChat::isPinned).reversed()
                .thenComparing(Comparator.comparingLong(TgChat::getPinnedOrder).reversed());
        comparator = newestFirst
                ? comparator.thenComparing(Comparator.comparingInt(TgChat::getLastDate).reversed())
                : comparator.thenComparing(chat -> chat.getTitle().toLowerCase(Locale.ROOT));
        result.sort(comparator);
        return result;
    }
}
