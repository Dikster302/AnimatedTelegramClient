package com.dikster.specialgram;

import org.drinkless.tdlib.TdApi;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Calendar;
import java.util.Locale;

/** Formats TDLib presence states for chat and profile presentation. */
public final class TdUserStatusFormatter {
    private TdUserStatusFormatter() { }

    public static String format(TdApi.UserStatus status) {
        if (status instanceof TdApi.UserStatusOnline) return "в сети";
        if (status instanceof TdApi.UserStatusOffline) {
            int timestamp = ((TdApi.UserStatusOffline) status).wasOnline;
            Date lastSeen=new Date(timestamp*1000L);
            Calendar now=Calendar.getInstance();
            Calendar seen=Calendar.getInstance();
            seen.setTime(lastSeen);
            boolean sameDay=now.get(Calendar.YEAR)==seen.get(Calendar.YEAR)
                    &&now.get(Calendar.DAY_OF_YEAR)==seen.get(Calendar.DAY_OF_YEAR);
            Calendar yesterday=(Calendar)now.clone();
            yesterday.add(Calendar.DAY_OF_YEAR,-1);
            boolean wasYesterday=yesterday.get(Calendar.YEAR)==seen.get(Calendar.YEAR)
                    &&yesterday.get(Calendar.DAY_OF_YEAR)==seen.get(Calendar.DAY_OF_YEAR);
            String time=new SimpleDateFormat("HH:mm",Locale.getDefault()).format(lastSeen);
            if(wasYesterday)return "был(а) в сети вчера в "+time;
            return "был(а) в сети "+time;
        }
        if (status instanceof TdApi.UserStatusRecently) return "был(а) недавно";
        if (status instanceof TdApi.UserStatusLastWeek) return "был(а) на этой неделе";
        if (status instanceof TdApi.UserStatusLastMonth) return "был(а) в этом месяце";
        return "давно не был(а) в сети";
    }
}
