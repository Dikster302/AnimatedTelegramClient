package com.dikster.specialgram;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.Build;
import android.util.Log;
import org.drinkless.tdlib.Client;
import org.drinkless.tdlib.TdApi;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import com.dikster.specialgram.data.ChatCacheRepository;

/** Native Java TDLib client: owns state, update routing, request dispatch and all controllers. */
public final class TdLibClient implements AutoCloseable {
    private static final class StoryAlbumLoad {
        final TgStory[] stories;
        final StoryAlbumStoriesCallback callback;
        final Set<Integer> fileIds = ConcurrentHashMap.newKeySet();
        final AtomicInteger pending = new AtomicInteger();
        final AtomicBoolean finished = new AtomicBoolean();
        final AtomicBoolean sealed = new AtomicBoolean();
        StoryAlbumLoad(int count, StoryAlbumStoriesCallback callback) {
            stories = new TgStory[count];
            this.callback = callback;
        }
    }
    private static final class StoryAlbumFileWaiter {
        final StoryAlbumLoad load;
        final int index;
        StoryAlbumFileWaiter(StoryAlbumLoad load, int index) {
            this.load = load;
            this.index = index;
        }
    }
    private final Context app;
    private boolean callServiceRunning;
    private boolean callServiceVideo;
    private boolean callServiceStartFailed;
    private long callServiceUserId;
    private boolean incomingCallNotificationVisible;
    private boolean incomingCallNotificationVideo;
    private long incomingCallNotificationUserId;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ChatCacheRepository chatCacheRepository;
    private final AtomicBoolean chatStateInitialized = new AtomicBoolean(false);
    private final Object chatStateLock = new Object();
    private final Object notificationRemovalLock = new Object();
    private final ArrayDeque<long[]> pendingNotificationRemovals = new ArrayDeque<>();
    private final ArrayDeque<Integer> pendingNotificationGroupRemovals = new ArrayDeque<>();
    private Long lastMessageCacheChatId;
    private final TdLibClientState<Auth> auth = new TdLibClientState<>(Auth.Loading);
    private final TdLibClientState<List<TgChat>> chats = new TdLibClientState<>(Collections.emptyList());
    private final TdLibClientState<List<TgChatFolder>> chatFolders = new TdLibClientState<>(Collections.emptyList());
    private final TdLibClientState<List<TgMessage>> messages = new TdLibClientState<>(Collections.emptyList());
    private final TdLibClientState<List<TgMessage>> searchResults = new TdLibClientState<>(Collections.emptyList());
    private final TdLibClientState<List<TgStory>> stories = new TdLibClientState<>(Collections.emptyList());
    private final TdLibClientState<List<TgStory>> archivedStories = new TdLibClientState<>(Collections.emptyList());
    private final TdLibClientState<String> profileMusic = new TdLibClientState<>("");
    private final AtomicBoolean archivedStoriesRequested = new AtomicBoolean(false);
    private final java.util.concurrent.atomic.AtomicLong profileGiftsRequestedForUser =
            new java.util.concurrent.atomic.AtomicLong(0L);
    private final TdLibClientState<List<TgContact>> contacts = new TdLibClientState<>(Collections.emptyList());
    private final TdLibClientState<TgProfile> profile = new TdLibClientState<>(null);
    private final TdLibClientState<TgAccount> account = new TdLibClientState<>(null);
    private final TdLibClientState<String> privacyLastSeen = new TdLibClientState<>("Загружаем…");
    private final TdLibClientState<String> privacyPhone = new TdLibClientState<>("Загружаем…");
    private final TdLibClientState<String> privacyPhoto = new TdLibClientState<>("Загружаем…");
    private final TdLibClientState<Map<Integer,String>> privacyExtra = new TdLibClientState<>(Collections.emptyMap());
    private final TdLibClientState<TgCallState> callState = new TdLibClientState<>(null);
    private final TdLibClientState<String> operationError = new TdLibClientState<>(null);

    private final TdChatSessionController chatSession = new TdChatSessionController();
    private final TdProfileSessionController profileSession = new TdProfileSessionController();
    private final Map<Long, List<String>> pendingEdits = new ConcurrentHashMap<>();
    private final Map<Long, String> pendingAnimatedText = new ConcurrentHashMap<>();
    private final Set<Long> animatedMessageFetches = ConcurrentHashMap.newKeySet();
    private final Map<Integer, Long> fileToChat = new ConcurrentHashMap<>();
    private final Map<Integer, TdPair<Long, Long>> videoFileToMessage = new ConcurrentHashMap<>();
    private final Map<Integer, TdPair<Long, Long>> mediaFileToMessage = new ConcurrentHashMap<>();
    private final Map<Integer, TdPair<Long, Integer>> storyFileToKey = new ConcurrentHashMap<>();
    private final Map<Integer, List<StoryAlbumFileWaiter>> storyAlbumFileWaiters = new ConcurrentHashMap<>();
    private final Map<Integer,TdPair<Long,Integer>> profilePhotoFileToIndex = new ConcurrentHashMap<>();
    private final Map<Integer,Long> contactPhotoFileToUser = new ConcurrentHashMap<>();
    private final Map<Long,java.util.Set<Long>> profilePhotoIds = new ConcurrentHashMap<>();
    private final Map<Long, Long> userToChat = new ConcurrentHashMap<>();
    private final Map<Long, Long> confirmedIds = new ConcurrentHashMap<>();

    private volatile Long myUserId;
    private volatile Integer myPhotoFileId;
    private volatile Long myPhotoId;
    private volatile Long myChatId;
    private final Client client;
    private final TdRequestGateway requestGateway;
    private final TdNotificationController notificationController;
    private final TdFileDownloadQueue fileDownloadQueue;
    private final ChatStoryRequestQueue storyQueue;
    private final TdAnimatedMessageController animatedMessageController;
    private final TdUserFullInfoQueue userFullInfoQueue;
    private final TdMessageViewQueue messageViewQueue;
    private final TdUserActionsController userActions;
    private final TdProfileController profileController;
    private final TdAccountStateController accountStateController;
    private final TdUserUpdateStateController userUpdateStateController;
    private final TdUserUpdateRouter userUpdateRouter;
    private final TdAccountActionsController accountActions;
    private final TdChatHistoryController chatHistoryController;
    private final java.util.Queue<Long> historyPrefetchQueue = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private final java.util.Set<Long> historyPrefetchQueued = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean historyPrefetchRunning = new AtomicBoolean(false);
    private final TdChatConversationController chatConversationController;
    private final TdStoryContentQueue storyContentQueue;
    private final TdStoryStateController storyStateController;
    private final TdStoryActionsController storyActions;
    private final TdMessageActionsController messageActions;
    private final TdMessageMappingController mapping;
    private final TdStickerController stickerController;
    private final TdGifController gifController;
    private final TdMessageStateController messageStateController;
    private final TdFileStateController fileStateController;
    private final TdPushRegistrationController pushRegistrationController;
    private final TdPrivacyController privacyController;
    private final TdCallController callController;
    private final TdChatActions chatActions;
    private final TdContactsController contactsController;
    private final TdChatRegistrationController chatRegistrationController;
    private final TdChatListLoader chatListLoader;
    private final TdChatFolderStateController chatFolderStateController;
    private final TdAuthorizationStateRouter authorizationStateRouter;
    private final TdUpdateStateController updateStateController;
    private final TdUpdateDispatchQueue updateDispatchQueue;
    private final TdOperationErrorController operationErrorController;
    private final TdAnimatedMessageSendController animatedMessageSendController;
    private final TdClientLifecycleController lifecycleController;
    private final TdClientOperationsController operationsController;

