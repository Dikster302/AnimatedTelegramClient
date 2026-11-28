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
    }

    private final Listener listener;

    public TdChatRegistrationController(Listener listener) {
        this.listener = listener;
    }

    public void updatePhoto(long chatId, TdApi.ChatPhotoInfo photo) {
        int fileId = photo == null || photo.small == null ? 0 : photo.small.id;
        if (fileId <= 0) return;
        List<TgChat> updated = new ArrayList<>(listener.chats().size());
        boolean found = false;
        for (TgChat chat : listener.chats()) {
            if (chat.getId() == chatId) {
                updated.add(new TgChat(chat.getId(), chat.getTitle(), chat.getPreview(),
                        chat.getLastDate(), chat.getUnreadCount(), "", chat.getKind(),
                        chat.getArchived(), chat.getStatus(), chat.isOnline(), chat.isPremium(),
                        chat.getLastReadOutboxMessageId(), chat.getHasStory(), chat.getHasUnviewedStory(),
                        chat.isPinned(), chat.isMarkedAsUnread(), chat.isMuted(), chat.getPinnedOrder()));
                found = true;
            } else updated.add(chat);
        }
        if (found) listener.setChats(updated);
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
        List<TgChat> chats = new ArrayList<>();
        for (TgChat chat : listener.chats()) {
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

        int photoId = TdChatMapper.photoFileId(source);
        if (photoId > 0 && item.getAvatarPath().trim().isEmpty()) {
            listener.onChatPhoto(photoId, source.id);
        }
        return item;
    }
}
