package com.toha.college;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.util.SizeF;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** A real, per-instance composable launcher widget. Its projections read private, local data only. */
public final class CustomWidgetProvider extends AppWidgetProvider {
    private static final String TICK="com.toha.college.CUSTOM_WIDGET_TICK", PIN="com.toha.college.CUSTOM_WIDGET_PIN_RESULT";
    private static final String PIN_PREFS="college.widget.pin.v1";
    private static final int[] PAPERS={R.drawable.widget_surface,R.drawable.widget_surface_forest,
            R.drawable.widget_surface_indigo,R.drawable.widget_surface_cherry};
    private static final Locale RU=new Locale("ru");
    private static final DateTimeFormatter CAL_DATE=DateTimeFormatter.ofPattern("d MMMM",RU);
    private static final DateTimeFormatter WEEKDAY=DateTimeFormatter.ofPattern("EEEE",RU);
    private static AlarmManager.OnAlarmListener boundary;
    private static ComponentName component(Context c){return new ComponentName(c,CustomWidgetProvider.class);}
    private static boolean ours(Context c,int id){
        if(id<=0)return false;AppWidgetManager m=AppWidgetManager.getInstance(c);
        AppWidgetProviderInfo info=m==null?null:m.getAppWidgetInfo(id);return info!=null&&component(c).equals(info.provider);
    }
    /** The result is a launcher request, not proof that the user has accepted it. */
    public static boolean pin(Context c,String designId){
        AppWidgetManager m=AppWidgetManager.getInstance(c);
        if(m==null||!m.isRequestPinAppWidgetSupported()||WidgetDesign.get(c,designId)==null)return false;
        SharedPreferences p=c.getSharedPreferences(PIN_PREFS,Context.MODE_PRIVATE);
        long now=System.currentTimeMillis();String token=UUID.randomUUID().toString();
        SharedPreferences.Editor e=p.edit();
        for(Map.Entry<String,?> entry:p.getAll().entrySet())if(entry.getKey().startsWith("at:")){
            Object stamp=entry.getValue();
            if(!(stamp instanceof Long)||Math.abs(now-(Long)stamp)>86_400_000L){
                String stale=entry.getKey().substring(3);e.remove("at:"+stale).remove("design:"+stale);
            }
        }
        e.putLong("at:"+token,now).putString("design:"+token,designId).apply();
        Intent finish=new Intent(c,CustomWidgetProvider.class).setAction(PIN)
                .setData(new Uri.Builder().scheme("college-studio").authority("pin").appendPath(token).build());
        // The launcher adds EXTRA_APPWIDGET_ID. Restrict its fill-in to a one-shot explicit component
        // with fixed action+data; the ID is verified as our widget and the design is read from private prefs.
        int flags=PendingIntent.FLAG_ONE_SHOT|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0);
        PendingIntent callback=PendingIntent.getBroadcast(c,0,finish,flags);
        boolean accepted=false;
        try{accepted=m.requestPinAppWidget(component(c),null,callback);return accepted;}
        catch(IllegalStateException|SecurityException ex){return false;}
        finally{if(!accepted){callback.cancel();p.edit().remove("at:"+token).remove("design:"+token).apply();}}
    }
    private static void finishPin(Context c,Intent intent){
        Uri u=intent.getData();if(u==null||!"college-studio".equals(u.getScheme())||!"pin".equals(u.getAuthority()))return;
        String token=u.getLastPathSegment();if(token==null||token.length()!=36)return;
        SharedPreferences p=c.getSharedPreferences(PIN_PREFS,Context.MODE_PRIVATE);
        String id=p.getString("design:"+token,null);long issued=p.getLong("at:"+token,0);
        p.edit().remove("at:"+token).remove("design:"+token).apply();
        int slot=intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
        if(id==null||Math.abs(System.currentTimeMillis()-issued)>86_400_000L||!ours(c,slot)||WidgetDesign.get(c,id)==null)return;
        WidgetDesign.bind(c,slot,id);refreshAll(c);
    }
    @Override public void onReceive(Context c,Intent i){
        String a=i.getAction();
        if(PIN.equals(a)){finishPin(c,i);return;}
        if(TICK.equals(a)||Intent.ACTION_TIME_CHANGED.equals(a)||Intent.ACTION_DATE_CHANGED.equals(a)||Intent.ACTION_TIMEZONE_CHANGED.equals(a)){
            refreshAll(c);return;
        }
        super.onReceive(c,i);
    }
    @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){refreshAll(c);}
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle o){refreshAll(c);}
    @Override public void onDisabled(Context c){schedule(c,0);}
    @Override public void onDeleted(Context c,int[] ids){for(int id:ids)WidgetDesign.unbind(c,id);refreshAll(c);}
    @Override public void onRestored(Context c,int[] oldIds,int[] newIds){
        for(int i=0;i<Math.min(oldIds.length,newIds.length);i++){
            String design=WidgetDesign.binding(c,oldIds[i]);
            if(!design.isEmpty()&&oldIds[i]!=newIds[i]){WidgetDesign.bind(c,newIds[i],design);WidgetDesign.unbind(c,oldIds[i]);}
        }
        refreshAll(c);
    }
    private static final class Value {
        final String label,main,detail,tab; long target; int meter=-1;
        Value(String label,String main,String detail,String tab){
            this.label=clip(label,55);this.main=clip(main,160);this.detail=clip(detail,250);this.tab=tab;
        }
    }
    private static String clip(String text,int max){
        if(text==null)return "";text=text.trim();
        return text.codePointCount(0,text.length())<=max?text:text.substring(0,text.offsetByCodePoints(0,max-1))+"…";
    }
    private static String forms(int n,String one,String few,String many){
        int u=n%10,h=n%100;return n+" "+(h>=11&&h<=14?many:u==1?one:u>=2&&u<=4?few:many);
    }
    private static String titlecase(String s){return s.isEmpty()?"":s.substring(0,1).toUpperCase(RU)+s.substring(1);}
    private static final class Snapshot {
        final Context c;final ZonedDateTime now;final LocalDate date;final LocalTime clock;
        final ArrayList<WidgetAgenda.Lesson> today=new ArrayList<>();
        WidgetAgenda.Card agenda,task;int nTasks;long nextBoundary,nextMinute;boolean dateSensitive;
        final HashMap<String,String[]> freeValues=new HashMap<>();
        Snapshot(Context c,ZonedDateTime z){this.c=c;now=z;date=z.toLocalDate();clock=z.toLocalTime();}
        void agenda(){
            if(agenda!=null)return;
            ArrayList<WidgetAgenda.Lesson> all=new ArrayList<>();
            JSONArray a=Store.items(c,"lessons");
            for(int i=0;i<a.length();i++){
                JSONObject o=a.optJSONObject(i);if(o==null)continue;
                WidgetAgenda.Lesson l=new WidgetAgenda.Lesson(o.optInt("day"),o.optString("week","all"),o.optString("subject").trim(),
                        o.optString("room").trim(),WidgetAgenda.time(o.optString("start")),WidgetAgenda.time(o.optString("end")));
                if(l.subject.isEmpty()||l.start==null||l.end==null||!l.start.isBefore(l.end))continue;
                all.add(l);if(WidgetAgenda.match(l,date))today.add(l);
            }
            today.sort(Comparator.comparing((WidgetAgenda.Lesson l)->l.start).thenComparing(l->l.subject));
            agenda=WidgetAgenda.lessons(all,date,clock);
            if(agenda.until>=0)nextBoundary=ZonedDateTime.ofLocal(date.atTime(agenda.until/60,agenda.until%60),now.getZone(),now.getOffset()).toInstant().toEpochMilli();
        }
        void tasks(){
            if(task!=null)return;ArrayList<WidgetAgenda.Task> items=new ArrayList<>();JSONArray ar=Store.items(c,"tasks");
            for(int i=0;i<ar.length();i++){
                JSONObject j=ar.optJSONObject(i);if(j==null||j.optBoolean("done"))continue;String title=j.optString("title").trim();if(title.isEmpty())continue;
                items.add(new WidgetAgenda.Task(title,j.optString("subject").trim(),WidgetAgenda.date(j.optString("due"))));
            }
            nTasks=items.size();task=WidgetAgenda.tasks(items,date);
        }
        Value value(WidgetDesign.Block b){
            String label=WidgetDesign.label(b.type);
            switch(b.type){
                case "text":return new Value(label,b.text==null||b.text.trim().isEmpty()?"Добавить текст":b.text,"","editor");
                case "date":{
                    dateSensitive=true;int week=date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
                    return new Value(label,CAL_DATE.format(date),titlecase(WEEKDAY.format(date))+" · "+(week%2==0?"чётная":"нечётная")+" неделя","schedule");
                }
                case "next":{
                    dateSensitive=true;agenda();return new Value(agenda.first==null?label:agenda.live?"Сейчас пара":agenda.tag+" · пара",agenda.title,agenda.meta,"schedule");
                }
                case "today":{
                    dateSensitive=true;agenda();if(today.isEmpty())return new Value("Расписание сегодня","Нет пар","Открыть расписание","schedule");
                    StringBuilder ss=new StringBuilder();for(WidgetAgenda.Lesson l:today){if(ss.length()>0)ss.append("  ·  ");ss.append(WidgetAgenda.TIME.format(l.start)).append(" ").append(l.subject);if(ss.length()>240)break;}
                    return new Value("Расписание сегодня",forms(today.size(),"пара","пары","пар"),ss.toString(),"schedule");
                }
                case "timer":{
                    dateSensitive=true;agenda();WidgetAgenda.Timer t=WidgetAgenda.countdown(agenda,now);long secs=Math.max(0,(t.targetEpochMillis-now.toInstant().toEpochMilli()+999)/1000);
                    String face=t.runs()?(secs>=3600?String.format(RU,"%d:%02d:%02d",secs/3600,(secs%3600)/60,secs%60):String.format(RU,"%02d:%02d",secs/60,secs%60)):t.face;
                    Value v=new Value(t.heading,face,t.runs()?t.subject:t.detail,"schedule");v.target=t.targetEpochMillis;return v;
                }
                case "progress":{
                    dateSensitive=true;agenda();int n=0;for(WidgetAgenda.Lesson l:today)if(!l.end.isAfter(clock))n++;
                    Value v=new Value(label,today.isEmpty()?"Нет пар":n+" из "+today.size(),today.isEmpty()?"Расписание свободно":"Завершено пар","schedule");
                    if(!today.isEmpty())v.meter=n*100/today.size();return v;
                }
                case "tasks":{
                    dateSensitive=true;tasks();return new Value(nTasks==0?label:"Задания · "+nTasks,task.title,task.meta,"tasks");
                }
                case "grades":{
                    JSONArray g=Store.items(c,"grades");int n=0,sum=0;
                    for(int i=0;i<g.length();i++){JSONObject j=g.optJSONObject(i);if(j!=null){int v=j.optInt("grade");if(v>=1&&v<=5){n++;sum+=v;}}}
                    if(n>0)return new Value(label,String.format(RU,"%.2f",(double)sum/n),
                            "Журнал · "+forms(n,"оценка","оценки","оценок"),"grades");
                    // Report grades are aggregates, never mix them with the student's individual marks.
                    for(GradeReports.Report r:GradeReports.list(c))if("month".equals(r.kind)){
                        java.time.YearMonth month=java.time.YearMonth.parse(r.month);
                        String monthName=month.getMonth().getDisplayName(java.time.format.TextStyle.FULL_STANDALONE,RU);
                        String average=GradeReports.average(r);
                        return new Value("Ведомость · "+monthName,average,
                                "Средний балл за "+monthName+" "+month.getYear(),"grades");
                    }
                    return new Value(label,"Пока нет оценок","Открыть оценки","grades");
                }
                case "exam":{
                    dateSensitive=true;
                    JSONArray events=Store.items(c,"exam_events");JSONObject selected=null,late=null;LocalDate nearest=null,lastLate=null;
                    for(int i=0;i<events.length();i++){
                        JSONObject event=events.optJSONObject(i);if(event==null||event.optBoolean("done",false))continue;
                        LocalDate d=WidgetAgenda.date(event.optString("date"));String title=event.optString("title").trim();if(d==null||title.isEmpty())continue;
                        if(d.isBefore(date)){if(lastLate==null||d.isAfter(lastLate)){late=event;lastLate=d;}}
                        else if(nearest==null||d.isBefore(nearest)){nearest=d;selected=event;}
                    }
                    if(selected==null){selected=late;nearest=lastLate;}
                    if(selected==null)return new Value(label,"Нет экзаменов","Добавь дату в планировщик","exam");
                    long distance=java.time.temporal.ChronoUnit.DAYS.between(date,nearest);
                    String when=distance==0?"Экзамен сегодня":distance==1?"Экзамен завтра":distance<0?"Дата прошла":
                            "Через "+forms((int)Math.min(distance,Integer.MAX_VALUE),"день","дня","дней");
                    String subject=selected.optString("subject").trim();
                    return new Value(when,selected.optString("title"),CAL_DATE.format(nearest)+(subject.isEmpty()?"":" · "+subject),"exam");
                }
                case "focus":{
                    dateSensitive=true;String todayKey=date.toString();JSONArray sessions=Store.items(c,"focus_sessions");int n=0;long mins=0;
                    for(int i=0;i<sessions.length();i++){JSONObject evt=sessions.optJSONObject(i);if(evt==null||!todayKey.equals(evt.optString("date")))continue;
                        int min=evt.optInt("minutes",0);if(min>0){mins+=min;n++;}}
                    return new Value(label,mins+" мин",n==0?"Начать первую сессию":forms(n,"сессия","сессии","сессий"),"focus");
                }
                case "note":{
                    JSONArray notes=Store.items(c,"notes");JSONObject last=null;for(int i=0;i<notes.length();i++){
                        JSONObject j=notes.optJSONObject(i);if(j!=null&&(!j.optString("title").trim().isEmpty()||!j.optString("text").trim().isEmpty())&&
                                (last==null||j.optString("date").compareTo(last.optString("date"))>0))last=j;
                    }
                    String title=last==null?"Пока нет записей":last.optString("title").trim();
                    return new Value(label,title.isEmpty()?"Без названия":title,last==null?"Открыть конспекты":clip(last.optString("text"),160),"notes");
                }
                default:return new Value(label,"Изменить блок","","editor");
            }
        }
    }
    private static String[] freeValue(Snapshot s,WidgetDesign.Block b){
        if("text".equals(b.type))return new String[]{WidgetDesign.label("text"),b.text==null||b.text.isEmpty()?"Добавить текст":b.text,"","-1"};
        String[] cached=s.freeValues.get(b.type);if(cached!=null)return cached;
        Value v=s.value(b);String main=v.main,detail=v.detail,label=v.label;
        if(v.target>0){
            long now=s.now.toInstant().toEpochMilli();
            long min=Math.max(0,(v.target-now+59_999)/60_000);
            String at=WidgetAgenda.TIME.format(s.clock),until=WidgetAgenda.TIME.format(java.time.Instant.ofEpochMilli(v.target).atZone(s.now.getZone()).toLocalTime());
            main="≈ "+min+" мин";
            // The minute reading is stamped, since a sleeping device / batched launcher can delay refresh.
            detail="На "+at+" · до "+until+" · "+v.detail;
            label=label+" · "+at;
            s.nextMinute=Math.min(v.target,now-now%60_000+60_000);
        }
        String[] out={label,main,detail,String.valueOf(v.meter)};s.freeValues.put(b.type,out);return out;
    }
    private static Snapshot lastCanvas;private static long lastCanvasStamp;
    static synchronized String[] canvasPreview(Context c,WidgetDesign.Block b){
        Context app=c.getApplicationContext();long now=SystemClock.elapsedRealtime();
        if(lastCanvas==null||lastCanvas.c!=app||now-lastCanvasStamp>=900){
            lastCanvas=new Snapshot(app,ZonedDateTime.now());lastCanvasStamp=now;
        }
        return freeValue(lastCanvas,b);
    }
    /** Exact same data projections shown in Widget Studio previews and on the launcher. */
    public static String[] preview(Context c,WidgetDesign.Block b){
        Value v=new Snapshot(c,ZonedDateTime.now()).value(b);return new String[]{v.label,v.main,v.detail};
    }
    private static PendingIntent edit(Context c,int id){
        Intent i=new Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                .setClassName(c,"com.toha.college.WidgetStudioActivity")
                .setData(new Uri.Builder().scheme("college-studio").authority("widget").appendPath(String.valueOf(id)).build())
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c,id,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private static PendingIntent open(Context c,int id,String tab){
        if("editor".equals(tab))return edit(c,id);
        Intent i=new Intent(c,MainActivity.class).setAction("com.toha.college.WIDGET_OPEN_"+tab)
                .putExtra("tab",tab).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if("exam".equals(tab)||"focus".equals(tab)){
            String className="com.toha.college."+("exam".equals(tab)?"ExamPlannerActivity":"FocusActivity");
            Intent direct=new Intent(c,MainActivity.class).setClassName(c,className)
              .setAction("com.toha.college.WIDGET_OPEN_"+tab).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
            if(c.getPackageManager().resolveActivity(direct,0)!=null)i=direct;
        }
        return PendingIntent.getActivity(c,8192,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private static RemoteViews cell(Context c,int id,Value v,int[] p,boolean detail,boolean tiny){
        RemoteViews cell=new RemoteViews(c.getPackageName(),R.layout.custom_widget_cell);
        cell.setInt(R.id.custom_widget_rule,"setBackgroundColor",p[6]);
        cell.setTextViewText(R.id.custom_widget_label,v.label.toUpperCase(RU));cell.setTextColor(R.id.custom_widget_label,p[3]);
        cell.setTextViewText(R.id.custom_widget_value,v.main);cell.setTextColor(R.id.custom_widget_value,p[4]);
        cell.setTextColor(R.id.custom_widget_clock,p[4]);
        cell.setTextViewText(R.id.custom_widget_detail,v.detail);cell.setTextColor(R.id.custom_widget_detail,p[5]);
        cell.setViewVisibility(R.id.custom_widget_label,tiny?View.GONE:View.VISIBLE);
        cell.setViewVisibility(R.id.custom_widget_detail,detail&&!v.detail.isEmpty()?View.VISIBLE:View.GONE);
        long remain=v.target-System.currentTimeMillis();boolean run=v.target>0&&remain>0;
        cell.setViewVisibility(R.id.custom_widget_clock,run?View.VISIBLE:View.GONE);
        cell.setViewVisibility(R.id.custom_widget_value,run?View.GONE:View.VISIBLE);
        if(run){cell.setChronometerCountDown(R.id.custom_widget_clock,true);
            cell.setChronometer(R.id.custom_widget_clock,SystemClock.elapsedRealtime()+remain,null,true);}
        if(v.meter>=0&&!tiny){cell.setViewVisibility(R.id.custom_widget_meter,View.VISIBLE);
            cell.setProgressBar(R.id.custom_widget_meter,100,v.meter,false);}
        cell.setOnClickPendingIntent(R.id.custom_widget_cell,open(c,id,v.tab));
        cell.setContentDescription(R.id.custom_widget_cell,v.label+". "+v.main+". "+v.detail);
        return cell;
    }
    private static final class Row {
        WidgetDesign.Block first,second;
        Row(WidgetDesign.Block b){first=b;}
    }
    private static int blocks(ArrayList<Row> rows,int start){int n=0;for(int i=start;i<rows.size();i++)n+=rows.get(i).second==null?1:2;return n;}
    private static void publish(Context c,AppWidgetManager m,int id,Snapshot s){
        WidgetDesign design=WidgetDesign.forWidget(c,id);
        if(design.freeform){publishFree(c,m,id,design,s);return;}
        int theme=design.theme>=0&&design.theme<=3?design.theme:ThemePrefs.getTheme(c);
        int[] p=ThemePrefs.colors(theme);RemoteViews host=new RemoteViews(c.getPackageName(),R.layout.custom_widget_host);
        host.setInt(R.id.custom_widget_root,"setBackgroundResource",PAPERS[theme]);
        host.setTextViewText(R.id.custom_widget_name,design.name);host.setTextColor(R.id.custom_widget_name,p[4]);
        host.setTextColor(R.id.custom_widget_hint,p[5]);host.setTextColor(R.id.custom_widget_edit,p[3]);
        host.setOnClickPendingIntent(R.id.custom_widget_header,edit(c,id));
        host.setContentDescription(R.id.custom_widget_header,design.name+". Изменить макет виджета");
        host.removeAllViews(R.id.custom_widget_body);
        Bundle o=m.getAppWidgetOptions(id);
        int w=o==null?0:o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,0);
        int h=o==null?0:o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,0);
        if(w<=0)w=228;if(h<=0)h=178;
        float font=Math.max(1,c.getResources().getConfiguration().fontScale);
        boolean single=w<192*font;ArrayList<Row> rows=new ArrayList<>();
        for(WidgetDesign.Block b:design.blocks){
            if(!single&&!b.wide&&!rows.isEmpty()){
                Row last=rows.get(rows.size()-1);
                if(!last.first.wide&&last.second==null){last.second=b;continue;}
            }
            rows.add(new Row(b));
        }
        if(rows.isEmpty()){
            host.setViewVisibility(R.id.custom_widget_hint,View.VISIBLE);
            host.setTextViewText(R.id.custom_widget_hint,"Нажми на название и добавь блок");
        }else{
            int available=Math.max(16,h-39);
            int base=(int)Math.ceil(10+30*font),full=(int)Math.ceil(12+43*font);
            boolean tiny=available<base;
            int n=Math.min(rows.size(),Math.max(1,available/base));
            int withDetail=Math.max(0,Math.min(n,(available-n*base)/(full-base)));
            // A narrow cell spans half a row unless the widget itself is too small for 2 columns.
            for(int j=0;j<n;j++){
                Row r=rows.get(j);RemoteViews row=new RemoteViews(c.getPackageName(),R.layout.custom_widget_row);
                row.setViewVisibility(R.id.custom_widget_right,(single||r.first.wide)?View.GONE:View.VISIBLE);
                row.removeAllViews(R.id.custom_widget_left);row.removeAllViews(R.id.custom_widget_right);
                row.addView(R.id.custom_widget_left,cell(c,id,s.value(r.first),p,j<withDetail,tiny));
                if(r.second!=null)row.addView(R.id.custom_widget_right,cell(c,id,s.value(r.second),p,j<withDetail,tiny));
                host.addView(R.id.custom_widget_body,row);
            }
            if(n<rows.size()){
                int remaining=blocks(rows,n);
                String hint="Ещё "+remaining+" · растяни виджет";
                host.setTextViewText(R.id.custom_widget_edit,"+"+remaining+" ↕");
                host.setTextViewTextSize(R.id.custom_widget_edit,TypedValue.COMPLEX_UNIT_SP,12);
                host.setContentDescription(R.id.custom_widget_header,design.name+". "+hint+". Изменить макет");
                if(available>=n*base+Math.ceil(13*font)){
                    host.setViewVisibility(R.id.custom_widget_hint,View.VISIBLE);host.setTextViewText(R.id.custom_widget_hint,hint);
                }
            }
        }
        m.updateAppWidget(id,host);
    }
    private static String tabFor(WidgetDesign.Block b){
        switch(b.type){
            case "text":return "editor";case "tasks":return "tasks";case "grades":return "grades";case "note":return "notes";case "exam":return "exam";case "focus":return "focus";
            default:return "schedule";
        }
    }
    private static RemoteViews freeHost(Context c,int id,WidgetDesign d,Bitmap bitmap,String desc){
        RemoteViews host=new RemoteViews(c.getPackageName(),R.layout.custom_widget_free);
        host.setImageViewBitmap(R.id.custom_widget_free_picture,bitmap);
        host.setOnClickPendingIntent(R.id.custom_widget_free_root,edit(c,id));
        host.setContentDescription(R.id.custom_widget_free_root,d.name+". "+desc+"Открыть редактор холста.");
        return host;
    }
    /** Position only inside the painted, rotated rect: its invisible corners must not steal taps. */
    @android.annotation.TargetApi(31)
    private static void addTargets(Context c,int id,RemoteViews host,WidgetDesign d,float hostW,float hostH,Snapshot s){
        float cw=Math.max(1,d.canvasW),ch=Math.max(1,d.canvasH);
        host.removeAllViews(R.id.custom_widget_free_targets);
        for(WidgetDesign.Block b:d.blocks){
            if(b==null||b.opacity<=0||b.w<=0||b.h<=0)continue;
            float[] rect=FreeWidgetRenderer.Geometry.hit(hostW,hostH,cw,ch,b.x,b.y,b.w,b.h,b.rotation);
            if(rect==null)continue;float left=rect[0],top=rect[1],right=rect[2],bottom=rect[3];
            RemoteViews button=new RemoteViews(c.getPackageName(),R.layout.custom_widget_free_target);
            int k=R.id.custom_widget_free_target,u=TypedValue.COMPLEX_UNIT_DIP;
            button.setViewLayoutWidth(k,right-left,u);button.setViewLayoutHeight(k,bottom-top,u);
            button.setViewLayoutMargin(k,RemoteViews.MARGIN_LEFT,left,u);button.setViewLayoutMargin(k,RemoteViews.MARGIN_TOP,top,u);
            String[] v=freeValue(s,b);button.setContentDescription(k,v[0]+". "+v[1]+". "+v[2]);
            button.setOnClickPendingIntent(k,open(c,id,tabFor(b)));
            host.addView(R.id.custom_widget_free_targets,button);
        }
    }
    private static void publishFree(Context c,AppWidgetManager m,int id,WidgetDesign d,Snapshot s){
        Bitmap bitmap=FreeWidgetRenderer.bitmap(c,d,b->freeValue(s,b));
        if(Build.VERSION.SDK_INT>=31){
            // Exact host size variants keep hit targets on the artwork through rotation/resize.
            // Every variant uses the same Bitmap object; RemoteViews' shared bitmap cache deduplicates it.
            Bundle o=m.getAppWidgetOptions(id);
            ArrayList<SizeF> sizes=o==null?null:o.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES);
            if(sizes!=null&&sizes.size()<=6){
                LinkedHashMap<SizeF,RemoteViews> layouts=new LinkedHashMap<>();
                for(SizeF size:sizes){
                    if(size==null||size.getWidth()<1||size.getHeight()<1||size.getWidth()>3000||size.getHeight()>3000||layouts.containsKey(size))continue;
                    RemoteViews host=freeHost(c,id,d,bitmap,"");addTargets(c,id,host,d,size.getWidth(),size.getHeight(),s);layouts.put(size,host);
                }
                if(!layouts.isEmpty()){
                    m.updateAppWidget(id,layouts.size()==1?layouts.values().iterator().next():new RemoteViews(layouts));return;
                }
            }
        }
        // Older/non-reporting launchers: paint without stretching or misleading approximate hit zones.
        StringBuilder all=new StringBuilder();for(WidgetDesign.Block b:d.blocks)if(b!=null&&b.opacity>0){
            String[] v=freeValue(s,b);all.append(v[0]).append(": ").append(clip(v[1],64)).append(". ");
        }
        m.updateAppWidget(id,freeHost(c,id,d,bitmap,all.toString()));
    }
    public static void refreshAll(Context raw){
        synchronized(CustomWidgetProvider.class){lastCanvas=null;}
        Context c=raw.getApplicationContext();AppWidgetManager m=AppWidgetManager.getInstance(c);if(m==null)return;
        int[] ids=m.getAppWidgetIds(component(c));
        if(ids.length==0){schedule(c,0);return;}
        Snapshot s=new Snapshot(c,ZonedDateTime.now());for(int id:ids)publish(c,m,id,s);
        long t=s.dateSensitive?s.date.plusDays(1).atStartOfDay(s.now.getZone()).toInstant().toEpochMilli():0;
        if(s.nextBoundary>System.currentTimeMillis()&&t>0)t=Math.min(t,s.nextBoundary);
        if(s.nextMinute>0&&t>0)t=Math.min(t,Math.max(System.currentTimeMillis()+100,s.nextMinute));
        schedule(c,t);
    }
    /** Non-wakeup only: a lesson/day transition, or the next minute of an active freeform timer. */
    private static synchronized void schedule(Context c,long when){
        AlarmManager a=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);if(a==null)return;
        if(boundary!=null){try{a.cancel(boundary);}catch(RuntimeException ignored){}boundary=null;}
        Intent i=new Intent(c,CustomWidgetProvider.class).setAction(TICK);
        PendingIntent p=PendingIntent.getBroadcast(c,7193,i,PendingIntent.FLAG_IMMUTABLE|
                (when<=0?PendingIntent.FLAG_NO_CREATE:PendingIntent.FLAG_UPDATE_CURRENT));
        if(p==null)return;if(when<=0){a.cancel(p);p.cancel();return;}
        // Listener is exact while process lives; explicit inexact non-wakeup backup survives its loss.
        boundary=()->refreshAll(c);
        try{a.setExact(AlarmManager.RTC,when,"CollegeStudioBoundary",boundary,new Handler(Looper.getMainLooper()));}
        catch(SecurityException ignored){boundary=null;}
        a.setWindow(AlarmManager.RTC,when,10L*60_000L,p);
    }
}