    public TdLibClient(Context context) {
        app = context.getApplicationContext();
        SpecialgramIncomingCallNotification.cancel(app);
        notificationController = new TdNotificationController(app, chatId -> {
            for (TgChat chat : chats.getValue()) if (chat.getId() == chatId) return chat.getTitle();
            return "Specialgram";
        });
        chatCacheRepository = new ChatCacheRepository(app);
        chatCacheRepository.load(cached -> {
            // Apply the disk snapshot only if no TDLib update has arrived first.
            synchronized (chatStateLock) {
                if (!cached.isEmpty() && chatStateInitialized.compareAndSet(false, true))
                    chats.setValue(cached);
            }
        });
        updateDispatchQueue = new TdUpdateDispatchQueue(new TdUpdateDispatchQueue.Listener() {
            @Override public void onUpdate(TdApi.Object update) { dispatchUpdate(update); }
            @Override public void onDispatchError(TdApi.Object update, RuntimeException failure) {
                DiagnosticsJournal.record(app, "Update" + update.getClass().getSimpleName(),
                        500, failure.getMessage());
            }
        });
        final TdStoryStateController[] storyStateRef = new TdStoryStateController[1];

        animatedMessageController = new TdAnimatedMessageController((function, callback, reportError) ->
                send(function, callback == null ? null : callback::onResult,
                        callback == null ? null : callback::onError, reportError),
                new TdAnimatedMessageController.TextProgressListener() {
                    @Override public void onTextProgress(long chatId, long messageId, String text) {
                        // Intermediate 40 ms character frames are UI-only. Persist
                        // once when the complete text has been acknowledged.
                        mainHandler.post(() -> applyAnimatedTextProgress(chatId, messageId, text, false));
                    }
                    @Override public void onTextProgressFinished(long chatId, long messageId, String text) {
                        mainHandler.post(() -> {
                            // If the row is not in the active list yet, keep the final text
                            // until the coalesced GetMessage callback has reconciled it.
                            if (applyAnimatedTextProgress(chatId, messageId, text, true)
                                    && !animatedMessageFetches.contains(messageId))
                                pendingAnimatedText.remove(messageId, text);
                        });
                    }
                    @Override public void onTextProgressError(long chatId, long messageId, TdApi.Error error) {
                        mainHandler.post(() -> {
                            pendingAnimatedText.remove(messageId);
                            reportOperationError(error == null || error.message == null
                                    ? "Не удалось завершить анимацию текста" : error.message);
                        });
                    }
                });

        fileDownloadQueue = new TdFileDownloadQueue(new TdFileDownloadQueue.Requester() {
            @Override public void send(TdApi.Function<?> function, TdFileDownloadQueue.Callback callback) {
                TdLibClient.this.send(function, callback::onResult, callback::onError, false);
            }
        }, new TdFileDownloadQueue.Listener() {
            @Override public void onFailed(int fileId, String reason) {
                mainHandler.post(() -> markStoryMediaUnavailable(fileId, reason));
            }
        });

        storyQueue = new ChatStoryRequestQueue(new ChatStoryRequestQueue.Requester() {
            @Override public void request(long chatId, ChatStoryRequestQueue.Callback callback) {
                TdLibClient.this.send(new TdApi.GetChatActiveStories(chatId),
                        callback::onResult, callback::onError, false);
            }
        }, result -> {
            if (result instanceof TdApi.ChatActiveStories)
                storyStateRef[0].updateChatStories((TdApi.ChatActiveStories) result);
        });

        mapping = new TdMessageMappingController(
                new TdMessageMappingController.Listener() {
                    @Override public String replyText(long messageId) {
                        for (TgMessage item : messages.getValue())
                            if (item.getId() == messageId) return item.getText();
                        return "";
                    }
                    @Override public void enqueueMediaFile(TdApi.File file, long chatId,
                                                            long messageId, String kind) {
                        fileDownloadQueue.enqueue(file.id);
                    }
                }, videoFileToMessage, mediaFileToMessage);

        operationErrorController = new TdOperationErrorController(new TdOperationErrorController.Listener() {
            @Override public void onOperationError(String value) { operationError.setValue(value); }
            @Override public void onClearOperationError() { operationError.setValue(null); }
        });
        animatedMessageSendController = new TdAnimatedMessageSendController(
                animatedMessageController, confirmedIds, pendingEdits, this::clearOperationError);

        client = TdClientFactory.create(new TdClientFactory.Listener() {
            @Override public void onUpdate(TdApi.Object update) { updateDispatchQueue.accept(update); }
            @Override public void onUpdateError(Throwable error) {
                // Ошибка обработки отдельного update не означает потерю авторизации.
                // Не переводим весь интерфейс в экран «Не удалось подключиться»:
                // TDLib продолжает присылать следующие обновления.
                String message = error == null || error.getMessage() == null
                        ? "Unknown TDLib update callback error" : error.getMessage();
                DiagnosticsJournal.record(app, "UpdateCallback", -1, message);
            }
            @Override public void onFatalError(Throwable error) {
                // Только фатальная ошибка клиента действительно завершает подключение.
                auth.setValue(new Auth.Error(error.getMessage() == null ? "TDLib fatal error" : error.getMessage()));
            }
        });
        TdRequestDispatcher dispatcher = new TdRequestDispatcher(app, client);
        requestGateway = new TdRequestGateway(dispatcher, operationError::setValue);

        stickerController = new TdStickerController((function, callback) ->
                send(function, callback == null ? null : callback::onResult,
                        callback == null ? null : callback::onError, false));

        gifController = new TdGifController((function, callback) ->
                send(function, callback == null ? null : callback::onResult,
                        callback == null ? null : callback::onError, false));

        userFullInfoQueue = new TdUserFullInfoQueue((function, callback) ->
                send(function, callback::onResult, callback::onError, false),
                (userId, info) -> {
                    if (myUserId != null && myUserId == userId) {
                        TgAccount latestAccount = TgModelStateController.withBio(account.getValue(),
                                info.bio == null ? "" : info.bio.text);
                        if (latestAccount != null) {
                            TdApi.Birthdate birthdate = info.birthdate;
                            String birthdayValue = "";
                            if (birthdate != null && birthdate.month > 0 && birthdate.day > 0) {
                                birthdayValue = birthdate.year > 0
                                        ? String.format(Locale.ROOT, "%04d-%02d-%02d",
                                                birthdate.year, birthdate.month, birthdate.day)
                                        : String.format(Locale.ROOT, "0000-%02d-%02d",
                                                birthdate.month, birthdate.day);
                            }
                            account.setValue(latestAccount.withBirthdate(birthdayValue));
                        }
                        TdApi.Audio audio = info.firstProfileAudio;
                        String music = "";
                        if (audio != null) {
                            String title = audio.title == null ? "" : audio.title.trim();
                            String performer = audio.performer == null ? "" : audio.performer.trim();
                            music = title;
                            if (!performer.isEmpty()) music = music.isEmpty() ? performer : music + " · " + performer;
                        }
                        profileMusic.setValue(music);
                        loadMyProfileGifts(userId);
                        loadMyArchivedStories();
                    }
                });

        accountStateController = new TdAccountStateController(new TdAccountStateController.Listener() {
            @Override public TgAccount account() { return TdLibClient.this.account.getValue(); }
            @Override public void setAccount(TgAccount value) { TdLibClient.this.account.setValue(value); }
            @Override public void setMyUserId(long value) { myUserId = value; }
            @Override public void setMyPhotoFileId(Integer value) { myPhotoFileId = value; }
            @Override public void setMyPhotoId(Long value) { myPhotoId = value; }
            @Override public void enqueueUserFullInfo(long userId) { userFullInfoQueue.enqueue(userId); }
            @Override public void enqueueFileDownload(int fileId) { fileDownloadQueue.enqueue(fileId); }
            @Override public String persistAvatar(int fileId,String sourcePath) { return PersistentAvatarStore.persist(app,fileId,sourcePath); }
        });

        messageViewQueue = new TdMessageViewQueue((function, callback) ->
                send(function, callback::onResult, callback::onError, false));

        // Profile lookups are optional background requests. A missing user/full-info/gifts
        // response must not raise the app-wide connection banner while opening a profile.
        userActions = new TdUserActionsController((function, callback) ->
                send(function, callback::onResult, callback::onError, false));

        profileController = new TdProfileController(userActions, profileSession,
                new TdProfileController.Listener() {
                    @Override public TgChat findChat(long chatId) {
                        for (TgChat item : chats.getValue()) if (item.getId() == chatId) return item;
                        return null;
                    }
                    @Override public TgProfile profile() { return profile.getValue(); }
                    @Override public void setProfile(TgProfile value) { profile.setValue(value); }
                    @Override public void onPrivateChatUser(long userId, long chatId) {
                        userToChat.put(userId,chatId);
                        profilePhotoIds.remove(userId);
                        profilePhotoFileToIndex.entrySet().removeIf(entry->entry.getValue().getFirst()==userId);
                    }
                    @Override public void onProfileUser(TdApi.User user, long chatId) {
                        setChats(TdUserStateController.updateChatUser(chats.getValue(), userToChat, user));
                        int photoId = user.profilePhoto == null || user.profilePhoto.small == null
                                ? 0 : user.profilePhoto.small.id;
                        if (photoId > 0) { fileToChat.put(photoId, chatId); fileDownloadQueue.enqueue(photoId); }
                    }

                    @Override public void onProfilePhotos(long userId,TdApi.ChatPhotos photos) {
                        profilePhotoIds.computeIfAbsent(userId,key->java.util.concurrent.ConcurrentHashMap.newKeySet());
                        if(photos!=null&&photos.photos!=null)
                            for(TdApi.ChatPhoto photo:photos.photos)appendProfilePhoto(userId,photo);
                    }
                    @Override public void onProfileExtraPhotos(long userId,TdApi.ChatPhoto personal,
                            TdApi.ChatPhoto main,TdApi.ChatPhoto publicPhoto){
                        appendProfilePhoto(userId,personal);
                        appendProfilePhoto(userId,main);
                        appendProfilePhoto(userId,publicPhoto);
                    }
                    @Override public void onProfileLoadError(TdApi.Error error) {
                        if (error == null) return;
                        operationError.setValue("Не удалось загрузить профиль (" + error.code + "): "
                                + (error.message == null ? "ошибка Telegram" : error.message));
                    }
                });

        userUpdateStateController = new TdUserUpdateStateController(new TdUserUpdateStateController.State() {
            @Override public List<TgChat> chats() { return chats.getValue(); }
            @Override public void setChats(List<TgChat> value) { TdLibClient.this.setChats(value); }
            @Override public List<TgContact> contacts() { return contacts.getValue(); }
            @Override public void setContacts(List<TgContact> value) { contacts.setValue(value); }
            @Override public TgProfile profile() { return profile.getValue(); }
            @Override public void setProfile(TgProfile value) { profile.setValue(value); }
            @Override public Long myUserId() { return myUserId; }
            @Override public void setLastSeenPrivacy(String value) { privacyLastSeen.setValue(value); }
            @Override public void setPhonePrivacy(String value) { privacyPhone.setValue(value); }
            @Override public void setPhotoPrivacy(String value) { privacyPhoto.setValue(value); }
            @Override public void setPrivacyExtra(int type,String value){setPrivacyExtraValue(type,value);}
        }, userToChat, profileController, accountStateController);
        userUpdateRouter = new TdUserUpdateRouter(userUpdateStateController);

        accountActions = new TdAccountActionsController((function, callback) ->
                send(function, callback::onResult, callback::onError, true),
                new TdAccountActionsController.Listener() {
                    @Override public void onAccountUser(TdApi.User user) {
                        Long previousMainPhotoId=myPhotoId;
                        accountStateController.updateAccount(user);
                        Long currentMainPhotoId=myPhotoId;
                        // When the owner changes their main avatar, the previous main photo
                        // becomes part of the historical gallery. It was intentionally marked
                        // as seen while it was the main photo, so release only that ID and reload
                        // the history without disturbing deduplication for all other photos.
                        if(previousMainPhotoId!=null
                                &&!previousMainPhotoId.equals(currentMainPhotoId)){
                            java.util.Set<Long> known=profilePhotoIds.get(user.id);
                            if(known!=null)known.remove(previousMainPhotoId);
                            loadMyProfilePhotos();
                        }
                    }
                    @Override public void onBioUpdated(String bio) {
                        account.setValue(TgModelStateController.withBio(account.getValue(), bio));
                    }
                    @Override public void onValidationError(String message) { operationError.setValue(message); }
                });

        chatHistoryController = new TdChatHistoryController((function, callback) ->
                send(function, callback::onResult, callback::onError, false));
        chatConversationController = new TdChatConversationController(chatSession, chatHistoryController,
                new TdChatConversationController.Listener() {
                    @Override public List<TgChat> chats() { return chats.getValue(); }
                    @Override public void setChats(List<TgChat> value) { TdLibClient.this.setChats(value); }
                    @Override public List<TgMessage> messages() { return messages.getValue(); }
                    @Override public void setMessages(List<TgMessage> value) { setActiveMessages(value); }
                    @Override public void loadCachedMessages(long chatId, TdChatConversationController.CacheCallback callback) {
                        chatCacheRepository.loadMessages(chatId, callback::onLoaded);
                    }
                    @Override public void openTdChat(long chatId) {
                        send(new TdApi.OpenChat(chatId), null, null, false);
                    }
                    @Override public void closeTdChat(long chatId) {
                        send(new TdApi.CloseChat(chatId), null, null, false);
                    }
                    @Override public void setSearchResults(List<TgMessage> value) { searchResults.setValue(value); }
                    @Override public TgMessage mapMessage(TdApi.Message value, long marker) {
                        return mapping.map(value, marker);
                    }
                    @Override public void enqueueViewedMessages(long chatId, long[] ids) {
                        messageViewQueue.enqueue(chatId, ids);
                    }
                    @Override public void onOperationError(String message) {
                        operationError.setValue(message == null ? "Не удалось выполнить действие с перепиской" : message);
                    }
                });

        storyContentQueue = new TdStoryContentQueue((function, callback) ->
                send(function, callback::onResult, callback::onError, false),
                new TdStoryContentQueue.Listener() {
                    @Override public void onStory(TdApi.Story story, boolean viewed) {
                        storyStateRef[0].updateStory(story, viewed);
                        updateStoryAlbumMetadata(story);
                    }
                    @Override public void onStoryMetadata(TdApi.Story story) {
                        // Album-only refresh must not overwrite the story's read state.
                        updateStoryAlbumMetadata(story);
                    }
                    @Override public void onError(TdApi.Error error) {
                        reportOperationError(error == null || error.message == null
                                ? "Не удалось загрузить историю" : error.message);
                    }
                    @Override public void onUnavailable(long chatId, int storyId) {
                        storyStateRef[0].removeUnavailableStory(chatId, storyId);
                    }
                });

        storyStateController = new TdStoryStateController(new TdStoryStateController.Listener() {
            @Override public List<TgChat> chats() { return chats.getValue(); }
            @Override public List<TgStory> stories() { return stories.getValue(); }
            @Override public void setChats(List<TgChat> value) { TdLibClient.this.setChats(value); }
            @Override public void setStories(List<TgStory> value) { stories.setValue(value); }
            @Override public void enqueueStoryContent(long chatId, int storyId, boolean viewed) {
                storyContentQueue.enqueue(chatId, storyId, viewed);
            }
            @Override public void onStoryMediaFile(TdApi.File file, TgStory story) {
                storyFileToKey.put(file.id, new TdPair<>(story.getChatId(), story.getStoryId()));
                fileDownloadQueue.enqueue(file.id);
            }
        });
        storyStateRef[0] = storyStateController;

        storyActions = new TdStoryActionsController((function, callback) ->
                send(function, callback == null ? null : callback::onResult,
                        callback == null ? null : callback::onError, false),
                new TdStoryActionsController.Listener() {
                    @Override public void onStoryPosted(TdApi.Story story) {
                        storyStateController.updateStory(story, false);
                        Long userId = myUserId;
                        if (userId != null) {
                            List<TgChat> next = new ArrayList<>();
                            for (TgChat item : chats.getValue())
                                next.add(item.getId() == userId
                                        ? TgModelStateController.withStoryFlags(item, true, true) : item);
                            setChats(next);
                        }
                    }
                    @Override public void onValidationError(String message) { reportOperationError(message); }
                    @Override public void onOperationError(String message) {
                        reportOperationError(message == null ? "Не удалось выполнить действие с историей" : message);
                    }
                });

        messageActions = new TdMessageActionsController((function, callback) ->
                send(function, callback == null ? null : callback::onResult,
                        callback == null ? null : callback::onError, false),
                new TdMessageActionsController.Listener() {
                    @Override public void onMessageDeleted(long chatId, long id) {
                        chatCacheRepository.deleteMessages(chatId, Collections.singletonList(id));
                        if (Objects.equals(chatSession.getActiveChat(), chatId)) {
                            List<TgMessage> next = new ArrayList<>();
                            for (TgMessage item : messages.getValue()) if (item.getId() != id) next.add(item);
                            messages.setValue(next);
                        }
                    }
                    @Override public void onHistoryCleared(long chatId) {
                        if (Objects.equals(chatSession.getActiveChat(), chatId))
                            messages.setValue(Collections.emptyList());
                        chatCacheRepository.clearMessages(chatId);
                        List<TgChat> next = new ArrayList<>();
                        for (TgChat item : chats.getValue())
                            next.add(item.getId() == chatId ? TgModelStateController.clearHistoryPreview(item) : item);
                        setChats(next);
                    }
                    @Override public void onOperationError(String message) { reportOperationError(message); }
                });

        messageStateController = new TdMessageStateController(new TdMessageStateController.Listener() {
            @Override public Long activeChatId() { return chatSession.getActiveChat(); }
            @Override public List<TgChat> chats() { return chats.getValue(); }
            @Override public List<TgMessage> messages() { return messages.getValue(); }
            @Override public void setMessages(List<TgMessage> value) { setActiveMessages(value); }
            @Override public void setMessagesTransient(List<TgMessage> value) {
                messages.setValue(value == null ? Collections.emptyList() : value);
            }
            @Override public void deleteMessages(long chatId, List<Long> ids) { chatCacheRepository.deleteMessages(chatId, ids); }
            @Override public void cacheMessage(long chatId, TgMessage message) {
                chatCacheRepository.upsertMessages(chatId, Collections.singletonList(message));
            }
            @Override public void refreshCachedMessage(long chatId, long messageId) {
                send(new TdApi.GetMessage(chatId, messageId), result -> {
                    if (result instanceof TdApi.Message) {
                        TgMessage refreshed = mapping.map((TdApi.Message) result, readMarkerForChat(chatId));
                        chatCacheRepository.upsertMessages(chatId, Collections.singletonList(refreshed));
                    }
                }, null, false);
            }
            @Override public void replaceCachedMessage(long chatId, long oldMessageId, TgMessage confirmedMessage) {
                chatCacheRepository.replaceMessageId(chatId, oldMessageId, confirmedMessage);
                if (!Objects.equals(chatSession.getActiveChat(), chatId)) return;

                // TDLib сначала публикует временное сообщение, а затем подтверждает его новым ID.
                // Обновляем live-state атомарным снимком, чтобы временная запись не оставалась в UI.
                LinkedHashMap<Long, TgMessage> reconciled = new LinkedHashMap<>();
                for (TgMessage current : messages.getValue()) {
                    if (current.getId() == oldMessageId || current.getId() == confirmedMessage.getId()) {
                        reconciled.put(confirmedMessage.getId(), confirmedMessage);
                    } else {
                        reconciled.put(current.getId(), current);
                    }
                }
                if (!reconciled.containsKey(confirmedMessage.getId()))
                    reconciled.put(confirmedMessage.getId(), confirmedMessage);

                List<TgMessage> next = new ArrayList<>(reconciled.values());
                next.sort(TgMessageOrder.CHRONOLOGICAL);
                setActiveMessages(next);
            }
            @Override public TgMessage mapMessage(TdApi.Message value, long marker) { return mapping.map(value, marker); }
            @Override public String animatedText(long messageId) { return pendingAnimatedText.get(messageId); }
            @Override public void moveAnimatedText(long oldMessageId, long newMessageId) {
                String text = pendingAnimatedText.remove(oldMessageId);
                if (text != null) pendingAnimatedText.put(newMessageId, text);
            }
            @Override public void enqueueViewedMessages(long chatId, long[] ids) { messageViewQueue.enqueue(chatId, ids); }
            @Override public boolean shouldAutoDeleteIncoming(long chatId, int messageDate) {
                return shouldAutoDeleteIncomingMessage(chatId, messageDate);
            }
            @Override public void deleteIncomingForEveryone(long chatId, TdApi.Message incoming) {
                if (incoming == null) return;
                send(new TdApi.DeleteMessages(chatId, new long[]{incoming.id}, true), result -> {
                    if (!(result instanceof TdApi.Ok))
                        restoreIncomingAfterAutoDeleteFailure(chatId, incoming,
                                "Telegram не подтвердил удаление входящего сообщения у обоих участников");
                }, error -> restoreIncomingAfterAutoDeleteFailure(chatId, incoming,
                        error == null || error.message == null
                                ? "Не удалось удалить входящее сообщение у обоих участников" : error.message), false);
            }
        }, animatedMessageController, confirmedIds, pendingEdits);

        fileStateController = new TdFileStateController(new TdFileStateController.Listener() {
            @Override public Long activeChatId() { return chatSession.getActiveChat(); }
            @Override public List<TgChat> chats() { return chats.getValue(); }
            @Override public void setChats(List<TgChat> value) { TdLibClient.this.setChats(value); }
            @Override public TgProfile profile() { return profile.getValue(); }
            @Override public void setProfile(TgProfile value) { profile.setValue(value); }
            @Override public List<TgMessage> messages() { return messages.getValue(); }
            @Override public void setMessages(List<TgMessage> value) { setActiveMessages(value); }
            @Override public void refreshCachedMessage(long chatId, long messageId) {
                send(new TdApi.GetMessage(chatId, messageId), result -> {
                    if (result instanceof TdApi.Message) {
                        TgMessage refreshed = mapping.map((TdApi.Message) result, 0L);
                        chatCacheRepository.upsertMessages(chatId, Collections.singletonList(refreshed));
                    }
                }, null, false);
            }
            @Override public List<TgStory> stories() { return stories.getValue(); }
            @Override public void setStories(List<TgStory> value) { stories.setValue(value); }
            @Override public List<TgStory> archivedStories() { return archivedStories.getValue(); }
            @Override public void setArchivedStories(List<TgStory> value) { archivedStories.setValue(value); }
            @Override public TgAccount account() { return account.getValue(); }
            @Override public void setAccount(TgAccount value) { account.setValue(value); }
            @Override public void markDownloadCompleted(int fileId) { fileDownloadQueue.markCompleted(fileId); }
            @Override public boolean isMyPhotoFile(int fileId) { return myPhotoFileId != null && myPhotoFileId == fileId; }
            @Override public String persistAvatar(int fileId, String sourcePath) {
                return PersistentAvatarStore.persist(app, fileId, sourcePath);
            }
            @Override public void onProfilePhotoDownloaded(long userId,int photoIndex,String path){
                TgProfile current=profile.getValue();
                if(current!=null&&current.getUserId()==userId)
                    profile.setValue(current.withPhotoPath(photoIndex,path));
                TgAccount own=account.getValue();
                if(myUserId!=null&&myUserId==userId&&own!=null)
                    account.setValue(own.withPhotoPath(photoIndex,path));
            }
            @Override public void onContactPhotoDownloaded(long userId,String path){
                List<TgContact> current=contacts.getValue();
                List<TgContact> updated=new ArrayList<>(current.size());
                for(TgContact contact:current)updated.add(contact.getId()==userId
                        ?new TgContact(contact.getId(),contact.getName(),contact.getUsername(),
                            contact.getPhone(),contact.getStatus(),contact.isOnline(),
                            contact.isPremium(),path,contact.getLastSeen()):contact);
                contacts.setValue(updated);
            }
            @Override public void onStoryFileDownloaded(TdApi.File file,long chatId,int storyId){
                if(file!=null&&file.local!=null&&file.local.path!=null)
                    completeStoryAlbumFile(file.id,file.local.path);
            }
        }, fileToChat, videoFileToMessage, mediaFileToMessage, storyFileToKey,
                profilePhotoFileToIndex,contactPhotoFileToUser);

        pushRegistrationController = new TdPushRegistrationController(app, (function, callback) ->
                send(function, callback::onResult, callback::onError, false));
        privacyController = new TdPrivacyController((function, callback) ->
                send(function, callback::onResult, callback::onError, true),
                new TdPrivacyController.Listener() {
                    @Override public void onValue(int type, String value) {
                        if(type==TdPrivacyController.STATUS)privacyLastSeen.setValue(value);
                        else if(type==TdPrivacyController.PHONE)privacyPhone.setValue(value);
                        else if(type==TdPrivacyController.PHOTO)privacyPhoto.setValue(value);
                        else setPrivacyExtraValue(type,value);
                    }
                    @Override public void onError(int type, String message) {
                        String setting;
                        switch(type){
                            case TdPrivacyController.STATUS:setting="последнего посещения";break;
                            case TdPrivacyController.PHONE:setting="номера телефона";break;
                            case TdPrivacyController.PHOTO:setting="фотографии профиля";break;
                            case TdPrivacyController.BIO:setting="описания";break;
                            case TdPrivacyController.BIRTHDATE:setting="даты рождения";break;
                            case TdPrivacyController.FORWARDED_LINK:setting="ссылки в пересылках";break;
                            case TdPrivacyController.CHAT_INVITES:setting="приглашений в группы";break;
                            case TdPrivacyController.CALLS:setting="звонков";break;
                            case TdPrivacyController.PEER_TO_PEER_CALLS:setting="P2P-звонков";break;
                            case TdPrivacyController.FIND_BY_PHONE:setting="поиска по номеру";break;
                            case TdPrivacyController.PRIVATE_VOICE_VIDEO_NOTES:setting="голосовых и видеосообщений";break;
                            case TdPrivacyController.PROFILE_AUDIO:setting="музыки в профиле";break;
                            default:setting="конфиденциальности";
                        }
                        operationError.setValue("Не удалось обновить настройки " + setting + ": " + message);
                    }
                });
        chatActions = new TdChatActions((function, callback) ->
                send(function, callback::onResult, callback::onError, true),
                new TdChatActions.Listener() {
                    @Override public void onRefreshChats() { loadChats(); }
                    @Override public void onOperationError(String message) {
                        operationError.setValue(message);
                    }
                });
        contactsController = new TdContactsController((function, callback) ->
                send(function, callback::onResult, callback::onError, false),
                new TdContactsController.Listener() {
                    @Override public void onUser(TdApi.User user) {
                    contacts.setValue(TdUserStateController.updateContact(contacts.getValue(), user));
                    setChats(TdUserStateController.updateChatUser(chats.getValue(), userToChat, user));
                    TdApi.ProfilePhoto photo=user.profilePhoto;
                    TdApi.File small=photo==null?null:photo.small;
                    if(small!=null&&small.id>0
                            &&(small.local==null||!small.local.isDownloadingCompleted)){
                        contactPhotoFileToUser.put(small.id,user.id);
                        fileDownloadQueue.enqueue(small.id);
                    }
                    }
                    @Override public void onLoadError(String message) {
                        operationError.setValue("Не удалось загрузить контакты: " + message);
                    }
                });

        chatRegistrationController = new TdChatRegistrationController(new TdChatRegistrationController.Listener() {
            @Override public List<TgChat> chats() { return chats.getValue(); }
            @Override public void setChats(List<TgChat> value) { TdLibClient.this.setChats(value); }
            @Override public void enqueueChatStories(long chatId) { storyQueue.enqueue(chatId); }
            @Override public void onPrivateChatUser(long userId, long chatId) {
                // Keep chat peers separate from the address-book contact list.
                userToChat.put(userId, chatId);
            }
            @Override public void onChatPhoto(int fileId, long chatId) {
                // Invalidate every older avatar download for this chat before accepting
                // the new photo. A late TDLib completion must not restore a stale image.
                for (Map.Entry<Integer, Long> entry : fileToChat.entrySet()) {
                    Long mappedChatId = entry.getValue();
                    if (mappedChatId != null && mappedChatId == chatId) {
                        fileToChat.remove(entry.getKey(), mappedChatId);
                    }
                }
                if (fileId > 0) {
                    fileToChat.put(fileId, chatId);
                    fileDownloadQueue.enqueue(fileId);
                }
            }
            @Override public String persistAvatar(int fileId, String sourcePath) {
                return PersistentAvatarStore.persist(app, fileId, sourcePath);
            }
        });
        chatListLoader = new TdChatListLoader((function, callback) ->
                send(function, callback::onResult, callback::onError, false),
                () -> chatCacheRepository.replaceAll(chats.getValue()),
                (listName, error) -> operationError.setValue("Не удалось загрузить список чатов ("
                        + listName + "): " + (error == null || error.message == null
                        ? "ошибка Telegram" : error.message)));
        chatFolderStateController = new TdChatFolderStateController(
                new TdChatFolderStateController.Listener() {
                    @Override public List<TgChatFolder> folders() { return chatFolders.getValue(); }
                    @Override public void setFolders(List<TgChatFolder> value) {
                        chatFolders.setValue(value == null ? Collections.emptyList() : value);
                    }
                    @Override public void loadFolder(int folderId) { chatListLoader.loadFolder(folderId); }
                });

        if (BuildConfig.TELEGRAM_API_ID.isBlank() || BuildConfig.TELEGRAM_API_HASH.isBlank())
            auth.setValue(new Auth.Error("Не настроены Telegram API ID/HASH. Добавьте TELEGRAM_API_ID и TELEGRAM_API_HASH в секреты GitHub Actions и создайте новую сборку."));

        authorizationStateRouter = new TdAuthorizationStateRouter(app, BuildConfig.TELEGRAM_API_ID,
                BuildConfig.TELEGRAM_API_HASH, new TdAuthorizationStateRouter.Listener() {
            @Override public void onAuthChanged(Auth value) { auth.setValue(value); }
            @Override public void onSend(TdApi.Function<?> function) {
                send(function, result -> {
                    if (result instanceof TdApi.Error) {
                        TdApi.Error error = (TdApi.Error) result;
                        auth.setValue(new Auth.Error("Не удалось инициализировать Telegram ("
                                + error.code + "): " + (error.message == null
                                ? "ошибка параметров TDLib" : error.message)));
                    }
                }, error -> auth.setValue(new Auth.Error("Не удалось инициализировать Telegram: "
                        + (error == null || error.message == null
                        ? "ошибка параметров TDLib" : error.message))), false);
            }
            @Override public void onAuthorized() {
                flushPendingNotificationRemovals();
                pushRegistrationController.onAuthorized();
                send(new TdApi.SetOption("notification_group_count_max", new TdApi.OptionValueInteger(10)),
                        null, null, false);
                send(new TdApi.SetOption("notification_group_size_max", new TdApi.OptionValueInteger(8)),
                        null, null, false);
                int keepMediaSeconds = app.getSharedPreferences("specialgram_storage", Context.MODE_PRIVATE)
                        .getInt("keep_media_seconds", 7 * 24 * 60 * 60);
                setStorageRetention(keepMediaSeconds);
                loadChats(); loadContacts(); loadPrivacySettings();
                // Cached chat snapshots can be restored before TDLib finishes authorization.
                // Do not issue background history requests until the account is ready.
                startNextHistoryPrefetch();
                operationsController.onAuthorized();
                send(new TdApi.GetMe(), result -> {
                    if (result instanceof TdApi.User) accountStateController.updateAccount((TdApi.User) result);
                }, null, true);
            }
        });

        callController=new TdCallController(app,
                (function,result,error)->send(function,result==null?null:result::accept,
                        error==null?null:error::accept,false),
                new TdCallController.Listener(){
                    @Override public void onState(TgCallState value){
                        callState.setValue(value);
                        updateCallForegroundService(value);
                    }
                    @Override public void onError(String message){operationError.setValue(message);}
                });

        updateStateController = new TdUpdateStateController(new TdUpdateStateController.State() {
            @Override public List<TgChat> chats() { return chats.getValue(); }
            @Override public void setChats(List<TgChat> value) { TdLibClient.this.setChats(value); }
            @Override public List<TgMessage> messages() { return messages.getValue(); }
            @Override public void setMessages(List<TgMessage> value) { setActiveMessages(value); }
            @Override public void markCachedMessagesRead(long chatId, long lastReadMessageId) {
                chatCacheRepository.markOutgoingMessagesRead(chatId, lastReadMessageId);
            }
        }, authorizationStateRouter, chatRegistrationController, storyStateController,
                chatSession, userUpdateRouter, chatFolderStateController,callController);
        lifecycleController = new TdClientLifecycleController(client,
                callController::close, animatedMessageController::close,
                messageViewQueue::close, userFullInfoQueue::close,
                pushRegistrationController::close, fileDownloadQueue::close, contactsController::close,
                chatListLoader::close, storyContentQueue::close, storyQueue::close);

        operationsController = new TdClientOperationsController(new TdClientOperationsController.Listener() {
            @Override public Long myUserId() { return myUserId; }
            @Override public boolean isAuthorized() { return auth.getValue() == Auth.Ready; }
            @Override public void sendAuthorization(TdApi.Function<?> function, Runnable onFinished) {
                send(function, result -> { if (onFinished != null) onFinished.run(); },
                        error -> { if (onFinished != null) onFinished.run(); }, false);
            }
            @Override public void sendPushNotification(TdApi.Function<?> function) {
                send(function, null, error -> {
                    if (error == null) return;
                    if (error.code == 406 && error.message != null) {
                        String detail=error.message.toLowerCase(java.util.Locale.ROOT);
                        if(detail.contains("reaction notifications are unsupported")
                                ||detail.contains("ignore notification in unknown chat")
                                ||detail.contains("unknown chat")
                                ||detail.contains("phone call notification is not supported")){
                            // TDLib deliberately drops these push payloads; they are not app failures.
                            return;
                        }
                    }
                    DiagnosticsJournal.record(app, "PushNotification", error.code, error.message);
                }, false);
            }
            @Override public boolean isReactionChosen(long messageId, String emoji) {
                for (TgMessage item : messages.getValue()) if (item.getId() == messageId)
                    for (TgReaction reaction : item.getReactions())
                        if (reaction.getEmoji().equals(emoji) && reaction.getChosen()) return true;
                return false;
            }
            @Override public void clearOperationError() { operationErrorController.clear(); }
            @Override public void reportOperationError(String message) { operationErrorController.report(message); }
        }, pushRegistrationController, chatListLoader, chatActions, profileController, contactsController,
                userActions, chatRegistrationController, privacyController, storyActions, storyStateController,
                chatConversationController, accountActions, messageActions, animatedMessageSendController,
                operationErrorController);

        updateDispatchQueue.markReady();
    }

