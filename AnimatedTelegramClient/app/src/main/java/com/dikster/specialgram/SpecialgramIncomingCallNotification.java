package com.dikster.specialgram;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

/** High-priority tap-to-open notification for incoming private calls while the app is backgrounded. */
public final class SpecialgramIncomingCallNotification {
    private static final String CHANNEL_ID="specialgram_incoming_calls";
    private static final int NOTIFICATION_ID=0x7F003315;

    private SpecialgramIncomingCallNotification(){}

    public static void show(Context context,boolean video){
        Context app=context.getApplicationContext();
        ensureChannel(app);
        Intent openApp=new Intent(app,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent contentIntent=PendingIntent.getActivity(app,NOTIFICATION_ID,openApp,
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification notification=new NotificationCompat.Builder(app,CHANNEL_ID)
                .setSmallIcon(android.R.drawable.sym_call_incoming)
                .setContentTitle(video?"Входящий видеозвонок":"Входящий звонок")
                .setContentText("Нажмите, чтобы открыть Specialgram")
                .setContentIntent(contentIntent)
                .setFullScreenIntent(contentIntent,true)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setOnlyAlertOnce(true)
                .setVibrate(new long[]{0L,350L,250L,350L})
                .build();
        try{NotificationManagerCompat.from(app).notify(NOTIFICATION_ID,notification);}
        catch(SecurityException ignored){}
    }

    public static void cancel(Context context){
        NotificationManagerCompat.from(context.getApplicationContext()).cancel(NOTIFICATION_ID);
    }

    private static void ensureChannel(Context context){
        if(Build.VERSION.SDK_INT<26)return;
        NotificationManager manager=context.getSystemService(NotificationManager.class);
        if(manager==null)return;
        NotificationChannel channel=new NotificationChannel(CHANNEL_ID,
                "Входящие звонки",NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("Уведомления о входящих голосовых и видеозвонках");
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        channel.enableVibration(true);
        manager.createNotificationChannel(channel);
    }
}