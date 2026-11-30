package com.dikster.specialgram;


import org.drinkless.tdlib.TdApi;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Applies completed TDLib downloads to chat, message, story and account state. */
public final class TdFileStateController {
    public interface Listener {
        Long activeChatId();
        List<TgChat> chats();
        void setChats(List<TgChat> chats);
        TgProfile profile();
        void setProfile(TgProfile profile);
        List<TgMessage> messages();
        void setMessages(List<TgMessage> messages);
        void refreshCachedMessage(long chatId, long messageId);
        List<TgStory> stories();
        void setStories(List<TgStory> stories);
        List<TgStory> archivedStories();
        void setArchivedStories(List<TgStory> stories);
        TgAccount account();
        void setAccount(TgAccount account);
        void markDownloadCompleted(int fileId);
        boolean isMyPhotoFile(int fileId);
        String persistAvatar(int fileId, String sourcePath);
        void onProfilePhotoDownloaded(long userId,int photoIndex,String path);
        void onContactPhotoDownloaded(long userId,String path);
        default void onStoryFileDownloaded(TdApi.File file,long chatId,int storyId) { }
    }

    private final Listener listener;
    private final Map<Integer, Long> fileToChat;
    private final Map<Integer, TdPair<Long, Long>> videoFileToMessage;
    private final Map<Integer, TdPair<Long, Long>> mediaFileToMessage;
    private final Map<Integer, TdPair<Long, Integer>> storyFileToKey;
    private final Map<Integer,TdPair<Long,Integer>> profilePhotoFileToIndex;
    private final Map<Integer,Long> contactPhotoFileToUser;

    public TdFileStateController(Listener listener,
                                 Map<Integer, Long> fileToChat,
                                 Map<Integer, TdPair<Long, Long>> videoFileToMessage,
                                 Map<Integer, TdPair<Long, Long>> mediaFileToMessage,
                                 Map<Integer, TdPair<Long, Integer>> storyFileToKey,
                                 Map<Integer,TdPair<Long,Integer>> profilePhotoFileToIndex,
                                 Map<Integer,Long> contactPhotoFileToUser) {
        this.listener = listener;
        this.fileToChat = fileToChat;
        this.videoFileToMessage = videoFileToMessage;
        this.mediaFileToMessage = mediaFileToMessage;
        this.storyFileToKey = storyFileToKey;
        this.profilePhotoFileToIndex=profilePhotoFileToIndex;
        this.contactPhotoFileToUser=contactPhotoFileToUser;
    }

    public boolean handle(TdApi.Object update) {
        if (!(update instanceof TdApi.UpdateFile)) return false;
        TdApi.File file = ((TdApi.UpdateFile) update).file;
        if (file == null || file.local == null || !file.local.isDownloadingCompleted
                || file.local.path == null || file.local.path.trim().isEmpty()
                || !new java.io.File(file.local.path).isFile()) return true;

        listener.markDownloadCompleted(file.id);
        Long avatarChatId = fileToChat.remove(file.id);
        boolean myPhoto = listener.isMyPhotoFile(file.id);
        String avatarPath = (avatarChatId != null || myPhoto)
                ? listener.persistAvatar(file.id, file.local.path) : file.local.path;
        if (avatarPath == null || avatarPath.isEmpty()) avatarPath = file.local.path;
        if (avatarChatId != null) {
            List<TgChat> chats = new ArrayList<>(listener.chats().size());
            for (TgChat chat : listener.chats()) chats.add(chat.getId() == avatarChatId
                    ? copyAvatar(chat, avatarPath) : chat);
            listener.setChats(chats);
            TgProfile profile = listener.profile();
            if (profile != null && profile.getChatId() == avatarChatId)
                listener.setProfile(copyAvatar(profile, avatarPath));
        }

        // Keep avatar-download identity separate from message-download routing below.
        TdPair<Long,Long> videoMessage=videoFileToMessage.remove(file.id);
        TdPair<Long,Long> mediaMessage=mediaFileToMessage.remove(file.id);
        if(videoMessage!=null&&mediaMessage!=null
                &&videoMessage.getFirst().equals(mediaMessage.getFirst())
                &&videoMessage.getSecond().equals(mediaMessage.getSecond())){
            long messageChatId=videoMessage.getFirst(),messageId=videoMessage.getSecond();
            if(isActive(messageChatId))updateMessage(messageChatId,messageId,file,true,true);
            else listener.refreshCachedMessage(messageChatId,messageId);
        }else{
            if(videoMessage!=null){
                long messageChatId=videoMessage.getFirst(),messageId=videoMessage.getSecond();
                if(isActive(messageChatId))updateMessage(messageChatId,messageId,file,false,true);
                else listener.refreshCachedMessage(messageChatId,messageId);
            }
            if(mediaMessage!=null){
                long messageChatId=mediaMessage.getFirst(),messageId=mediaMessage.getSecond();
                if(isActive(messageChatId))updateMessage(messageChatId,messageId,file,true,false);
                else listener.refreshCachedMessage(messageChatId,messageId);
            }
        }

        TdPair<Long,Integer> profilePhoto=profilePhotoFileToIndex.remove(file.id);
        if(profilePhoto!=null){
            String stored=listener.persistAvatar(file.id,file.local.path);
            listener.onProfilePhotoDownloaded(profilePhoto.getFirst(),profilePhoto.getSecond(),
                    stored==null||stored.isEmpty()?file.local.path:stored);
        }

        Long contactUserId=contactPhotoFileToUser.remove(file.id);
        if(contactUserId!=null){
            String stored=listener.persistAvatar(file.id,file.local.path);
            listener.onContactPhotoDownloaded(contactUserId,
                    stored==null||stored.isEmpty()?file.local.path:stored);
        }

        TdPair<Long, Integer> storyKey = storyFileToKey.remove(file.id);
        if (storyKey != null) {
            List<TgStory> stories = new ArrayList<>(listener.stories().size());
            for (TgStory story : listener.stories()) stories.add(
                    story.getChatId() == storyKey.getFirst() && story.getStoryId() == storyKey.getSecond()
                            ? copyPath(story, file.local.path) : story);
            listener.setStories(stories);
            List<TgStory> archived = new ArrayList<>(listener.archivedStories().size());
            for (TgStory story : listener.archivedStories()) archived.add(
                    story.getChatId() == storyKey.getFirst() && story.getStoryId() == storyKey.getSecond()
                            ? copyPath(story, file.local.path) : story);
            listener.setArchivedStories(archived);
            listener.onStoryFileDownloaded(file,storyKey.getFirst(),storyKey.getSecond());
        }

        if (myPhoto) {
            TgAccount account = listener.account();
            if (account != null) listener.setAccount(copyAvatar(account, avatarPath));
        }
        return true;
    }

