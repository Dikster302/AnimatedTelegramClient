package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Mirrors Telegram folder metadata and authoritative per-folder chat positions. */
public final class TdChatFolderStateController {
    public interface Listener {
        List<TgChatFolder> folders();
        void setFolders(List<TgChatFolder> folders);
        void loadFolder(int folderId);
    }

    private final Listener listener;
    private final Map<Integer, Map<Long, TgChatFolder.ChatPosition>> positions = new HashMap<>();

    public TdChatFolderStateController(Listener listener) {
        this.listener = listener;
    }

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
            Map<Long, TgChatFolder.ChatPosition> folderPositions =
                    positions.computeIfAbsent(item.getKey(), key -> new HashMap<>());
            next.add(new TgChatFolder(item.getKey(), item.getValue(), folderPositions));
        }
        positions.keySet().retainAll(titles.keySet());
        listener.setFolders(next);
        for (TgChatFolder folder : next) listener.loadFolder(folder.getId());
    }

    public synchronized void updatePosition(long chatId, TdApi.ChatPosition position) {
        if (position == null || !(position.list instanceof TdApi.ChatListFolder)) return;
        int folderId = ((TdApi.ChatListFolder) position.list).chatFolderId;
        Map<Long, TgChatFolder.ChatPosition> folderPositions =
                positions.computeIfAbsent(folderId, key -> new HashMap<>());
        boolean present = position.order != 0L;
        if (present) {
            folderPositions.put(chatId,
                    new TgChatFolder.ChatPosition(position.isPinned, position.order));
        } else {
            folderPositions.remove(chatId);
        }

        List<TgChatFolder> next = new ArrayList<>();
        List<TgChatFolder> current = listener.folders();
        if (current != null) for (TgChatFolder folder : current) {
            next.add(folder.getId() == folderId
                    ? new TgChatFolder(folder.getId(), folder.getTitle(), folderPositions)
                    : folder);
        }
        listener.setFolders(next);
    }
}
