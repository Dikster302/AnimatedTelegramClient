package com.dikster.specialgram;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import org.drinkless.tdlib.TdApi;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Mirrors TDLib's active notification groups into Android's notification shade. */
public final class TdNotificationController {
    public interface ChatTitleProvider { String title(long chatId); }

    private static final String CHANNEL_ID = "specialgram_messages_v1";
    private static final int SUMMARY_ID_BASE = 1_000_000;
    private final Context app;
    private final ChatTitleProvider titles;
    private final NotificationManagerCompat manager;
    private final Map<Integer, GroupState> groups = new LinkedHashMap<>();

    private static final class GroupState {
        final int id;
        long chatId;
        int totalCount;
        boolean silent;
        final LinkedHashMap<Integer, TdApi.Notification> notifications = new LinkedHashMap<>();
        GroupState(int id, long chatId) { this.id = id; this.chatId = chatId; }
    }

    public TdNotificationController(Context context, ChatTitleProvider titles) {
        if (context == null) throw new IllegalArgumentException("context == null");
        this.app = context.getApplicationContext();
        this.titles = titles;
        this.manager = NotificationManagerCompat.from(app);
        createChannel();
    }

    public synchronized boolean handle(TdApi.Object update) {
        if (update instanceof TdApi.UpdateActiveNotifications) {
            // Replace only notifications owned by this TDLib mirror. cancelAll() would
            // also remove unrelated notifications posted by other app components.
            clearPostedNotifications();
            groups.clear();
            TdApi.NotificationGroup[] values =
                    ((TdApi.UpdateActiveNotifications) update).groups;
            if (values != null) for (TdApi.NotificationGroup value : values) {
                if (value != null) restore(value);
            }
            return true;
        }
        if (update instanceof TdApi.UpdateNotificationGroup) {
            TdApi.UpdateNotificationGroup value = (TdApi.UpdateNotificationGroup) update;
            GroupState group = groups.computeIfAbsent(value.notificationGroupId,
                    id -> new GroupState(id, value.chatId));
            group.chatId = value.chatId;
            group.totalCount = Math.max(0, value.totalCount);
            group.silent = value.notificationSoundId == 0L;
            if (value.removedNotificationIds != null) {
                for (int id : value.removedNotificationIds) {
                    group.notifications.remove(id);
                    manager.cancel(id);
                }
            }
            if (value.addedNotifications != null) {
                for (TdApi.Notification notification : value.addedNotifications) {
                    if (notification != null) group.notifications.put(notification.id, notification);
                }
            }
            // TDLib can send a final group update after its last notification was removed.
            // Drop the empty state instead of retaining dead groups for the lifetime of the app.
            if (group.totalCount == 0 && group.notifications.isEmpty()) {
                manager.cancel(SUMMARY_ID_BASE + group.id);
                groups.remove(group.id);
                return true;
            }
            postGroup(group);
            return true;
        }
        if (update instanceof TdApi.UpdateNotification) {
            TdApi.UpdateNotification value = (TdApi.UpdateNotification) update;
            GroupState group = groups.get(value.notificationGroupId);
            if (group != null && value.notification != null) {
                group.notifications.put(value.notification.id, value.notification);
                postNotification(group, value.notification);
                postSummary(group);
            }
            return true;
        }
        return false;
    }

    private void clearPostedNotifications() {
        for (GroupState group : groups.values()) {
            for (Integer notificationId : group.notifications.keySet()) {
                if (notificationId != null) manager.cancel(notificationId);
            }
            manager.cancel(SUMMARY_ID_BASE + group.id);
        }
    }

    /** True only while TDLib's latest notification snapshot still contains this group. */
    public synchronized boolean hasGroup(int groupId) {
        GroupState group = groups.get(groupId);
        return group != null && (group.totalCount > 0 || !group.notifications.isEmpty());
    }

    private void restore(TdApi.NotificationGroup source) {
        GroupState group = new GroupState(source.id, source.chatId);
        group.totalCount = Math.max(0, source.totalCount);
        group.silent = true;
        if (source.notifications != null) {
            for (TdApi.Notification notification : source.notifications) {
                if (notification != null) group.notifications.put(notification.id, notification);
            }
        }
        groups.put(group.id, group);
        postGroup(group);
    }

    private void postGroup(GroupState group) {
        for (TdApi.Notification notification : group.notifications.values())
            postNotification(group, notification);
        postSummary(group);
    }

