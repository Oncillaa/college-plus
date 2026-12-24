package com.toha.college;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** All records stay in this app's private preferences, in independent collections. */
public final class Store {
    private Store(){}
    private static SharedPreferences prefs(Context c){return c.getApplicationContext().getSharedPreferences("college.local.v1",Context.MODE_PRIVATE);}
    /** Even an intentionally empty, restored timetable counts as user data. */
    public static boolean has(Context c,String key){return prefs(c).contains(key);}
    static boolean isFresh(Context c){ return prefs(c).getAll().isEmpty(); }
    public static JSONArray items(Context c,String key){
        String raw=prefs(c).getString(key,"[]");
        try{return new JSONArray(raw);}catch(JSONException|NullPointerException e){return new JSONArray();}
    }
    public static void save(Context c,String key,JSONArray data){
        if(data==null)throw new IllegalArgumentException("Expected an array");
        prefs(c).edit().putString(key,data.toString()).apply();
        if("lessons".equals(key)||"tasks".equals(key)) CollegeWidgets.refreshAll(c.getApplicationContext());
        else if("grades".equals(key)||"notes".equals(key)||"grade_reports".equals(key)||"exam_events".equals(key)||"focus_sessions".equals(key)) CustomWidgetProvider.refreshAll(c.getApplicationContext());
    }
    static String[] keysFor(int version){
        if(version==1)return new String[]{"lessons","tasks","grades","notes"};
        if(version==2)return new String[]{"lessons","tasks","grades","notes","study_decks","study_cards"};
        if(version==3)return new String[]{"lessons","tasks","grades","notes","study_decks","study_cards","grade_reports","widget_designs"};
        if(version==4)return new String[]{"lessons","tasks","grades","notes","study_decks","study_cards","grade_reports","widget_designs","exam_events","focus_sessions"};
        throw new IllegalArgumentException("Unsupported backup version");
    }
    /** The caller validated the entire snapshot. Version 1 intentionally leaves v2-only records alone. */
    public static boolean restore(Context c,JSONObject source){return restore(c,source,false);}
    public static boolean restore(Context c,JSONObject source,boolean onlyLessons){
        if(source==null)return false;
        int v=source.optInt("version",0);if(v!=1 && v!=2 && v!=3 && v!=4)return false;
        String[] keys=onlyLessons ? new String[]{"lessons"} : keysFor(v);
        SharedPreferences.Editor editor=prefs(c).edit();
        for(String key:keys){
            JSONArray value=source.optJSONArray(key);
            if(value==null)return false;
            editor.putString(key,value.toString());
        }
        // A single edit/commit prevents half-imported collections.
        return editor.commit();
    }
}
