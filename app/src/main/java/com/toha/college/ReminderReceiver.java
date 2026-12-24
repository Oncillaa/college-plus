package com.toha.college;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Local, optional approximate reminders; no service, polling or exact-alarm permission. */
public final class ReminderReceiver extends BroadcastReceiver {
    static final String CHANNEL = "college_deadlines_v1";
    static final String PERMISSION = "android.permission.POST_NOTIFICATIONS";
    static final String ACTION = "com.toha.college.TASK_REMINDER";
    static final String DEFAULT_TIME = "09:00";
    private static final int NOTICE = 517;

    static long dueMillis(String day, String time) {
        if (day == null || time == null || !day.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") ||
                !time.matches("[0-9]{2}:[0-9]{2}")) return -1;
        String s = day + " " + time;
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);
        f.setLenient(false); f.setTimeZone(TimeZone.getDefault());
        try { Date d = f.parse(s); return d == null ? -1 : d.getTime(); }
        catch (ParseException e) { return -1; }
    }

    private static PendingIntent alarm(Context c, String id, int flags) {
        Intent i = new Intent(c, ReminderReceiver.class).setAction(ACTION)
            .setData(new Uri.Builder().scheme("college").authority("homework").appendPath(id).build())
            .putExtra("id", id);
        return PendingIntent.getBroadcast(c, 0, i, flags | PendingIntent.FLAG_IMMUTABLE);
    }
    static void ensureChannel(Context c) {
        NotificationManager nm = (NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        if(nm == null || Build.VERSION.SDK_INT < 26) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Учебные дедлайны", NotificationManager.IMPORTANCE_DEFAULT);
        ch.setDescription("Напоминания о заданиях, для которых ты выбрал время");
        ch.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        nm.createNotificationChannel(ch);
    }
    static boolean permitted(Context c) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED) return false;
        NotificationManager nm = (NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        if(nm == null || (Build.VERSION.SDK_INT >= 24 && !nm.areNotificationsEnabled())) return false;
        if(Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = nm.getNotificationChannel(CHANNEL);
            if(ch!=null && ch.getImportance()==NotificationManager.IMPORTANCE_NONE) return false;
        }
        return true;
    }
    static void cancel(Context c, String id) {
        PendingIntent p = alarm(c,id,PendingIntent.FLAG_NO_CREATE);
        AlarmManager am = (AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        if(p!=null) { if(am!=null) am.cancel(p); p.cancel(); }
        NotificationManager nm = (NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        if(nm!=null) nm.cancel("task:"+id, NOTICE);
    }
    static boolean sync(Context c, JSONObject t) {
        String id = t.optString("id","");
        if(id.isEmpty()) return false;
        cancel(c,id);
        if(t.optBoolean("done") || !t.optBoolean("remind")) return true;
        long at = dueMillis(t.optString("due"),t.optString("remindTime",DEFAULT_TIME));
        if (at<=System.currentTimeMillis() || !permitted(c)) return false;
        AlarmManager am = (AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        if(am==null) return false;
        try {
            // Inexact by design. Android may defer delivery (including in Doze).
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(c,id,PendingIntent.FLAG_UPDATE_CURRENT));
            return true;
        } catch(SecurityException ex) { return false; }
    }
    @Override public void onReceive(Context c, Intent i) {
        if(i==null) return;
        String act=i.getAction();
        JSONArray tasks=Store.items(c,"tasks");
        if(Intent.ACTION_BOOT_COMPLETED.equals(act)|| Intent.ACTION_MY_PACKAGE_REPLACED.equals(act)||
           Intent.ACTION_TIMEZONE_CHANGED.equals(act)||Intent.ACTION_TIME_CHANGED.equals(act)) {
            for(int j=0;j<tasks.length();j++) {
                JSONObject t=tasks.optJSONObject(j);
                if(t!=null && t.optBoolean("remind") && !t.optBoolean("done")) sync(c,t);
            }
            return;
        }
        if(!ACTION.equals(act) || !permitted(c)) return;
        String id=i.getStringExtra("id");
        if(id==null) return;
        for(int j=0;j<tasks.length();j++) {
            JSONObject t=tasks.optJSONObject(j);
            if(t==null || !id.equals(t.optString("id"))) continue;
            if(t.optBoolean("done") || !t.optBoolean("remind")) return;
            long target=dueMillis(t.optString("due"),t.optString("remindTime",DEFAULT_TIME));
            if(target<=0) return;
            if(target>System.currentTimeMillis()+1000) {sync(c,t);return;}
            ensureChannel(c);
            NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
            if(nm==null) return;
            Intent open=new Intent(c,MainActivity.class).setAction(Intent.ACTION_VIEW)
                .setData(new Uri.Builder().scheme("college").authority("open-task").appendPath(id).build())
                .putExtra("tab","tasks").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent content=PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder nb=Build.VERSION.SDK_INT>=26 ? new Notification.Builder(c,CHANNEL) : new Notification.Builder(c);
            String title=t.optString("title","Учебное задание"),subject=t.optString("subject","");
            String info=subject.isEmpty()?"Сегодня срок сдачи":subject+" · Срок сдачи сегодня";
            // Avoid saying "today" for delayed background delivery on a later day.
            String now=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date());
            if(!now.equals(t.optString("due"))) info=(subject.isEmpty()?"":subject+" · ")+"Срок: "+t.optString("due");
            Notification n=nb.setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(title)
                .setContentText(info).setStyle(new Notification.BigTextStyle().bigText(info)).setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE).setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(content).build();
            try { nm.notify("task:"+id,NOTICE,n); } catch(SecurityException ignored) {}
            return;
        }
    }
}
