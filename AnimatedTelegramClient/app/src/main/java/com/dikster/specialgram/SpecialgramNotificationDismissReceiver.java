package com.dikster.specialgram;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Keeps TDLib's active notification state in sync with Android notification dismissals. */
public final class SpecialgramNotificationDismissReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        if (!(context.getApplicationContext() instanceof SpecialgramApp)) return;
        int groupId = intent.getIntExtra("notification_group_id", 0);
        int notificationId = intent.getIntExtra("notification_id", 0);
        TdLibClient client = ((SpecialgramApp) context.getApplicationContext()).getTd();
        if (groupId <= 0 || client == null) return;
        if (notificationId > 0) client.removeNotification(groupId, notificationId);
        else client.removeNotificationGroup(groupId);
    }
}
