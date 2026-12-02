package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Applies message-related TDLib updates and reconciles animated-message send IDs. */
public final class TdMessageStateController {
    public interface Listener {
        Long activeChatId();
        List<TgChat> chats();
        List<TgMessage> messages();
        void setMessages(List<TgMessage> messages);
        /** Publishes a live message edit without writing the entire active page to disk. */
        void setMessagesTransient(List<TgMessage> messages);
        void deleteMessages(long chatId, List<Long> messageIds);
        void cacheMessage(long chatId, TgMessage message);
        void refreshCachedMessage(long chatId, long messageId);
        void replaceCachedMessage(long chatId, long oldMessageId, TgMessage confirmedMessage);
        TgMessage mapMessage(TdApi.Message message, long readMarker);
        String animatedText(long messageId);
        void moveAnimatedText(long oldMessageId, long newMessageId);
        void enqueueViewedMessages(long chatId, long[] messageIds);
        boolean shouldAutoDeleteIncoming(long chatId, int messageDate);
        void deleteIncomingForEveryone(long chatId, TdApi.Message message);
    }

    private final Listener listener;
    private final TdAnimatedMessageController animatedMessages;
    private final Map<Long, Long> confirmedIds;
    private final Map<Long, List<String>> pendingEdits;

    public TdMessageStateController(Listener listener,
                                    TdAnimatedMessageController animatedMessages,
                                    Map<Long, Long> confirmedIds,
                                    Map<Long, List<String>> pendingEdits) {
        this.listener = listener;
        this.animatedMessages = animatedMessages;
        this.confirmedIds = confirmedIds;
        this.pendingEdits = pendingEdits;
    }

    public boolean handle(TdApi.Object update) {
        if (update instanceof TdApi.UpdateDeleteMessages) {
            TdApi.UpdateDeleteMessages value = (TdApi.UpdateDeleteMessages) update;
            Set<Long> deleted = new HashSet<>();
            for (long id : value.messageIds) deleted.add(id);
            listener.deleteMessages(value.chatId, new ArrayList<>(deleted));
            if (isActive(value.chatId)) {
                List<TgMessage> messages = new ArrayList<>();
                for (TgMessage message : listener.messages())
                    if (!deleted.contains(message.getId())) messages.add(message);
                listener.setMessages(messages);
            }
            return true;
        }
        if (update instanceof TdApi.UpdateNewMessage) {
            TdApi.Message message = ((TdApi.UpdateNewMessage) update).message;
            // ./mute applies to private chats only. Start the revoke request before mapping,
            // caching or exposing the incoming message to the UI.
            if (!message.isOutgoing && message.chatId > 0L
                    && listener.shouldAutoDeleteIncoming(message.chatId, message.date)) {
                listener.deleteIncomingForEveryone(message.chatId, message);
                return true;
            }
            TgMessage mapped = listener.mapMessage(message, readMarker(message.chatId));
            // UpdateNewMessage can race with the final animated EditMessageText.
            // Prefer the newest locally tracked text instead of briefly restoring
            // the first-character payload delivered by the original SendMessage.
            String animatedText = listener.animatedText(message.id);
            if (animatedText != null && !animatedText.equals(mapped.getText()))
                mapped = copy(mapped, animatedText, mapped.isRead(), mapped.getReplyToText(),
                        mapped.isPinned(), mapped.getReactions());
            listener.cacheMessage(message.chatId, mapped);
            if (isActive(message.chatId)) {
                String replyText = mapped.getReplyToText();
                for (TgMessage item : listener.messages()) {
                    if (item.getId() == mapped.getReplyToMessageId()) {
                        replyText = item.getText();
                        break;
                    }
                }
                List<TgMessage> messages = new ArrayList<>(listener.messages());
                messages.add(copy(mapped, mapped.getText(), mapped.isRead(), replyText,
                        mapped.isPinned(), mapped.getReactions()));
                LinkedHashMap<Long, TgMessage> unique = new LinkedHashMap<>();
                for (TgMessage item : messages) unique.put(item.getId(), item);
                messages = new ArrayList<>(unique.values());
                messages.sort(TgMessageOrder.CHRONOLOGICAL);
                listener.setMessages(messages);
                if (!message.isOutgoing) listener.enqueueViewedMessages(message.chatId,
                        new long[]{message.id});
            }
            return true;
        }
        if (update instanceof TdApi.UpdateMessageContent) {
            TdApi.UpdateMessageContent value = (TdApi.UpdateMessageContent) update;
            if (isActive(value.chatId)) {
                String animatedText = listener.animatedText(value.messageId);
                String text = animatedText == null
                        ? TdMessageTextFormatter.display(value.newContent) : animatedText;
                updateMessageContent(value.chatId, value.messageId, text,
                        animatedText != null);
            } else {
                listener.refreshCachedMessage(value.chatId, value.messageId);
            }
            return true;
        }
        if (update instanceof TdApi.UpdateMessageIsPinned) {
            TdApi.UpdateMessageIsPinned value = (TdApi.UpdateMessageIsPinned) update;
            if (isActive(value.chatId))
                updateMessage(value.chatId, value.messageId, null, null, value.isPinned, null);
            else
                listener.refreshCachedMessage(value.chatId, value.messageId);
            return true;
        }
        if (update instanceof TdApi.UpdateMessageInteractionInfo) {
            TdApi.UpdateMessageInteractionInfo value = (TdApi.UpdateMessageInteractionInfo) update;
            if (isActive(value.chatId)) {
                List<TgReaction> reactions = TdMessageMapper.mapReactions(value.interactionInfo);
                updateMessage(value.chatId, value.messageId, null, null, null, reactions);
            } else {
                listener.refreshCachedMessage(value.chatId, value.messageId);
            }
            return true;
        }
        if (update instanceof TdApi.UpdateMessageSendSucceeded) {
            TdApi.UpdateMessageSendSucceeded value = (TdApi.UpdateMessageSendSucceeded) update;
            long oldId = value.oldMessageId;
            long newId = value.message.id;
            List<String> characters;
            synchronized (confirmedIds) {
                // Keep the old->new id only until the initial SendMessage callback
                // consumes it. If that callback already stored pending edits, consume
                // them here and do not retain an unnecessary id mapping.
                confirmedIds.put(oldId, newId);
                characters = pendingEdits.remove(oldId);
                if (characters != null) confirmedIds.remove(oldId);
            }
            // The local animated text is keyed by TDLib's temporary ID until
            // send confirmation. Move it before replacing the row with the server ID,
            // otherwise the confirmation can briefly restore the initial one-grapheme text.
            listener.moveAnimatedText(oldId, newId);
            TgMessage confirmed = listener.mapMessage(value.message, readMarker(value.message.chatId));
            String animatedText = listener.animatedText(newId);
            if (animatedText != null && !animatedText.equals(confirmed.getText()))
                confirmed = copy(confirmed, animatedText, confirmed.isRead(),
                        confirmed.getReplyToText(), confirmed.isPinned(), confirmed.getReactions());
            listener.replaceCachedMessage(value.message.chatId, oldId, confirmed);
            if (characters != null)
                animatedMessages.schedule(value.message.chatId, newId, characters);
            return true;
        }
        return false;
    }