    private void postNotification(GroupState group, TdApi.Notification notification) {
        String title = chatTitle(group.chatId);
        String body = body(notification.type);
        if (body.isEmpty()) body = "Новое сообщение";
        if (notification.type instanceof TdApi.NotificationTypeNewMessage) {
            TdApi.NotificationTypeNewMessage type =
                    (TdApi.NotificationTypeNewMessage) notification.type;
            if (type.message != null && type.message.isOutgoing) {
                manager.cancel(notification.id);
                return;
            }
            if (!type.showPreview) body = "Новое сообщение";
        } else if (notification.type instanceof TdApi.NotificationTypeNewPushMessage) {
            TdApi.NotificationTypeNewPushMessage type =
                    (TdApi.NotificationTypeNewPushMessage) notification.type;
            if (type.isOutgoing) {
                manager.cancel(notification.id);
                return;
            }
            if (type.senderName != null && !type.senderName.trim().isEmpty()
                    && group.chatId < 0L && !body.equals("Новое сообщение")) {
                body = type.senderName + ": " + body;
            }
        }

        Intent launch = new Intent(app, MainActivity.class);
        launch.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        launch.putExtra("specialgram_notification_chat_id", group.chatId);
        PendingIntent contentIntent = PendingIntent.getActivity(app,
                20_000 + notification.id, launch,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent dismiss = new Intent(app, SpecialgramNotificationDismissReceiver.class);
        dismiss.putExtra("notification_group_id", group.id);
        dismiss.putExtra("notification_id", notification.id);
        PendingIntent deleteIntent = PendingIntent.getBroadcast(app,
                30_000 + notification.id, dismiss,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        boolean silent = notification.isSilent || group.silent;
        NotificationCompat.Builder builder = new NotificationCompat.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_specialgram)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(contentIntent)
                .setDeleteIntent(deleteIntent)
                .setGroup(groupKey(group))
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setWhen(Math.max(0L, notification.date) * 1000L)
                .setNumber(Math.max(1, group.totalCount))
                .setPriority(NotificationCompat.PRIORITY_HIGH);
        if (silent) builder.setSilent(true);
        try { manager.notify(notification.id, builder.build()); }
        catch (SecurityException ignored) { }
    }

    private void postSummary(GroupState group) {
        int summaryId = SUMMARY_ID_BASE + group.id;
        if (group.notifications.isEmpty() || group.totalCount <= 1) {
            manager.cancel(summaryId);
            return;
        }
        String title = chatTitle(group.chatId);
        Intent launch = new Intent(app, MainActivity.class);
        launch.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        launch.putExtra("specialgram_notification_chat_id", group.chatId);
        PendingIntent contentIntent = PendingIntent.getActivity(app,
                40_000 + group.id, launch,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent dismiss = new Intent(app, SpecialgramNotificationDismissReceiver.class);
        dismiss.putExtra("notification_group_id", group.id);
        PendingIntent deleteIntent = PendingIntent.getBroadcast(app,
                50_000 + group.id, dismiss,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_specialgram)
                .setContentTitle(title)
                .setContentText(group.totalCount + " новых сообщений")
                .setStyle(new NotificationCompat.BigTextStyle()
                        .setSummaryText(group.totalCount + " новых сообщений"))
                .setContentIntent(contentIntent)
                .setDeleteIntent(deleteIntent)
                .setGroup(groupKey(group))
                .setGroupSummary(true)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setNumber(group.totalCount)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setSilent(true);
        try { manager.notify(summaryId, builder.build()); }
        catch (SecurityException ignored) { }
    }

    private String chatTitle(long chatId) {
        if (titles == null) return "Specialgram";
        String value = titles.title(chatId);
        return value == null || value.trim().isEmpty() ? "Specialgram" : value;
    }

    private static String groupKey(GroupState group) {
        return "specialgram_group_" + group.id;
    }

    private static String body(TdApi.NotificationType type) {
        if (type instanceof TdApi.NotificationTypeNewMessage) {
            TdApi.NotificationTypeNewMessage value = (TdApi.NotificationTypeNewMessage) type;
            if (value.message == null || value.message.content == null) return "Новое сообщение";
            String text = TdMessageTextFormatter.display(value.message.content);
            return text == null || text.trim().isEmpty() ? "Новое сообщение" : text;
        }
        if (type instanceof TdApi.NotificationTypeNewPushMessage) {
            TdApi.PushMessageContent content =
                    ((TdApi.NotificationTypeNewPushMessage) type).content;
            if (content instanceof TdApi.PushMessageContentText) {
                String text = ((TdApi.PushMessageContentText) content).text;
                return text == null || text.trim().isEmpty() ? "Новое сообщение" : text;
            }
            if (content instanceof TdApi.PushMessageContentPhoto) return "Фото";
            if (content instanceof TdApi.PushMessageContentVideo) return "Видео";
            if (content instanceof TdApi.PushMessageContentVoiceNote) return "Голосовое сообщение";
            if (content instanceof TdApi.PushMessageContentVideoNote) return "Видеокружок";
            if (content instanceof TdApi.PushMessageContentDocument) return "Файл";
            if (content instanceof TdApi.PushMessageContentSticker) return "Стикер";
            return "Новое сообщение";
        }
        if (type instanceof TdApi.NotificationTypeNewSecretChat) return "Новый секретный чат";
        if (type instanceof TdApi.NotificationTypeNewCall) return "Входящий звонок";
        return "Новое уведомление";
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager notificationManager =
                (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
        if (notificationManager == null) return;
        NotificationChannel existing = notificationManager.getNotificationChannel(CHANNEL_ID);
        if (existing != null) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                "Сообщения", NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("Новые сообщения и звонки Specialgram");
        notificationManager.createNotificationChannel(channel);
    }
}
