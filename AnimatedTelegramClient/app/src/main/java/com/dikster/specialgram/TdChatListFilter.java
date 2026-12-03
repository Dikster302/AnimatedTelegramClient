package com.dikster.specialgram;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Search, folder filtering and ordering for the Telegram-style chat list. */
public final class TdChatListFilter {
    /** Internal marker for the system archive; never use a visible folder name as identity. */
    public static final String ARCHIVE_LIST_TOKEN = "\0archive";

    private TdChatListFilter() { }

    public static List<TgChat> filter(List<TgChat> chats, String query,
                                     boolean newestFirst, boolean unreadOnly, String folder) {
        return filter(chats, query, newestFirst, unreadOnly, folder,
                java.util.Collections.emptyList());
    }

    public static List<TgChat> filter(List<TgChat> chats, String query,
                                     boolean newestFirst, boolean unreadOnly, String folder,
                                     List<TgChatFolder> folders) {
        // Trim and collapse whitespace so accidental spaces around a query
        // cannot make every chat disappear from the result list.
        String needle = normalizeSearchText(query);
        String selected = folder == null ? "Все чаты" : folder;
        boolean allChats = "Все".equals(selected) || "Все чаты".equals(selected);
        boolean archive = ARCHIVE_LIST_TOKEN.equals(selected);

        TgChatFolder selectedFolder = null;
        if (!allChats && !archive && folders != null) {
            for (TgChatFolder item : folders) {
                if (item != null && selected.equals(item.getTitle())) {
                    selectedFolder = item;
                    break;
                }
            }
        }

        List<TgChat> result = new ArrayList<>();
        if (chats == null) return result;
        for (TgChat chat : chats) {
            if (chat == null) continue;
            String title = normalizeSearchText(chat.getTitle());
            String preview = normalizeSearchText(chat.getPreview());
            if (!title.contains(needle) && !preview.contains(needle)) continue;
            if (unreadOnly && chat.getUnreadCount() <= 0) continue;

            boolean matches = allChats ? !chat.getArchived()
                    : archive ? chat.getArchived()
                    : selectedFolder != null && selectedFolder.containsChat(chat.getId());
            if (matches) result.add(chat);
        }

        final TgChatFolder folderPositions = selectedFolder;
        Comparator<TgChat> comparator = (first, second) -> {
            boolean firstPinned = folderPositions == null
                    ? first.isPinned() : folderPositions.isChatPinned(first.getId());
            boolean secondPinned = folderPositions == null
                    ? second.isPinned() : folderPositions.isChatPinned(second.getId());
            int byPinned = Boolean.compare(secondPinned, firstPinned);
            if (byPinned != 0) return byPinned;

            long firstOrder = folderPositions == null
                    ? first.getPinnedOrder() : folderPositions.getChatOrder(first.getId());
            long secondOrder = folderPositions == null
                    ? second.getPinnedOrder() : folderPositions.getChatOrder(second.getId());
            if (firstPinned) {
                int byPinnedOrder = Long.compare(secondOrder, firstOrder);
                if (byPinnedOrder != 0) return byPinnedOrder;
            }

            int bySelectedSort;
            if (newestFirst) {
                // Custom folders follow TDLib's per-folder order. All Chats and Archive
                // use the selected date sort rather than silently reverting to TDLib's
                // global position order when the user changes the sort setting.
                bySelectedSort = folderPositions == null
                        ? Integer.compare(second.getLastDate(), first.getLastDate())
                        : Long.compare(secondOrder, firstOrder);
            } else {
                String firstTitle = first.getTitle() == null
                        ? "" : first.getTitle().toLowerCase(Locale.ROOT);
                String secondTitle = second.getTitle() == null
                        ? "" : second.getTitle().toLowerCase(Locale.ROOT);
                bySelectedSort = firstTitle.compareTo(secondTitle);
            }
            if (bySelectedSort != 0) return bySelectedSort;

            int byPosition = Long.compare(secondOrder, firstOrder);
            return byPosition != 0 ? byPosition : Long.compare(first.getId(), second.getId());
        };
        result.sort(comparator);
        return result;
    }

    private static String normalizeSearchText(String value) {
        if(value==null)return "";
        return value.trim().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);
    }
}
