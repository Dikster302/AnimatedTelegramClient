package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.ArrayList;
import java.util.List;

/** Registers TDLib chat snapshots and hands off related user, story and avatar requests. */
public final class TdChatRegistrationController {
    public interface Listener {
        List<TgChat> chats();
        void setChats(List<TgChat> chats);
        void enqueueChatStories(long chatId);
        void onPrivateChatUser(long userId, long chatId);
        void onChatPhoto(int fileId, long chatId);
        default String persistAvatar(int fileId, String sourcePath) { return sourcePath; }
    }

    private final Listener listener;

    public TdChatRegistrationController(Listener listener) {
        this.listener = listener;
    }

    public void updatePhoto(long chatId, TdApi.ChatPhotoInfo photo) {
        int fileId = photo == null || photo.small == null ? 0 : photo.small.id;
        List<TgChat> current = listener.chats();
        List<TgChat> updated = new ArrayList<>(current == null ? 0 : current.size());
        boolean found = false;
        if (current != null) for (TgChat chat : current) {
            if (chat.getId() == chatId) {
                // Clear the previous local path immediately. This handles both a new
                // photo (which will be downloaded below) and explicit photo removal.
                updated.add(new TgChat(chat.getId(), chat.getTitle(), chat.getPreview(),
                        chat.getLastDate(), chat.getUnreadCount(), "", chat.getKind(),
                        chat.getArchived(), chat.getStatus(), chat.isOnline(), chat.isPremium(),
                        chat.getLastReadOutboxMessageId(), chat.getHasStory(), chat.getHasUnviewedStory(),
                        chat.isPinned(), chat.isMarkedAsUnread(), chat.isMuted(), chat.getPinnedOrder()));
                found = true;
            } else updated.add(chat);
        }
        if (found) listener.setChats(updated);
        // Also notify with fileId=0 so an old in-flight download can be detached on removal.
        listener.onChatPhoto(fileId, chatId);
    }

    public TgChat putChat(TdApi.Chat source, boolean archived) {
        TgChat previous = null;
        for (TgChat chat : listener.chats()) {
            if (chat.getId() == source.id) {
                previous = chat;
                break;
            }
        }
        TgChat item = TdChatMapper.map(source, archived, previous);
        int photoId = TdChatMapper.photoFileId(source);
        String completedPhotoPath = completedPhotoPath(source);
        if (photoId > 0 && completedPhotoPath != null) {
            // Persist before publishing the snapshot so the visible chat and disk cache
            // both receive the durable path, not TDLib's temporary download location.
            String persistentPath = listener.persistAvatar(photoId, completedPhotoPath);
            if (persistentPath != null && !persistentPath.trim().isEmpty())
                item = copyAvatar(item, persistentPath);
        }

        List<TgChat> chats = new ArrayList<>();
        List<TgChat> current = listener.chats();
        if (current != null) for (TgChat chat : current) {
            if (chat.getId() != source.id) chats.add(chat);
        }
        chats.add(item);
        TdChatStateController.sortChats(chats);
        listener.setChats(chats);

        // Re-request active stories after every TDLib chat snapshot, including chats restored
        // from the local cache. ChatStoryRequestQueue applies a per-chat cooldown and deduplication.
        listener.enqueueChatStories(source.id);
        Long userId = TdChatMapper.privateUserId(source);
        if (userId != null) listener.onPrivateChatUser(userId, source.id);

        if (photoId > 0 && completedPhotoPath == null) {
            // Queue incomplete files even when a previous avatar path exists: it may
            // belong to an older photo and must not suppress the current download.
            listener.onChatPhoto(photoId, source.id);
        }
        return item;
    }

    private static String completedPhotoPath(TdApi.Chat chat) {
        if (chat == null || chat.photo == null || chat.photo.small == null
                || chat.photo.small.local == null) return null;
        TdApi.LocalFile local = chat.photo.small.local;
        if (!local.isDownloadingCompleted || local.path == null || local.path.trim().isEmpty()
                || !new java.io.File(local.path).isFile()) return null;
        return local.path;
    }

    private static TgChat copyAvatar(TgChat chat, String path) {
        return new TgChat(chat.getId(), chat.getTitle(), chat.getPreview(), chat.getLastDate(),
                chat.getUnreadCount(), path, chat.getKind(), chat.getArchived(), chat.getStatus(),
                chat.isOnline(), chat.isPremium(), chat.getLastReadOutboxMessageId(),
                chat.getHasStory(), chat.getHasUnviewedStory(), chat.isPinned(),
                chat.isMarkedAsUnread(), chat.isMuted(), chat.getPinnedOrder());
    }
}
