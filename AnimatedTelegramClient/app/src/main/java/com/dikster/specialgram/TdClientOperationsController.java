package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;

/** Java application command facade over focused TDLib controllers. */
public final class TdClientOperationsController {
    public interface ContactListener { void onReady(TgChat chat); }

    public interface Listener {
        Long myUserId();
        boolean isAuthorized();
        void sendAuthorization(TdApi.Function<?> function, Runnable onFinished, java.util.function.Consumer<TdApi.Error> onError);
        void sendPushNotification(TdApi.Function<?> function);
        boolean isReactionChosen(long messageId, String emoji);
        void clearOperationError();
        void reportOperationError(String message);
    }

    private final Listener listener;
    private final TdPushRegistrationController push;
    private final TdChatListLoader chatList;
    private final TdChatActions chatActions;
    private final TdProfileController profile;
    private final TdContactsController contacts;
    private final TdUserActionsController userActions;
    private final TdChatRegistrationController chatRegistration;
    private final TdPrivacyController privacy;
    private final TdStoryActionsController storyActions;
    private final TdStoryStateController storyState;
    private final TdChatConversationController conversation;
    private final TdAccountActionsController accountActions;
    private final TdMessageActionsController messageActions;
    private final TdAnimatedMessageSendController animatedMessages;
    private final TdOperationErrorController operationErrors;
    private final java.util.ArrayDeque<String> pendingPushPayloads = new java.util.ArrayDeque<>();
    private final java.util.concurrent.atomic.AtomicBoolean authorizationRequestInFlight = new java.util.concurrent.atomic.AtomicBoolean(false);

    public TdClientOperationsController(Listener listener,
            TdPushRegistrationController push, TdChatListLoader chatList,
            TdChatActions chatActions, TdProfileController profile,
            TdContactsController contacts, TdUserActionsController userActions,
            TdChatRegistrationController chatRegistration, TdPrivacyController privacy,
            TdStoryActionsController storyActions, TdStoryStateController storyState,
            TdChatConversationController conversation, TdAccountActionsController accountActions,
            TdMessageActionsController messageActions, TdAnimatedMessageSendController animatedMessages,
            TdOperationErrorController operationErrors) {
        this.listener = listener;
        this.push = push;
        this.chatList = chatList;
        this.chatActions = chatActions;
        this.profile = profile;
        this.contacts = contacts;
        this.userActions = userActions;
        this.chatRegistration = chatRegistration;
        this.privacy = privacy;
        this.storyActions = storyActions;
        this.storyState = storyState;
        this.conversation = conversation;
        this.accountActions = accountActions;
        this.messageActions = messageActions;
        this.animatedMessages = animatedMessages;
        this.operationErrors = operationErrors;
    }

    public void updatePushToken(String token) {
        push.updateToken(token, listener.isAuthorized());
    }

    public synchronized void processPushPayload(String payload) {
        if (payload == null || payload.trim().isEmpty()) return;
        // Firebase can start the process before TDLib has restored the account database.
        // Hold the payload until authorization is ready rather than sending it into an
        // uninitialized session and producing a spurious unknown-chat result.
        if (!listener.isAuthorized()) {
            while (pendingPushPayloads.size() >= 32) pendingPushPayloads.removeFirst();
            pendingPushPayloads.addLast(payload);
            return;
        }
        listener.sendPushNotification(TdAuthorizationController.processPushNotification(payload));
    }

    public synchronized void onAuthorized() {
        while (!pendingPushPayloads.isEmpty()) {
            String payload = pendingPushPayloads.removeFirst();
            listener.sendPushNotification(TdAuthorizationController.processPushNotification(payload));
        }
    }

    public void phone(String value) { sendAuthorization(TdAuthorizationController.setPhoneNumber(value)); }
    public void code(String value) { sendAuthorization(TdAuthorizationController.checkCode(value)); }
    public void password(String value) { sendAuthorization(TdAuthorizationController.checkPassword(value)); }
    public void email(String value) { sendAuthorization(TdAuthorizationController.setEmailAddress(value)); }
    public void emailCode(String value) { sendAuthorization(TdAuthorizationController.checkEmailCode(value)); }
    public void register(String firstName, String lastName) {
        sendAuthorization(TdAuthorizationController.registerUser(firstName, lastName));
    }
    public void resendCode() {
        sendAuthorization(TdAuthorizationController.resendAuthenticationCode());
    }
    public void requestQrLogin() {
        sendAuthorization(TdAuthorizationController.requestQrCodeAuthentication());
    }

