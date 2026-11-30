package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Owns story list state, viewed flags and story-media download handoff. */
public final class TdStoryStateController {
    public interface Listener {
        List<TgChat> chats();
        List<TgStory> stories();
        void setChats(List<TgChat> chats);
        void setStories(List<TgStory> stories);
        void enqueueStoryContent(long chatId, int storyId, boolean viewed);
        void onStoryMediaFile(TdApi.File file, TgStory story);
    }

    private final Listener listener;

    public TdStoryStateController(Listener listener) {
        this.listener = listener;
    }

    public void updateChatStories(TdApi.ChatActiveStories update) {
        if (update == null) return;
        TdApi.StoryInfo[] active = update.stories == null
                ? new TdApi.StoryInfo[0] : update.stories;
        boolean hasStory = active.length > 0;
        boolean hasUnviewed = false;
        for (TdApi.StoryInfo story : active) {
            if (story != null && story.storyId > update.maxReadStoryId) hasUnviewed = true;
        }
        List<TgChat> chats = new ArrayList<>();
        for (TgChat chat : listener.chats()) {
            chats.add(chat.getId() == update.chatId
                    ? withStoryFlags(chat, hasStory, hasUnviewed) : chat);
        }
        listener.setChats(chats);

        if (!hasStory) {
            List<TgStory> stories = new ArrayList<>();
            for (TgStory story : listener.stories()) {
                if (story.getChatId() != update.chatId) stories.add(story);
            }
            listener.setStories(stories);
        } else {
            for (TdApi.StoryInfo story : active) {
                if (story == null || story.storyId <= 0) continue;
                listener.enqueueStoryContent(update.chatId, story.storyId,
                        story.storyId <= update.maxReadStoryId);
            }
        }
    }

    public void updateStory(TdApi.Story source, Boolean viewed) {
        if (source == null) return;
        String owner = "История";
        for (TgChat chat : listener.chats()) {
            if (chat.getId() == source.posterChatId) {
                owner = chat.getTitle();
                break;
            }
        }
        boolean isViewed = viewed != null && viewed;
        if (viewed == null) {
            for (TgStory story : listener.stories()) {
                if (story.getChatId() == source.posterChatId && story.getStoryId() == source.id) {
                    isViewed = story.isViewed();
                    break;
                }
            }
        }

        TdStoryMapper.Result mapped = TdStoryMapper.map(source, owner, isViewed);
        TgStory item = mapped.story;
        List<TgStory> stories = new ArrayList<>();
        for (TgStory story : listener.stories()) {
            if (story.getChatId() != item.getChatId() || story.getStoryId() != item.getStoryId()) {
                stories.add(story);
            }
        }
        stories.add(item);
        stories.sort(Comparator.comparingInt(TgStory::getDate));
        listener.setStories(stories);

        TdApi.File file = mapped.mediaFile;
        if (file != null && (file.local == null || !file.local.isDownloadingCompleted
                || file.local.path == null || file.local.path.trim().isEmpty()
                || !new java.io.File(file.local.path).isFile())) {
            listener.onStoryMediaFile(file, item);
        }
    }

    /** Removes a story whose server-side record disappeared while it was loading. */
    public void removeUnavailableStory(long chatId, int storyId) {
        deleteStory(chatId, storyId);
    }

    public void deleteStory(long chatId, int storyId) {
        List<TgStory> stories = new ArrayList<>();
        for (TgStory story : listener.stories()) {
            if (story.getChatId() != chatId || story.getStoryId() != storyId) stories.add(story);
        }
        listener.setStories(stories);
        updateChatStoryFlags(chatId, stories);
    }

    public void markViewed(long chatId, int storyId) {
        List<TgStory> stories = new ArrayList<>();
        for (TgStory story : listener.stories()) {
            if (story.getChatId() == chatId && story.getStoryId() == storyId) {
                stories.add(new TgStory(story.getChatId(), story.getStoryId(), story.getOwnerName(),
                        story.getDate(), story.getCaption(), story.isVideo(), story.getPath(), true,
                        story.getViewCount(), story.getPrivacyMode(), story.isPostedToProfile(),
                        story.canTogglePostedToProfile(), story.canEdit(),
                        story.canBeAddedToAlbum(), story.getAlbumIds()));
            } else {
                stories.add(story);
            }
        }
        listener.setStories(stories);
        updateChatUnviewedFlag(chatId, stories);
    }

    private void updateChatUnviewedFlag(long chatId, List<TgStory> stories) {
        boolean hasUnviewed = false;
        for (TgStory story : stories) {
            if (story.getChatId() == chatId && !story.isViewed()) hasUnviewed = true;
        }
        List<TgChat> chats = new ArrayList<>();
        for (TgChat chat : listener.chats()) {
            chats.add(chat.getId() == chatId
                    ? withStoryFlags(chat, chat.getHasStory(), hasUnviewed) : chat);
        }
        listener.setChats(chats);
    }

    private void updateChatStoryFlags(long chatId, List<TgStory> stories) {
        boolean hasStory = false;
        boolean hasUnviewed = false;
        for (TgStory story : stories) {
            if (story.getChatId() == chatId) {
                hasStory = true;
                if (!story.isViewed()) hasUnviewed = true;
            }
        }
        List<TgChat> chats = new ArrayList<>();
        for (TgChat chat : listener.chats()) {
            chats.add(chat.getId() == chatId
                    ? withStoryFlags(chat, hasStory, hasUnviewed) : chat);
        }
        listener.setChats(chats);
    }

    private static TgChat withStoryFlags(TgChat c, boolean hasStory, boolean hasUnviewed) {
        return new TgChat(c.getId(), c.getTitle(), c.getPreview(), c.getLastDate(),
                c.getUnreadCount(), c.getAvatarPath(), c.getKind(), c.getArchived(),
                c.getStatus(), c.isOnline(), c.isPremium(), c.getLastReadOutboxMessageId(),
                hasStory, hasUnviewed, c.isPinned(), c.isMarkedAsUnread(), c.isMuted(), c.getPinnedOrder());
    }
}
