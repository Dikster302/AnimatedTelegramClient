package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;

/** Synchronizes the current Telegram account model and its profile-photo download. */
public final class TdAccountStateController {
    public interface Listener {
        TgAccount account();
        void setAccount(TgAccount account);
        void setMyUserId(long userId);
        void setMyPhotoFileId(Integer fileId);
        void setMyPhotoId(Long photoId);
        void enqueueUserFullInfo(long userId);
        void enqueueFileDownload(int fileId);
        String persistAvatar(int fileId,String sourcePath);
    }

    private final Listener listener;

    public TdAccountStateController(Listener listener) {
        this.listener = listener;
    }

    public void updateAccount(TdApi.User user) {
        listener.setMyUserId(user.id);
        TgAccount previous = listener.account();
        TgAccount mapped = TdUserMapper.toAccount(user, previous);
        listener.enqueueUserFullInfo(user.id);

        // Use TDLib's large profile-photo file for the visible avatar. The
        // profile-photo history gallery also keeps its largest size, so both
        // references resolve to the same persistent file instead of showing the
        // current avatar twice at two different resolutions.
        TdApi.File photo = user.profilePhoto == null ? null
                : user.profilePhoto.big != null ? user.profilePhoto.big : user.profilePhoto.small;
        int photoId = photo == null ? 0 : photo.id;
        listener.setMyPhotoFileId(photoId > 0 ? photoId : null);
        listener.setMyPhotoId(user.profilePhoto == null ? null : user.profilePhoto.id);
        String avatarPath = previous == null ? "" : previous.getAvatarPath();
        if (photo != null && photo.local != null && photo.local.isDownloadingCompleted
                && photo.local.path != null && !photo.local.path.trim().isEmpty()) {
            String persisted=listener.persistAvatar(photo.id,photo.local.path);
            avatarPath=persisted==null||persisted.trim().isEmpty()?photo.local.path:persisted;
        } else if (photoId > 0) {
            listener.enqueueFileDownload(photoId);
        } else {
            avatarPath = "";
        }
        listener.setAccount(new TgAccount(mapped.getName(), mapped.getUsername(), mapped.getPhone(),
                mapped.isPremium(), mapped.isVerified(), mapped.getBio(), avatarPath,
                mapped.getFirstName(), mapped.getLastName(), mapped.getPhotoPaths(),mapped.getBirthdate(),mapped.getGifts()));
    }
}