    private void sendAuthorization(TdApi.Function<?> function) {
        if (function == null || !authorizationRequestInFlight.compareAndSet(false, true)) return;
        try {
            listener.sendAuthorization(function, () -> authorizationRequestInFlight.set(false), error -> {
                if (error != null) listener.reportOperationError("Ошибка авторизации Telegram (" + error.code + "): " + (error.message == null ? "не удалось отправить запрос" : error.message));
            });
        } catch (RuntimeException failure) {
            authorizationRequestInFlight.set(false);
            throw failure;
        }
    }

    public void loadChats() {
        chatList.load(new TdApi.ChatListMain(), false);
        chatList.load(new TdApi.ChatListArchive(), true);
    }

    public void archiveChat(long id, boolean archived) { chatActions.archive(id, archived); }
    public void toggleChatPinned(long id, boolean pinned, boolean archived) {
        chatActions.togglePinned(id, pinned, archived);
    }
    public void toggleChatPinnedInFolder(long id,boolean pinned,int folderId) {
        chatActions.togglePinnedInFolder(id,pinned,folderId);
    }
    public void addChatToFolder(long id,int folderId) { chatActions.addToFolder(id,folderId); }
    public void deleteChatHistory(long id) { chatActions.deleteHistory(id); }
    public void toggleChatUnread(long id, boolean unread) { chatActions.toggleUnread(id, unread); }
    public void toggleChatMuted(long id, boolean muted) { chatActions.toggleMuted(id, muted); }
    public void openProfile(long chatId) { profile.openProfile(chatId); }
    public void searchProfileSection(long chatId,String tab,TdChatConversationController.ProfileSectionCallback callback) {
        searchProfileSection(chatId,tab,0L,callback);
    }
    public void searchProfileSection(long chatId,String tab,long fromMessageId,
                                     TdChatConversationController.ProfileSectionCallback callback) {
        conversation.searchProfileSection(chatId,tab,fromMessageId,callback);
    }
    public void loadAvailableGifts(TdUserActionsController.AvailableGiftsListener callback) {
        userActions.loadAvailableGifts(callback);
    }
    public void sendGift(long userId,long giftId,TdUserActionsController.Callback callback) {
        listener.clearOperationError();
        userActions.sendGift(userId,giftId,new TdUserActionsController.Callback(){
            @Override public void onResult(TdApi.Object result){
                if(callback!=null)callback.onResult(result);
            }
            @Override public void onError(TdApi.Error error){
                listener.reportOperationError(error==null?"Не удалось отправить подарок":error.message);
                if(callback!=null)callback.onError(error);
            }
        });
    }
    public void loadContacts() { contacts.load(); }

    public void openContact(long userId, ContactListener callback) {
        userActions.createPrivateChat(userId, new TdUserActionsController.Callback() {
            @Override public void onResult(TdApi.Object result) {
                if (!(result instanceof TdApi.Chat)) {
                    listener.reportOperationError("Telegram не вернул созданный личный чат");
                    return;
                }
                TdApi.Chat chat = (TdApi.Chat) result;
                TgChat mapped = chatRegistration.putChat(chat, false);
                if (mapped != null && callback != null) callback.onReady(mapped);
                else listener.reportOperationError("Не удалось открыть личный чат");
            }
            @Override public void onError(TdApi.Error error) {
                listener.reportOperationError(error == null ? "Не удалось открыть личный чат" : error.message);
            }
        });
    }

    public void createBasicGroup(String title, long[] userIds, ContactListener callback) {
        if (userIds == null || userIds.length == 0) {
            listener.reportOperationError("Выбери хотя бы одного участника группы");
            return;
        }
        userActions.createBasicGroup(userIds, title, new TdUserActionsController.Callback() {
            @Override public void onResult(TdApi.Object result) {
                if (!(result instanceof TdApi.Chat)) {
                    listener.reportOperationError("Telegram не вернул созданную группу");
                    return;
                }
                TgChat mapped = chatRegistration.putChat((TdApi.Chat) result, false);
                if (mapped != null && callback != null) callback.onReady(mapped);
                else listener.reportOperationError("Не удалось открыть созданную группу");
            }
            @Override public void onError(TdApi.Error error) {
                listener.reportOperationError(error == null ? "Не удалось создать группу" : error.message);
            }
        });
    }

