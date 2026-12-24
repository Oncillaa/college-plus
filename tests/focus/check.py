"""JVM state-transition checks. Substitute only persistence/alarm ports, not FocusState.java."""
from pathlib import Path
import tempfile,subprocess
root=Path(__file__).resolve().parents[2]
files={
'android/content/Context.java':'''package android.content; public class Context {public static int MODE_PRIVATE=0; private final SharedPreferences p=new SharedPreferences(); public Context getApplicationContext(){return this;} public SharedPreferences getSharedPreferences(String k,int m){return p;}}''',
'android/content/SharedPreferences.java':'''package android.content; import java.util.*; public class SharedPreferences{final Map<String,Object> m=new HashMap<>(); public int getInt(String k,int d){return (Integer)m.getOrDefault(k,d);} public long getLong(String k,long d){return (Long)m.getOrDefault(k,d);}public String getString(String k,String d){return (String)m.getOrDefault(k,d);}public boolean getBoolean(String k,boolean d){return (Boolean)m.getOrDefault(k,d);}public Editor edit(){return new Editor();}public class Editor{final Map<String,Object> next=new HashMap<>();public Editor putInt(String k,int v){next.put(k,v);return this;}public Editor putLong(String k,long v){next.put(k,v);return this;}public Editor putBoolean(String k,boolean v){next.put(k,v);return this;}public Editor putString(String k,String v){next.put(k,v);return this;}public void apply(){m.putAll(next);}}}''',
'org/json/JSONException.java':'''package org.json;public class JSONException extends Exception{}''',
'org/json/JSONObject.java':'''package org.json;import java.util.*;public class JSONObject{final Map<String,Object> m=new HashMap<>();public String optString(String k){return (String)m.getOrDefault(k,"");}public int optInt(String k){return (Integer)m.getOrDefault(k,0);}public JSONObject put(String k,Object v)throws JSONException{m.put(k,v);return this;}}''',
'org/json/JSONArray.java':'''package org.json;import java.util.*;public class JSONArray{final ArrayList<JSONObject> xs=new ArrayList<>();public int length(){return xs.size();}public JSONObject optJSONObject(int i){return xs.get(i);}public JSONArray put(JSONObject j){xs.add(j);return this;}}''',
'com/toha/college/Store.java':'''package com.toha.college;import android.content.*;import org.json.*;class Store{static JSONArray rows=new JSONArray();static JSONArray items(Context c,String k){return rows;}static void save(Context c,String k,JSONArray a){rows=a;}}''',
'com/toha/college/FocusReceiver.java':'''package com.toha.college;import android.content.*;class FocusReceiver{static void sync(Context c){}static void cancelAlarm(Context c){}}''',
'com/toha/college/Check.java':'''package com.toha.college;
import android.content.*;import java.time.*;import org.json.*;
class Check{
 static void t(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
    Context c=new Context();long base=LocalDate.of(2026,1,1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
    FocusState.configure(c,2,1,"Математика");FocusState.start(c,base);FocusState.S started=FocusState.get(c);
    t(started.status==1&&started.left(base)==120000&&started.id.length()==36);
    t(FocusState.finishDue(c,started.id,started.end,started.end-1)==null);
    FocusState.pause(c,base+12000);t(FocusState.get(c).left(base+100000)==108000);
    FocusState.start(c,base+25000);FocusState.S resumed=FocusState.get(c);
    t(resumed.id.equals(started.id)&&resumed.end==base+133000);
    t(FocusState.finishDue(c,started.id,started.end,base+140000)==null);
    t(FocusState.finishDue(c,"stale",resumed.end,resumed.end)==null);
    t(FocusState.finishDue(c,resumed.id,resumed.end,base+86400000)!=null);
    t(FocusState.finishDue(c,resumed.id,resumed.end,base+86400001)==null);
    t(FocusState.get(c).pausePhase&&FocusState.get(c).status==0&&Store.rows.length()==1);
    JSONObject row=Store.rows.optJSONObject(0);t(row.optString("date").equals("2026-01-01")&&row.optInt("minutes")==2&&row.optString("subject").equals("Математика"));
    FocusState.start(c,base+150000);FocusState.finishDue(c,null,0,base+220000);t(Store.rows.length()==1&&!FocusState.get(c).pausePhase);
    FocusState.start(c,base+250000);FocusState.reset(c);t(FocusState.finishDue(c,null,0,base+999999)==null&&Store.rows.length()==1);
    FocusState.configure(c,0,999,"");t(FocusState.get(c).work==1&&FocusState.get(c).rest==60);
    t(FocusState.mmss(59999).equals("01:00")&&FocusState.mmss(0).equals("00:00"));
    LocalDate now=LocalDate.now();t(FocusState.withinWeek(now.minusDays(6),now)&&!FocusState.withinWeek(now.minusDays(7),now));
    System.out.println("OK: start, pause/resume, stale alarms, reset, breaks, delayed finish date, duplicate rejection and seven-day window.");
 }}'''}
with tempfile.TemporaryDirectory() as t:
    temp=Path(t);paths=[]
    for name,value in files.items():
        p=temp/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(value);paths.append(str(p))
    paths.append(str(root/'app/src/main/java/com/toha/college/FocusState.java'))
    subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-encoding','UTF-8','-d',str(temp),*paths],check=True)
    subprocess.run(['java','-cp',str(temp),'com.toha.college.Check'],check=True)
