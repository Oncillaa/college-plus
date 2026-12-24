package com.toha.college;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import static com.toha.college.Ui.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

public final class BackupActivity extends Activity {
    private static final int VERSION=4;
    private final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private boolean busy; private TextView status;
    private static final int EXPORT = 41, IMPORT = 42, MAX_BYTES = 8*1024*1024;

    private LinearLayout panel;
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color, int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView label(String s,int size,int color,boolean bold){
        TextView t=Ui.txt(this,s,size,color,bold);t.setLineSpacing(dp(2),1f);return t;
    }
    private void add(View v,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);panel.addView(v,p);}
    private TextView action(String title,int bg,int color,Runnable click){
        TextView v=label(title,16,color,true);v.setPadding(dp(18),dp(17),dp(18),dp(17));NotebookHeading.control(v,bg,bg==PRIMARY,x->click.run());v.setMinimumHeight(dp(48));return v;
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b); Ui.load(this); getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(BG);scroll.setFillViewport(true);
        scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(20),dp(18),dp(20),dp(32));scroll.addView(panel);setContentView(scroll);
        NotebookHeading.back(panel,"Назад",this::finish);
        gap(panel,14);NotebookHeading.add(panel,"Резервная копия","ХРАНЕНИЕ  /  JSON","archive");
        add(label("Переходишь из «Колледжа» 1.0? Не удаляй старое приложение. Открой в нём ⋯ → «Резервная копия» → «Сохранить копию», затем здесь нажми «Восстановить из файла».",15,MUTED,false),10);
        TextView info=label("В копию «Колледжа+» входят расписание, задания, оценки, конспекты, учебные карточки, месячные ведомости, макеты виджетов, экзамены и историю фокуса. Привязка виджетов к рабочему столу не переносится. Фотографии, аудиозаписи лекций, черновики расшифровок и ИИ-помощника в копию не входят. Чтобы перенести текст лекции, сначала сохрани его в конспекты. JSON не защищён паролем: сохраняй его в надёжном месте.",15,INK,false);
        info.setPadding(dp(18),dp(18),dp(18),dp(18));info.setBackground(NotebookHeading.outline(this,SURFACE,LINE));add(info,24);
        add(action("Сохранить копию  ↓",PRIMARY,PRIMARY_INK,()->pick(EXPORT)),24);
        add(action("Восстановить из файла  ↑",SURFACE2,INK,()->pick(IMPORT)),12);
        add(label("Можно перенести только расписание, не трогая другие записи. Файлы версии 1.0 поддерживаются.",14,MUTED,false),18);
        status=label("",14,ACCENT,false);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(status,10);Ui.animateIn(panel);
    }
    private void pick(int code){
        if(busy)return;
        Intent i=new Intent(code==EXPORT?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(code==EXPORT?"application/json":"*/*");
        if(code==EXPORT)i.putExtra(Intent.EXTRA_TITLE,"college-plus-"+LocalDate.now()+".json");
        try{startActivityForResult(i,code);}catch(Exception e){toast("Не удалось открыть список файлов");}
    }
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        if(busy||(request!=EXPORT&&request!=IMPORT))return;
        busy=true;status.setText(request==EXPORT?"Сохраняю копию…":"Проверяю файл…");
        worker.execute(()->{
            try{
                if(request==EXPORT){
                    JSONObject o=new JSONObject();o.put("format","college-backup");o.put("version",VERSION);
                    for(String k:Store.keysFor(VERSION))o.put(k,Store.items(this,k));
                    validate(o);
                    byte[] bytes=o.toString().getBytes(StandardCharsets.UTF_8);
                    if(bytes.length>MAX_BYTES)throw new IOException("Слишком большой файл");
                    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException();out.write(bytes);}
                    finishTask("Копия сохранена",null);
                }else{
                    byte[] bytes;
                    try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
                        if(in==null)throw new IOException();
                        byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>MAX_BYTES)throw new IOException("Слишком большой файл");out.write(buf,0,n);}bytes=out.toByteArray();
                    }
                    JSONObject o=new JSONObject(new String(bytes,StandardCharsets.UTF_8));validate(o);
                    finishTask("",()->confirm(o));
                }
            }catch(Exception e){finishTask(request==EXPORT?"Копию не удалось сохранить. Проверь место и права на файл.":"Не удалось прочитать копию. Нужен JSON Колледжа формата 1–4 до 8 МБ. Данные не изменены.",null);}
        });
    }
    private void finishTask(String text,Runnable next){runOnUiThread(()->{
        if(isFinishing()||isDestroyed())return;busy=false;status.setText(text);if(!text.isEmpty())toast(text);if(next!=null)next.run();
    });}
    private void confirm(JSONObject o){
        int v=o.optInt("version");
        String summary="В файле: "+o.optJSONArray("lessons").length()+" пар, "+o.optJSONArray("tasks").length()+" заданий, "+o.optJSONArray("grades").length()+" оценок, "+o.optJSONArray("notes").length()+" конспектов.";
        summary+=v==1?"\n\nКопия 1.0 заменит эти четыре раздела. Твои наборы и карточки останутся.":" Ещё "+o.optJSONArray("study_decks").length()+" наборов и "+o.optJSONArray("study_cards").length()+" карточек.\n\nПолное восстановление заменит первые шесть разделов.";
        if(v>=3)summary+="\nЕщё "+o.optJSONArray("grade_reports").length()+" ведомостей и "+o.optJSONArray("widget_designs").length()+" макетов виджетов. Они также будут заменены.";
        else summary+="\nВедомости и макеты виджетов останутся.";
        if(v==4)summary+="\nЕщё "+o.optJSONArray("exam_events").length()+" экзаменов и "+o.optJSONArray("focus_sessions").length()+" сессий фокуса.";else summary+="\nЭкзамены и история фокуса останутся.";
        AlertDialog.Builder chooser=new AlertDialog.Builder(this).setTitle("Что перенести?").setMessage(summary)
            .setNegativeButton("Отмена",null).setPositiveButton("Все разделы",(d,w)->confirmWrite(o,false));
        if(o.optJSONArray("lessons").length()>0)chooser.setNeutralButton("Только пары",(d,w)->confirmWrite(o,true));
        chooser.show();
    }
    private void confirmWrite(JSONObject o,boolean onlyLessons){
        String details=onlyLessons?"Текущее расписание «Колледжа+» будет заменено расписанием из файла. Задания, оценки, конспекты и карточки останутся."
            :o.optInt("version")==1?"Расписание, задания, оценки и конспекты «Колледжа+» будут заменены. Карточки останутся."
            :"Расписание, задания, оценки, конспекты, наборы и карточки «Колледжа+» будут заменены.";
        if(!onlyLessons && o.optInt("version")>=3)details+=" Ведомости и макеты виджетов тоже будут заменены.";
        if(!onlyLessons && o.optInt("version")==4)details+=" Экзамены и история фокуса тоже будут заменены.";
        new AlertDialog.Builder(this).setTitle("Заменить записи?").setMessage(details+"\n\nСтарое приложение и его данные не изменятся.")
            .setNegativeButton("Отмена",null).setPositiveButton("Заменить",(d,w)->restore(o,onlyLessons)).show();
    }
    private void restore(JSONObject o,boolean onlyLessons){
        if(busy)return;busy=true;status.setText("Восстанавливаю…");
        worker.execute(()->{
            boolean stored=false;try{
                JSONArray old=onlyLessons?null:Store.items(this,"tasks");
                if(!Store.restore(this,o,onlyLessons)){finishTask("Не удалось сохранить данные",null);return;}
                stored=true;
                CollegeWidgets.refreshAll(getApplicationContext());
                if(!onlyLessons){
                    for(int i=0;i<old.length();i++){JSONObject t=old.optJSONObject(i);if(t!=null)ReminderReceiver.cancel(this,t.optString("id"));}
                    JSONArray tasks=o.getJSONArray("tasks");for(int i=0;i<tasks.length();i++)ReminderReceiver.sync(this,tasks.getJSONObject(i));
                }
                finishTask(onlyLessons?"Расписание перенесено":"Данные восстановлены",()->{setResult(RESULT_OK);finish();});
            }catch(Exception e){
                if(stored)finishTask("Записи сохранены. Проверь виджеты и напоминания.",()->{setResult(RESULT_OK);finish();});
                else finishTask("Не удалось сохранить данные",null);
            }
        });
    }
    @Override protected void onDestroy(){worker.shutdown();super.onDestroy();}
    static void validate(JSONObject root)throws Exception{
        Object vn=root.opt("version");
        if(!"college-backup".equals(root.getString("format"))||!(vn instanceof Number))throw new JSONException("Format");
        int version=((Number)vn).intValue();
        if(((Number)vn).doubleValue()!=version||(version!=1&&version!=2&&version!=3&&version!=4))throw new JSONException("Version");
        Set<String> decks=new HashSet<>();
        for(String k:Store.keysFor(version)){
            JSONArray arr=root.getJSONArray(k); if(arr.length()>5000)throw new JSONException("Too many");
            Set<String> ids=new HashSet<>();
            for(int i=0;i<arr.length();i++){
                JSONObject row=arr.getJSONObject(i);
                String id=str(row,"id",true,200);if(!ids.add(id))throw new JSONException("Duplicate");
                switch(k){
                    case "lessons":
                        int day=row.getInt("day");if(day<1||day>7)throw new JSONException("Day");
                        String week=row.getString("week");if(!Arrays.asList("all","odd","even").contains(week))throw new JSONException("Week");
                        LocalTime start=time(row.getString("start")),end=time(row.getString("end"));if(!end.isAfter(start))throw new JSONException("Time");
                        str(row,"subject",true,500);str(row,"room",false,500);str(row,"teacher",false,500);break;
                    case "tasks":
                        str(row,"title",true,500);str(row,"subject",false,500);String due=row.getString("due");if(!due.isEmpty())LocalDate.parse(due);str(row,"note",false,10000);
                        row.getBoolean("done");row.getBoolean("remind");if(row.has("remindTime"))time(row.getString("remindTime"));
                        if(row.has("priority")&&!Arrays.asList("low","normal","high").contains(row.getString("priority")))throw new JSONException("Priority");
                        if(row.has("subtasks")){JSONArray items=row.getJSONArray("subtasks");if(items.length()>32)throw new JSONException("Subtasks");for(int z=0;z<items.length();z++){JSONObject item=items.getJSONObject(z);str(item,"title",true,160);if(!(item.opt("done") instanceof Boolean))throw new JSONException("Subtask");}}break;
                    case "grades":
                        str(row,"subject",true,500);double grade=row.getDouble("grade");if(!Double.isFinite(grade)||grade<1||grade>5||grade!=Math.rint(grade))throw new JSONException("Grade");
                        str(row,"note",false,10000);LocalDate.parse(row.getString("date"));break;
                    case "notes":
                        str(row,"title",true,500);str(row,"text",false,50000);LocalDate.parse(row.getString("date"));if(row.has("pinned")&&!(row.opt("pinned") instanceof Boolean))throw new JSONException("Pinned");break;
                    case "study_decks":
                        str(row,"title",true,100);decks.add(id);break;
                    case "exam_events":
                        str(row,"title",true,100);str(row,"subject",false,100);LocalDate.parse(row.getString("date"));str(row,"note",false,1000);if(!(row.opt("done") instanceof Boolean))throw new JSONException("Exam done");break;
                    case "focus_sessions":
                        LocalDate.parse(row.getString("date"));str(row,"subject",false,100);Object mins=row.opt("minutes");if(!(mins instanceof Number)||((Number)mins).doubleValue()!=((Number)mins).intValue()||((Number)mins).intValue()<1||((Number)mins).intValue()>180)throw new JSONException("Focus minutes");break;
                    case "grade_reports":
                        if(!GradeReports.validJson(row))throw new JSONException("Invalid grade report");break;
                    case "widget_designs":
                        if(!WidgetDesign.validJson(row))throw new JSONException("Invalid widget design");break;
                    case "study_cards":
                        if(!decks.contains(str(row,"deckId",true,200)))throw new JSONException("Unknown deck");
                        str(row,"question",true,1000);str(row,"answer",true,1000);
                        if(!(row.opt("known") instanceof Boolean))throw new JSONException("known");break;
                }
            }
        }
    }
    private static LocalTime time(String value)throws Exception{if(!value.matches("[0-9]{2}:[0-9]{2}"))throw new JSONException("Time");return LocalTime.parse(value);}
    private static String str(JSONObject row,String key,boolean needed,int max)throws Exception{
        Object value=row.opt(key);if(value==null&&!needed)return "";
        if(!(value instanceof String))throw new JSONException(key);
        String s=(String)value;if(s.length()>max||(needed&&s.trim().isEmpty()))throw new JSONException(key);return s;
    }
}


