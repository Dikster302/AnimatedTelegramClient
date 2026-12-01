package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** Applies TDLib chat-list and read-marker updates to immutable UI state. */
public final class TdChatStateController {
    public static final class State {
        public final List<TgChat> chats;
        public final List<TgMessage> messages;
        State(List<TgChat> chats, List<TgMessage> messages) {
            this.chats = chats;
            this.messages = messages;
        }
    }

    private static final int MAX_PRE_ACTIVITY_STATUS = 512;
    private static final ConcurrentMap<Long, String> PRE_ACTIVITY_STATUS = new ConcurrentHashMap<>();
    // A chat can leave one list before TDLib announces its position in the other list.
    // Keep the model briefly available so the following positive position can restore it.
    private static final long PENDING_LIST_REMOVAL_TTL_MS = 120_000L;
    private static final int MAX_PENDING_LIST_REMOVALS = 512;
    private static final class PendingListRemoval {
        final TgChat chat;
        final long createdAt;
        PendingListRemoval(TgChat chat, long createdAt) {
            this.chat = chat;
            this.createdAt = createdAt;
        }
    }
    private static final ConcurrentMap<Long, PendingListRemoval> PENDING_LIST_REMOVALS =
            new ConcurrentHashMap<>();

    private TdChatStateController() { }

    public static List<TgChat> updateTitle(List<TgChat> source, long chatId, String title) {
        List<TgChat> result = new ArrayList<>(source.size());
        for (TgChat chat : source) result.add(chat.getId() == chatId
                ? copyChat(chat, title, chat.getPreview(), chat.getLastDate(), chat.getUnreadCount(),
                    chat.getLastReadOutboxMessageId(), chat.isPinned(), chat.isMarkedAsUnread(), chat.isMuted())
                : chat);
        return result;
    }

    public static List<TgChat> updatePreview(List<TgChat> source, long chatId, TdApi.Message message) {
        List<TgChat> result = new ArrayList<>(source.size());
        for (TgChat chat : source) {
            if (chat.getId() == chatId) {
                // TDLib sends a null last_message when the chat has no remaining
                // messages. Clear the old preview and timestamp instead of leaving
                // a deleted message visible in the chat list.
                String preview = message == null ? ""
                        : TdMessageTextFormatter.preview(message.content);
                int date = message == null ? 0 : message.date;
                result.add(copyChat(chat, chat.getTitle(), preview, date, chat.getUnreadCount(),
                        chat.getLastReadOutboxMessageId(), chat.isPinned(), chat.isMarkedAsUnread(), chat.isMuted()));
            } else result.add(chat);
        }
        sortChats(result);
        return result;
    }

    public static List<TgChat> updateUnreadCount(List<TgChat> source, long chatId, int unreadCount) {
        List<TgChat> result = new ArrayList<>(source.size());
        for (TgChat chat : source) result.add(chat.getId() == chatId
                ? copyChat(chat, chat.getTitle(), chat.getPreview(), chat.getLastDate(), unreadCount,
                    chat.getLastReadOutboxMessageId(), chat.isPinned(), chat.isMarkedAsUnread(), chat.isMuted())
                : chat);
        return result;
    }