    public void openSavedMessages(ContactListener callback) {
        Long userId = listener.myUserId();
        if (userId == null) {
            listener.reportOperationError("Не удалось определить аккаунт Telegram");
            return;
        }
        userActions.createPrivateChat(userId, new TdUserActionsController.Callback() {
            @Override public void onResult(TdApi.Object result) {
                if (!(result instanceof TdApi.Chat)) {
                    listener.reportOperationError("Telegram не вернул чат «Избранное»");
                    return;
                }
                TgChat mapped = chatRegistration.putChat((TdApi.Chat) result, false);
                if (mapped != null && callback != null) callback.onReady(mapped);
                else listener.reportOperationError("Не удалось открыть чат «Избранное»");
            }
            @Override public void onError(TdApi.Error error) {
                listener.reportOperationError(error == null ? "Не удалось открыть Избранное" : error.message);
            }
        });
    }

    public void loadPrivacySettings() { privacy.loadAll(); }
    public void setLastSeenPrivacy(String value) { privacy.set(TdPrivacyController.STATUS, value); }
    public void setPhonePrivacy(String value) { privacy.set(TdPrivacyController.PHONE, value); }
    public void setPhotoPrivacy(String value) { privacy.set(TdPrivacyController.PHOTO, value); }
    public void closeProfile() { profile.closeProfile(); }

    public void openStory(long chatId, int storyId) {
        storyActions.open(chatId, storyId);
        storyState.markViewed(chatId, storyId);
    }
    public void closeStory(long chatId, int storyId) { storyActions.close(chatId, storyId); }
    public void reactToStory(long chatId, int storyId, String emoji) {
        storyActions.react(chatId, storyId, emoji == null ? "❤️" : emoji);
    }

    public void postPhotoStory(String path, String caption) {
        postPhotoStory(path, caption, 1);
    }

    public void postPhotoStory(String path, String caption, int privacyMode) {
        postPhotoStory(path, caption, privacyMode, 86400);
    }

    public void postPhotoStory(String path, String caption, int privacyMode, int activePeriod) {
        postPhotoStory(path, caption, privacyMode, activePeriod, new long[0], new long[0]);
    }

    public void postPhotoStory(String path, String caption, int privacyMode, int activePeriod,
                               long[] selectedUserIds, long[] excludedUserIds) {
        listener.clearOperationError();
        Long userId = listener.myUserId();
        if (userId == null) {
            listener.reportOperationError("Не удалось определить аккаунт Telegram");
            return;
        }
        storyActions.postPhoto(userId, path, caption, privacyMode, activePeriod,
                selectedUserIds, excludedUserIds);
    }

    public void postVideoStory(String path, double duration) {
        postVideoStory(path, duration, "", 1);
    }

    public void postVideoStory(String path, double duration, String caption) {
        postVideoStory(path, duration, caption, 1);
    }

    public void postVideoStory(String path, double duration, String caption, int privacyMode) {
        postVideoStory(path, duration, caption, privacyMode, 86400);
    }

    public void postVideoStory(String path, double duration, String caption, int privacyMode, int activePeriod) {
        postVideoStory(path, duration, caption, privacyMode, activePeriod, new long[0], new long[0]);
    }

    public void postVideoStory(String path, double duration, String caption, int privacyMode,
                               int activePeriod, long[] selectedUserIds, long[] excludedUserIds) {
        listener.clearOperationError();
        Long userId = listener.myUserId();
        if (userId == null) {
            listener.reportOperationError("Не удалось определить аккаунт Telegram");
            return;
        }
        storyActions.postVideo(userId, path, duration, caption, privacyMode, activePeriod,
                selectedUserIds, excludedUserIds);
    }

    public void openChat(long id) { conversation.openChat(id); }
    public void closeChat() { conversation.closeChat(); }
    public void searchChatMessages(long chatId, String query) {
        conversation.searchChatMessages(chatId, query);
    }
    public void loadOlderMessages(long chatId) { conversation.loadOlderMessages(chatId); }