    /**
     * Message-content updates can arrive every 40 ms during Specialgram's animated send.
     * Publish the changed row to the UI immediately, but never serialize the whole
     * 500-message page for each character. Ordinary edits still persist just that row.
     */
    private void updateMessageContent(long chatId, long messageId, String text,
                                      boolean animatedInProgress) {
        List<TgMessage> current = listener.messages();
        List<TgMessage> updated = new ArrayList<>(current.size());
        TgMessage changed = null;
        for (TgMessage message : current) {
            if (message.getId() == messageId) {
                changed = copy(message, text, message.isRead(), message.getReplyToText(),
                        message.isPinned(), message.getReactions());
                updated.add(changed);
            } else {
                updated.add(message);
            }
        }
        if (changed == null) return;
        listener.setMessagesTransient(updated);
        if (!animatedInProgress) listener.cacheMessage(chatId, changed);
    }

    private void updateMessage(long chatId, long messageId, String text, Boolean read,
                               Boolean pinned, List<TgReaction> reactions) {
        List<TgMessage> updated = new ArrayList<>(listener.messages().size());
        for (TgMessage message : listener.messages()) {
            if (message.getId() != messageId) {
                updated.add(message);
            } else {
                updated.add(copy(message,
                        text == null ? message.getText() : text,
                        read == null ? message.isRead() : read,
                        message.getReplyToText(),
                        pinned == null ? message.isPinned() : pinned,
                        reactions == null ? message.getReactions() : reactions));
            }
        }
        listener.setMessages(updated);
    }

    private long readMarker(long chatId) {
        for (TgChat chat : listener.chats())
            if (chat.getId() == chatId) return chat.getLastReadOutboxMessageId();
        return 0L;
    }

    private boolean isActive(long chatId) {
        Long active = listener.activeChatId();
        return active != null && active == chatId;
    }

    private static TgMessage copy(TgMessage message, String text, boolean read, String replyText,
                                  boolean pinned, List<TgReaction> reactions) {
        return new TgMessage(message.getId(), text, message.getOutgoing(), message.getDate(), read,
                message.getVideoShape(), message.getVideoPath(), message.getReplyToMessageId(),
                replyText, reactions, message.getPhotoPath(), message.getMediaKind(),
                message.getMediaPath(), message.getMediaName(), message.getMediaMimeType(),
                message.getMediaDuration(), message.getMediaSize(), pinned, message.getMediaWaveform())
                .withSenderId(message.getSenderId());
    }
}
