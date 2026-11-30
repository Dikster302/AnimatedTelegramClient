package com.dikster.specialgram;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;

/** Keeps microphone/camera access alive while an accepted call is running in the background. */
public final class SpecialgramCallService extends Service {
    public static final String ACTION_START="com.dikster.specialgram.action.START_CALL";
    public static final String ACTION_STOP="com.dikster.specialgram.action.STOP_CALL";
    public static final String EXTRA_VIDEO="extra_video";
    private static final String CHANNEL_ID="specialgram_active_calls";
    private static final int NOTIFICATION_ID=0x7F003314;

    @Override public void onCreate(){
        super.onCreate();
        if(Build.VERSION.SDK_INT>=26){
            NotificationManager manager=getSystemService(NotificationManager.class);
            if(manager!=null){
                NotificationChannel channel=new NotificationChannel(CHANNEL_ID,
                        "Активные звонки",NotificationManager.IMPORTANCE_LOW);
                channel.setDescription("Уведомление во время голосового или видеозвонка");
                channel.setShowBadge(false);
                manager.createNotificationChannel(channel);
            }
        }
    }

    @Override public int onStartCommand(Intent intent,int flags,int startId){
        String action=intent==null?null:intent.getAction();
        if(ACTION_STOP.equals(action)){
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        if(!ACTION_START.equals(action)){
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        boolean video=intent.getBooleanExtra(EXTRA_VIDEO,false);
        Intent openApp=new Intent(this,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent contentIntent=PendingIntent.getActivity(this,NOTIFICATION_ID,openApp,
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification notification=new NotificationCompat.Builder(this,CHANNEL_ID)
                .setSmallIcon(android.R.drawable.sym_call_outgoing)
                .setContentTitle(video?"Видеозвонок Specialgram":"Звонок Specialgram")
                .setContentText("Нажмите, чтобы вернуться к звонку")
                .setContentIntent(contentIntent)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .build();
        if(Build.VERSION.SDK_INT>=29){
            int type=ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
            if(video)type|=ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
            startForeground(NOTIFICATION_ID,notification,type);
        }else{
            startForeground(NOTIFICATION_ID,notification);
        }
        return START_NOT_STICKY;
    }

    @Override public IBinder onBind(Intent intent){return null;}
}