    public void updateMyProfile(String firstName, String lastName, String username, String bio) {
        listener.clearOperationError();
        Long id = listener.myUserId();
        accountActions.updateProfile(firstName, lastName, username, bio, id == null ? 0L : id);
    }
    public void setMyProfilePhoto(String path) {
        listener.clearOperationError();
        Long id = listener.myUserId();
        accountActions.setProfilePhoto(path, id == null ? 0L : id);
    }

    public void sendSticker(long chatId, String path) {
        listener.clearOperationError();
        messageActions.sendSticker(chatId, path);
    }

    public void sendAnimation(long chatId,String path,String caption){
        listener.clearOperationError();
        messageActions.sendAnimation(chatId,path,caption);
    }

    public void sendPhoto(long chatId, String path, String caption) {
        listener.clearOperationError();
        messageActions.sendPhoto(chatId, path, caption);
    }
    public void sendAudioFile(long chatId,String path,int duration){
        listener.clearOperationError();
        messageActions.sendAudioFile(chatId,path,duration);
    }
    public void sendLocation(long chatId,double latitude,double longitude,float accuracy){
        messageActions.sendLocation(chatId,latitude,longitude,accuracy);
    }

    public void sendContact(long chatId,String phone,String firstName,String lastName){
        listener.clearOperationError();
        messageActions.sendContact(chatId,phone,firstName,lastName);
    }
    public void sendDocument(long chatId, String path, String caption) {
        listener.clearOperationError();
        messageActions.sendDocument(chatId, path, caption);
    }
    public void sendVideo(long chatId, String path, String shape) {
        listener.clearOperationError();
        messageActions.sendVideo(chatId, path, shape);
    }
    public void sendVideoNote(long chatId,String path,int duration,int length,String shape) {
        listener.clearOperationError();
        messageActions.sendVideoNote(chatId,path,duration,length,shape);
    }
    public void sendVoiceNote(long chatId,String path,int duration,byte[] waveform) {
        listener.clearOperationError();
        messageActions.sendVoiceNote(chatId,path,duration,waveform);
    }
    public void reactToMessage(long chatId, long messageId, String emoji) {
        listener.clearOperationError();
        messageActions.react(chatId, messageId, emoji,
                listener.isReactionChosen(messageId, emoji));
    }
    public void forwardMessage(long fromChatId, long toChatId, long messageId) {
        listener.clearOperationError();
        messageActions.forward(fromChatId, toChatId, messageId);
    }
    public void pinMessage(long chatId, long messageId, boolean pin) {
        listener.clearOperationError();
        messageActions.pin(chatId, messageId, pin);
    }
    public void deleteMessage(long chatId, long messageId, boolean revoke) {
        listener.clearOperationError();
        messageActions.delete(chatId, messageId, revoke);
    }
    public void clearHistory(long chatId, boolean revoke) {
        listener.clearOperationError();
        messageActions.clearHistory(chatId, revoke);
    }
    public void editMessage(long chatId, long messageId, String text) {
        listener.clearOperationError();
        messageActions.editText(chatId, messageId, text);
    }
    public void editMessage(long chatId,TgMessage message,String text){
        if(message==null)return;
        listener.clearOperationError();
        String kind=message.getMediaKind()==null?"":message.getMediaKind();
        switch(kind){
            case "video":
                messageActions.editCaption(chatId,message.getId(),text,message.getVideoShape());
                break;
            case "photo":case "document":case "audio":case "animation":case "gif":
                messageActions.editCaption(chatId,message.getId(),text);
                break;
            default:
                messageActions.editText(chatId,message.getId(),text);
                break;
        }
    }
    public void sendPlain(long chatId, String text, Long replyToMessageId) {
        listener.clearOperationError();
        messageActions.sendText(chatId, text, replyToMessageId);
    }
    public void replyToStory(long chatId, int storyId, String text) {
        listener.clearOperationError();
        messageActions.replyToStory(chatId, storyId, text);
    }
    public void sendAnimated(long chatId, String text, Long replyToMessageId) {
        animatedMessages.send(chatId, text, replyToMessageId);
    }

    public void clearOperationError() { operationErrors.clear(); }
    public void reportOperationError(String message) { operationErrors.report(message); }
}