    public static List<TgChat> updatePinned(List<TgChat> source, long chatId, TdApi.ChatPosition position) {
        if (!(position.list instanceof TdApi.ChatListMain)
                && !(position.list instanceof TdApi.ChatListArchive)) return source;
        prunePendingListRemovals((System.nanoTime() / 1_000_000L));
        boolean positionIsArchive = position.list instanceof TdApi.ChatListArchive;
        List<TgChat> result = new ArrayList<>(source.size() + 1);
        TgChat current = null;
        for (TgChat chat : source) {
            if (chat.getId() == chatId) current = chat;
            else result.add(chat);
        }
        if (position.order > 0L) {
            // Positive position is authoritative for the target list. It may also
            // complete a move whose old-list removal arrived first.
            if (current == null) current = takePendingListRemoval(chatId, (System.nanoTime() / 1_000_000L));
            else PENDING_LIST_REMOVALS.remove(chatId);
            if (current != null)
                result.add(copyChatWithPosition(current, positionIsArchive,
                        position.isPinned, position.order));
        } else if (current != null) {
            // order=0 removes the chat from this particular list. If it is already
            // represented in the opposite list, this is just the old half of a move.
            if (current.getArchived() == positionIsArchive) {
                PENDING_LIST_REMOVALS.put(chatId,
                        new PendingListRemoval(current, (System.nanoTime() / 1_000_000L)));
            } else {
                result.add(current);
                PENDING_LIST_REMOVALS.remove(chatId);
            }
        } else {
            PendingListRemoval pending = PENDING_LIST_REMOVALS.get(chatId);
            if (pending != null && pending.chat.getArchived() != positionIsArchive)
                PENDING_LIST_REMOVALS.remove(chatId);
        }
        sortChats(result);
        return result;
    }

    private static TgChat takePendingListRemoval(long chatId, long now) {
        PendingListRemoval pending = PENDING_LIST_REMOVALS.remove(chatId);
        if (pending == null || now - pending.createdAt > PENDING_LIST_REMOVAL_TTL_MS) return null;
        return pending.chat;
    }

    private static void prunePendingListRemovals(long now) {
        for (java.util.Map.Entry<Long, PendingListRemoval> entry : PENDING_LIST_REMOVALS.entrySet()) {
            PendingListRemoval pending = entry.getValue();
            if (pending == null || now - pending.createdAt > PENDING_LIST_REMOVAL_TTL_MS)
                PENDING_LIST_REMOVALS.remove(entry.getKey(), pending);
        }
        if (PENDING_LIST_REMOVALS.size() > MAX_PENDING_LIST_REMOVALS) {
            for (Long id : PENDING_LIST_REMOVALS.keySet()) {
                PENDING_LIST_REMOVALS.remove(id);
                if (PENDING_LIST_REMOVALS.size() <= MAX_PENDING_LIST_REMOVALS) break;
            }
        }
    }

    /** TDLib position.order is authoritative for both pinned and unpinned chats. */
    static void sortChats(List<TgChat> chats) {
        chats.sort((first, second) -> {
            int byPosition = Long.compare(second.getPinnedOrder(), first.getPinnedOrder());
            return byPosition != 0 ? byPosition : Long.compare(second.getId(), first.getId());
        });
    }

    private static TgChat copyChatWithPosition(TgChat c, boolean archived, boolean pinned, long order) {
        return new TgChat(c.getId(), c.getTitle(), c.getPreview(), c.getLastDate(),
                c.getUnreadCount(), c.getAvatarPath(), c.getKind(), archived, c.getStatus(),
                c.isOnline(), c.isPremium(), c.getLastReadOutboxMessageId(), c.getHasStory(),
                c.getHasUnviewedStory(), pinned, c.isMarkedAsUnread(), c.isMuted(),
                order);
    }

    public static List<TgChat> updateMarkedUnread(List<TgChat> source, long chatId, boolean unread) {
        List<TgChat> result = new ArrayList<>(source.size());
        for (TgChat chat : source) result.add(chat.getId() == chatId
                ? copyChat(chat, chat.getTitle(), chat.getPreview(), chat.getLastDate(), chat.getUnreadCount(),
                    chat.getLastReadOutboxMessageId(), chat.isPinned(), unread, chat.isMuted())
                : chat);
        return result;
    }

    private static void rememberPreActivityStatus(long chatId, String status) {
        if (status == null || status.isEmpty()) return;
        PRE_ACTIVITY_STATUS.putIfAbsent(chatId, status);
        if (PRE_ACTIVITY_STATUS.size() > MAX_PRE_ACTIVITY_STATUS) {
            for (Long id : PRE_ACTIVITY_STATUS.keySet()) {
                if (PRE_ACTIVITY_STATUS.size() <= MAX_PRE_ACTIVITY_STATUS) break;
                PRE_ACTIVITY_STATUS.remove(id);
            }
        }
    }

