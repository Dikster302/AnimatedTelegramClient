package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;

/** Converts TDLib stories and selects their highest-resolution media file. */
public final class TdStoryMapper {
    public static final class Result {
        public final TgStory story;
        public final TdApi.File mediaFile;
        Result(TgStory story, TdApi.File mediaFile) {
            this.story = story;
            this.mediaFile = mediaFile;
        }
    }
    private TdStoryMapper() { }

    public static Result map(TdApi.Story source, String ownerName, boolean viewed) {
        TdApi.File file = null;
        long bestArea = -1L;
        boolean video = false;
        if (source.content instanceof TdApi.StoryContentPhoto) {
            TdApi.Photo photo = ((TdApi.StoryContentPhoto) source.content).photo;
            if (photo != null && photo.sizes != null) for (TdApi.PhotoSize size : photo.sizes) {
                if (size == null || size.photo == null) continue;
                long area = size.width * (long) size.height;
                if (area > bestArea) { bestArea = area; file = size.photo; }
            }
        } else if (source.content instanceof TdApi.StoryContentVideo) {
            TdApi.StoryVideo videoContent = ((TdApi.StoryContentVideo) source.content).video;
            file = videoContent == null ? null : videoContent.video;
            video = true;
        }
        String path = file == null ? "unsupported" :
                file.local != null && file.local.isDownloadingCompleted
                        && file.local.path != null && new java.io.File(file.local.path).isFile()
                        ? file.local.path : "";
        String caption = source.caption == null ? "" : safe(source.caption.text);
        int viewCount = source.interactionInfo == null ? 0
                : Math.max(0, source.interactionInfo.viewCount);
        TgStory story = new TgStory(source.posterChatId, source.id,
                ownerName == null || ownerName.isEmpty() ? "История" : ownerName,
                source.date, caption, video, path, viewed, viewCount, privacyMode(source.privacySettings), source.isPostedToChatPage,
                source.canToggleIsPostedToChatPage, source.canBeEdited, source.canBeAddedToAlbum, source.albumIds);
        return new Result(story, file);
    }
    private static int privacyMode(TdApi.StoryPrivacySettings settings) {
        if (settings instanceof TdApi.StoryPrivacySettingsEveryone) {
            TdApi.StoryPrivacySettingsEveryone value =
                    (TdApi.StoryPrivacySettingsEveryone) settings;
            return value.exceptUserIds == null || value.exceptUserIds.length == 0 ? 0 : -1;
        }
        if (settings instanceof TdApi.StoryPrivacySettingsContacts) {
            TdApi.StoryPrivacySettingsContacts value =
                    (TdApi.StoryPrivacySettingsContacts) settings;
            return value.exceptUserIds == null || value.exceptUserIds.length == 0 ? 1 : -1;
        }
        if (settings instanceof TdApi.StoryPrivacySettingsCloseFriends) return 2;
        // Selected-user privacy and exclusion lists are represented as custom
        // until their complete editors are available; never relabel them as public.
        return -1;
    }
    private static String safe(String value) { return value == null ? "" : value; }
}
