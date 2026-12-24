package com.toha.college;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Three real RemoteViews providers. Every instance mirrors the user's own offline data only. */
public final class CollegeWidgets {
    private CollegeWidgets(){}
    private static final String TICK="com.toha.college.WIDGET_TICK";
    private static final int[] PAPERS={R.drawable.widget_surface,R.drawable.widget_surface_forest,
            R.drawable.widget_surface_indigo,R.drawable.widget_surface_cherry};
    /** Bitmap-backed tint keeps the phone's selected ink in launchers on all supported API levels. */
    private static void icon(Context c,RemoteViews v,int view,int drawable,int color){
        Drawable d=c.getDrawable(drawable).mutate();d.setTint(color);
        int px=Math.max(24,Math.round(24*c.getResources().getDisplayMetrics().density));
        Bitmap bitmap=Bitmap.createBitmap(px,px,Bitmap.Config.ARGB_8888);
        d.setBounds(0,0,px,px);d.draw(new Canvas(bitmap));v.setImageViewBitmap(view,bitmap);
    }
    public static final class Lessons extends Base {}
    public static final class Deadlines extends Base {}
    public static final class Countdown extends Base {}
    private static AlarmManager.OnAlarmListener liveBoundary;
    public abstract static class Base extends AppWidgetProvider{
        @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){refreshAll(c);}
        @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options){refreshAll(c);}
        @Override public void onDisabled(Context c){refreshAll(c);}
        @Override public void onReceive(Context c,Intent i){
            if(TICK.equals(i.getAction())||Intent.ACTION_TIME_CHANGED.equals(i.getAction())||Intent.ACTION_DATE_CHANGED.equals(i.getAction())||Intent.ACTION_TIMEZONE_CHANGED.equals(i.getAction())){
                refreshAll(c);return;
            }
            super.onReceive(c,i);
        }
    }
    private static WidgetAgenda.Card loadLessons(Context c,LocalDate d,LocalTime t){
        JSONArray a=Store.items(c,"lessons");List<WidgetAgenda.Lesson> lessons=new ArrayList<>();
        for(int i=0;i<a.length();i++){
            JSONObject j=a.optJSONObject(i);if(j==null)continue;
            lessons.add(new WidgetAgenda.Lesson(j.optInt("day"),j.optString("week","all"),j.optString("subject","").trim(),
                j.optString("room","").trim(),WidgetAgenda.time(j.optString("start","")),WidgetAgenda.time(j.optString("end",""))));
        }
        return WidgetAgenda.lessons(lessons,d,t);
    }
    private static WidgetAgenda.Card loadTasks(Context c,LocalDate d){
        JSONArray a=Store.items(c,"tasks");List<WidgetAgenda.Task> tasks=new ArrayList<>();
        for(int i=0;i<a.length();i++){
            JSONObject j=a.optJSONObject(i);if(j==null||j.optBoolean("done",false))continue;
            String title=j.optString("title","").trim();if(title.isEmpty())continue;
            tasks.add(new WidgetAgenda.Task(title,j.optString("subject","").trim(),WidgetAgenda.date(j.optString("due",""))));
        }
        return WidgetAgenda.tasks(tasks,d);
    }
    public static void refreshAll(Context raw){
        Context c=raw.getApplicationContext();AppWidgetManager m=AppWidgetManager.getInstance(c);
        if(m==null)return;
        CustomWidgetProvider.refreshAll(c);
        int[] ls=m.getAppWidgetIds(new ComponentName(c,Lessons.class)),ts=m.getAppWidgetIds(new ComponentName(c,Deadlines.class));
        // With no installed instance, never wake the device or touch the student's collections.
        int[] cs=m.getAppWidgetIds(new ComponentName(c,Countdown.class));
        if(ls.length+ts.length+cs.length==0){schedule(c,0L,false);return;}
        ZonedDateTime z=ZonedDateTime.now();LocalDate d=z.toLocalDate();int next=-1;
        boolean live=false;
        if(ls.length+cs.length>0){
            WidgetAgenda.Card item=loadLessons(c,d,z.toLocalTime());next=item.until;
            for(int id:ls)publish(c,m,id,item,true);
            if(cs.length>0){WidgetAgenda.Timer timer=WidgetAgenda.countdown(item,z);live=timer.runs();for(int id:cs)publishTimer(c,m,id,timer);}
        }
        if(ts.length>0){
            WidgetAgenda.Card item=loadTasks(c,d);for(int id:ts)publish(c,m,id,item,false);
        }
        ZoneId zone=z.getZone();long trigger=d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        if(next>=0){
            long near=ZonedDateTime.ofLocal(d.atTime(next/60,next%60),zone,z.getOffset()).toInstant().toEpochMilli();
            if(near>z.toInstant().toEpochMilli())trigger=Math.min(trigger,near);
        }
        schedule(c,trigger,live);
    }
    private static synchronized void schedule(Context c,long when,boolean live){
        AlarmManager a=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);if(a==null)return;
        // Listener alarm is precise while this process is alive; non-wakeup RTC.
        // On Android 14+ the OS drops listener alarms when the process loses lifecycle.
        // The separate explicit inexact PendingIntent below survives process death.
        if(liveBoundary!=null){try{a.cancel(liveBoundary);}catch(RuntimeException ignored){} liveBoundary=null;}
        if(live&&when>System.currentTimeMillis()){
            liveBoundary=()->refreshAll(c);
            try{a.setExact(AlarmManager.RTC,when,"CollegeLessonBoundary",liveBoundary,new Handler(Looper.getMainLooper()));}
            catch(SecurityException ignored){liveBoundary=null;}
        }
        Intent i=new Intent(c,Lessons.class).setAction(TICK);
        int flags=PendingIntent.FLAG_IMMUTABLE|(when==0?PendingIntent.FLAG_NO_CREATE:PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent p=PendingIntent.getBroadcast(c,6107,i,flags);
        if(p==null)return;
        if(when==0){a.cancel(p);p.cancel();return;}
        // No exact alarm permission, never wakes a sleeping device; launcher/system may batch.
        a.setWindow(AlarmManager.RTC,when,10L*60_000L,p);
    }
    private static void publishTimer(Context c,AppWidgetManager m,int id,WidgetAgenda.Timer t){
        RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.widget_countdown);
        int[] p=ThemePrefs.palette(c);
        v.setInt(R.id.timer_root,"setBackgroundResource",PAPERS[ThemePrefs.getTheme(c)]);
        v.setTextColor(R.id.timer_heading,p[3]);v.setTextColor(R.id.timer_clock,p[4]);
        v.setTextColor(R.id.timer_static,p[4]);v.setTextColor(R.id.timer_subject,p[4]);v.setTextColor(R.id.timer_detail,p[5]);
        icon(c,v,R.id.timer_refresh,R.drawable.widget_refresh,p[3]);
        v.setTextViewText(R.id.timer_heading,t.heading);
        v.setTextViewText(R.id.timer_subject,t.subject);
        v.setTextViewText(R.id.timer_detail,t.detail);
        long now=System.currentTimeMillis(),remain=t.targetEpochMillis-now;
        boolean run=t.runs()&&remain>0;
        v.setViewVisibility(R.id.timer_clock,run?View.VISIBLE:View.GONE);
        v.setViewVisibility(R.id.timer_static,run?View.GONE:View.VISIBLE);
        v.setTextViewText(R.id.timer_static,t.face);
        v.setChronometerCountDown(R.id.timer_clock,true);
        v.setChronometer(R.id.timer_clock,SystemClock.elapsedRealtime()+(run?remain:0),null,run);
        // Ending time plus a dedicated refresh action stay usable if Android has batched an alarm.
        Intent open=new Intent(c,MainActivity.class).setAction(c.getPackageName()+".OPEN_TIMER")
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP)
          .putExtra("tab","schedule");
        v.setOnClickPendingIntent(R.id.timer_root,PendingIntent.getActivity(c,6110,open,
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
        v.setOnClickPendingIntent(R.id.timer_refresh,PendingIntent.getBroadcast(c,6111,new Intent(c,Countdown.class).setAction(TICK),
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
        m.updateAppWidget(id,v);
    }
    private static void publish(Context c,AppWidgetManager m,int id,WidgetAgenda.Card card,boolean lesson){
        RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.widget_card);
        int[] p=ThemePrefs.palette(c);
        int mark=lesson?p[3]:p[7];
        v.setInt(R.id.widget_root,"setBackgroundResource",PAPERS[ThemePrefs.getTheme(c)]);
        icon(c,v,R.id.widget_icon,lesson?R.drawable.widget_calendar:R.drawable.widget_checklist,mark);
        v.setInt(R.id.widget_rule,"setBackgroundColor",p[6]);
        v.setTextColor(R.id.widget_title,p[4]);v.setTextColor(R.id.widget_meta,p[5]);
        v.setTextColor(R.id.widget_more,p[5]);v.setTextColor(R.id.widget_tag,mark);
        v.setTextViewText(R.id.widget_kind,lesson?"БЛИЖАЙШАЯ ПАРА":"ЗАДАНИЯ");
        v.setTextColor(R.id.widget_kind,mark);
        v.setTextViewText(R.id.widget_tag,card.tag);v.setTextViewText(R.id.widget_title,card.title);
        v.setTextViewText(R.id.widget_meta,card.meta);v.setTextViewText(R.id.widget_more,card.more);
        Bundle o=m.getAppWidgetOptions(id);int minH=o==null?0:o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,0);
        int minW=o==null?0:o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,0);
        float fontScale=c.getResources().getConfiguration().fontScale;
        boolean extra=minH>=Math.ceil(118*Math.max(1f,fontScale))&&!card.more.isEmpty();
        v.setViewVisibility(R.id.widget_more,extra?View.VISIBLE:View.GONE);
        if(minW>0&&minW<195*fontScale) {
            v.setTextViewText(R.id.widget_kind,lesson?"ПАРА":"ЗАДАНИЯ");
            if(!lesson&&card.tag.contains(": "))v.setTextViewText(R.id.widget_tag,card.tag.substring(card.tag.indexOf(": ")+2));
        }
        String tab=lesson?"schedule":"tasks";
        Intent i=new Intent(c,MainActivity.class).setAction("com.toha.college.OPEN_"+tab)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("tab",tab);
        v.setOnClickPendingIntent(R.id.widget_root,PendingIntent.getActivity(c,lesson?6101:6102,i,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
        v.setContentDescription(R.id.widget_root,(lesson?"Ближайшая пара. ":"Задания. ")+card.tag+". "+card.title+". "+card.meta+". Открыть.");
        m.updateAppWidget(id,v);
    }
}
