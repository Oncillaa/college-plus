package com.toha.college;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.UUID;

/** Monthly snapshots. Original documents and OCR text are never written to this collection. */
public final class GradeReports {
    private GradeReports() {}
    public static final String KEY = "grade_reports";
    public static final int MAX_ROWS=128, MAX_SUBJECT=120, MAX_TITLE=140;
    private static final Locale RU = new Locale("ru","RU");

    public static final class Row {
        public String subject, grade;
        public Row(String subject,String grade){this.subject=subject;this.grade=grade;}
    }
    public static final class Report {
        public String id=UUID.randomUUID().toString();
        public String month=new SimpleDateFormat("yyyy-MM",Locale.US).format(new Date());
        public String title="", kind="month";
        public ArrayList<Row> rows=new ArrayList<>();
    }

    private static String clean(String s){
        return s==null?"":s.replace('\u00a0',' ').replace('\u202f',' ').trim().replaceAll(" {2,}"," ");
    }
    static String key(String s){return clean(s).toLowerCase(RU).replace('ё','е');}
    public static boolean validMonth(String m){
        return m!=null&&m.matches("[0-9]{4}-(0[1-9]|1[0-2])")&&!m.startsWith("0000");
    }
    /** Canonical values match exactly the display and backup representations. */
    public static String normalizeGrade(String s){
        String v=key(s);
        if(v.matches("[1-5]"))return v;
        if(v.equals("зачет")||v.equals("зачтено"))return "зачёт";
        if(v.equals("незачет")||v.equals("не зачет")||v.equals("не зачтено")||v.equals("незачтено"))return "незачёт";
        return "";
    }
    private static boolean cleanText(String s,int max,boolean allowEmpty){
        if(s==null||s.length()>max||(!allowEmpty&&clean(s).isEmpty()))return false;
        for(int i=0;i<s.length();i++){char ch=s.charAt(i);if(Character.isISOControl(ch)||Character.getType(ch)==Character.FORMAT)return false;}
        return true;
    }
    public static boolean valid(Report r){
        if(r==null||r.id==null||!r.id.matches("[A-Za-z0-9._-]{1,128}")||!validMonth(r.month)||
           !("month".equals(r.kind)||"semester".equals(r.kind))||!cleanText(r.title,MAX_TITLE,true)||r.rows==null||r.rows.isEmpty()||r.rows.size()>MAX_ROWS)return false;
        HashSet<String> names=new HashSet<>();
        for(Row p:r.rows){
            if(p==null||!cleanText(p.subject,MAX_SUBJECT,false)||!p.subject.codePoints().anyMatch(Character::isLetter)||
               normalizeGrade(p.grade).isEmpty()||!names.add(key(p.subject)))return false;
        }
        return true;
    }
    // Source grade records can be manually entered: subjects are not limited to the OCR dictionary.
    private static JSONObject encode(Report r) throws JSONException {
        JSONObject out=new JSONObject();out.put("id",r.id);out.put("month",r.month);out.put("kind",r.kind);out.put("title",clean(r.title));
        JSONArray data=new JSONArray();
        for(Row p:r.rows){JSONObject n=new JSONObject();n.put("subject",clean(p.subject));n.put("grade",normalizeGrade(p.grade));data.put(n);}
        out.put("rows",data);return out;
    }
    private static Report decode(JSONObject j){
        if(j==null||j.length()!=5||!(j.opt("kind") instanceof String)||!(j.opt("id") instanceof String)||!(j.opt("month") instanceof String)||
           !(j.opt("title") instanceof String)||!(j.opt("rows") instanceof JSONArray))return null;
        JSONArray data=j.optJSONArray("rows");if(data.length()<1||data.length()>MAX_ROWS)return null;
        Report r=new Report();r.id=j.optString("id");r.kind=j.optString("kind");r.month=j.optString("month");r.title=j.optString("title");
        for(int i=0;i<data.length();i++){
            JSONObject p=data.optJSONObject(i);
            if(p==null||p.length()!=2||!(p.opt("subject") instanceof String)||!(p.opt("grade") instanceof String))return null;
            String g=p.optString("grade");if(!g.equals(normalizeGrade(g)))return null;
            r.rows.add(new Row(p.optString("subject"),g));
        }
        return valid(r)?r:null;
    }
    public static boolean validJson(JSONObject j){return decode(j)!=null;}
    /** Averages only numeric subject results, unweighted. Pass/fail remains visible in the report. */
    public static String average(Report r){
        int n=0,sum=0;
        if(r!=null&&r.rows!=null)for(Row row:r.rows)if(row!=null){
            String g=normalizeGrade(row.grade);
            if(g.length()==1){n++;sum+=g.charAt(0)-'0';}
        }
        if(n==0)return "—";
        return new DecimalFormat("0.00",DecimalFormatSymbols.getInstance(RU)).format((double)sum/n);
    }
    public static ArrayList<Report> list(Context c){
        ArrayList<Report> out=new ArrayList<>();JSONArray a=Store.items(c,KEY);
        for(int i=0;i<a.length();i++){Report r=decode(a.optJSONObject(i));if(r!=null)out.add(r);}
        Collections.sort(out,(l,r)->r.month.compareTo(l.month));return out;
    }
    public static Report get(Context c,String id){
        if(id==null)return null;JSONArray a=Store.items(c,KEY);
        for(int i=0;i<a.length();i++){JSONObject j=a.optJSONObject(i);if(j!=null&&id.equals(j.optString("id")))return decode(j);}
        return null;
    }
    public static synchronized void save(Context c,Report r){
        if(!valid(r))throw new IllegalArgumentException("Проверь месяц, названия предметов и оценки: у каждого предмета должен быть один итог.");
        try{
            JSONObject row=encode(r);JSONArray cur=Store.items(c,KEY),out=new JSONArray();out.put(row);
            for(int i=0;i<cur.length();i++){Object old=cur.opt(i);
                if(!(old instanceof JSONObject)||!r.id.equals(((JSONObject)old).optString("id")))out.put(old);}
            Store.save(c,KEY,out);
        }catch(JSONException e){throw new IllegalStateException("Не удалось сохранить ведомость",e);}
    }
    /** Initialize an empty report archive for a fresh installation. */
    public static synchronized void seedIfAbsent(Context c) {
        if(!Store.has(c,KEY))Store.save(c,KEY,new JSONArray());
    }
    public static synchronized void remove(Context c,String id){
        if(id==null)return;JSONArray cur=Store.items(c,KEY),out=new JSONArray();boolean changed=false;
        for(int i=0;i<cur.length();i++){Object old=cur.opt(i);
            if(old instanceof JSONObject&&id.equals(((JSONObject)old).optString("id"))){changed=true;continue;}out.put(old);}
        if(changed)Store.save(c,KEY,out);
    }
}
