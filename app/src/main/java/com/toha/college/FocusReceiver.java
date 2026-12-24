package com.toha.college;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;

/** Explicit, non-exported receiver. Uses approximate alarms only; never records audio or runs a service. */
public final class FocusReceiver extends BroadcastReceiver{
    static final String ACTION="com.toha.college.FOCUS_FINISH",CHANNEL="college_focus_v1";
    static final int CODE=34251;
    private static NotificationManager nm(Context c){return (NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);}
    static void channel(Context c){
        NotificationManager m=nm(c);if(m==null)return;
        NotificationChannel n=new NotificationChannel(CHANNEL,"Учебный таймер",NotificationManager.IMPORTANCE_DEFAULT);
        n.setDescription("Окончание выбранного учебного отрезка или отдыха");n.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);m.createNotificationChannel(n);
    }
    static boolean permitted(Context c){
        if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED)return false;
        NotificationManager m=nm(c);if(m==null||!m.areNotificationsEnabled())return false;
        NotificationChannel n=m.getNotificationChannel(CHANNEL);return n==null||n.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    static void cancelAlarm(Context c){
        Intent i=new Intent(c,FocusReceiver.class).setAction(ACTION);
        PendingIntent p=PendingIntent.getBroadcast(c,CODE,i,PendingIntent.FLAG_NO_CREATE|PendingIntent.FLAG_IMMUTABLE);
        AlarmManager a=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        if(p!=null){if(a!=null)a.cancel(p);p.cancel();}
    }
    static void sync(Context c){
        cancelAlarm(c);FocusState.S s=FocusState.get(c);
        if(s.status!=FocusState.RUNNING||!s.notify||!permitted(c))return;
        AlarmManager a=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);if(a==null)return;
        Intent i=new Intent(c,FocusReceiver.class).setAction(ACTION).putExtra("id",s.id).putExtra("end",s.end);
        PendingIntent p=PendingIntent.getBroadcast(c,CODE,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        try{a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,s.end,p);}catch(SecurityException unavailable){p.cancel();}
    }
    @Override public void onReceive(Context c,Intent i){
        if(i==null||!ACTION.equals(i.getAction()))return;String id=i.getStringExtra("id");if(id==null)return;
        long now=System.currentTimeMillis();FocusState.S s=FocusState.finishDue(c,id,i.getLongExtra("end",0),now);
        if(s==null)return;if(!s.notify||!permitted(c)||now-s.end>2*60*60*1000L)return;channel(c);
        PendingIntent go=PendingIntent.getActivity(c,CODE,new Intent(c,FocusActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(s.pausePhase?"Перерыв окончен":"Время отдохнуть")
            .setContentText(s.pausePhase?"Можно начать следующий учебный отрезок.":"Завершённый отрезок добавлен в журнал фокуса.").setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setCategory(Notification.CATEGORY_REMINDER).setContentIntent(go).build();
        try{NotificationManager m=nm(c);if(m!=null)m.notify(CODE,n);}catch(SecurityException ignored){}
    }
}