    private boolean applyAnimatedTextProgress(long chatId, long messageId, String text,
                                              boolean persistToCache) {
        if (chatId == 0L || messageId == 0L || text == null) return false;
        boolean active = Objects.equals(chatSession.getActiveChat(), chatId);
        if (active) {
            List<TgMessage> current = messages.getValue();
            List<TgMessage> updated = new ArrayList<>(current.size() + 1);
            boolean found = false;
            for (TgMessage item : current) {
                if (item.getId() == messageId) {
                    updated.add(copyWithText(item, text));
                    found = true;
                } else updated.add(item);
            }
            if (found) {
                pendingAnimatedText.put(messageId, text);
                if (persistToCache) setActiveMessages(updated);
                else messages.setValue(updated);
                return true;
            }
        }
        // TDLib can acknowledge SendMessage before UpdateNewMessage reaches the UI.
        // Coalesce all intermediate text steps into one GetMessage request rather
        // than issuing a network request for every 40 ms character update.
        pendingAnimatedText.put(messageId, text);
        if (!animatedMessageFetches.add(messageId)) return false;
        send(new TdApi.GetMessage(chatId, messageId), result -> {
            animatedMessageFetches.remove(messageId);
            if (!(result instanceof TdApi.Message)) {
                pendingAnimatedText.remove(messageId);
                return;
            }
            TgMessage refreshed = mapping.map((TdApi.Message) result, readMarkerForChat(chatId));
            String latestText = pendingAnimatedText.get(messageId);
            if (latestText != null && !latestText.equals(refreshed.getText()))
                refreshed = copyWithText(refreshed, latestText);
            chatCacheRepository.upsertMessages(chatId, Collections.singletonList(refreshed));
            if (!Objects.equals(chatSession.getActiveChat(), chatId)) {
                if (latestText != null) pendingAnimatedText.remove(messageId, latestText);
                return;
            }
            List<TgMessage> latest = new ArrayList<>(messages.getValue());
            boolean replaced = false;
            for (int i = 0; i < latest.size(); i++) {
                if (latest.get(i).getId() == messageId) {
                    latest.set(i, refreshed);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) latest.add(refreshed);
            latest.sort(TgMessageOrder.CHRONOLOGICAL);
            setActiveMessages(latest);
            if (latestText != null) pendingAnimatedText.remove(messageId, latestText);
        }, error -> {
            animatedMessageFetches.remove(messageId);
            pendingAnimatedText.remove(messageId);
        }, false);
        return false;
    }

    private static TgMessage copyWithText(TgMessage item, String text) {
        return new TgMessage(item.getId(), text, item.getOutgoing(), item.getDate(),
                item.isRead(), item.getVideoShape(), item.getVideoPath(),
                item.getReplyToMessageId(), item.getReplyToText(), item.getReactions(),
                item.getPhotoPath(), item.getMediaKind(), item.getMediaPath(),
                item.getMediaName(), item.getMediaMimeType(), item.getMediaDuration(),
                item.getMediaSize(), item.isPinned(), item.getMediaWaveform())
                .withSenderId(item.getSenderId());
    }

    private long readMarkerForChat(long chatId) {
        for (TgChat chat : chats.getValue())
            if (chat.getId() == chatId) return chat.getLastReadOutboxMessageId();
        return 0L;
    }

    private void setActiveMessages(List<TgMessage> value) {
        List<TgMessage> snapshot = value == null ? Collections.emptyList() : value;
        Long activeChat = chatSession.getActiveChat();
        List<TgMessage> previous = messages.getValue();
        messages.setValue(snapshot);
        if (activeChat == null) {
            lastMessageCacheChatId = null;
            return;
        }

        // Most message-state updates replace just one immutable row in an otherwise
        // unchanged list. Persist only those changed/new rows instead of rebuilding
        // and serializing all 500 cached messages on every read/reaction/status tick.
        java.util.Map<Long, TgMessage> oldById = new java.util.HashMap<>();
        if (Objects.equals(lastMessageCacheChatId, activeChat) && previous != null) {
            for (TgMessage item : previous)
                if (item != null) oldById.put(item.getId(), item);
        }
        List<TgMessage> changed = new ArrayList<>();
        for (TgMessage item : snapshot) {
            if (item == null) continue;
            TgMessage old = oldById.get(item.getId());
            if (old == null || !old.equals(item)) changed.add(item);
        }
        lastMessageCacheChatId = activeChat;
        if (!changed.isEmpty()) chatCacheRepository.upsertMessages(activeChat, changed);
    }

    private void setChats(List<TgChat> value) {
        List<TgChat> snapshot = value == null ? Collections.emptyList() : value;
        synchronized (chatStateLock) {
            chatStateInitialized.set(true);
            chats.setValue(snapshot);
        }
        chatCacheRepository.upsertChats(snapshot);
        // Warm recent chat history in the background as soon as chats arrive from TDLib.
        // Each chat is capped at the same 500-message tail retained by the local cache.
        for (TgChat chat : snapshot) {
            // Warm only the most recent 40 chats. Loading hundreds of histories
            // in the background creates needless TDLib traffic and can hit stale chats.
            if (chat != null && chat.getId() != 0L
                    && historyPrefetchQueued.size() < 40
                    && historyPrefetchQueued.add(chat.getId()))
                historyPrefetchQueue.offer(chat.getId());
        }
        startNextHistoryPrefetch();
    }

    private void startNextHistoryPrefetch() {
        if (auth.getValue() != Auth.Ready) return;
        if (!historyPrefetchRunning.compareAndSet(false, true)) return;
        Long chatId = historyPrefetchQueue.poll();
        if (chatId == null) {
            historyPrefetchRunning.set(false);
            return;
        }
        prefetchHistoryPage(chatId, 0L, 0);
    }

    private void prefetchHistoryPage(long chatId, long fromMessageId, int loadedCount) {
        if (loadedCount >= 500) {
            finishHistoryPrefetch(chatId);
            return;
        }
        // Confirm that the chat is still accessible before requesting its history.
        // Old chat-list entries can outlive the underlying TDLib chat access.
        if (loadedCount == 0 && fromMessageId == 0L) {
            send(new TdApi.GetChat(chatId), result -> {
                if (result instanceof TdApi.Chat)
                    requestPrefetchHistoryPage(chatId, fromMessageId, loadedCount);
                else finishHistoryPrefetch(chatId);
            }, error -> finishHistoryPrefetch(chatId), false);
            return;
        }
        requestPrefetchHistoryPage(chatId, fromMessageId, loadedCount);
    }

    private void requestPrefetchHistoryPage(long chatId, long fromMessageId, int loadedCount) {
        send(new TdApi.GetChatHistory(chatId, fromMessageId, 0, 50, false), result -> {
            if (!(result instanceof TdApi.Messages)) {
                finishHistoryPrefetch(chatId);
                return;
            }
            TdApi.Message[] page = ((TdApi.Messages) result).messages;
            if (page == null || page.length == 0) {
                finishHistoryPrefetch(chatId);
                return;
            }
            long marker = readMarkerForChat(chatId);
            List<TgMessage> mapped = new ArrayList<>(page.length);
            for (TdApi.Message message : page) mapped.add(mapping.map(message, marker));
            chatCacheRepository.upsertMessages(chatId, mapped);

            long oldestId = page[page.length - 1].id;
            int total = loadedCount + page.length;
            // TDLib can return a short page before the end of history. Continue
            // from its oldest message ID; stop only on an invalid/repeated cursor
            // or when the local prefetch budget has been reached.
            if (oldestId <= 0L || oldestId == fromMessageId || total >= 500) {
                finishHistoryPrefetch(chatId);
                return;
            }
            // Keep TDLib request traffic serialized and leave the UI responsive.
            mainHandler.postDelayed(() -> prefetchHistoryPage(chatId, oldestId, total), 120L);
        }, error -> finishHistoryPrefetch(chatId), false);
    }

    private void finishHistoryPrefetch(long chatId) {
        // Each chat is prefetched once per app session. Re-enqueueing here caused
        // the queue to cycle through the same chats indefinitely.
        historyPrefetchRunning.set(false);
        mainHandler.postDelayed(this::startNextHistoryPrefetch, 120L);
    }

    private void dispatchUpdate(TdApi.Object update) {
        if (notificationController.handle(update)) return;
        if (messageStateController.handle(update) || fileStateController.handle(update)) return;
        updateStateController.route(update);
    }

    private void send(TdApi.Function<?> function) { send(function, null, null, true); }
    private void send(TdApi.Function<?> function, TdRequestGateway.ResultHandler result,
                      TdRequestGateway.ErrorHandler error, boolean reportError) {
        requestGateway.send(function, result, error, reportError);
    }

    /** Clears only downloaded media belonging to one chat; the chat history is untouched. */
    public void clearChatStorageCache(long chatId, StorageStatisticsCallback callback) {
        if (chatId == 0L) {
            if (callback != null) callback.onError(new TdApi.Error(400, "Invalid chat"));
            return;
        }
        TdApi.FileType[] types = {
                new TdApi.FileTypePhoto(), new TdApi.FileTypeVideo(),
                new TdApi.FileTypeDocument(), new TdApi.FileTypeAudio(),
                new TdApi.FileTypeVoiceNote(), new TdApi.FileTypeVideoNote(),
                new TdApi.FileTypeAnimation(), new TdApi.FileTypeSticker(),
                new TdApi.FileTypePhotoStory(), new TdApi.FileTypeVideoStory()
        };
        TdApi.OptimizeStorage optimize = new TdApi.OptimizeStorage();
        optimize.size = 0L; optimize.ttl = 0; optimize.count = 0; optimize.immunityDelay = 0;
        optimize.fileTypes = types; optimize.chatIds = new long[]{chatId};
        optimize.excludeChatIds = new long[0]; optimize.chatLimit = 0;
        send(optimize, result -> {
            if (callback == null) return;
            if (result instanceof TdApi.StorageStatistics)
                callback.onResult((TdApi.StorageStatistics) result);
            else if (result instanceof TdApi.Error) callback.onError((TdApi.Error) result);
        }, error -> { if (callback != null) callback.onError(error); }, false);
    }

    /** Configures TDLib's background cache optimizer; zero disables automatic removal. */
    public void setStorageRetention(int seconds) {
        boolean enabled = seconds > 0;
        send(new TdApi.SetOption("use_storage_optimizer", new TdApi.OptionValueBoolean(enabled)),
                null, null, false);
        if (enabled) {
            send(new TdApi.SetOption("storage_max_time_from_last_access",
                    new TdApi.OptionValueInteger(seconds)), null, null, false);
        }
    }

    public interface StorageStatisticsCallback {
        void onResult(TdApi.StorageStatistics statistics);
        void onError(TdApi.Error error);
    }

    /** Requests deferred video or video-note media through the shared download queue. */
    public boolean downloadMessageMedia(long chatId,long messageId){
        return mapping!=null&&mapping.downloadMedia(chatId,messageId);
    }

    public boolean downloadMessageVideo(long chatId,long messageId){
        return downloadMessageMedia(chatId,messageId);
    }

    public void getStorageStatistics(StorageStatisticsCallback callback) {
        send(new TdApi.GetStorageStatistics(30), result -> {
            if (callback == null) return;
            if (result instanceof TdApi.StorageStatistics)
                callback.onResult((TdApi.StorageStatistics) result);
            else if (result instanceof TdApi.Error)
                callback.onError((TdApi.Error) result);
        }, error -> { if (callback != null) callback.onError(error); }, false);
    }

    /** Removes selected downloaded media from TDLib's cache without deleting messages or account data. */
    public void clearStorageCache(TdApi.FileType[] fileTypes, StorageStatisticsCallback callback) {
        TdApi.OptimizeStorage optimize = new TdApi.OptimizeStorage();
        optimize.size = 0L;
        optimize.ttl = 0;
        optimize.count = 0;
        optimize.immunityDelay = 0;
        optimize.fileTypes = fileTypes == null ? new TdApi.FileType[0] : fileTypes;
        optimize.chatIds = new long[0];
        optimize.excludeChatIds = new long[0];
        optimize.chatLimit = 0;
        send(optimize, result -> {
            if (callback == null) return;
            if (result instanceof TdApi.StorageStatistics)
                callback.onResult((TdApi.StorageStatistics) result);
            else if (result instanceof TdApi.Error)
                callback.onError((TdApi.Error) result);
        }, error -> { if (callback != null) callback.onError(error); }, false);
    }

    public Long getMyUserId() { return myUserId; }
    public Long getMyChatId() { return myChatId; }
    public TdLibClientState<Auth> getAuth() { return auth; }
    public TdLibClientState<List<TgChat>> getChats() { return chats; }
    public TdLibClientState<List<TgChatFolder>> getChatFolders() { return chatFolders; }
    public TdLibClientState<List<TgMessage>> getMessages() { return messages; }
    public TdLibClientState<List<TgMessage>> getSearchResults() { return searchResults; }
    public TdLibClientState<List<TgStory>> getStories() { return stories; }
    public TdLibClientState<List<TgStory>> getArchivedStories() { return archivedStories; }
    public TdLibClientState<String> getProfileMusic() { return profileMusic; }

    /** Loads all received gifts for the current account, following TDLib pagination. */
    private void loadMyProfileGifts(long userId) {
        if (userId <= 0L) return;
        long previous=profileGiftsRequestedForUser.getAndSet(userId);
        if(previous==userId)return;
        loadMyProfileGiftsPage(userId,"",new ArrayList<>());
    }

    private void loadMyProfileGiftsPage(long userId,String offset,List<String> items){
        if(myUserId==null||myUserId.longValue()!=userId)return;
        userActions.loadProfileGifts(userId,offset,new TdUserActionsController.GiftsListener(){
            @Override public void onGifts(TdApi.ReceivedGifts received){
                if(myUserId==null||myUserId.longValue()!=userId||received==null)return;
                if(received.gifts!=null)for(TdApi.ReceivedGift gift:received.gifts){
                    if(gift==null)continue;
                    String emoji="🎁";
                    if(gift.gift instanceof TdApi.SentGiftRegular){
                        TdApi.Gift original=((TdApi.SentGiftRegular)gift.gift).gift;
                        if(original!=null&&original.sticker!=null&&original.sticker.emoji!=null
                                &&!original.sticker.emoji.trim().isEmpty())emoji=original.sticker.emoji;
                    }
                    String line=emoji+"  "+new java.text.SimpleDateFormat("dd.MM.yyyy",Locale.getDefault())
                            .format(new java.util.Date(gift.date*1000L));
                    if(!gift.isPrivate&&gift.text!=null&&gift.text.text!=null
                            &&!gift.text.text.trim().isEmpty())line+="\n"+gift.text.text.trim();
                    items.add(line);
                }
                String next=received.nextOffset==null?"":received.nextOffset;
                if(!next.isEmpty()&&!next.equals(offset)&&received.gifts!=null
                        &&received.gifts.length>0){
                    loadMyProfileGiftsPage(userId,next,items);
                    return;
                }
                publishMyProfileGifts(userId,items);
            }
            @Override public void onError(TdApi.Error error){
                if(myUserId!=null&&myUserId.longValue()==userId){
                    publishMyProfileGifts(userId,items);
                    profileGiftsRequestedForUser.compareAndSet(userId,0L);
                }
                // Keep the profile usable when gifts are unavailable or hidden by privacy settings.
            }
        });
    }

    private void publishMyProfileGifts(long userId,List<String> items){
        if(myUserId==null||myUserId.longValue()!=userId)return;
        TgAccount current=account.getValue();
        if(current!=null)account.setValue(current.withGifts(new ArrayList<>(items)));
    }

    public void loadMyArchivedStories() {
        Long userId = myUserId;
        if (userId == null || userId <= 0L || !archivedStoriesRequested.compareAndSet(false, true)) return;
        // GetChatArchivedStories expects a chat identifier, not a bare user identifier.
        send(new TdApi.CreatePrivateChat(userId, false), chatResult -> {
            if (!(chatResult instanceof TdApi.Chat)) { archivedStoriesRequested.set(false); return; }
            long archiveChatId = ((TdApi.Chat) chatResult).id;
            myChatId = archiveChatId;
            userToChat.put(userId, archiveChatId);
            // The self chat isn't guaranteed to be present in the ordinary chat list.
            // Fetch its active stories explicitly so "Моя история" is restored after relaunch.
            storyQueue.enqueue(archiveChatId);
            loadMyArchivedStoryPage(userId, archiveChatId, 0, new ArrayList<>());
        }, error -> archivedStoriesRequested.set(false), false);
    }

    private void loadMyArchivedStoryPage(long userId, long chatId, int offset, List<TgStory> accumulated) {
        if (myUserId == null || myUserId.longValue() != userId || myChatId == null
                || myChatId.longValue() != chatId || offset < 0) {
            archivedStoriesRequested.set(false);
            return;
        }
        send(new TdApi.GetChatArchivedStories(chatId, offset, 100), result -> {
            if (!(result instanceof TdApi.Stories)) {
                archivedStoriesRequested.set(false);
                return;
            }
            TdApi.Stories page = (TdApi.Stories) result;
            TdApi.Story[] values = page.stories;
            int count = values == null ? 0 : values.length;
            if (values != null) for (TdApi.Story value : values) {
                if (value == null) continue;
                TdStoryMapper.Result item = TdStoryMapper.map(value,
                        account.getValue() == null ? "Мой профиль" : account.getValue().getName(), true);
                accumulated.add(item.story);
                if (item.mediaFile != null) {
                    storyFileToKey.put(item.mediaFile.id,
                            new TdPair<>(item.story.getChatId(), item.story.getStoryId()));
                    boolean localMediaReady=item.mediaFile.local!=null
                            &&item.mediaFile.local.isDownloadingCompleted
                            &&item.mediaFile.local.path!=null
                            &&!item.mediaFile.local.path.trim().isEmpty()
                            &&new java.io.File(item.mediaFile.local.path).isFile();
                    if(!localMediaReady){
                        // TDLib may retain a completed flag after its local cache file
                        // has been evicted. Re-request it instead of leaving an empty archive tile.
                        fileDownloadQueue.enqueue(item.mediaFile.id);
                    }else{
                        int last = accumulated.size() - 1;
                        accumulated.set(last, new TgStory(item.story.getChatId(), item.story.getStoryId(),
                                item.story.getOwnerName(), item.story.getDate(), item.story.getCaption(),
                                item.story.isVideo(), item.mediaFile.local.path, item.story.isViewed(),
                                item.story.getViewCount()));
                    }
                }
            }
            // Publish each fetched page so completed media downloads can update visible archive items.
            if (myUserId != null && myUserId.longValue() == userId)
                archivedStories.setValue(new ArrayList<>(accumulated));
            int nextOffset = offset + count;
            if (count > 0 && nextOffset > offset && nextOffset < page.totalCount) {
                loadMyArchivedStoryPage(userId, chatId, nextOffset, accumulated);
            } else {
                if (myUserId != null && myUserId.longValue() == userId)
                    archivedStories.setValue(new ArrayList<>(accumulated));
            }
        }, error -> archivedStoriesRequested.set(false), false);
    }
    public TdLibClientState<List<TgContact>> getContacts() { return contacts; }
    public TdLibClientState<TgProfile> getProfile() { return profile; }
    public TdLibClientState<TgAccount> getAccount() { return account; }
    public TdLibClientState<String> getPrivacyLastSeen() { return privacyLastSeen; }
    public TdLibClientState<String> getPrivacyPhone() { return privacyPhone; }
    public TdLibClientState<String> getPrivacyPhoto() { return privacyPhoto; }
    public TdLibClientState<Map<Integer,String>> getPrivacyExtra(){return privacyExtra;}
    private synchronized void updateCallForegroundService(TgCallState value){
        boolean incoming=value!=null&&!value.outgoing&&!value.connected&&value.error.isEmpty()
                &&"Входящий звонок".equals(value.status);
        boolean notifyIncoming=incoming&&!MainActivity.isAppVisible();
        if(notifyIncoming){
            if(!incomingCallNotificationVisible||incomingCallNotificationVideo!=value.video
                    ||incomingCallNotificationUserId!=value.userId)
                SpecialgramIncomingCallNotification.show(app,value.video);
            incomingCallNotificationVisible=true;
            incomingCallNotificationVideo=value.video;
            incomingCallNotificationUserId=value.userId;
        }else if(incomingCallNotificationVisible){
            SpecialgramIncomingCallNotification.cancel(app);
            incomingCallNotificationVisible=false;
            incomingCallNotificationVideo=false;
            incomingCallNotificationUserId=0L;
        }
        boolean shouldRun=value!=null&&value.error.isEmpty()
                &&!value.status.startsWith("Завершение")
                &&(value.connected||value.outgoing||value.status.startsWith("Подготовка")
                ||value.status.startsWith("Соединение"));
        if(shouldRun){
            if((callServiceRunning||callServiceStartFailed)
                    &&callServiceVideo==value.video&&callServiceUserId==value.userId)return;
            Intent start=new Intent(app,SpecialgramCallService.class)
                    .setAction(SpecialgramCallService.ACTION_START)
                    .putExtra(SpecialgramCallService.EXTRA_VIDEO,value.video);
            try{
                if(Build.VERSION.SDK_INT>=26)app.startForegroundService(start);
                else app.startService(start);
                callServiceRunning=true;
                callServiceStartFailed=false;
                callServiceVideo=value.video;
                callServiceUserId=value.userId;
            }catch(RuntimeException failure){
                callServiceRunning=false;
                callServiceStartFailed=true;
                callServiceVideo=value.video;
                callServiceUserId=value.userId;
                Log.w("SpecialgramCall","Unable to start foreground call service",failure);
            }
        }else{
            if(callServiceRunning)app.stopService(new Intent(app,SpecialgramCallService.class));
            callServiceRunning=false;
            callServiceStartFailed=false;
            callServiceVideo=false;
            callServiceUserId=0L;
        }
    }

    public void onAppVisibilityChanged(){updateCallForegroundService(callState.getValue());}
    public TdLibClientState<TgCallState> getCallState(){return callState;}
    public void startCall(long userId,boolean video){callController.start(userId,video);}
    public void acceptCall(int callId){callController.accept(callId);}
    public void declineCall(){callController.decline();}
    public void hangUpCall(){callController.hangUp();}
    public void toggleCallMute(){callController.toggleMute();}
    public void setCallSpeaker(boolean enabled){callController.setSpeaker(enabled);}
    public void switchCallCamera(){callController.switchCamera();}
    public TdLibClientState<String> getOperationError() { return operationError; }

    public void removeNotification(int groupId, int notificationId) {
        if (groupId <= 0 || notificationId <= 0) return;
        if (auth.getValue() == Auth.Ready) {
            send(new TdApi.RemoveNotification(groupId, notificationId), null, null, false);
            return;
        }
        // A dismiss receiver can cold-start the process before TDLib reaches
        // WaitTdlibParameters. Queue a small bounded set instead of calling TDLib
        // before its parameters have been initialized.
        synchronized (notificationRemovalLock) {
            if (pendingNotificationRemovals.size() >= 64)
                pendingNotificationRemovals.removeFirst();
            pendingNotificationRemovals.addLast(new long[]{groupId, notificationId});
        }
    }

    private void flushPendingNotificationRemovals() {
        List<long[]> pending = new ArrayList<>();
        List<Integer> pendingGroups = new ArrayList<>();
        synchronized (notificationRemovalLock) {
            while (!pendingNotificationRemovals.isEmpty())
                pending.add(pendingNotificationRemovals.removeFirst());
            while (!pendingNotificationGroupRemovals.isEmpty())
                pendingGroups.add(pendingNotificationGroupRemovals.removeFirst());
        }
        for (long[] item : pending) {
            if (item != null && item.length == 2 && item[0] > 0L && item[1] > 0L)
                send(new TdApi.RemoveNotification((int) item[0], (int) item[1]), null, null, false);
        }
        for (Integer groupId : pendingGroups)
            if (groupId != null && groupId > 0)
                send(new TdApi.RemoveNotificationGroup(groupId, 0), null, null, false);
    }

    public void removeNotificationGroup(int groupId) {
        if (groupId <= 0 || !notificationController.hasGroup(groupId)) return;
        if (auth.getValue() == Auth.Ready) {
            send(new TdApi.RemoveNotificationGroup(groupId, 0), null, null, false);
            return;
        }
        synchronized (notificationRemovalLock) {
            if (pendingNotificationGroupRemovals.size() >= 64)
                pendingNotificationGroupRemovals.removeFirst();
            pendingNotificationGroupRemovals.addLast(groupId);
        }
    }

    public void updatePushToken(String token) { operationsController.updatePushToken(token); }
    public void processPushPayload(String payload) { operationsController.processPushPayload(payload); }
    public void phone(String value) { operationsController.phone(value); }
    public void code(String value) { operationsController.code(value); }
    public void password(String value) { operationsController.password(value); }
    public void email(String value) { operationsController.email(value); }
    public void emailCode(String value) { operationsController.emailCode(value); }
    public void register(String firstName, String lastName) { operationsController.register(firstName, lastName); }
    public void resendAuthCode() { operationsController.resendCode(); }
    public void requestQrAuth() { operationsController.requestQrLogin(); }
    public void loadChats() { operationsController.loadChats(); }
    public void archiveChat(long id, boolean archived) { operationsController.archiveChat(id, archived); }
    public void toggleChatPinned(long id, boolean pinned, boolean archived) { operationsController.toggleChatPinned(id, pinned, archived); }
    public void toggleChatPinnedInFolder(long id,boolean pinned,int folderId) { operationsController.toggleChatPinnedInFolder(id,pinned,folderId); }
    public void addChatToFolder(long id,int folderId) { operationsController.addChatToFolder(id,folderId); }
    public void deleteChatHistory(long id) { operationsController.deleteChatHistory(id); }
    public void toggleChatUnread(long id, boolean unread) { operationsController.toggleChatUnread(id, unread); }
    public void toggleChatMuted(long id, boolean muted) { operationsController.toggleChatMuted(id, muted); }

    /** Enables or disables immediate revoke-deletion of incoming messages in one private chat. */
    public void setAutoDeleteIncomingMessages(long chatId, boolean enabled) {
        if (chatId <= 0L) return;
        android.content.SharedPreferences preferences =
                app.getSharedPreferences("message_commands", Context.MODE_PRIVATE);
        java.util.Set<String> stored = new java.util.HashSet<>(
                preferences.getStringSet("auto_delete_incoming_chats", Collections.emptySet()));
        String key = Long.toString(chatId);
        String activatedAtKey = "auto_delete_incoming_since_" + key;
        android.content.SharedPreferences.Editor editor = preferences.edit();
        if (enabled) {
            if (!stored.contains(key) || preferences.getLong(activatedAtKey, 0L) <= 0L)
                editor.putLong(activatedAtKey, System.currentTimeMillis() / 1000L);
            stored.add(key);
        } else {
            stored.remove(key);
            editor.remove(activatedAtKey);
        }
        editor.putStringSet("auto_delete_incoming_chats", stored).apply();
    }

    /**
     * ./mute blocks the peer from sending new messages and revoke-deletes any
     * incoming messages that race with the block. The previous block state is
     * persisted so ./unmute never removes a block that existed before this command.
     */
    public void setPrivateChatMuted(long chatId, boolean muted,
                                    TdUserActionsController.Callback callback) {
        if (chatId <= 0L) {
            if (callback != null) callback.onError(new TdApi.Error(400, "Некорректный чат"));
            return;
        }
        send(new TdApi.GetChat(chatId), chatResult -> {
            if (!(chatResult instanceof TdApi.Chat)
                    || !(((TdApi.Chat) chatResult).type instanceof TdApi.ChatTypePrivate)) {
                if (callback != null) callback.onError(new TdApi.Error(400,
                        "Команда ./mute доступна только в личной переписке"));
                return;
            }
            long userId=((TdApi.ChatTypePrivate)((TdApi.Chat)chatResult).type).userId;
            if(userId<=0L){
                if(callback!=null)callback.onError(new TdApi.Error(400,"Не удалось определить собеседника"));
                return;
            }
            android.content.SharedPreferences preferences=
                    app.getSharedPreferences("message_commands",Context.MODE_PRIVATE);
            String previousBlockKey="mute_preexisting_block_"+chatId;
            if(!muted){
                boolean hadPreviousBlock=preferences.getBoolean(previousBlockKey,false);
                boolean commandOwnedBlock=preferences.contains(previousBlockKey)&&!hadPreviousBlock;
                if(!commandOwnedBlock){
                    setAutoDeleteIncomingMessages(chatId,false);
                    preferences.edit().remove(previousBlockKey).apply();
                    if(hadPreviousBlock)updateCurrentProfileBlockState(userId,true);
                    if(callback!=null)callback.onResult(new TdApi.Ok());
                    return;
                }
                send(new TdApi.SetMessageSenderBlockList(new TdApi.MessageSenderUser(userId),null),
                        result->{
                            if(result instanceof TdApi.Ok){
                                setAutoDeleteIncomingMessages(chatId,false);
                                preferences.edit().remove(previousBlockKey).apply();
                                updateCurrentProfileBlockState(userId,false);
                                if(callback!=null)callback.onResult(result);
                            }else if(callback!=null)callback.onError(new TdApi.Error(500,
                                    "Telegram не подтвердил снятие блокировки"));
                        },error->{if(callback!=null)callback.onError(error);},true);
                return;
            }

            boolean autoDeleteWasEnabled=isAutoDeleteIncomingEnabled(chatId);
            send(new TdApi.GetUserFullInfo(userId),fullInfoResult->{
                if(!(fullInfoResult instanceof TdApi.UserFullInfo)){
                    if(callback!=null)callback.onError(new TdApi.Error(500,
                            "Не удалось проверить состояние блокировки собеседника"));
                    return;
                }
                boolean alreadyBlocked=((TdApi.UserFullInfo)fullInfoResult).blockList
                        instanceof TdApi.BlockListMain;
                if(!preferences.contains(previousBlockKey))
                    preferences.edit().putBoolean(previousBlockKey,alreadyBlocked).apply();
                if(!autoDeleteWasEnabled)setAutoDeleteIncomingMessages(chatId,true);
                if(alreadyBlocked){
                    updateCurrentProfileBlockState(userId,true);
                    if(callback!=null)callback.onResult(new TdApi.Ok());
                    return;
                }
                send(new TdApi.SetMessageSenderBlockList(new TdApi.MessageSenderUser(userId),
                                new TdApi.BlockListMain()),
                        result->{
                            if(result instanceof TdApi.Ok){
                                updateCurrentProfileBlockState(userId,true);
                                if(callback!=null)callback.onResult(result);
                            }else{
                                if(!autoDeleteWasEnabled)setAutoDeleteIncomingMessages(chatId,false);
                                preferences.edit().remove(previousBlockKey).apply();
                                if(callback!=null)callback.onError(new TdApi.Error(500,
                                        "Telegram не подтвердил блокировку собеседника"));
                            }
                        },error->{
                            if(!autoDeleteWasEnabled)setAutoDeleteIncomingMessages(chatId,false);
                            preferences.edit().remove(previousBlockKey).apply();
                            if(callback!=null)callback.onError(error);
                        },true);
            },error->{if(callback!=null)callback.onError(error);},false);
        },error->{if(callback!=null)callback.onError(error);},false);
    }

    private void updateCurrentProfileBlockState(long userId,boolean blocked){
        TgProfile current=profile.getValue();
        if(current!=null&&current.getUserId()==userId)
            profile.setValue(current.withBlocked(blocked));
    }

    private boolean isPrivateChatId(long chatId) {
        for (TgChat chat : chats.getValue()) {
            if (chat != null && chat.getId() == chatId) return chat.isPrivateChat();
        }
        return false;
    }

    private void restoreIncomingAfterAutoDeleteFailure(long chatId, TdApi.Message original,
                                                           String errorMessage) {
        // The message was withheld from the UI while revoke-delete was pending.
        // Re-fetch first so a timeout after a successful delete does not resurrect it.
        send(new TdApi.GetMessage(chatId, original.id), result -> {
            if (result instanceof TdApi.Message) {
                cacheAndPublishIncoming(chatId, (TdApi.Message) result);
            } else if (!(result instanceof TdApi.Error) || ((TdApi.Error) result).code != 404) {
                // If the lookup itself failed, prefer showing the original message to
                // silently losing it; TDLib's later delete update will reconcile state.
                cacheAndPublishIncoming(chatId, original);
            }
            reportOperationError(errorMessage);
        }, ignored -> {
            cacheAndPublishIncoming(chatId, original);
            reportOperationError(errorMessage);
        }, false);
    }

    private void cacheAndPublishIncoming(long chatId, TdApi.Message source) {
        TgMessage restored = mapping.map(source, 0L);
        chatCacheRepository.upsertMessages(chatId, Collections.singletonList(restored));
        if (!Objects.equals(chatSession.getActiveChat(), chatId)) return;
        List<TgMessage> next = new ArrayList<>(messages.getValue());
        boolean present = false;
        for (TgMessage item : next) {
            if (item.getId() == restored.getId()) { present = true; break; }
        }
        if (!present) next.add(restored);
        next.sort(TgMessageOrder.CHRONOLOGICAL);
        setActiveMessages(next);
    }

    private boolean isAutoDeleteIncomingEnabled(long chatId) {
        if (chatId <= 0L) return false;
        android.content.SharedPreferences preferences =
                app.getSharedPreferences("message_commands", Context.MODE_PRIVATE);
        return preferences.getStringSet("auto_delete_incoming_chats", Collections.emptySet())
                .contains(Long.toString(chatId));
    }

    private boolean shouldAutoDeleteIncomingMessage(long chatId, int messageDate) {
        // Defensive type check also protects against stale preferences from older builds:
        // ./mute must never revoke-delete messages in groups, supergroups or channels.
        if (!isPrivateChatId(chatId) || !isAutoDeleteIncomingEnabled(chatId)) return false;
        android.content.SharedPreferences preferences =
                app.getSharedPreferences("message_commands", Context.MODE_PRIVATE);
        long activatedAt = preferences.getLong(
                "auto_delete_incoming_since_" + chatId, 0L);
        // Migrate older installations lazily. Never interpret a missing timestamp
        // as "enabled since forever": that could revoke-delete the entire chat history.
        // The first event establishes a safe boundary and is left untouched.
        if (activatedAt <= 0L) {
            preferences.edit().putLong("auto_delete_incoming_since_" + chatId,
                    System.currentTimeMillis() / 1000L).apply();
            return false;
        }
        return messageDate >= activatedAt;
    }

    public void setUserBlocked(long userId, boolean blocked, TdUserActionsController.Callback callback) {
        if (userId <= 0L) {
            if (callback != null) callback.onError(new TdApi.Error(400, "Некорректный пользователь"));
            return;
        }
        send(new TdApi.SetMessageSenderBlockList(new TdApi.MessageSenderUser(userId),
                        blocked ? new TdApi.BlockListMain() : null),
                result -> {
                    if (result instanceof TdApi.Ok) {
                        TgProfile current = profile.getValue();
                        if (current != null && current.getUserId() == userId)
                            profile.setValue(current.withBlocked(blocked));
                        if (callback != null) callback.onResult(result);
                    } else if (callback != null) {
                        callback.onError(new TdApi.Error(500, "Telegram не подтвердил изменение блокировки"));
                    }
                },
                error -> { if (callback != null) callback.onError(error); }, true);
    }

    public interface ChatPreviewCallback { void onLoaded(List<TgMessage> messages); }
    public void loadChatPreview(long chatId,ChatPreviewCallback callback){
        chatHistoryController.loadInitial(chatId,new TdChatHistoryController.Callback(){
            @Override public void onResult(TdApi.Object result){
                List<TgMessage> items=new ArrayList<>();
                if(result instanceof TdApi.Messages){
                    TdApi.Message[] values=((TdApi.Messages)result).messages;
                    if(values!=null)for(int i=values.length-1;i>=0;i--)
                        items.add(TdMessageMapper.map(values[i],0L,null,null));
                }
                if(callback!=null)callback.onLoaded(items);
            }
            @Override public void onError(TdApi.Error error){
                if(callback!=null)callback.onLoaded(Collections.emptyList());
            }
        });
    }

    private void appendProfilePhoto(long userId,TdApi.ChatPhoto photo){
        if(photo==null||photo.sizes==null||photo.sizes.length==0)return;
        java.util.Set<Long> ids=profilePhotoIds.computeIfAbsent(userId,
                key->java.util.concurrent.ConcurrentHashMap.newKeySet());
        boolean ownUser=myUserId!=null&&myUserId.longValue()==userId;
        Long currentPhotoId=myPhotoId;
        Integer currentPhotoFileId=myPhotoFileId;
        boolean isCurrentMainPhoto=ownUser&&currentPhotoId!=null
                &&currentPhotoId.longValue()==photo.id;
        TdApi.File best=null;long bestArea=-1L;
        for(TdApi.PhotoSize size:photo.sizes){
            if(size==null||size.photo==null)continue;
            // TDLib can deliver the profile-photo list before the account snapshot
            // carrying ProfilePhoto.id. The small file ID is already known earlier;
            // use it too so the current avatar is never appended as an extra photo.
            if(ownUser&&currentPhotoFileId!=null&&currentPhotoFileId>0
                    &&size.photo.id==currentPhotoFileId)isCurrentMainPhoto=true;
            long area=(long)Math.max(1,size.width)*Math.max(1,size.height);
            if(area>bestArea){bestArea=area;best=size.photo;}
        }
        if(isCurrentMainPhoto){
            ids.add(photo.id);
            return;
        }
        if(best==null)return;
        TgProfile current=profile.getValue();
        TgAccount own=account.getValue();
        boolean forProfile=current!=null&&current.getUserId()==userId;
        boolean forAccount=myUserId!=null&&myUserId==userId&&own!=null;
        // Do not consume the deduplication key until a live model can accept the
        // photo. TDLib may return photo metadata just before the account/profile
        // snapshot is published; marking it seen here would permanently lose it.
        if(!forProfile&&!forAccount)return;
        if(!ids.add(photo.id))return;
        List<String> paths=new ArrayList<>(forProfile?current.getPhotoPaths():own.getPhotoPaths());
        int index=paths.size();
        String path="";
        boolean localFileReady=best.local!=null&&best.local.isDownloadingCompleted
                &&best.local.path!=null&&!best.local.path.trim().isEmpty()
                &&new java.io.File(best.local.path).isFile();
        if(localFileReady){
            path=PersistentAvatarStore.persist(app,best.id,best.local.path);
            // A persistence failure must not turn a successfully downloaded photo
            // into an empty gallery slot; TDLib's completed local file remains usable.
            if(path==null||path.trim().isEmpty()||!new java.io.File(path).isFile())
                path=best.local.path;
        }
        paths.add(path==null?"":path);
        if(!localFileReady){
            profilePhotoFileToIndex.put(best.id,new TdPair<>(userId,index));
            fileDownloadQueue.enqueue(best.id);
        }
        if(forProfile){
            TgProfile latest=profile.getValue();
            if(latest!=null&&latest.getUserId()==userId)profile.setValue(latest.withPhotoPaths(paths));
        }
        if(forAccount){
            TgAccount latest=account.getValue();
            if(latest!=null&&myUserId!=null&&myUserId==userId)account.setValue(latest.withPhotoPaths(paths));
        }
    }

    public void loadMyProfilePhotos(){
        Long userId=myUserId;
        if(userId==null||userId==0L)return;
        profilePhotoIds.computeIfAbsent(userId,key->java.util.concurrent.ConcurrentHashMap.newKeySet());
        loadMyProfilePhotoPage(userId,0);
        send(new TdApi.GetUserFullInfo(userId),result->{
            if(result instanceof TdApi.UserFullInfo){
                TdApi.UserFullInfo info=(TdApi.UserFullInfo)result;
                appendProfilePhoto(userId,info.personalPhoto);
                appendProfilePhoto(userId,info.photo);
                appendProfilePhoto(userId,info.publicPhoto);
            }
        },null,false);
    }

    // compile-only validation trigger: optional photo failures stay out of global error UI.
    private void loadMyProfilePhotoPage(long userId,int offset){
        if(myUserId==null||myUserId.longValue()!=userId||offset<0)return;
        send(new TdApi.GetUserProfilePhotos(userId,offset,100),result->{
            if(myUserId==null||myUserId.longValue()!=userId||!(result instanceof TdApi.ChatPhotos))return;
            TdApi.ChatPhotos photos=(TdApi.ChatPhotos)result;
            if(photos.photos!=null)for(TdApi.ChatPhoto photo:photos.photos)appendProfilePhoto(userId,photo);
            int count=photos.photos==null?0:photos.photos.length;
            int nextOffset=offset+count;
            if(count>0&&nextOffset>offset&&nextOffset<photos.totalCount)
                loadMyProfilePhotoPage(userId,nextOffset);
        },error->{
            // Profile photos are optional metadata; don't surface their failures
            // as a whole-screen connection error.
        },false);
    }

    public void openProfile(long id) { operationsController.openProfile(id); }
    public void searchProfileSection(long chatId,String tab,TdChatConversationController.ProfileSectionCallback callback) {
        searchProfileSection(chatId,tab,0L,callback);
    }
    public void searchProfileSection(long chatId,String tab,long fromMessageId,
                                     TdChatConversationController.ProfileSectionCallback callback) {
        operationsController.searchProfileSection(chatId,tab,fromMessageId,callback);
    }

    public interface MyProfileSectionCallback {
        void onResult(List<TgMessage> messages,long nextFromMessageId);
    }

    /** Searches the current account's own chat without requiring it to be the active conversation. */
    public void searchMyProfileSection(String tab,long fromMessageId,MyProfileSectionCallback callback){
        if(callback==null)return;
        Long userId=myUserId;
        if(userId==null||userId<=0L){
            callback.onResult(null,0L);
            return;
        }
        Long ownChatId=myChatId;
        if(ownChatId!=null&&ownChatId>0L){
            searchMyProfileSectionInChat(ownChatId,tab,fromMessageId,callback);
            return;
        }
        send(new TdApi.CreatePrivateChat(userId,false),result->{
            if(!(result instanceof TdApi.Chat)){
                callback.onResult(null,0L);
                return;
            }
            long createdChatId=((TdApi.Chat)result).id;
            if(myUserId==null||myUserId.longValue()!=userId){
                callback.onResult(null,0L);
                return;
            }
            myChatId=createdChatId;
            userToChat.put(userId,createdChatId);
            searchMyProfileSectionInChat(createdChatId,tab,fromMessageId,callback);
        },error->callback.onResult(null,0L),false);
    }

    private void searchMyProfileSectionInChat(long chatId,String tab,long fromMessageId,
                                               MyProfileSectionCallback callback){
        chatHistoryController.searchProfileSection(chatId,tab,fromMessageId,
                new TdChatHistoryController.Callback(){
            @Override public void onResult(TdApi.Object result){
                if(!(result instanceof TdApi.FoundChatMessages)){
                    callback.onResult(null,0L);
                    return;
                }
                TdApi.FoundChatMessages page=(TdApi.FoundChatMessages)result;
                List<TgMessage> mapped=new ArrayList<>();
                if(page.messages!=null)for(TdApi.Message message:page.messages)
                    mapped.add(mapping.map(message,0L));
                mapped.sort((left,right)->Integer.compare(right.getDate(),left.getDate()));
                callback.onResult(mapped,page.nextFromMessageId);
            }
            @Override public void onError(TdApi.Error error){
                callback.onResult(null,0L);
            }
        });
    }
    public void loadAvailableGifts(TdUserActionsController.AvailableGiftsListener callback) {
        operationsController.loadAvailableGifts(callback);
    }
    public void sendGift(long userId,long giftId,TdUserActionsController.Callback callback) {
        operationsController.sendGift(userId,giftId,callback);
    }
    public void loadContacts() { operationsController.loadContacts(); }
    public void openSavedMessages(TdContactReadyListener callback) {
        operationsController.openSavedMessages(callback == null ? null : callback::onReady);
    }
    public void createBasicGroup(String title, long[] userIds, TdContactReadyListener callback) {
        operationsController.createBasicGroup(title, userIds, callback == null ? null : callback::onReady);
    }
    public void openContact(long id, TdContactReadyListener callback) {
        operationsController.openContact(id, callback == null ? null : callback::onReady);
    }
    public void loadPrivacySettings() { operationsController.loadPrivacySettings(); }
    public void setLastSeenPrivacy(String value) { operationsController.setLastSeenPrivacy(value); }
    public void setPhonePrivacy(String value) { operationsController.setPhonePrivacy(value); }
    public void setPhotoPrivacy(String value) { operationsController.setPhotoPrivacy(value); }
    public void setPrivacyExtra(int type,String value){privacyController.set(type,value);}

    private void setPrivacyExtraValue(int type,String value){
        Map<Integer,String> updated=new java.util.HashMap<>(privacyExtra.getValue());
        updated.put(type,value);
        privacyExtra.setValue(Collections.unmodifiableMap(updated));
    }
    public void closeProfile() { operationsController.closeProfile(); }
    public void setStoryPrivacy(int storyId, int privacyMode) {
        if (storyId <= 0) {
            reportOperationError("Не удалось определить историю для изменения приватности");
            return;
        }
        TdApi.StoryPrivacySettings privacy;
        switch (privacyMode) {
            case 0: privacy = new TdApi.StoryPrivacySettingsEveryone(new long[0]); break;
            case 2: privacy = new TdApi.StoryPrivacySettingsCloseFriends(); break;
            default: privacy = new TdApi.StoryPrivacySettingsContacts(new long[0]); break;
        }
        send(new TdApi.SetStoryPrivacySettings(storyId, privacy), result -> {
            if (!(result instanceof TdApi.Ok))
                reportOperationError("Telegram не подтвердил изменение приватности истории");
        }, error -> reportOperationError(error == null || error.message == null
                ? "Не удалось изменить приватность истории" : error.message), false);
    }
    public void editStoryCaption(long chatId, int storyId, String caption) {
        if (chatId <= 0L || storyId <= 0) {
            reportOperationError("Не удалось определить историю");
            return;
        }
        String value = caption == null ? "" : caption.trim();
        TdApi.FormattedText text = new TdApi.FormattedText(value, null);
        send(new TdApi.EditStory(chatId, storyId, null, null, text), result -> {
            if (!(result instanceof TdApi.Ok))
                reportOperationError("Telegram не подтвердил изменение подписи истории");
        }, error -> reportOperationError(error == null || error.message == null
                ? "Не удалось изменить подпись истории" : error.message), false);
    }

    public void toggleStoryPostedToProfile(long chatId, int storyId, boolean posted) {
        if (chatId <= 0L || storyId <= 0) {
            reportOperationError("Не удалось определить историю");
            return;
        }
        send(new TdApi.ToggleStoryIsPostedToChatPage(chatId, storyId, posted), result -> {
            if (!(result instanceof TdApi.Ok))
                reportOperationError("Telegram не подтвердил изменение истории в профиле");
        }, error -> reportOperationError(error == null || error.message == null
                ? "Не удалось изменить сохранение истории в профиле" : error.message), false);
    }

    public interface StoryAlbumsCallback {
        void onResult(List<TgStoryAlbum> albums);
        void onError(String message);
    }
    public interface StoryAlbumStoriesCallback {
        void onResult(List<TgStory> stories);
        void onError(String message);
    }
    public interface StoryAlbumActionCallback {
        void onComplete();
        void onError(String message);
    }
    public interface StoryAlbumCreatedCallback {
        void onCreated(TgStoryAlbum album);
        void onError(String message);
    }

    public void loadMyStoryAlbums(StoryAlbumsCallback callback) {
        Long userId = myUserId;
        if (userId == null || userId <= 0L) {
            if (callback != null) callback.onError("Не удалось определить аккаунт Telegram");
            return;
        }
        send(new TdApi.GetChatStoryAlbums(userId), result -> {
            if (!(result instanceof TdApi.StoryAlbums)) {
                if (callback != null) callback.onError("Telegram не вернул альбомы историй");
                return;
            }
            List<TgStoryAlbum> values = new ArrayList<>();
            TdApi.StoryAlbum[] albums = ((TdApi.StoryAlbums) result).albums;
            if (albums != null) for (TdApi.StoryAlbum album : albums) {
                if (album != null && album.id > 0)
                    values.add(new TgStoryAlbum(album.id, album.name));
            }
            if (callback != null) callback.onResult(values);
        }, error -> {
            if (callback != null) callback.onError(error == null || error.message == null
                    ? "Не удалось загрузить альбомы историй" : error.message);
        }, false);
    }

    public void loadStoryAlbumStories(int albumId, StoryAlbumStoriesCallback callback) {
        Long userId = myUserId;
        if (userId == null || userId <= 0L || albumId <= 0) {
            if (callback != null) callback.onError("Не удалось определить альбом");
            return;
        }
        send(new TdApi.GetStoryAlbumStories(userId, albumId, 0, 100), result -> {
            if (!(result instanceof TdApi.Stories)) {
                if (callback != null) callback.onError("Telegram не вернул истории альбома");
                return;
            }
            TdApi.Story[] source = ((TdApi.Stories) result).stories;
            int count = source == null ? 0 : source.length;
            if (callback == null) return;
            StoryAlbumLoad load = new StoryAlbumLoad(count, callback);
            if (source != null) for (int i = 0; i < source.length; i++) {
                TdApi.Story story = source[i];
                if (story == null) {
                    load.stories[i] = null;
                    continue;
                }
                TdStoryMapper.Result mapped = TdStoryMapper.map(story,
                        account.getValue() == null ? "Моя история" : account.getValue().getName(), false);
                if (mapped == null || mapped.story == null) continue;
                load.stories[i] = mapped.story;
                TdApi.File media = mapped.mediaFile;
                if (media != null && mapped.story.getPath().isEmpty()) {
                    load.pending.incrementAndGet();
                    load.fileIds.add(media.id);
                    List<StoryAlbumFileWaiter> waiters = storyAlbumFileWaiters.computeIfAbsent(
                            media.id, ignored -> Collections.synchronizedList(new ArrayList<>()));
                    waiters.add(new StoryAlbumFileWaiter(load, i));
                    storyFileToKey.put(media.id, new TdPair<>(mapped.story.getChatId(), mapped.story.getStoryId()));
                    fileDownloadQueue.enqueue(media.id);
                }
            }
            load.sealed.set(true);
            if (load.pending.get() == 0) {
                finishStoryAlbumLoad(load, false);
            } else {
                mainHandler.postDelayed(() -> finishStoryAlbumLoad(load, true), 30_000L);
            }
        }, error -> {
            if (callback != null) callback.onError(error == null || error.message == null
                    ? "Не удалось открыть альбом историй" : error.message);
        }, false);
    }

    private void markStoryMediaUnavailable(int fileId, String reason) {
        TdPair<Long, Integer> key = storyFileToKey.get(fileId);
        if (key == null) return;
        long chatId = key.getFirst();
        int storyId = key.getSecond();
        List<TgStory> current = stories.getValue();
        List<TgStory> updated = new ArrayList<>(current.size());
        for (TgStory story : current) {
            updated.add(story.getChatId() == chatId && story.getStoryId() == storyId
                    && story.getPath().isEmpty() ? story.withPath("unsupported") : story);
        }
        stories.setValue(updated);
        List<TgStory> archived = archivedStories.getValue();
        List<TgStory> archivedUpdated = new ArrayList<>(archived.size());
        for (TgStory story : archived) {
            archivedUpdated.add(story.getChatId() == chatId && story.getStoryId() == storyId
                    && story.getPath().isEmpty() ? story.withPath("unsupported") : story);
        }
        archivedStories.setValue(archivedUpdated);
        failStoryAlbumFile(fileId);
        DiagnosticsJournal.record(app, "StoryMediaDownload", 500,
                reason == null || reason.trim().isEmpty()
                        ? "Не удалось загрузить медиа истории" : reason);
    }

    /** Completes album waiters immediately when TDLib permanently rejects a media file. */
    private void failStoryAlbumFile(int fileId) {
        List<StoryAlbumFileWaiter> waiters = storyAlbumFileWaiters.remove(fileId);
        if (waiters == null) return;
        synchronized (waiters) {
            for (StoryAlbumFileWaiter waiter : waiters) {
                StoryAlbumLoad load = waiter.load;
                if (load.finished.get()) continue;
                TgStory story = load.stories[waiter.index];
                if (story != null && story.getPath().isEmpty())
                    load.stories[waiter.index] = story.withPath("unsupported");
                load.fileIds.remove(fileId);
                if (load.pending.decrementAndGet() <= 0 && load.sealed.get())
                    finishStoryAlbumLoad(load, false);
            }
        }
    }

    private String reasonForStoryDownloadFailure(int fileId) {
        return "Не удалось загрузить медиа истории (fileId=" + fileId + ")";
    }

    private void completeStoryAlbumFile(int fileId, String path) {
        List<StoryAlbumFileWaiter> waiters = storyAlbumFileWaiters.remove(fileId);
        if (waiters == null || path == null || path.trim().isEmpty()
                || !new java.io.File(path).isFile()) return;
        synchronized (waiters) {
            for (StoryAlbumFileWaiter waiter : waiters) {
                StoryAlbumLoad load = waiter.load;
                if (load.finished.get()) continue;
                TgStory story = load.stories[waiter.index];
                if (story != null) load.stories[waiter.index] = story.withPath(path);
                load.fileIds.remove(fileId);
                if (load.pending.decrementAndGet() <= 0 && load.sealed.get())
                    finishStoryAlbumLoad(load, false);
            }
        }
    }

    private void finishStoryAlbumLoad(StoryAlbumLoad load, boolean timedOut) {
        if (load == null || !load.finished.compareAndSet(false, true)) return;
        for (Integer fileId : new ArrayList<>(load.fileIds)) {
            List<StoryAlbumFileWaiter> waiters = storyAlbumFileWaiters.get(fileId);
            if (waiters != null) {
                synchronized (waiters) {
                    waiters.removeIf(waiter -> waiter.load == load);
                    if (waiters.isEmpty()) storyAlbumFileWaiters.remove(fileId, waiters);
                }
            }
        }
        List<TgStory> values = new ArrayList<>(load.stories.length);
        for (TgStory story : load.stories) {
            if (story != null) values.add(timedOut && story.getPath().isEmpty()
                    ? story.withPath("unsupported") : story);
        }
        mainHandler.post(() -> load.callback.onResult(values));
    }

    public void createStoryAlbum(String name, int[] storyIds, StoryAlbumActionCallback callback) {
        Long userId = myUserId;
        String value = name == null ? "" : name.trim();
        if (userId == null || userId <= 0L || value.length() < 1 || value.length() > 12) {
            if (callback != null) callback.onError("Название альбома должно содержать от 1 до 12 символов");
            return;
        }
        send(new TdApi.CreateStoryAlbum(userId, value, validStoryIds(storyIds)), result -> {
            if (result instanceof TdApi.StoryAlbum) {
                refreshStoryAlbumMembership(userId, validStoryIds(storyIds));
                if (callback != null) callback.onComplete();
            } else if (callback != null) callback.onError("Telegram не подтвердил создание альбома");
        }, error -> albumActionError(callback, error, "Не удалось создать альбом"), false);
    }

    public void createStoryAlbumWithResult(String name, int[] storyIds,
                                             StoryAlbumCreatedCallback callback) {
        Long userId = myUserId;
        String value = name == null ? "" : name.trim();
        if (userId == null || userId <= 0L || value.length() < 1 || value.length() > 12) {
            if (callback != null) callback.onError("Название альбома должно содержать от 1 до 12 символов");
            return;
        }
        send(new TdApi.CreateStoryAlbum(userId, value, validStoryIds(storyIds)), result -> {
            if (result instanceof TdApi.StoryAlbum) {
                TdApi.StoryAlbum album = (TdApi.StoryAlbum) result;
                refreshStoryAlbumMembership(userId, validStoryIds(storyIds));
                if (callback != null) callback.onCreated(new TgStoryAlbum(album.id, album.name));
            } else if (callback != null) callback.onError("Telegram не подтвердил создание альбома");
        }, error -> {
            if (callback != null) callback.onError(error == null || error.message == null
                    ? "Не удалось создать альбом" : error.message);
        }, false);
    }

    public void renameStoryAlbum(int albumId, String name, StoryAlbumActionCallback callback) {
        Long userId = myUserId;
        String value = name == null ? "" : name.trim();
        if (userId == null || albumId <= 0 || value.length() < 1 || value.length() > 12) {
            if (callback != null) callback.onError("Название альбома должно содержать от 1 до 12 символов");
            return;
        }
        send(new TdApi.SetStoryAlbumName(userId, albumId, value), result -> {
            if (result instanceof TdApi.StoryAlbum) {
                if (callback != null) callback.onComplete();
            } else if (callback != null) callback.onError("Telegram не подтвердил переименование");
        }, error -> albumActionError(callback, error, "Не удалось переименовать альбом"), false);
    }

    public void deleteStoryAlbum(int albumId, StoryAlbumActionCallback callback) {
        Long userId = myUserId;
        if (userId == null || albumId <= 0) {
            if (callback != null) callback.onError("Не удалось определить альбом");
            return;
        }
        send(new TdApi.DeleteStoryAlbum(userId, albumId), result -> {
            if (result instanceof TdApi.Ok) {
                if (callback != null) callback.onComplete();
            } else if (callback != null) callback.onError("Telegram не подтвердил удаление альбома");
        }, error -> albumActionError(callback, error, "Не удалось удалить альбом"), false);
    }

    public void addStoriesToAlbum(int albumId, int[] storyIds, StoryAlbumActionCallback callback) {
        changeStoryAlbumStories(albumId, storyIds, true, callback);
    }
    public void removeStoriesFromAlbum(int albumId, int[] storyIds, StoryAlbumActionCallback callback) {
        changeStoryAlbumStories(albumId, storyIds, false, callback);
    }
    private void changeStoryAlbumStories(int albumId, int[] storyIds, boolean add,
                                         StoryAlbumActionCallback callback) {
        Long userId = myUserId;
        int[] ids = validStoryIds(storyIds);
        if (userId == null || albumId <= 0 || ids.length == 0) {
            if (callback != null) callback.onError("Выбери хотя бы одну историю");
            return;
        }
        TdApi.Function<?> function = add
                ? new TdApi.AddStoryAlbumStories(userId, albumId, ids)
                : new TdApi.RemoveStoryAlbumStories(userId, albumId, ids);
        send(function, result -> {
            if (result instanceof TdApi.StoryAlbum) {
                refreshStoryAlbumMembership(userId, ids);
                if (callback != null) callback.onComplete();
            } else if (callback != null) callback.onError("Telegram не подтвердил изменение альбома");
        }, error -> albumActionError(callback, error,
                add ? "Не удалось добавить истории" : "Не удалось убрать истории"), false);
    }

    public void reorderStoryAlbumStories(int albumId, int[] orderedStoryIds,
                                         StoryAlbumActionCallback callback) {
        Long userId = myUserId;
        int[] ids = validStoryIds(orderedStoryIds);
        if (userId == null || albumId <= 0 || ids.length < 2) {
            if (callback != null) callback.onError("Недостаточно историй для изменения порядка");
            return;
        }
        send(new TdApi.ReorderStoryAlbumStories(userId, albumId, ids), result -> {
            if (result instanceof TdApi.StoryAlbum) {
                if (callback != null) callback.onComplete();
            } else if (callback != null) callback.onError("Telegram не подтвердил порядок историй");
        }, error -> albumActionError(callback, error, "Не удалось изменить порядок историй"), false);
    }

    public void reorderStoryAlbums(int[] orderedAlbumIds, StoryAlbumActionCallback callback) {
        Long userId = myUserId;
        int[] ids = orderedAlbumIds == null ? new int[0] : orderedAlbumIds.clone();
        if (userId == null || ids.length < 2) {
            if (callback != null) callback.onError("Недостаточно альбомов для сортировки");
            return;
        }
        send(new TdApi.ReorderStoryAlbums(userId, ids), result -> {
            if (result instanceof TdApi.Ok) {
                if (callback != null) callback.onComplete();
            } else if (callback != null) callback.onError("Telegram не подтвердил порядок альбомов");
        }, error -> albumActionError(callback, error, "Не удалось изменить порядок альбомов"), false);
    }

    private void refreshStoryAlbumMembership(long userId, int[] storyIds) {
        if (userId <= 0L || storyIds == null || storyIds.length == 0) return;
        // Album refreshes share the same paced queue as story viewing. Direct GetStory
        // calls here bypassed the global flood gate and could trigger repeated 429s.
        for (int storyId : storyIds) {
            if (storyId > 0) storyContentQueue.enqueueRefresh(userId, storyId);
        }
    }

    private void updateStoryAlbumMetadata(TdApi.Story source) {
        if (source == null) return;
        updateAlbumMetadataInState(stories, source);
        updateAlbumMetadataInState(archivedStories, source);
    }

    private void updateAlbumMetadataInState(TdLibClientState<List<TgStory>> state,
                                            TdApi.Story source) {
        List<TgStory> current = state.getValue();
        if (current == null || current.isEmpty()) return;
        List<TgStory> updated = null;
        for (int i = 0; i < current.size(); i++) {
            TgStory item = current.get(i);
            if (item != null && item.getChatId() == source.posterChatId
                    && item.getStoryId() == source.id) {
                if (updated == null) updated = new ArrayList<>(current);
                updated.set(i, item.withAlbumMetadata(source.canBeAddedToAlbum, source.albumIds));
            }
        }
        if (updated != null) state.setValue(updated);
    }

    private static int[] validStoryIds(int[] source) {
        if (source == null || source.length == 0) return new int[0];
        java.util.LinkedHashSet<Integer> ids = new java.util.LinkedHashSet<>();
        for (int id : source) if (id > 0) ids.add(id);
        int[] result = new int[ids.size()];
        int index = 0;
        for (Integer id : ids) result[index++] = id;
        return result;
    }
    private static void albumActionError(StoryAlbumActionCallback callback, TdApi.Error error,
                                         String fallback) {
        if (callback != null) callback.onError(error == null || error.message == null
                ? fallback : error.message);
    }

    public void deleteStory(long chatId, int storyId) {
        if (chatId <= 0L || storyId <= 0) {
            reportOperationError("Не удалось определить историю для удаления");
            return;
        }
        send(new TdApi.DeleteStory(chatId, storyId), result -> {
            if (result instanceof TdApi.Ok) {
                storyStateController.deleteStory(chatId, storyId);
                List<TgStory> remainingArchived=new ArrayList<>();
                for(TgStory archived:archivedStories.getValue()){
                    if(archived.getChatId()!=chatId||archived.getStoryId()!=storyId)
                        remainingArchived.add(archived);
                }
                archivedStories.setValue(remainingArchived);
            } else {
                reportOperationError("Telegram не подтвердил удаление истории");
            }
        }, error -> reportOperationError(error == null || error.message == null
                ? "Не удалось удалить историю" : error.message), false);
    }
    public void openStory(long chatId, int storyId) { operationsController.openStory(chatId, storyId); }
    public void closeStory(long chatId, int storyId) { operationsController.closeStory(chatId, storyId); }
    public void reactToStory(long chatId, int storyId, String emoji) { operationsController.reactToStory(chatId, storyId, emoji); }
    public void postPhotoStory(String path, String caption) { operationsController.postPhotoStory(path, caption); }
    public void postPhotoStory(String path, String caption, int privacyMode) {
        operationsController.postPhotoStory(path, caption, privacyMode);
    }
    public void postPhotoStory(String path, String caption, int privacyMode, int activePeriod) {
        operationsController.postPhotoStory(path, caption, privacyMode, activePeriod);
    }
    public void postPhotoStory(String path, String caption, int privacyMode, int activePeriod,
                               long[] selectedUserIds, long[] excludedUserIds) {
        operationsController.postPhotoStory(path, caption, privacyMode, activePeriod,
                selectedUserIds, excludedUserIds);
    }
    public void postVideoStory(String path, double duration) { operationsController.postVideoStory(path, duration); }
    public void postVideoStory(String path, double duration, String caption) {
        operationsController.postVideoStory(path, duration, caption);
    }
    public void postVideoStory(String path, double duration, String caption, int privacyMode) {
        operationsController.postVideoStory(path, duration, caption, privacyMode);
    }
    public void postVideoStory(String path, double duration, String caption, int privacyMode, int activePeriod) {
        operationsController.postVideoStory(path, duration, caption, privacyMode, activePeriod);
    }
    public void postVideoStory(String path, double duration, String caption, int privacyMode,
                               int activePeriod, long[] selectedUserIds, long[] excludedUserIds) {
        operationsController.postVideoStory(path, duration, caption, privacyMode, activePeriod,
                selectedUserIds, excludedUserIds);
    }
    public void openChat(long id) { operationsController.openChat(id); }
    public void closeChat() { operationsController.closeChat(); }
    public void searchChatMessages(long id, String query) { operationsController.searchChatMessages(id, query); }
    public void loadOlderMessages(long id) { operationsController.loadOlderMessages(id); }
    public void clearOperationError() { operationsController.clearOperationError(); }
    public void updateMyProfile(String first, String last, String username, String bio) { operationsController.updateMyProfile(first, last, username, bio); }
    public void setMyProfilePhoto(String path) { operationsController.setMyProfilePhoto(path); }
    public void reportOperationError(String value) { operationsController.reportOperationError(value); }
    public void sendPhoto(long id, String path, String caption) { operationsController.sendPhoto(id, path, caption); }
    public void sendSticker(long id, String path) { operationsController.sendSticker(id, path); }
    public void loadSavedAnimations(TdStickerController.Callback callback) {
        gifController.loadSaved(callback);
    }
    public void searchInlineAnimations(long chatId, String query, TdStickerController.Callback callback) {
        gifController.search(chatId, query, callback);
    }
    public void searchInlineAnimations(long chatId, String query, String offset,
                                        TdStickerController.Callback callback) {
        gifController.search(chatId, query, offset, callback);
    }
    public void sendInlineAnimation(long chatId, long queryId, String resultId,
                                    TdStickerController.Callback callback) {
        gifController.sendInline(chatId, queryId, resultId, callback);
    }
    public void downloadAnimationFile(int fileId, TdStickerController.Callback callback) {
        gifController.downloadFile(fileId, callback);
    }

    public void saveAnimation(int fileId, TdStickerController.Callback callback) {
        gifController.saveAnimation(fileId, callback);
    }
    public void removeSavedAnimation(int fileId, TdStickerController.Callback callback) {
        gifController.removeSavedAnimation(fileId, callback);
    }

    public void loadInstalledStickerSets(TdStickerController.Callback callback) {
        stickerController.loadInstalled(callback);
    }
    public void loadTrendingStickerSets(TdStickerController.Callback callback) {
        stickerController.loadTrending(callback);
    }
    public void searchStickerSets(String query, TdStickerController.Callback callback) {
        stickerController.searchSets(query, callback);
    }
    public void loadStickerSet(long setId, TdStickerController.Callback callback) {
        stickerController.loadSet(setId, callback);
    }
    public void searchStickerSetByName(String name, TdStickerController.Callback callback) {
        stickerController.searchSetByName(name, callback);
    }
    public void searchStickers(long chatId, String query, TdStickerController.Callback callback) {
        stickerController.searchStickers(chatId, query, callback);
    }
    public void loadRecentStickers(TdStickerController.Callback callback) {
        stickerController.loadRecent(callback);
    }
    public void loadFavoriteStickers(TdStickerController.Callback callback) {
        stickerController.loadFavorites(callback);
    }
    public void installStickerSet(long setId, boolean install, TdStickerController.Callback callback) {
        stickerController.installSet(setId, install, callback);
    }
    public void downloadSticker(int fileId, TdStickerController.Callback callback) {
        stickerController.downloadSticker(fileId, callback);
    }
    public void setStickerFavorite(int fileId, boolean favorite, TdStickerController.Callback callback) {
        stickerController.setFavorite(fileId, favorite, callback);
    }
    public void sendSticker(long chatId, TdApi.Sticker sticker, TdStickerController.Callback callback) {
        stickerController.send(chatId, sticker, callback);
    }

    public void sendAnimation(long id,String path,String caption) { operationsController.sendAnimation(id,path,caption); }
    public void sendAudioFile(long id,String path,int duration) { operationsController.sendAudioFile(id,path,duration); }
    public void sendLocation(long id,double latitude,double longitude,float accuracy) { operationsController.sendLocation(id,latitude,longitude,accuracy); }
    public void sendContact(long id,String phone,String first,String last) { operationsController.sendContact(id,phone,first,last); }
    public void sendDocument(long id, String path, String caption) { operationsController.sendDocument(id, path, caption); }
    public void sendVideo(long id, String path, String shape) { operationsController.sendVideo(id, path, shape); }
    public void sendVideoNote(long id, String path, int duration, int length, String shape) { operationsController.sendVideoNote(id, path, duration, length, shape); }
    public void sendVoiceNote(long id,String path,int duration,byte[] waveform) { operationsController.sendVoiceNote(id,path,duration,waveform); }
    public void reactToMessage(long id, long messageId, String emoji) { operationsController.reactToMessage(id, messageId, emoji); }
    public void forwardMessage(long from, long to, long id) { operationsController.forwardMessage(from, to, id); }
    public void pinMessage(long chatId, long id, boolean pin) { operationsController.pinMessage(chatId, id, pin); }
    public void deleteMessage(long chatId, long id, boolean revoke) { operationsController.deleteMessage(chatId, id, revoke); }
    public void clearHistory(long chatId, boolean revoke) { operationsController.clearHistory(chatId, revoke); }
    public void editMessage(long chatId, long id, String text) { operationsController.editMessage(chatId, id, text); }
    public void editMessage(long chatId,TgMessage message,String text){
        operationsController.editMessage(chatId,message,text);
    }
    public void sendPlain(long id, String text, Long reply) { operationsController.sendPlain(id, text, reply); }
    private volatile long lastTypingChatId;
    private volatile long lastTypingActionAt;
    public void sendTypingAction(long chatId, boolean typing) {
        if (chatId <= 0L) return;
        long now = android.os.SystemClock.elapsedRealtime();
        if (typing && lastTypingChatId == chatId && now - lastTypingActionAt < 3500L) return;
        lastTypingChatId = chatId;
        lastTypingActionAt = now;
        TdApi.ChatAction action = typing ? new TdApi.ChatActionTyping() : new TdApi.ChatActionCancel();
        send(new TdApi.SendChatAction(chatId, null, null, action), null, null, false);
    }

    public interface StoryViewersCallback {
        void onResult(List<String> viewers);
        void onError(String message);
    }

    /** Loads every available page of the real Telegram viewer/reaction list for an owned story. */
    public void loadStoryViewers(int storyId, StoryViewersCallback callback) {
        if (storyId <= 0 || callback == null) return;
        final class ViewerPager {
            private static final int PAGE_SIZE = 100;
            private static final int MAX_PAGES = 100;
            private final java.util.List<String> allRows = new java.util.ArrayList<>();
            private final java.util.Set<String> usedOffsets = new java.util.HashSet<>();
            private int pageCount = 0;
            private boolean completed = false;

            void load(String offset) {
                if (completed) return;
                if (pageCount >= MAX_PAGES || (!offset.isEmpty() && !usedOffsets.add(offset))) {
                    finish();
                    return;
                }
                pageCount++;
                send(new TdApi.GetStoryInteractions(storyId, "", false, false, false, offset, PAGE_SIZE),
                        result -> {
                            if (!(result instanceof TdApi.StoryInteractions)) {
                                fail("Telegram не вернул список просмотров");
                                return;
                            }
                            TdApi.StoryInteractions page = (TdApi.StoryInteractions) result;
                            TdApi.StoryInteraction[] interactions = page.interactions;
                            if (interactions == null || interactions.length == 0) {
                                finish();
                                return;
                            }
                            java.util.List<String> pageRows = java.util.Collections.synchronizedList(
                                    new java.util.ArrayList<>(java.util.Collections.nCopies(interactions.length, "")));
                            java.util.concurrent.atomic.AtomicInteger remaining =
                                    new java.util.concurrent.atomic.AtomicInteger(interactions.length);
                            for (int i = 0; i < interactions.length; i++) {
                                resolveInteraction(interactions[i], pageRows, i, remaining, () -> {
                                    if (remaining.get() == 0) {
                                        synchronized (ViewerPager.this) {
                                            if (completed) return;
                                            for (String row : pageRows) allRows.add(row);
                                            String next = page.nextOffset == null ? "" : page.nextOffset;
                                            if (next.isEmpty() || allRows.size() >= 10000 || pageCount >= MAX_PAGES) {
                                                finish();
                                            } else {
                                                load(next);
                                            }
                                        }
                                    }
                                });
                            }
                        },
                        error -> fail(error == null || error.message == null
                                ? "Не удалось загрузить просмотры истории" : error.message),
                        false);
            }

            private void resolveInteraction(TdApi.StoryInteraction interaction,
                                            java.util.List<String> rows, int index,
                                            java.util.concurrent.atomic.AtomicInteger remaining,
                                            Runnable onResolved) {
                String suffix = storyInteractionSuffix(interaction);
                String date = interaction == null ? "" : formatStoryInteractionDate(interaction.interactionDate);
                TdApi.MessageSender sender = interaction == null ? null : interaction.actorId;
                if (sender instanceof TdApi.MessageSenderUser) {
                    long id = ((TdApi.MessageSenderUser) sender).userId;
                    send(new TdApi.GetUser(id), userResult -> {
                        String name = "Пользователь " + id;
                        if (userResult instanceof TdApi.User) {
                            TdApi.User user = (TdApi.User) userResult;
                            String first = user.firstName == null ? "" : user.firstName.trim();
                            String last = user.lastName == null ? "" : user.lastName.trim();
                            String joined = (first + " " + last).trim();
                            if (!joined.isEmpty()) name = joined;
                        }
                        rows.set(index, name + suffix + date);
                        if (remaining.decrementAndGet() == 0) onResolved.run();
                    }, error -> {
                        rows.set(index, "Пользователь " + id + suffix + date);
                        if (remaining.decrementAndGet() == 0) onResolved.run();
                    }, false);
                } else if (sender instanceof TdApi.MessageSenderChat) {
                    long id = ((TdApi.MessageSenderChat) sender).chatId;
                    send(new TdApi.GetChat(id), chatResult -> {
                        String name = chatResult instanceof TdApi.Chat ? ((TdApi.Chat) chatResult).title : "Чат " + id;
                        rows.set(index, name + suffix + date);
                        if (remaining.decrementAndGet() == 0) onResolved.run();
                    }, error -> {
                        rows.set(index, "Чат " + id + suffix + date);
                        if (remaining.decrementAndGet() == 0) onResolved.run();
                    }, false);
                } else {
                    rows.set(index, "Просмотр" + suffix + date);
                    if (remaining.decrementAndGet() == 0) onResolved.run();
                }
            }

            private synchronized void finish() {
                if (completed) return;
                completed = true;
                callback.onResult(new java.util.ArrayList<>(allRows));
            }

            private synchronized void fail(String message) {
                if (completed) return;
                if (!allRows.isEmpty()) {
                    completed = true;
                    callback.onResult(new java.util.ArrayList<>(allRows));
                } else {
                    completed = true;
                    callback.onError(message);
                }
            }
        }
        new ViewerPager().load("");
    }

    private static String storyInteractionSuffix(TdApi.StoryInteraction interaction){
        if(interaction==null||interaction.type==null)return "";
        if(interaction.type instanceof TdApi.StoryInteractionTypeForward)return "  ·  ↗ Переслал";
        if(interaction.type instanceof TdApi.StoryInteractionTypeRepost)return "  ·  ↗ Репост";
        if(interaction.type instanceof TdApi.StoryInteractionTypeView){
            TdApi.ReactionType reaction=((TdApi.StoryInteractionTypeView)interaction.type).chosenReactionType;
            if(reaction instanceof TdApi.ReactionTypeEmoji)
                return "  ·  "+((TdApi.ReactionTypeEmoji)reaction).emoji;
        }
        return "";
    }

    private static String formatStoryInteractionDate(int timestamp){
        if(timestamp<=0)return "";
        return "  ·  "+new java.text.SimpleDateFormat("HH:mm",java.util.Locale.getDefault())
                .format(new java.util.Date(timestamp*1000L));
    }

    public void replyToStory(long chatId, int storyId, String text) { operationsController.replyToStory(chatId, storyId, text); }
    public void sendAnimated(long id, String text, Long reply) { operationsController.sendAnimated(id, text, reply); }

    @Override public void close() {
        app.stopService(new Intent(app,SpecialgramCallService.class));
        SpecialgramIncomingCallNotification.cancel(app);
        callServiceRunning=false;
        incomingCallNotificationVisible=false;
        lifecycleController.close();
        chatCacheRepository.close();
    }
}