    public static List<TgChat> updateActivity(List<TgChat> source, long chatId, String activity) {
        List<TgChat> result = new ArrayList<>(source.size());
        for (TgChat c : source) {
            if (c.getId() == chatId) {
                String status;
                if (activity == null || activity.isEmpty()) status = PRE_ACTIVITY_STATUS.remove(chatId);
                else {
                    if (!c.getStatus().startsWith("печатает") && !c.getStatus().startsWith("записывает")
                            && !c.getStatus().startsWith("отправляет") && !c.getStatus().startsWith("выбирает"))
                        rememberPreActivityStatus(chatId, c.getStatus());
                    status = activity;
                }
                if (status == null) status = "";
                result.add(new TgChat(c.getId(), c.getTitle(), c.getPreview(),
                    c.getLastDate(), c.getUnreadCount(), c.getAvatarPath(), c.getKind(), c.getArchived(),
                    status, c.isOnline(),
                    c.isPremium(), c.getLastReadOutboxMessageId(), c.getHasStory(), c.getHasUnviewedStory(),
                    c.isPinned(), c.isMarkedAsUnread(), c.isMuted(), c.getPinnedOrder()));
            } else result.add(c);
        }
        return result;
    }

    public static List<TgChat> updateMuted(List<TgChat> source, long chatId, TdApi.ChatNotificationSettings settings) {
        boolean muted = settings != null && settings.muteFor > 0;
        List<TgChat> result = new ArrayList<>(source.size());
        for (TgChat chat : source) result.add(chat.getId() == chatId
                ? copyChat(chat, chat.getTitle(), chat.getPreview(), chat.getLastDate(), chat.getUnreadCount(),
                    chat.getLastReadOutboxMessageId(), chat.isPinned(), chat.isMarkedAsUnread(), muted)
                : chat);
        return result;
    }

    public static State updateOutboxRead(List<TgChat> chats, List<TgMessage> messages,
                                         Long activeChatId, long chatId, long lastReadId) {
        List<TgChat> updatedChats = new ArrayList<>(chats.size());
        for (TgChat chat : chats) updatedChats.add(chat.getId() == chatId
                ? copyChat(chat, chat.getTitle(), chat.getPreview(), chat.getLastDate(), chat.getUnreadCount(),
                    lastReadId, chat.isPinned(), chat.isMarkedAsUnread(), chat.isMuted())
                : chat);

        List<TgMessage> updatedMessages = messages;
        if (activeChatId != null && activeChatId == chatId) {
            updatedMessages = new ArrayList<>(messages.size());
            for (TgMessage message : messages) {
                if (message.getOutgoing()) {
                    updatedMessages.add(copyRead(message, message.getId() <= lastReadId));
                } else updatedMessages.add(message);
            }
        }
        return new State(updatedChats, updatedMessages);
    }

    private static TgChat copyChat(TgChat c, String title, String preview, int lastDate,
                                   int unreadCount, long readId, boolean pinned,
                                   boolean markedUnread, boolean muted) {
        return new TgChat(c.getId(), title, preview, lastDate, unreadCount, c.getAvatarPath(),
                c.getKind(), c.getArchived(), c.getStatus(), c.isOnline(), c.isPremium(), readId,
                c.getHasStory(), c.getHasUnviewedStory(), pinned, markedUnread, muted,c.getPinnedOrder());
    }

    private static TgMessage copyRead(TgMessage m, boolean read) {
        return new TgMessage(m.getId(), m.getText(), m.getOutgoing(), m.getDate(), read,
                m.getVideoShape(), m.getVideoPath(), m.getReplyToMessageId(), m.getReplyToText(),
                m.getReactions(), m.getPhotoPath(), m.getMediaKind(), m.getMediaPath(),
                m.getMediaName(), m.getMediaMimeType(), m.getMediaDuration(), m.getMediaSize(),
                m.isPinned()).withSenderId(m.getSenderId());
    }
}
