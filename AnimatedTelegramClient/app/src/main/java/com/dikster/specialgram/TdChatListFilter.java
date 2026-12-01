package com.dikster.specialgram;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Search, folder filtering and ordering for the Telegram-style chat list. */
public final class TdChatListFilter {
    /** Internal marker for the system archive; never use a visible folder name as identity. */
    public static final String ARCHIVE_LIST_TOKEN = "\u0000archive";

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
            boolean matches;
            if ("Все".equals(selected) || "Все чаты".equals(selected)) {
                matches = !archived;
            } else if (ARCHIVE_LIST_TOKEN.equals(selected)) {
                matches = archived;
            } else {
                // Named folders are never synthesized locally. Their membership comes
                // exclusively from TDLib ChatListFolder positions, so Telegram's own
                // include/exclude rules (bots, groups, channels, muted/read chats, etc.)
                // remain the source of truth.
                matches = false;
                if (folders != null) for (TgChatFolder item : folders) {
                    if (item != null && selected.equals(item.getTitle())) {
                        matches = item.containsChat(chat.getId());
                        break;
                    }
                }
            }
            if (matches) result.add(chat);
        }
        Comparator<TgChat> comparator = (first, second) -> {
            // Pinned chats always stay above regular chats. Their TDLib order is
            // meaningful; for unpinned chats, use the selected user sort instead
            // of the global ChatPosition order (which would mask A-Z sorting).
            int byPinned = Boolean.compare(second.isPinned(), first.isPinned());
            if (byPinned != 0) return byPinned;
            if (first.isPinned()) {
                int byPinnedOrder = Long.compare(second.getPinnedOrder(), first.getPinnedOrder());
                if (byPinnedOrder != 0) return byPinnedOrder;
            }
            int bySelectedSort;
            if (newestFirst) {
                bySelectedSort = Integer.compare(second.getLastDate(), first.getLastDate());
            } else {
                String firstTitle = first.getTitle() == null ? "" : first.getTitle().toLowerCase(Locale.ROOT);
                String secondTitle = second.getTitle() == null ? "" : second.getTitle().toLowerCase(Locale.ROOT);
                bySelectedSort = firstTitle.compareTo(secondTitle);
            }
            return bySelectedSort != 0 ? bySelectedSort : Long.compare(first.getId(), second.getId());
        };
        result.sort(comparator);
        return result;
    }
}