/** Shared, accessible instrument panels for reading, scanning and study tools. */
final class NotebookHeading {
    private NotebookHeading(){}
    private static final Typeface SANS=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    static GradientDrawable outline(android.content.Context c,int fill,int stroke){
        GradientDrawable g=Ui.bg(c,fill,3);g.setStroke(Math.max(1,Ui.dp(c,.8f)),stroke);return g;
    }
    static void control(View v,int fill,boolean selected,View.OnClickListener action){
        // Keep native ripple, focus and press motion; the frame is non-interactive.
        Ui.act(v,fill,3,false,action);android.content.Context c=v.getContext();
        v.setForeground(outline(c,android.graphics.Color.TRANSPARENT,selected?fill:Ui.LINE));
    }
    static android.graphics.drawable.StateListDrawable input(android.content.Context c){
        android.graphics.drawable.StateListDrawable state=new android.graphics.drawable.StateListDrawable();
        state.addState(new int[]{android.R.attr.state_focused},outline(c,Ui.BG,Ui.ACCENT));
        state.addState(new int[]{},outline(c,Ui.BG,Ui.LINE));return state;
    }
    static LinearLayout panel(android.content.Context c){
        LinearLayout l=Ui.col(c);l.setBackground(outline(c,Ui.SURFACE,Ui.LINE));boolean dense=ThemePrefs.compact(c);
        Ui.pad(l,dense?12:15,dense?10:14);return l;
    }
    static void rule(LinearLayout into){
        android.content.Context c=into.getContext();View line=new View(c);line.setBackgroundColor(Ui.LINE);
        into.addView(line,new LinearLayout.LayoutParams(-1,Math.max(1,Ui.dp(c,.8f))));
    }
    static void marker(LinearLayout parent,String text){
        android.content.Context c=parent.getContext();LinearLayout bar=Ui.row(c);parent.addView(bar);
        View mark=new View(c);mark.setBackgroundColor(Ui.PRIMARY);bar.addView(mark,new LinearLayout.LayoutParams(Ui.dp(c,3),Ui.dp(c,14)));
        Ui.hgap(bar,8);bar.addView(Ui.overline(c,text,Ui.ACCENT));Ui.gap(parent,9);
    }
    static void back(LinearLayout parent,String label,Runnable go){
        android.content.Context c=parent.getContext();LinearLayout row=Ui.row(c);parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
        TextView link=Ui.txt(c,"‹   "+label,15,Ui.INK,true);link.setGravity(android.view.Gravity.CENTER);
        Ui.pad(link,6,6);link.setMinimumHeight(Ui.dp(c,48));Ui.act(link,Ui.BG,2,false,v->go.run());row.addView(link);
        Ui.hgap(row,9);row.addView(Ui.overline(c,"КОЛЛЕДЖ+",Ui.MUTED));rule(parent);
    }
    static void track(LinearLayout parent,int now,int total){
        android.content.Context c=parent.getContext();ProgressBar p=new ProgressBar(c,null,android.R.attr.progressBarStyleHorizontal);
        p.setIndeterminate(false);p.setMax(Math.max(1,total));p.setProgress(Math.max(0,now));
        p.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.PRIMARY));
        p.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Ui.LINE));
        p.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        parent.addView(p,new LinearLayout.LayoutParams(-1,Ui.dp(c,4)));Ui.gap(parent,10);
    }
    static void add(LinearLayout parent,String title,String index,String art){
        android.content.Context c=parent.getContext();boolean dense=ThemePrefs.compact(c);
        LinearLayout strip=Ui.row(c);parent.addView(strip,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout letters=Ui.col(c);strip.addView(letters,new LinearLayout.LayoutParams(0,-2,1));
        letters.addView(Ui.overline(c,index,Ui.ACCENT));Ui.gap(letters,dense?4:7);
        TextView heading=Ui.txt(c,title,dense?27:31,Ui.INK,true);
        heading.setTypeface(Typeface.create("serif",Typeface.NORMAL));heading.setLetterSpacing(-.015f);
        if(android.os.Build.VERSION.SDK_INT>=28)heading.setAccessibilityHeading(true);letters.addView(heading);
        if(ThemePrefs.pictures(c)&&c.getResources().getConfiguration().screenWidthDp>=342&&c.getResources().getConfiguration().fontScale<=1.25f){
            Ui.hgap(strip,10);CampusArt trace=new CampusArt(c,art,Ui.ACCENT,Ui.VIOLET);strip.addView(trace,new LinearLayout.LayoutParams(Ui.dp(c,dense?56:76),Ui.dp(c,dense?40:51)));
        }
        Ui.gap(parent,dense?8:12);rule(parent);Ui.gap(parent,dense?8:12);
    }
    /** Small section-specific technical drawings, in the coordinates of the stationery grid. */
    private static final class TracePlot extends View{
        final String type;final android.graphics.Paint pen=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        final android.graphics.Path path=new android.graphics.Path();
        TracePlot(android.content.Context c,String type){super(c);this.type=type;
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);setFocusable(false);}
        @Override public void onDraw(android.graphics.Canvas c){
            c.save();c.scale(getWidth()/76f,getHeight()/51f);pen.setStyle(android.graphics.Paint.Style.STROKE);
            pen.setStrokeWidth(.65f);pen.setColor(Ui.LINE);
            for(int x=2;x<=74;x+=12)c.drawLine(x,3,x,48,pen);
            for(int y=3;y<=48;y+=9)c.drawLine(2,y,74,y,pen);
            pen.setColor(Ui.ACCENT);pen.setStrokeWidth(1.05f);
            if(type.equals("scan")){
                c.drawRect(20,8,57,43,pen);
                for(int y=16;y<38;y+=6)c.drawLine(24,y,y==34?44:51,y,pen);
                c.drawLine(14,26,63,26,pen);
                for(int x:new int[]{18,59})for(int y:new int[]{7,44})c.drawRect(x-1,y-1,x+1,y+1,pen);
            }else if(type.equals("study")){
                c.drawRect(14,12,52,36,pen);c.drawRect(19,15,57,39,pen);c.drawRect(24,18,62,42,pen);
                c.drawLine(29,25,53,25,pen);c.drawLine(29,30,46,30,pen);
            }else if(type.equals("archive")){
                c.drawRect(15,9,36,22,pen);c.drawRect(40,29,62,42,pen);c.drawLine(25,22,25,36,pen);
                c.drawLine(25,36,39,36,pen);c.drawLine(35,33,39,36,pen);c.drawLine(35,39,39,36,pen);
            }else{
                boolean voice=type.equals("audio");for(int level=0;level<(voice?1:3);level++){path.reset();
                    for(int i=0;i<70;i++){double t=i/69.0,env=Math.sin(Math.PI*t);double wave=voice?(Math.sin(54*t)+.46*Math.sin(98*t))*env:
                        Math.sin(2*Math.PI*(t*1.14+.09*level))*env;
                        float x=3+i,y=(float)(26-(voice?12:16)*wave+level*1.2);
                        if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}
                    c.drawPath(path,pen);}
            }
            pen.setColor(Ui.MUTED);pen.setStrokeWidth(.85f);
            for(int x:new int[]{3,73})for(int y:new int[]{4,47}){c.drawLine(x-2,y,x+2,y,pen);c.drawLine(x,y-2,x,y+2,pen);}
            c.restore();
        }
    }
}