    private boolean isActive(long chatId) {
        Long active = listener.activeChatId();
        return active != null && active == chatId;
    }

    private void updateMessage(long chatId,long messageId,TdApi.File file,
                               boolean media,boolean video){
        List<TgMessage> current=listener.messages();
        List<TgMessage> messages=new ArrayList<>(current.size());
        boolean found=false;
        for(TgMessage message:current){
            if(message.getId()!=messageId){
                messages.add(message);
                continue;
            }
            found=true;
            String mediaPath=media?file.local.path:message.getMediaPath();
            String photoPath=media&&"photo".equals(message.getMediaKind())
                    ?file.local.path:message.getPhotoPath();
            long mediaSize=media?file.size:message.getMediaSize();
            String videoPath=video?file.local.path:message.getVideoPath();
            messages.add(new TgMessage(message.getId(),message.getText(),message.getOutgoing(),
                    message.getDate(),message.isRead(),message.getVideoShape(),videoPath,
                    message.getReplyToMessageId(),message.getReplyToText(),message.getReactions(),
                    photoPath,message.getMediaKind(),mediaPath,message.getMediaName(),
                    message.getMediaMimeType(),message.getMediaDuration(),mediaSize,message.isPinned()));
        }
        if(found)listener.setMessages(messages);
        else listener.refreshCachedMessage(chatId,messageId);
    }

    private static TgChat copyAvatar(TgChat chat, String path) {
        return new TgChat(chat.getId(), chat.getTitle(), chat.getPreview(), chat.getLastDate(),
                chat.getUnreadCount(), path, chat.getKind(), chat.getArchived(), chat.getStatus(),
                chat.isOnline(), chat.isPremium(), chat.getLastReadOutboxMessageId(),
                chat.getHasStory(), chat.getHasUnviewedStory(), chat.isPinned(),
                chat.isMarkedAsUnread(), chat.isMuted(), chat.getPinnedOrder());
    }

    private static TgProfile copyAvatar(TgProfile profile, String path) {
        return new TgProfile(profile.getChatId(), profile.getName(), profile.getKind(), profile.getPhone(),
                profile.getBio(), path, profile.getUsername(), profile.getStatus(), profile.isOnline(),
                profile.isPremium(), profile.isVerified(), profile.getCommonGroups(), profile.getBirthdate(),
                profile.getGiftCount(), profile.canBeCalled(), profile.supportsVideoCalls(),
                profile.getGifts(), profile.getUserId(),profile.getPhotoPaths());
    }

    private static TgAccount copyAvatar(TgAccount account, String path) {
        return new TgAccount(account.getName(), account.getUsername(), account.getPhone(),
                account.isPremium(), account.isVerified(), account.getBio(), path,
                account.getFirstName(), account.getLastName(),account.getPhotoPaths(),
                account.getBirthdate(),account.getGifts());
    }

    private static TgStory copyPath(TgStory story, String path) {
        return story.withPath(path);
    }
}
