package com.toha.college;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Demonstration timetable with fictitious classroom labels. Upper split rows are odd ISO weeks. */
public final class ScheduleSeed {
    private ScheduleSeed() {}
    public static final String GROUP = "Демо";
    private static void add(JSONArray out, int day, String week, String start, String end, String subject, String room, String teacher) throws JSONException {
        JSONObject row = new JSONObject();
        row.put("id", "demo-" + (out.length()+1));
        row.put("day",day); row.put("week",week); row.put("start",start); row.put("end",end);
        row.put("subject",subject); row.put("room",room); row.put("teacher",teacher);
        out.put(row);
    }
    static JSONArray data() {
        JSONArray out = new JSONArray();
        try {
            add(out,1,"all","09:00","09:45","Единый классный час","Demo","" );
            add(out,1,"all","09:55","11:25","ОБЗР","Demo","" );
            add(out,1,"all","11:35","13:05","Химия","Demo","" );
            add(out,1,"all","13:45","15:15","История","Demo","" );
            add(out,2,"even","09:00","10:30","Информатика","Demo","" );
            add(out,2,"all","10:40","12:10","Математика","Demo","" );
            add(out,2,"all","12:50","14:20","Обществознание","Demo","" );
            add(out,2,"odd","14:30","16:00","Информатика","Demo","" );
            add(out,3,"odd","09:00","10:30","Математика","Demo","" );
            add(out,3,"even","09:00","10:30","Введение в специальность","Demo","" );
            add(out,3,"all","10:40","12:10","Физика","Demo","" );
            add(out,3,"all","12:50","14:20","Информатика","Demo","" );
            add(out,3,"even","14:30","16:00","Математика","Demo","" );
            add(out,4,"all","09:00","10:30","История","Demo","" );
            add(out,4,"odd","10:40","12:10","Биология","Demo","" );
            add(out,4,"even","10:40","12:10","Физкультура","Demo","" );
            add(out,4,"even","12:50","14:20","Русский язык","Demo","" );
            add(out,5,"all","09:00","10:30","Литература","Demo","" );
            add(out,5,"all","10:40","12:10","Математика","Demo","" );
            add(out,5,"all","12:50","14:20","Английский язык","Demo","" );
            add(out,6,"all","09:00","10:30","Физика","Demo","" );
            add(out,6,"all","10:40","12:10","Математика","Demo","" );
            add(out,6,"odd","12:20","13:50","Физкультура","Demo","" );
            add(out,6,"even","12:20","13:50","География","Demo","" );
        } catch (JSONException e) { throw new IllegalStateException(e); }
        return out;
    }
    /** Runs only on a fresh install; e.g. a user who removed every class keeps an empty timetable. */
    public static void ensure(Context c) {
        if (Store.isFresh(c)) Store.save(c,"lessons",data());
    }
}
