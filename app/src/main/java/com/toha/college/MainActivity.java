package com.toha.college;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Switch;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import static com.toha.college.Ui.*;

/** Phone-first offline dashboard. Navigation stays in one activity and survives recreation. */
public class MainActivity extends Activity {
    private static final String[] IDS={"home","schedule","tasks","grades","notes"};
    private static final String[] SHORT={"Сегодня","Пары","Задания","Оценки","Ещё"};
    private static final String[] LONG={"Сегодня","Расписание","Задания","Успеваемость","Ещё"};
    private static final Locale RU=new Locale("ru","RU");
    private LinearLayout shell,nav,body; private ScrollView scroll;
    private String current="home"; private boolean active;
    private String heroStamp="";private TextView liveTiming;private android.widget.ProgressBar liveMeter;private LinearLayout liveGroup;
    private static String stamp(Calendar now,Pair pair){
        return fmt(now,"yyyy-MM-dd")+(pair==null?"|нет":"|"+fmt(pair.date,"yyyy-MM-dd")+"|"+pair.live+"|"+pair.row.optString("id")+"|"+pair.row.optString("start")+"|"+pair.row.optString("end")+"|"+pair.row.optString("subject"));
    }
    private void updateMinute(){
        Calendar now=iso(Calendar.getInstance());Pair p=nextPair(Store.items(this,"lessons"),now);
        if(!stamp(now,p).equals(heroStamp)){
            int y=scroll.getScrollY();body.removeAllViews();renderHome();scroll.post(()->scroll.scrollTo(0,y));return;
        }
        if(p==null)return;
        int m=now.get(Calendar.HOUR_OF_DAY)*60+now.get(Calendar.MINUTE);
        if(liveTiming!=null)liveTiming.setText(timing(p,m));
        if(liveMeter!=null){int elapsed=m-minuteOf(p.row.optString("start"));liveMeter.setProgress(elapsed);
            liveMeter.setContentDescription("Прошло "+elapsed+" из "+liveMeter.getMax()+" минут");}
        if(liveGroup!=null)liveGroup.setContentDescription(heroDescription(p,m));
    }
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable minute=new Runnable(){@Override public void run(){
        if(!active)return;
        if("home".equals(current)&&body!=null)updateMinute();
        handler.postDelayed(this,60000-(System.currentTimeMillis()%60000)+120);
    }};
    @Override public void onCreate(Bundle state){
        super.onCreate(state);Ui.load(this);ScheduleSeed.ensure(this);GradeReports.seedIfAbsent(this);Window w=getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);w.setNavigationBarColor(BG);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        current=valid(state==null?getIntent().getStringExtra("tab"):state.getString("tab"));
        shell=col(this);shell.setBackgroundColor(BG);
        shell.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        setContentView(shell);tab(current);if(state==null)consumeRecord(getIntent());
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("tab",current);}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);tab(valid(i.getStringExtra("tab")));consumeRecord(i);}
    private void consumeRecord(Intent intent){
        if(intent==null)return;String id=intent.getStringExtra("record_id");intent.removeExtra("record_id");if(id==null||id.isEmpty()||id.length()>128)return;
        if("tasks".equals(current))Tasks.open(this,id);else if("notes".equals(current))Notes.open(this,id);
    }
    @Override protected void onResume(){super.onResume();active=true;
        if("home".equals(current)&&body!=null){int y=scroll.getScrollY();body.removeAllViews();renderHome();scroll.post(()->scroll.scrollTo(0,y));}
        handler.removeCallbacks(minute);handler.postDelayed(minute,60000-(System.currentTimeMillis()%60000)+120);
    }
    @Override protected void onPause(){handler.removeCallbacks(minute);active=false;super.onPause();}
    @Override public void onBackPressed(){if(!"home".equals(current))tab("home");else super.onBackPressed();}
    static String valid(String v){for(String id:IDS)if(id.equals(v))return v;return "home";}
    public void refresh(){tab(current);}
    public void tab(String id){
        boolean changed=!valid(id).equals(current);current=valid(id);if(shell==null)return;boolean initial=shell.getChildCount()==0;shell.removeAllViews();shell.setBackgroundColor(BG);getWindow().setNavigationBarColor(BG);
        LinearLayout wrap=col(this);
        FrameLayout center=new FrameLayout(this);
        shell.addView(center,new LinearLayout.LayoutParams(-1,0,1));
        int sw=getResources().getDisplayMetrics().widthPixels;
        FrameLayout.LayoutParams bounded=new FrameLayout.LayoutParams(Math.min(sw,dp(this,700)),-1,Gravity.CENTER_HORIZONTAL);
        center.addView(wrap,bounded);
        LinearLayout bar=row(this);bar.setPadding(dp(this,18),dp(this,4),dp(this,8),dp(this,4));bar.setMinimumHeight(dp(this,54));wrap.addView(bar,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout brand=row(this);brand.setGravity(Gravity.CENTER_VERTICAL);brand.setContentDescription("Колледж+. На главную");brand.setMinimumHeight(dp(this,44));
        View mark=icon(this,"book",DARK);mark.setBackground(bg(this,ACCENT,6));pad(mark,4,4);
        brand.addView(mark,new LinearLayout.LayoutParams(dp(this,25),dp(this,25)));hgap(brand,8);
        brand.addView(txt(this,"Колледж+",17,INK,true));brand.setOnClickListener(v->tab("home"));brand.setFocusable(true);
        bar.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        String group=ThemePrefs.group(this);
        if(!group.isEmpty()&&getResources().getConfiguration().fontScale<=1.35f){
            TextView tag=txt(this,group,12,MUTED,true);tag.setMaxWidth(dp(this,100));tag.setSingleLine(true);tag.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tag.setGravity(Gravity.CENTER);tag.setBackground(bg(this,SURFACE,6));pad(tag,8,4);bar.addView(tag);hgap(bar,2);
        }
        FrameLayout search=new FrameLayout(this);search.setContentDescription("Найти в колледже");act(search,BG,10,false,v->runTool("search"));
        search.addView(icon(this,"search",MUTED),new FrameLayout.LayoutParams(dp(this,19),dp(this,19),Gravity.CENTER));
        bar.addView(search,new LinearLayout.LayoutParams(dp(this,42),dp(this,46)));
        TextView more=txt(this,"•••",18,INK,true);more.setGravity(Gravity.CENTER);more.setContentDescription("Все инструменты и настройки");act(more,BG,10,false,v->QuickActions.tools(this));
        bar.addView(more,new LinearLayout.LayoutParams(dp(this,48),dp(this,48)));
        scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);
        wrap.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));body=col(this);
        body.setPadding(dp(this,18),dp(this,6),dp(this,18),dp(this,18));scroll.addView(body);
        switch(current){
            case "schedule":Schedule.render(this,body);break;
            case "tasks":Tasks.render(this,body);break;
            case "grades":Grades.render(this,body);break;
            case "notes":
                toolRow(body,"notes","Все инструменты","Таймер, экзамены, диктофон, виджеты и настройки",()->QuickActions.tools(this));
                Notes.render(this,body);gap(body,14);section(body,"Настройки");
                toolRow(body,"settings","Оформление","Цвета, плотность и быстрые действия",this::appearance);
                toolRow(body,"palette","Мои виджеты","Создать макет или изменить свой",this::widgetStudio);
                toolRow(body,"notes","Резервная копия и перенос","Сохранить записи или открыть копию",this::backup);break;
            default:renderHome();break;
        }
        View rule=new View(this);rule.setBackgroundColor(LINE);shell.addView(rule,new LinearLayout.LayoutParams(-1,dp(this,1)));
        nav=row(this);nav.setBackgroundColor(BG);nav.setPadding(dp(this,4),dp(this,4),dp(this,4),dp(this,5));shell.addView(nav,new LinearLayout.LayoutParams(-1,-2));
        for(int j=0;j<IDS.length;j++){final String dest=IDS[j];boolean selected=dest.equals(current);LinearLayout item=col(this);item.setGravity(Gravity.CENTER);item.setMinimumHeight(dp(this,51));pad(item,0,3);
            item.setContentDescription(LONG[j]+(selected?", выбранная вкладка":""));item.setSelected(selected);
            act(item,BG,12,false,v->tab(dest));
            FrameLayout halo=new FrameLayout(this);halo.setBackground(bg(this,selected?SURFACE2:BG,8));item.addView(halo,new LinearLayout.LayoutParams(dp(this,40),dp(this,24)));
            halo.addView(icon(this,dest,selected?ACCENT:MUTED),new FrameLayout.LayoutParams(dp(this,18),dp(this,18),Gravity.CENTER));
            gap(item,3);TextView label=txt(this,SHORT[j],10,selected?ACCENT:MUTED,selected);label.setGravity(Gravity.CENTER);item.addView(label);
            nav.addView(item,new LinearLayout.LayoutParams(0,-2,1));
        }
        if(changed||initial)Ui.animateIn(body);
    }
    void runTool(String id){
        switch(id){
            case "focus":openToolActivity(FocusActivity.class);break;
            case "exams":openToolActivity(ExamPlannerActivity.class);break;
            case "search":openToolActivity(SearchActivity.class);break;
            case "scan":scan();break;case "ai":ai();break;case "lecture":lecture();break;
            case "study":study();break;case "reports":gradeReports();break;
            case "widgets":widgetStudio();break;case "widgethelp":widgets();break;
            case "backup":backup();break;case "appearance":appearance();break;
            case "schedule":Schedule.openDay(this,iso(Calendar.getInstance()));break;
            case "tasks":tab("tasks");break;case "notes":tab("notes");break;case "grades":tab("grades");break;
            case "newtask":tab("tasks");Tasks.create(this);break;case "newnote":tab("notes");Notes.create(this);break;
            case "shortcuts":QuickActions.customize(this);break;
            case "about":new AlertDialog.Builder(this).setTitle("Колледж+").setMessage("Личный органайзер студента. Расписание, задания, оценки, конспекты и учебные карточки хранятся на телефоне. Аккаунт не нужен. Сканер, ИИ-помощник и расшифровка лекций работают на устройстве. Интернет нужен только для скачивания выбранных моделей.").setPositiveButton("Понятно",null).show();break;
        }
    }
    private void openToolActivity(Class<?> cls){startActivity(new Intent(this,cls));afterLaunch();}
    void quickChanged(){int y=scroll==null?0:scroll.getScrollY();refresh();scroll.post(()->scroll.scrollTo(0,y));}
    private void widgets(){new AlertDialog.Builder(this).setTitle("Виджеты рабочего стола").setMessage(
        "Зажми свободное место на главном экране и открой «Виджеты» → «Колледж+». Выбери «Таймер пары» для обратного отсчёта, «Ближайшая пара» для расписания или «Дедлайны» для заданий. Или выбери «Мой виджет» и собери его из блоков в конструкторе.\n\nЗаполни расписание и задания. На некоторых телефонах переход к следующей паре может задержаться в режиме энергосбережения.")
        .setPositiveButton("Конструктор",(d,w)->widgetStudio()).setNegativeButton("Закрыть",null).show();}
    private void afterLaunch(){
        if(Ui.motionAllowed(this))overridePendingTransition(android.R.anim.fade_in,android.R.anim.fade_out);
        else overridePendingTransition(0,0);
    }
    void gradeReports(){startActivityForResult(new Intent(this,GradeReportsActivity.class),54);afterLaunch();}
    private void widgetStudio(){startActivityForResult(new Intent(this,WidgetStudioActivity.class),55);afterLaunch();}
    private void backup(){startActivityForResult(new Intent(this,BackupActivity.class),50);afterLaunch();}
    void scan(){startActivityForResult(new Intent(this,ScanActivity.class),51);afterLaunch();}
    private void ai(){startActivity(new Intent(this,AiActivity.class));afterLaunch();}
    private void lecture(){startActivityForResult(new Intent(this,LectureActivity.class),53);afterLaunch();}
    private void lectureShortcut(){toolRow(body,"mic","Диктофон лекций","Записать голос и получить текст на телефоне",this::lecture);}
    private void aiShortcut(){toolRow(body,"spark","ИИ-помощник","Разобрать задание с фото, сократить текст или составить тест",this::ai);}
    private void study(){startActivityForResult(new Intent(this,StudyActivity.class),52);afterLaunch();}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if((request==50&&result==RESULT_OK)||request==51||request==52||request==53||request==54||request==55)refresh();
    }
    static Calendar iso(Calendar src){Calendar c=(Calendar)src.clone();c.setFirstDayOfWeek(Calendar.MONDAY);c.setMinimalDaysInFirstWeek(4);return c;}
    static String fmt(Calendar c,String p){return new SimpleDateFormat(p,RU).format(c.getTime());}
    static int day(Calendar c){return (c.get(Calendar.DAY_OF_WEEK)+5)%7+1;}
    static boolean matches(JSONObject o,Calendar d){
        if(o.optInt("day",-1)!=day(d))return false;
        String w=o.optString("week","all");return "all".equals(w)||((iso(d).get(Calendar.WEEK_OF_YEAR)%2==0)?"even":"odd").equals(w);
    }
    static int minuteOf(String hhmm){
        if(hhmm==null||!hhmm.matches("\\d{2}:\\d{2}"))return -1;
        int h=Integer.parseInt(hhmm.substring(0,2)),m=Integer.parseInt(hhmm.substring(3));
        return h<24&&m<60?h*60+m:-1;
    }
    static List<JSONObject> lessonsOn(JSONArray data,Calendar day){
        ArrayList<JSONObject> out=new ArrayList<>();for(int i=0;i<data.length();i++){JSONObject o=data.optJSONObject(i);if(o==null||!matches(o,day))continue;
            int a=minuteOf(o.optString("start")),b=minuteOf(o.optString("end"));if(a>=0&&b>a)out.add(o);}
        Collections.sort(out,(a,b)->a.optString("start").compareTo(b.optString("start")));return out;
    }
    static class Pair {final JSONObject row;final Calendar date;final boolean live;final int offset;
        Pair(JSONObject r,Calendar d,boolean live,int offset){this.row=r;date=(Calendar)d.clone();this.live=live;this.offset=offset;}}
    static Pair nextPair(JSONArray lessons,Calendar now){
        Calendar date=iso(now);int n=now.get(Calendar.HOUR_OF_DAY)*60+now.get(Calendar.MINUTE);
        for(int off=0;off<=28;off++,date.add(Calendar.DAY_OF_MONTH,1)){
            for(JSONObject o:lessonsOn(lessons,date)){int start=minuteOf(o.optString("start")),end=minuteOf(o.optString("end"));
                if(off>0||end>n)return new Pair(o,date,off==0&&start<=n,off);}
        }return null;
    }
    static String initialCapital(String s){if(s.isEmpty())return s;return s.substring(0,1).toUpperCase(RU)+s.substring(1);}
    static String plural(int n,String one,String few,String many){int u=n%10,h=n%100;return n+" "+(h>=11&&h<=14?many:u==1?one:u>=2&&u<=4?few:many);}
    private static String roomSuffix(JSONObject lesson){
        String room=lesson.optString("room").trim();
        if(room.isEmpty())return "";
        return "  ·  "+(room.matches("(?iu)^(ауд|каб|зал|корп|онлайн|лаборатория|мастерская).*$")?room:"ауд. "+room);
    }
    private void section(LinearLayout p,String text){TextView t=txt(this,text,19,INK,true);p.addView(t);gap(p,10);}
    private void toolRow(LinearLayout parent,String iconName,String title,String desc,Runnable onClick){
        LinearLayout row=row(this);pad(row,15,12);act(row,SURFACE,16,false,v->onClick.run());
        View icon=icon(this,iconName,ACCENT);row.addView(icon,new LinearLayout.LayoutParams(dp(this,20),dp(this,20)));hgap(row,12);
        LinearLayout words=col(this);words.addView(txt(this,title,16,INK,true));gap(words,4);words.addView(txt(this,desc,13,MUTED,false));row.addView(words,new LinearLayout.LayoutParams(0,-2,1));hgap(row,8);
        row.addView(icon(this,"arrow",MUTED),new LinearLayout.LayoutParams(dp(this,17),dp(this,17)));parent.addView(row,new LinearLayout.LayoutParams(-1,-2));gap(parent,8);
    }
    private static String artFor(String subject) {
        String s=subject.toLowerCase(RU);
        if(s.contains("физик")||s.contains("хими"))return "physics";
        if(s.contains("матем")||s.contains("геоме"))return "math";
        if(s.contains("информ"))return "computer";
        return "book";
    }
    private static String until(int minutes) {
        if(minutes<60)return minutes+" мин";
        int h=minutes/60,m=minutes%60;
        return h+" ч"+(m==0?"":" "+m+" мин");
    }
    private void line(LinearLayout p,int color) {
        View r=new View(this);r.setBackgroundColor(color);r.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        p.addView(r,new LinearLayout.LayoutParams(-1,Math.max(1,dp(this,1))));
    }
    private TextView display(String s,int size,int color){
        TextView t=txt(this,s,size,color,false);t.setTypeface(Typeface.create("serif",Typeface.NORMAL));return t;
    }
    private void heading(LinearLayout parent,String title,String right,Runnable go){
        LinearLayout row=row(this);row.addView(txt(this,title,20,INK,true),new LinearLayout.LayoutParams(0,-2,1));
        hgap(row,6);TextView link=txt(this,right,13,ACCENT,true);pad(link,5,0);link.setGravity(Gravity.CENTER);
        link.setMinHeight(dp(this,44));act(link,BG,5,false,v->go.run());row.addView(link);parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
    }
    private static String timing(Pair p,int minute){
        if(p.live)return "До конца "+until(Math.max(0,minuteOf(p.row.optString("end"))-minute));
        if(p.offset==0)return "До начала "+until(Math.max(0,minuteOf(p.row.optString("start"))-minute));return "Начало пары";
    }
    private String heroDescription(Pair p,int minute){
        String when=p.offset==0?"Сегодня":p.offset==1?"Завтра":fmt(p.date,"EEEE, d MMMM");
        return when+". "+p.row.optString("subject")+". "+p.row.optString("start")+"–"+p.row.optString("end")+roomSuffix(p.row)+". "+timing(p,minute)+". Открыть расписание.";
    }
    private void hero(Pair n,int minute) {
        liveTiming=null;liveMeter=null;liveGroup=null;
        LinearLayout card=col(this);act(card,ACCENT,12,true,v->{if(n==null)tab("schedule");else Schedule.openDay(this,n.date);});pad(card,16,14);
        LinearLayout strip=row(this);String when=n==null?"МОЙ ДЕНЬ":n.live?"ПАРА ИДЁТ":n.offset==0?"СЕГОДНЯ":n.offset==1?"ЗАВТРА":fmt(n.date,"EEE, d MMM").toUpperCase(RU);
        strip.addView(overline(this,n!=null&&!n.live?"ДАЛЬШЕ  /  "+when:when,DARK),new LinearLayout.LayoutParams(0,-2,1));
        strip.addView(icon(this,"arrow",DARK),new LinearLayout.LayoutParams(dp(this,20),dp(this,20)));card.addView(strip);
        gap(card,10);
        if(n==null){
            card.addView(display("Пока без пар",30,DARK));gap(card,4);
            card.addView(txt(this,"Добавь предмет, время и аудиторию в расписании.",14,DARK,false));
        }else{
            LinearLayout band=row(this);LinearLayout info=col(this);String start=n.row.optString("start"),end=n.row.optString("end");
            TextView time=txt(this,n.live?end:start,36,DARK,true);time.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));
            info.addView(time);
            liveTiming=txt(this,timing(n,minute),13,DARK,false);info.addView(liveTiming);band.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            String subject=n.row.optString("subject","Пара");
            if(ThemePrefs.pictures(this)){
                int w=getResources().getConfiguration().screenWidthDp>=400?95:78;
                if(getResources().getConfiguration().fontScale>1.3f)w=61;
                CampusArt art=new CampusArt(this,artFor(subject),DARK,(DARK&0x00ffffff)|0x66000000);art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                band.addView(art,new LinearLayout.LayoutParams(dp(this,w),dp(this,68)));
            }
            card.addView(band);gap(card,10);line(card,(DARK & 0x00ffffff)|0x44000000);gap(card,10);
            card.addView(txt(this,subject,20,DARK,true));gap(card,4);
            String teacher=n.row.optString("teacher");String meta=start+"–"+end+roomSuffix(n.row);
            card.addView(txt(this,meta,14,DARK,false));
            if(!teacher.isEmpty()){gap(card,2);card.addView(txt(this,teacher,13,DARK,false));}
            if(n.live){
                int duration=minuteOf(end)-minuteOf(start),elapsed=minute-minuteOf(start);
                gap(card,11);android.widget.ProgressBar progress=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
                liveMeter=progress;progress.setMax(duration);progress.setProgress(elapsed);progress.setProgressTintList(ColorStateList.valueOf(DARK));progress.setProgressBackgroundTintList(ColorStateList.valueOf((DARK & 0x00ffffff)|0x44000000));
                progress.setContentDescription("Прошло "+elapsed+" из "+duration+" минут");card.addView(progress,new LinearLayout.LayoutParams(-1,dp(this,4)));
            }
        }
        if(n!=null){liveGroup=card;card.setContentDescription(heroDescription(n,minute));}
        body.addView(card,new LinearLayout.LayoutParams(-1,-2));
    }
    private void timetable(List<JSONObject> today,int minute) {
        if(today.isEmpty()){
            TextView empty=txt(this,"Сегодня пар нет. Расписание на другие дни открывается по ссылке выше.",15,MUTED,false);
            pad(empty,0,9);body.addView(empty);return;
        }
        boolean compact=ThemePrefs.compact(this);
        for(int i=0;i<today.size();i++) {
            JSONObject l=today.get(i);String s=l.optString("start"),e=l.optString("end");
            boolean live=minute>=minuteOf(s)&&minute<minuteOf(e);
            line(body,LINE);LinearLayout row=row(this);act(row,BG,4,false,v->Schedule.openDay(this,iso(Calendar.getInstance())));pad(row,2,compact?7:11);
            LinearLayout clock=col(this);clock.addView(txt(this,s,15,live?ACCENT:INK,true));gap(clock,2);
            clock.addView(txt(this,e,12,MUTED,false));row.addView(clock);hgap(row,12);
            LinearLayout words=col(this);String sub=l.optString("subject","Пара");words.addView(txt(this,sub,16,INK,true));
            String room=roomSuffix(l).replaceFirst("^\\s*·\\s*","");String teacher=l.optString("teacher");
            String meta=room+(compact||teacher.isEmpty()?"":(room.isEmpty()?"":"  ·  ")+teacher);
            if(live)meta="Сейчас"+(meta.isEmpty()?"":"  ·  "+meta);
            if(!meta.isEmpty()){gap(words,3);words.addView(txt(this,meta,13,live?ACCENT:MUTED,false));}
            row.addView(words,new LinearLayout.LayoutParams(0,-2,1));body.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }line(body,LINE);
    }
    private void renderHome(){
        Calendar now=iso(Calendar.getInstance());JSONArray lessons=Store.items(this,"lessons"),tasks=Store.items(this,"tasks");
        List<JSONObject> todays=lessonsOn(lessons,now),pending=new ArrayList<>();String today=fmt(now,"yyyy-MM-dd");
        int overdue=0,minute=now.get(Calendar.HOUR_OF_DAY)*60+now.get(Calendar.MINUTE);
        for(int i=0;i<tasks.length();i++){JSONObject t=tasks.optJSONObject(i);if(t==null||t.optBoolean("done"))continue;pending.add(t);
            String d=t.optString("due");if(d.length()==10&&d.compareTo(today)<0)overdue++;}
        Collections.sort(pending,(a,b)->{String x=a.optString("due"),y=b.optString("due");if(x.isEmpty())x="9999";if(y.isEmpty())y="9999";return x.compareTo(y);});
        int week=now.get(Calendar.WEEK_OF_YEAR);
        body.addView(overline(this,"НЕДЕЛЯ "+week+"    /    "+(week%2==0?"ЧЁТНАЯ":"НЕЧЁТНАЯ"),MUTED));gap(body,4);
        body.addView(display(initialCapital(fmt(now,"EEEE")),38,INK));gap(body,2);
        String date=fmt(now,"d MMMM")+"   ·   "+plural(todays.size(),"пара","пары","пар");
        body.addView(txt(this,date,15,MUTED,false));gap(body,14);
        Pair next=nextPair(lessons,now);heroStamp=stamp(now,next);hero(next,minute);
        if(ThemePrefs.shortcuts(this)){gap(body,5);QuickActions.shelf(this,body);}
        gap(body,12);heading(body,"Пары сегодня","Вся неделя →",()->runTool("schedule"));timetable(todays,minute);
        gap(body,14);heading(body,"Задания",pending.isEmpty()?"Добавить →":"Все: "+pending.size()+" →",()->runTool(pending.isEmpty()?"newtask":"tasks"));
        if(pending.isEmpty()){
            body.addView(txt(this,"Открытых заданий нет.",15,MUTED,false));gap(body,7);
        }else{
            if(overdue>0){body.addView(txt(this,"Срок прошёл: "+overdue,13,ALERT,true));gap(body,6);}
            for(int i=0;i<Math.min(3,pending.size());i++){JSONObject t=pending.get(i);String due=t.optString("due"),label="Без срока";
                if(due.length()==10)label=due.equals(today)?"Сегодня":due.substring(8,10)+"."+due.substring(5,7)+"."+due.substring(0,4);
                String sub=t.optString("subject");toolRow(body,"tasks",t.optString("title","Задание"),sub.isEmpty()?label:label+"  ·  "+sub,()->{tab("tasks");if(!t.optString("id").isEmpty())Tasks.open(this,t.optString("id"));});}
        }
        
        if(lessons.length()==0 && tasks.length()==0 && Store.items(this,"grades").length()==0 && Store.items(this,"notes").length()==0){
            gap(body,8);toolRow(body,"notes","Перенести свои записи","Открыть файл резервной копии",this::backup);}
    }
    private static ColorStateList toggleColors(int positive,int negative){
        return new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{positive,negative});
    }
    private interface Toggle {void set(boolean enabled);}
    private void preferenceToggle(LinearLayout panel,String label,boolean initial,Toggle listener){
        Switch sw=new Switch(this);sw.setText(label);sw.setTextSize(15);sw.setTextColor(INK);sw.setMinHeight(dp(this,48));pad(sw,2,4);
        sw.setThumbTintList(toggleColors(ACCENT,MUTED));sw.setTrackTintList(toggleColors(SURFACE2,LINE));
        sw.setSwitchPadding(dp(this,10));sw.setChecked(initial);sw.setOnCheckedChangeListener((btn,on)->{listener.set(on);appearanceChanged(false);});
        panel.addView(sw,new LinearLayout.LayoutParams(-1,-2));line(panel,LINE);
    }
    private void appearanceChanged(boolean widgetsToo){
        int y=scroll==null?0:scroll.getScrollY();Ui.load(this);refresh();scroll.post(()->scroll.scrollTo(0,y));
        if(widgetsToo)CollegeWidgets.refreshAll(getApplicationContext());
    }
    private void appearance() {
        AlertDialog dialog=new AlertDialog.Builder(this).create();
        LinearLayout outer=col(this);outer.setBackground(bg(this,BG,16));pad(outer,16,12);
        LinearLayout head=row(this);head.addView(display("Оформление",25,INK),new LinearLayout.LayoutParams(0,-2,1));
        TextView finish=txt(this,"Готово",14,ACCENT,true);finish.setGravity(Gravity.CENTER);finish.setMinHeight(dp(this,46));pad(finish,8,2);
        act(finish,BG,6,false,v->dialog.dismiss());head.addView(finish);outer.addView(head);line(outer,LINE);
        ScrollView scroller=new ScrollView(this);outer.addView(scroller,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout panel=col(this);scroller.addView(panel);gap(panel,15);panel.addView(overline(this,"ЦВЕТ ОБЛОЖКИ",MUTED));gap(panel,8);
        int theme=ThemePrefs.getTheme(this);
        for(int i=0;i<ThemePrefs.NAMES.length;i+=2){
            LinearLayout strip=row(this);panel.addView(strip,new LinearLayout.LayoutParams(-1,-2));
            for(int j=i;j<Math.min(i+2,ThemePrefs.NAMES.length);j++){
                final int choice=j;int[] palette=ThemePrefs.colors(j);boolean selected=j==theme;
                LinearLayout chip=row(this);chip.setSelected(selected);chip.setMinimumHeight(dp(this,46));pad(chip,8,6);
                act(chip,selected?SURFACE2:SURFACE,8,false,v->{if(choice==ThemePrefs.getTheme(this))return;
                    ThemePrefs.setTheme(this,choice);appearanceChanged(true);dialog.dismiss();appearance();});
                View dot=new View(this);dot.setBackground(bg(this,palette[3],8));chip.addView(dot,new LinearLayout.LayoutParams(dp(this,12),dp(this,12)));
                hgap(chip,6);chip.addView(txt(this,ThemePrefs.NAMES[j]+(selected?" ✓":""),14,INK,selected),new LinearLayout.LayoutParams(0,-2,1));
                chip.setContentDescription(ThemePrefs.NAMES[j]+(selected?", выбрана":""));strip.addView(chip,new LinearLayout.LayoutParams(0,-2,1));if(j%2==0)hgap(strip,7);
            }gap(panel,7);
        }
        gap(panel,10);panel.addView(overline(this,"ЭКРАН «СЕГОДНЯ»",MUTED));
        preferenceToggle(panel,"Иллюстрация на обложке",ThemePrefs.pictures(this),on->ThemePrefs.setPictures(this,on));
        preferenceToggle(panel,"Компактные строки пар",ThemePrefs.compact(this),on->ThemePrefs.setCompact(this,on));
        preferenceToggle(panel,"Быстрые действия",ThemePrefs.shortcuts(this),on->ThemePrefs.setShortcuts(this,on));
        preferenceToggle(panel,"Плавные переходы",ThemePrefs.motion(this),on->ThemePrefs.setMotion(this,on));
        gap(panel,12);
        toolRow(panel,"settings","Закреплённые инструменты","Выбрать действия и поменять порядок",()->{dialog.dismiss();QuickActions.customize(this);});
        toolRow(panel,"book","Моя группа",ThemePrefs.group(this),()->{
            EditText group=new EditText(this);group.setText(ThemePrefs.group(this));group.setSingleLine(true);group.setInputType(InputType.TYPE_CLASS_TEXT);
            group.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});group.setSelectAllOnFocus(true);
            LinearLayout field=col(this);pad(field,20,4);field.addView(group);
            new AlertDialog.Builder(this).setTitle("Название группы").setMessage("Это подпись вверху экрана. Расписание не изменится.")
                .setView(field).setPositiveButton("Сохранить",(d,w)->{
                    ThemePrefs.setGroup(this,group.getText().toString());appearanceChanged(true);dialog.dismiss();appearance();
                }).setNegativeButton("Отмена",null).show();
        });
        dialog.setView(outer);dialog.show();
        Window win=dialog.getWindow();if(win!=null){
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));int screen=getResources().getDisplayMetrics().widthPixels;
            win.setLayout(Math.min(dp(this,460),screen-dp(this,24)),android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }
}
