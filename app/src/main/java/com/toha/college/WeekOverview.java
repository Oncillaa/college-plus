package com.toha.college;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Locale;

/** Read-only index of recurring lessons. Searches and weekly summaries never update the source records. */
final class WeekOverview {
    private WeekOverview(){}
    static Calendar iso(Calendar input){Calendar c=(Calendar)input.clone();c.setFirstDayOfWeek(Calendar.MONDAY);c.setMinimalDaysInFirstWeek(4);return c;}
    static int day(Calendar c){return (c.get(Calendar.DAY_OF_WEEK)+5)%7+1;}
    static String week(Calendar c){return c.get(Calendar.WEEK_OF_YEAR)%2==0?"even":"odd";}
    static Calendar move(Calendar date,int n){Calendar c=(Calendar)date.clone();c.add(Calendar.DATE,n);return c;}
    static boolean matches(JSONObject j,String parity){String w=j.optString("week","all");return w.equals("all")||w.equals(parity);}
    static int minute(String s){
        if(s==null||s.length()!=5||s.charAt(2)!=':')return -1;
        for(int i=0;i<5;i++)if(i!=2&&(s.charAt(i)<'0'||s.charAt(i)>'9'))return -1;
        int h=(s.charAt(0)-'0')*10+s.charAt(1)-'0',m=(s.charAt(3)-'0')*10+s.charAt(4)-'0';
        return h<24&&m<60?h*60+m:-1;
    }
    static String normalized(String s){return s.toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
    static final class Entry {
        final JSONObject lesson;final int start,end; final String terms;
        Entry(JSONObject j){lesson=j;start=minute(j.optString("start"));end=minute(j.optString("end"));
            terms=normalized(j.optString("subject")+" "+j.optString("teacher")+" "+(j.optString("room").isEmpty()?"":"аудитория кабинет "+j.optString("room"))+" "+(j.optString("room").equals("с/з")?"спортзал":""));}
    }
    static final class Moment {
        final Entry entry;final Calendar date;final boolean live;final int minutes,progress;
        Moment(Entry e,Calendar d,boolean live,int minutes,int progress){entry=e;date=d;this.live=live;this.minutes=minutes;this.progress=progress;}
    }
    static final class Plan {
        final ArrayList<ArrayList<Entry>> byDay=new ArrayList<>(7);final int size;
        Plan(JSONArray rows){
            for(int i=0;i<7;i++)byDay.add(new ArrayList<>());int n=0;
            for(int i=0;i<rows.length();i++){JSONObject j=rows.optJSONObject(i);if(j==null)continue;int k=j.optInt("day");
                if(k<1||k>7)continue;byDay.get(k-1).add(new Entry(j));n++;}
            for(ArrayList<Entry> list:byDay)Collections.sort(list,(x,y)->{
                int cmp=x.lesson.optString("start").compareTo(y.lesson.optString("start"));return cmp!=0?cmp:x.lesson.optString("subject").compareToIgnoreCase(y.lesson.optString("subject"));
            });size=n;
        }
        ArrayList<JSONObject> on(Calendar selected){
            Calendar date=iso(selected);String w=week(date);ArrayList<JSONObject> visible=new ArrayList<>();
            for(Entry e:byDay.get(day(date)-1))if(matches(e.lesson,w))visible.add(e.lesson);return visible;
        }
        ArrayList<JSONObject> search(String q,String parity){
            String norm=normalized(q==null?"":q);String[] bits=norm.isEmpty()?new String[0]:norm.split(" +");
            ArrayList<JSONObject> found=new ArrayList<>();
            for(ArrayList<Entry> list:byDay)for(Entry e:list){
                if(!"any".equals(parity)&&!matches(e.lesson,parity))continue;boolean hit=true;
                for(String b:bits)if(!e.terms.contains(b)){hit=false;break;}if(hit)found.add(e.lesson);
            }
            return found;
        }
        /** 53-week ISO years can put two odd weeks in a row. Check one additional week instead of assuming parity flips. */
        static Calendar occurrence(JSONObject lesson,Calendar selected,String filter){
            Calendar dt=iso(selected);dt.add(Calendar.DATE,lesson.optInt("day")-day(dt));
            for(int i=0;i<4;i++){String w=week(dt);if(matches(lesson,w)&&("any".equals(filter)||w.equals(filter)))return dt;dt.add(Calendar.DATE,7);}
            return null;
        }
        Moment at(Calendar current){
            Calendar base=iso(current);long now=base.getTimeInMillis();if(size==0)return null;
            for(int n=0;n<28;n++){
                Calendar d=move(base,n);String w=week(d);
                for(Entry e:byDay.get(day(d)-1)){
                    if(e.start<0||e.end<=e.start||!matches(e.lesson,w))continue;
                    Calendar start=(Calendar)d.clone();start.set(Calendar.HOUR_OF_DAY,e.start/60);start.set(Calendar.MINUTE,e.start%60);start.set(Calendar.SECOND,0);start.set(Calendar.MILLISECOND,0);
                    Calendar end=(Calendar)start.clone();end.set(Calendar.HOUR_OF_DAY,e.end/60);end.set(Calendar.MINUTE,e.end%60);
                    long x=start.getTimeInMillis(),y=end.getTimeInMillis();if(now>=y)continue;
                    boolean live=now>=x;return new Moment(e,d,live,(int)(((live?y:x)-now+59999L)/60000),live?(int)Math.max(0,Math.min(100,(now-x)*100L/Math.max(1L,y-x))):0);
                }
            }
            return null;
        }
    }
}
