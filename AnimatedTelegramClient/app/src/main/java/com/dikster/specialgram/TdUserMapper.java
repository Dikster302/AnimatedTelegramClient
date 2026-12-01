package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;

/** Maps TDLib user snapshots to account, contact and profile presentation models. */
public final class TdUserMapper {
    private TdUserMapper() { }

    public static String statusText(TdApi.UserStatus status) {
        return TdUserStatusFormatter.format(status);
    }

    public static TgContact toContact(TdApi.User user) {
        String name = fullName(user);
        String username = username(user);
        long lastSeen=user.status instanceof TdApi.UserStatusOffline
                ?((TdApi.UserStatusOffline)user.status).wasOnline:0L;
        return new TgContact(user.id, name, username, safe(user.phoneNumber),
                statusText(user.status), user.status instanceof TdApi.UserStatusOnline,
                user.isPremium, avatarPath(user),lastSeen);
    }

    private static String avatarPath(TdApi.User user) {
        if (user == null || user.profilePhoto == null || user.profilePhoto.small == null
                || user.profilePhoto.small.local == null
                || !user.profilePhoto.small.local.isDownloadingCompleted
                || user.profilePhoto.small.local.path == null
                || !new java.io.File(user.profilePhoto.small.local.path).isFile()) return "";
        return user.profilePhoto.small.local.path;
    }

    public static TgAccount toAccount(TdApi.User user, TgAccount previous) {
        String name = fullName(user);
        String username = username(user);
        return new TgAccount(name.isEmpty() ? "Мой аккаунт" : name, username,
                safe(user.phoneNumber), user.isPremium,
                user.verificationStatus != null && user.verificationStatus.isVerified,
                previous == null ? "" : safe(previous.getBio()),
                previous == null ? "" : safe(previous.getAvatarPath()),
                safe(user.firstName), safe(user.lastName),previous==null?java.util.Collections.emptyList():previous.getPhotoPaths(),
                previous==null?"":previous.getBirthdate(),previous==null?java.util.Collections.emptyList():previous.getGifts());
    }

    public static TgProfile updateProfile(TdApi.User user, TgProfile previous) {
        if (previous == null) return null;
        String name = fullName(user);
        String username = username(user);
        return new TgProfile(previous.getChatId(),
                name.isEmpty() ? previous.getName() : name,
                previous.getKind(), safe(user.phoneNumber), previous.getBio(),
                previous.getAvatarPath(), username, statusText(user.status),
                user.status instanceof TdApi.UserStatusOnline, user.isPremium,
                user.verificationStatus != null && user.verificationStatus.isVerified,
                previous.getCommonGroups(),previous.getBirthdate(),previous.getGiftCount(),
                previous.canBeCalled(),previous.supportsVideoCalls(),previous.getGifts(),previous.getUserId(),previous.getPhotoPaths()).withBlocked(previous.isBlocked());
    }

    private static String username(TdApi.User user) {
        if (user.usernames == null || user.usernames.activeUsernames == null
                || user.usernames.activeUsernames.length == 0) return "";
        return safe(user.usernames.activeUsernames[0]);
    }

    private static String fullName(TdApi.User user) {
        String first = safe(user.firstName).trim();
        String last = safe(user.lastName).trim();
        if (first.isEmpty()) return last;
        if (last.isEmpty()) return first;
        return first + " " + last;
    }

    private static String safe(String value) { return value == null ? "" : value; }
}
