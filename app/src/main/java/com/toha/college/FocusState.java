package com.toha.college;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.time.*;
import java.util.UUID;

/** One running interval at most; run ID doubles as the log ID, so a late alarm can't add it twice. */
public final class FocusState {
    private FocusState(){}
    static final int IDLE=0,RUNNING=1,PAUSED=2;
    static final String LOG="focus_sessions";
    private static SharedPreferences p(Context c){return c.getApplicationContext().getSharedPreferences("college.focus.v1",Context.MODE_PRIVATE);}
    static int limit(int n,int min,int max){return Math.max(min,Math.min(max,n));}
    static long remaining(long end,long now,long duration){return end<=now?0:Math.min(duration,end-now);}
    static String mmss(long millis){long sec=(Math.max(0,millis)+999)/1000;return String.format(java.util.Locale.ROOT,"%02d:%02d",sec/60,sec%60);}
    static boolean withinWeek(LocalDate day,LocalDate today){return !day.isAfter(today)&&!day.isBefore(today.minusDays(6));}
    static final class S {
        int work,rest,status;boolean pausePhase,notify;String id,subject,last;long end,left;
        long duration(){return (pausePhase?rest:work)*60000L;}
        long left(long now){return status==RUNNING?remaining(end,now,duration()):status==PAUSED?Math.max(0,Math.min(duration(),left)):duration();}
    }
    static S get(Context c){
        SharedPreferences p=p(c);S s=new S();s.work=limit(p.getInt("work",25),1,180);s.rest=limit(p.getInt("rest",5),1,60);
        s.status=p.getInt("status",IDLE);s.pausePhase=p.getBoolean("break",false);s.notify=p.getBoolean("notify",false);
        s.id=p.getString("id","");s.subject=p.getString("subject","");s.last=p.getString("last","");
        s.end=p.getLong("end",0);s.left=p.getLong("left",0);return s;
    }
    static synchronized void configure(Context c,int work,int rest,String subject){
        if(get(c).status!=IDLE)return;
        String t=subject==null?"":subject.trim();if(t.length()>100)t=t.substring(0,100);
        p(c).edit().putInt("work",limit(work,1,180)).putInt("rest",limit(rest,1,60)).putString("subject",t).apply();
    }
    static synchronized void alerts(Context c,boolean on){p(c).edit().putBoolean("notify",on).apply();FocusReceiver.sync(c);}
    static synchronized void phase(Context c,boolean rest){
        if(get(c).status!=IDLE)return;p(c).edit().putBoolean("break",rest).putString("last","").apply();
    }
    static synchronized void start(Context c,long now){
        S s=get(c);if(s.status==RUNNING)return;
        String id=s.status==PAUSED?s.id:UUID.randomUUID().toString();
        long left=s.left(now);if(left<=0)return;
        p(c).edit().putString("id",id).putInt("status",RUNNING).putLong("end",now+left).putLong("left",left).putString("last","").apply();
        FocusReceiver.sync(c);
    }
    static synchronized void pause(Context c,long now){
        S s=get(c);if(s.status!=RUNNING)return;
        if(s.left(now)==0){finishDue(c,null,0,now);return;}
        p(c).edit().putInt("status",PAUSED).putLong("left",s.left(now)).putLong("end",0).apply();FocusReceiver.sync(c);
    }
    static synchronized void reset(Context c){
        p(c).edit().putInt("status",IDLE).putLong("left",0).putLong("end",0).putString("id","").putString("last","").apply();
        FocusReceiver.sync(c);
    }
    /** Caller passes the alarm's identity+target or null when reconciling on screen. */
    static synchronized S finishDue(Context c,String expected,long target,long now){
        S s=get(c);
        if(s.status!=RUNNING||s.id.isEmpty()||s.end<=0||s.end>now||
           (expected!=null&&(!expected.equals(s.id)||target!=s.end)))return null;
        if(!s.pausePhase){
            JSONArray log=Store.items(c,LOG);boolean seen=false;
            for(int i=0;i<log.length();i++){JSONObject j=log.optJSONObject(i);if(j!=null&&s.id.equals(j.optString("id"))){seen=true;break;}}
            if(!seen)try{
                JSONObject j=new JSONObject();j.put("id",s.id);j.put("minutes",s.work);j.put("subject",s.subject);
                // A notification can be deferred by Android; count the day on which the timer ENDED.
                j.put("date",Instant.ofEpochMilli(s.end).atZone(ZoneId.systemDefault()).toLocalDate().toString());log.put(j);Store.save(c,LOG,log);
            }catch(JSONException impossible){return null;}
        }
        p(c).edit().putInt("status",IDLE).putBoolean("break",!s.pausePhase).putString("id","").putLong("left",0).putLong("end",0)
            .putString("last",s.pausePhase?"Перерыв окончен. Начни новый учебный отрезок, когда будешь готов.":"Учебный отрезок записан в журнал. Теперь можно отдохнуть.").apply();
        FocusReceiver.cancelAlarm(c);return s;
    }
}
