package com.dikster.specialgram;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Regression checks for global and per-folder chat ordering. */
public final class TdChatListFilterSmoke {
    private static TgChat chat(long id, String title, int date, boolean archived,
                               boolean pinned, long pinnedOrder) {
        return new TgChat(id, title, "", date, 0, "", "Личный чат", archived, "",
                false, false, 0L, false, false, pinned, false, false, pinnedOrder);
    }

    private static void expectIds(List<TgChat> chats, long... ids) {
        if (chats.size() != ids.length) {
            throw new AssertionError("Expected " + ids.length + " chats, got " + chats.size());
        }
        for (int i = 0; i < ids.length; i++) {
            if (chats.get(i).getId() != ids[i]) {
                throw new AssertionError("At " + i + " expected chat " + ids[i]
                        + " but got " + chats.get(i).getId());
            }
        }
    }

    public static void main(String[] args) {
        List<TgChat> chats = Arrays.asList(
                chat(1, "Older", 100, false, false, 0),
                chat(2, "Newest", 300, false, false, 0),
                chat(3, "Pinned low", 50, false, true, 10),
                chat(4, "Pinned high", 40, false, true, 20),
                chat(5, "Archive newer", 500, true, false, 0),
                chat(6, "Archive older", 200, true, false, 0));

        expectIds(TdChatListFilter.filter(chats, "", true, false, "Все чаты"),
                4, 3, 2, 1);
        expectIds(TdChatListFilter.filter(chats, "", false, false, "Все чаты"),
                4, 3, 1, 2);
        expectIds(TdChatListFilter.filter(chats, "", true, false,
                TdChatListFilter.ARCHIVE_LIST_TOKEN), 5, 6);

        Map<Long, TgChatFolder.ChatPosition> positions = new HashMap<>();
        positions.put(1L, new TgChatFolder.ChatPosition(false, 100));
        positions.put(2L, new TgChatFolder.ChatPosition(false, 300));
        positions.put(3L, new TgChatFolder.ChatPosition(true, 10));
        positions.put(4L, new TgChatFolder.ChatPosition(true, 20));
        TgChatFolder folder = new TgChatFolder(7, "Работа", positions);
        expectIds(TdChatListFilter.filter(chats, "", true, false, "Работа",
                Collections.singletonList(folder)), 4, 3, 2, 1);
        expectIds(TdChatListFilter.filter(chats, "new", true, false, "Все чаты"),
                2);
    }
}
