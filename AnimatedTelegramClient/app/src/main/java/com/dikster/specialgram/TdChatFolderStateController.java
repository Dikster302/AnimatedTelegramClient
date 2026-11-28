package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Mirrors Telegram folder updates and requests the corresponding TDLib chat lists. */
public final class TdChatFolderStateController {
    public interface Listener {
        List<TgChatFolder> folders();
        void setFolders(List<TgChatFolder> folders);
        void loadFolder(int folderId);
    }
    private final Listener listener;
    private final Map<Integer, Set<Long>> membership = new HashMap<>();

    public TdChatFolderStateController(Listener listener) { this.listener = listener; }

    public synchronized void updateFolders(TdApi.ChatFolderInfo[] source) {
        Map<Integer, String> titles = new LinkedHashMap<>();
        if (source != null) for (TdApi.ChatFolderInfo item : source) {
            String title = item == null || item.name == null || item.name.text == null
                    ? "" : item.name.text.text;
            if (item != null && item.id > 0 && title != null && !title.trim().isEmpty())
                titles.put(item.id, title.trim());
        }
        List<TgChatFolder> next = new ArrayList<>();
        for (Map.Entry<Integer, String> item : titles.entrySet()) {
            Set<Long> ids = membership.computeIfAbsent(item.getKey(), key -> new HashSet<>());
            next.add(new TgChatFolder(item.getKey(), item.getValue(), ids));
        }
        membership.keySet().retainAll(titles.keySet());
        listener.setFolders(next);
        for (TgChatFolder folder : next) listener.loadFolder(folder.getId());
    }

    public synchronized void updatePosition(long chatId, TdApi.ChatPosition position) {
        if (position == null || !(position.list instanceof TdApi.ChatListFolder)) return;
        int folderId = ((TdApi.ChatListFolder) position.list).chatFolderId;
        Set<Long> ids = membership.computeIfAbsent(folderId, key -> new HashSet<>());
        boolean present = position.order != 0L;
        if (present) ids.add(chatId); else ids.remove(chatId);
        List<TgChatFolder> next = new ArrayList<>();
        for (TgChatFolder folder : listener.folders()) {
            next.add(folder.getId() == folderId
                    ? folder.withChat(chatId, present) : folder);
        }
        listener.setFolders(next);
    }
}
