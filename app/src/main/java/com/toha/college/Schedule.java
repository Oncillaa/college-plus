package com.toha.college;

import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.text.TextWatcher;
import android.text.Editable;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.UUID;
import java.util.WeakHashMap;

/** Offline, weekly recurring classes. Monday-first ISO week parity. */
public final class Schedule {
    private Schedule() {}
    private static final String KEY = "lessons";
    private static int PAPER, INSET, EDGE, TEXT, MUTED, MINT, INK, PINK;
    private static void colors(Context c) {
        Ui.load(c);
        PAPER=Ui.SURFACE; INSET=Ui.SURFACE2; EDGE=Ui.LINE; TEXT=Ui.INK;
        MUTED=Ui.MUTED; MINT=Ui.ACCENT; INK=Ui.DARK; PINK=Ui.ALERT;
    }
    private static int dialogTheme(){
        return Color.red(Ui.BG)>140 ? AlertDialog.THEME_DEVICE_DEFAULT_LIGHT : AlertDialog.THEME_DEVICE_DEFAULT_DARK;
    }
    private static final Locale RU = new Locale("ru","RU");
    private static final String[] SHORT={"Пн","Вт","Ср","Чт","Пт","Сб","Вс"};
    private static final String[] DAYS={"Понедельник","Вторник","Среда","Четверг","Пятница","Суббота","Воскресенье"};
    private static final String[] WKEY={"all","odd","even"};
    private static final String[] WTEXT={"Каждую неделю","По нечётным неделям","По чётным неделям"};
    private static final WeakHashMap<MainActivity,State> S = new WeakHashMap<>();
    private static class State { Calendar selected=now(); String drawnDay=""; boolean weekView; }
    static void openDay(MainActivity a,Calendar date) {
        State s=S.get(a);if(s==null){s=new State();S.put(a,s);}Calendar c=now();
        c.set(date.get(Calendar.YEAR),date.get(Calendar.MONTH),date.get(Calendar.DAY_OF_MONTH));s.weekView=false;s.selected=c;a.tab("schedule");
    }
    private static void select(MainActivity a,State s,Calendar d){s.selected=d;s.weekView=false;a.refresh();}

    private static Calendar now(){
        Calendar c=new GregorianCalendar(RU); c.setFirstDayOfWeek(Calendar.MONDAY);
        c.setMinimalDaysInFirstWeek(4); c.set(Calendar.HOUR_OF_DAY,12); c.set(Calendar.MINUTE,0);
        c.set(Calendar.SECOND,0); c.set(Calendar.MILLISECOND,0); return c;
    }
    private static int day(Calendar c){return (c.get(Calendar.DAY_OF_WEEK)+5)%7+1;}
    private static boolean odd(Calendar c){return c.get(Calendar.WEEK_OF_YEAR)%2==1;}
    private static Calendar moved(Calendar c,int days){Calendar a=(Calendar)c.clone(); a.add(Calendar.DAY_OF_MONTH,days);return a;}
    private static Calendar monday(Calendar c){return moved(c,1-day(c));}
    private static boolean same(Calendar a,Calendar b){return a.get(Calendar.YEAR)==b.get(Calendar.YEAR)&&a.get(Calendar.DAY_OF_YEAR)==b.get(Calendar.DAY_OF_YEAR);}
    private static String fmt(Calendar c,String p){return new SimpleDateFormat(p,RU).format(c.getTime());}
    private static String recurrence(String w){return "odd".equals(w)?WTEXT[1]:"even".equals(w)?WTEXT[2]:WTEXT[0];}
    private static boolean shows(JSONObject j,Calendar d){
        String w=j.optString("week","all");return j.optInt("day")==day(d)&&("all".equals(w)||(odd(d)?"odd":"even").equals(w));
    }
    private static int dp(Context c,float d){return (int)(c.getResources().getDisplayMetrics().density*d+.5f);}
    private static void pad(View v,int x,int y){v.setPadding(dp(v.getContext(),x),dp(v.getContext(),y),dp(v.getContext(),x),dp(v.getContext(),y));}
    private static GradientDrawable bg(Context c,int fill,int outline,int rad){
        GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(c,rad)); if(outline!=0)g.setStroke(dp(c,1),outline); return g;
    }
    private static LinearLayout col(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private static LinearLayout row(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private static TextView txt(Context c,String s,int size,int color,boolean bold){
        TextView t=new TextView(c);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setIncludeFontPadding(true);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;
    }
    private static TextView ctl(Context c,String s,boolean solid,Runnable action){
        TextView t=txt(c,s,14,solid?INK:MINT,true);t.setGravity(Gravity.CENTER);pad(t,10,5);t.setMinHeight(dp(c,44));
        t.setBackground(bg(c,solid?MINT:INSET,solid?0:EDGE,13));t.setFocusable(true);t.setOnClickListener(v->action.run());return t;
    }
    private static LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,-2,1);}
    private static void gap(LinearLayout l,int n){
        View v=new View(l.getContext());boolean h=l.getOrientation()==LinearLayout.HORIZONTAL;
        l.addView(v,new LinearLayout.LayoutParams(h?dp(l.getContext(),n):1,h?1:dp(l.getContext(),n)));
    }
    private static LinearLayout card(LinearLayout l,int margin){
        Context c=l.getContext();LinearLayout x=col(c);pad(x,16,14);x.setBackground(bg(c,PAPER,EDGE,19));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(c,margin);l.addView(x,lp);return x;
    }
    private static void adjust(State s,int n,MainActivity a){s.selected=moved(s.selected,n);a.refresh();}
    private static int minute(String x){
        if(x==null||!x.matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]"))return -1;
        return Integer.parseInt(x.substring(0,2))*60+Integer.parseInt(x.substring(3));
    }

    private static TextView mono(Context c,String value,int size,int tint) {
        TextView t=txt(c,value,size,tint,false); t.setTypeface(Typeface.MONOSPACE);
        t.setIncludeFontPadding(false); return t;
    }
    private static TextView title(Context c,String value,int size){
        TextView t=txt(c,value,size,TEXT,false);
        t.setTypeface(Typeface.create("serif",Typeface.NORMAL)); return t;
    }
    private static String roomText(String room){
        return room.isEmpty()?"":("с/з".equals(room)?"Спортзал":"Ауд. "+room);
    }
    private static String mark(String name){
        String n=name.toLowerCase(RU);
        if(n.contains("матем"))return "π"; if(n.contains("информ"))return "{ }";
        if(n.contains("физик"))return "φ"; if(n.contains("хими"))return "H";
        if(n.contains("англ"))return "Aa"; if(n.contains("русск")||n.contains("литер"))return "Я";
        return n.isEmpty()?"·":n.substring(0,1).toUpperCase(RU);
    }
    private static int subjectInk(String name){
        return new int[]{Ui.ACCENT,Ui.VIOLET,Ui.ALERT}[Math.floorMod(name.hashCode(),3)];
    }
    private static void showImport(MainActivity a) {
        new AlertDialog.Builder(a,dialogTheme()).setTitle("Добавить расписание группы?")
            .setMessage("Будут добавлены занятия группы "+ScheduleSeed.GROUP+" с понедельника по субботу. Чётные и нечётные недели уже отмечены.")
            .setNegativeButton("Отмена",null).setPositiveButton("Добавить",(d,w)->{
                if(Store.items(a,KEY).length()!=0){Toast.makeText(a,"Расписание уже заполнено",Toast.LENGTH_SHORT).show();return;}
                Store.save(a,KEY,ScheduleSeed.data()); a.refresh();
            }).show();
    }
    public static void render(MainActivity a, LinearLayout body) {
        colors(a);
        State temp=S.get(a);if(temp==null){temp=new State();S.put(a,temp);} final State s=temp;
        Calendar selected=s.selected, mon=monday(selected), today=now();
        boolean compact=ThemePrefs.compact(a);
        String selectedKey=fmt(selected,"yyyy-MM-dd")+(s.weekView?"#week":"#day");
        boolean dayChanged=!s.drawnDay.isEmpty()&&!s.drawnDay.equals(selectedKey);
        s.drawnDay=selectedKey;
        JSONArray raw=Store.items(a,KEY);
        WeekOverview.Plan plan=new WeekOverview.Plan(raw);int[] counts=new int[7];
        ArrayList<JSONObject> visible=plan.on(selected);for(int i=0;i<7;i++)counts[i]=plan.on(moved(mon,i)).size();
        LinearLayout banner=row(a);body.addView(banner);banner.addView(title(a,"Расписание",33),weight());
        TextView search=ctl(a,"Поиск",false,()->search(a,s,plan));search.setContentDescription("Найти пару по предмету, преподавателю или аудитории");banner.addView(search);
        gap(body,compact?4:9);
        LinearLayout calendar=col(a);pad(calendar,10,9);calendar.setBackground(bg(a,PAPER,EDGE,13));body.addView(calendar);
        LinearLayout week=row(a);calendar.addView(week);
        LinearLayout cap=col(a);week.addView(cap,weight());pad(cap,4,0);
        Calendar sun=moved(mon,6);
        cap.addView(txt(a,fmt(mon,mon.get(Calendar.MONTH)==sun.get(Calendar.MONTH)?"d":"d MMM")+" – "+fmt(sun,"d MMMM"),19,TEXT,true));
        cap.addView(txt(a,(odd(selected)?"Нечётная":"Чётная")+" неделя · № "+selected.get(Calendar.WEEK_OF_YEAR),12,MUTED,false));
        TextView previous=ctl(a,"‹",false,()->adjust(s,-7,a)); previous.setTextSize(25);previous.setContentDescription("Предыдущая неделя");week.addView(previous,new LinearLayout.LayoutParams(dp(a,44),-2));
        gap(week,4);
        TextView next=ctl(a,"›",false,()->adjust(s,7,a)); next.setTextSize(25);next.setContentDescription("Следующая неделя");week.addView(next,new LinearLayout.LayoutParams(dp(a,44),-2));
        gap(calendar,8);
        HorizontalScrollView sc=new HorizontalScrollView(a);sc.setHorizontalScrollBarEnabled(false);sc.setFillViewport(true);calendar.addView(sc);
        LinearLayout days=row(a);sc.addView(days);View active=null;
        for(int i=0;i<7;i++){
            Calendar d=moved(mon,i);boolean on=same(d,selected),current=same(d,today);
            LinearLayout chip=col(a);chip.setGravity(Gravity.CENTER);pad(chip,2,4);
            chip.setBackground(bg(a,on?MINT:PAPER,current&&!on?MINT:0,9));
            TextView dow=txt(a,SHORT[i],11,on?INK:MUTED,false);chip.addView(dow);
            chip.addView(mono(a,Integer.toString(d.get(Calendar.DAY_OF_MONTH)),17,on?INK:TEXT));
            gap(chip,4);
            View dot=new View(a); dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            dot.setBackground(bg(a,counts[i]>0?(on?INK:MINT):Color.TRANSPARENT,0,2));chip.addView(dot,new LinearLayout.LayoutParams(dp(a,counts[i]>0?8:3),dp(a,3)));
            chip.setFocusable(true);chip.setSelected(on);chip.setContentDescription(DAYS[i]+", "+fmt(d,"d MMMM")+", занятий: "+counts[i]+(current?", сегодня":"")+(on?", выбрано":""));
            chip.setOnClickListener(v->{if(s.weekView||!same(s.selected,d))select(a,s,d);});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(a,34),-2,1);if(i>0)lp.leftMargin=dp(a,2);days.addView(chip,lp);if(on)active=chip;
        }
        final View activeChip=active;if(activeChip!=null)sc.post(()->{int right=activeChip.getRight();if(right>sc.getWidth())sc.scrollTo(right-sc.getWidth(),0);});
        gap(calendar,7);LinearLayout modes=row(a);calendar.addView(modes);
        TextView dayMode=ctl(a,"День",!s.weekView,()->{if(s.weekView){s.weekView=false;a.refresh();}});
        dayMode.setSelected(!s.weekView);modes.addView(dayMode,weight());gap(modes,4);
        TextView weekMode=ctl(a,"Неделя",s.weekView,()->{if(!s.weekView){s.weekView=true;a.refresh();}});
        weekMode.setSelected(s.weekView);modes.addView(weekMode,weight());gap(modes,4);
        modes.addView(ctl(a,"Сегодня",false,()->select(a,s,now())),weight());
        gap(body,compact?12:19);
        LinearLayout sheet=col(a);body.addView(sheet);
        if(s.weekView){weekPanel(a,s,sheet,mon,plan,compact);if(dayChanged)Ui.animateIn(sheet);gap(body,12);return;}
        if(same(selected,today)&&plan.size>0)livePanel(a,sheet,plan);
        LinearLayout head=row(a);sheet.addView(head);LinearLayout hd=col(a);head.addView(hd,weight());
        hd.addView(title(a,DAYS[day(selected)-1],25));hd.addView(txt(a,fmt(selected,"d MMMM"),13,MUTED,false));
        head.addView(ctl(a,"+ Пара",true,()->editor(a,s,null)));
        if(visible.isEmpty()){
            LinearLayout empty=card(sheet,12);empty.addView(title(a,raw.length()==0?"Чистое расписание":"День без пар",22));gap(empty,3);
            empty.addView(txt(a,raw.length()==0?"Добавь занятия вручную или возьми расписание с листа.":"На выбранный день занятия не записаны.",14,MUTED,false));
            if(raw.length()==0){gap(empty,10);empty.addView(ctl(a,"Расписание "+ScheduleSeed.GROUP,false,()->showImport(a)));}
        }
        int lastEnd=-1;
        for(JSONObject item:visible){
            int start=minute(item.optString("start")),end=minute(item.optString("end")); String subject=item.optString("subject");
            if(lastEnd>=0&&start>lastEnd&&!compact){
                TextView rest=txt(a,"Перерыв · "+(start-lastEnd)+" мин",12,MUTED,false);
                rest.setPadding(dp(a,10),dp(a,3),0,0);sheet.addView(rest);
            }
            lastEnd=Math.max(lastEnd,end);
            LinearLayout ticket=row(a);Ui.act(ticket,PAPER,12,false,v->editor(a,s,item));pad(ticket,compact?8:12,compact?8:13);
            LinearLayout.LayoutParams tlp=new LinearLayout.LayoutParams(-1,-2);tlp.topMargin=dp(a,compact?5:7);sheet.addView(ticket,tlp);
            LinearLayout clock=col(a);clock.setGravity(Gravity.CENTER_HORIZONTAL);ticket.addView(clock);
            clock.addView(mono(a,item.optString("start"),15,TEXT));gap(clock,3);clock.addView(mono(a,item.optString("end"),12,MUTED));
            gap(ticket,compact?7:10);View strip=new View(a);int tint=subjectInk(subject);strip.setBackground(bg(a,tint,0,2));
            ticket.addView(strip,new LinearLayout.LayoutParams(dp(a,3),dp(a,compact?30:42)));gap(ticket,compact?8:12);
            LinearLayout info=col(a);ticket.addView(info,weight()); info.addView(txt(a,subject,compact?16:18,TEXT,true));
            String room=roomText(item.optString("room","")), teacher=item.optString("teacher","");
            if(!room.isEmpty()||!teacher.isEmpty()){info.addView(txt(a,room+(room.isEmpty()||teacher.isEmpty()?"":" · ")+teacher,13,MUTED,false));}
            String w=item.optString("week","all");if(!"all".equals(w)){info.addView(txt(a,recurrence(w),11,MUTED,false));}
            if(!compact&&ThemePrefs.pictures(a)){
                gap(ticket,5); TextView seal=mono(a,mark(subject),14,tint); seal.setGravity(Gravity.CENTER);
                seal.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);seal.setBackground(bg(a,INSET,0,7));
                ticket.addView(seal,new LinearLayout.LayoutParams(dp(a,28),dp(a,28)));
            }
            ticket.setContentDescription(subject+", "+item.optString("start")+" – "+item.optString("end")+(room.isEmpty()?"":", "+room)+(teacher.isEmpty()?"":", "+teacher)+", "+recurrence(w)+". Изменить пару");
        }
        if(dayChanged)Ui.animateIn(sheet);
        gap(body,12);
    }

    private static String countText(int n){
        int last=n%10,h=n%100;return n+" "+(last==1&&h!=11?"пара":last>=2&&last<=4&&(h<12||h>14)?"пары":"пар");
    }
    private static String remaining(int n){
        if(n<60)return n+" мин";return n/60+" ч"+(n%60==0?"":" "+n%60+" мин");
    }
    private static void weekPanel(MainActivity a,State s,LinearLayout sheet,Calendar mon,WeekOverview.Plan plan,boolean compact){
        int total=0;for(int i=0;i<7;i++)total+=plan.on(moved(mon,i)).size();
        LinearLayout hd=row(a);sheet.addView(hd);LinearLayout caption=col(a);hd.addView(caption,weight());
        caption.addView(title(a,"Вся неделя",25));caption.addView(txt(a,countText(total)+" · "+fmt(mon,"d MMM")+" – "+fmt(moved(mon,6),"d MMM"),13,MUTED,false));
        hd.addView(ctl(a,"+ Пара",true,()->editor(a,s,null)));
        if(plan.size==0){gap(sheet,8);sheet.addView(ctl(a,"Загрузить расписание "+ScheduleSeed.GROUP,false,()->showImport(a)));}
        for(int i=0;i<7;i++){
            Calendar d=moved(mon,i);ArrayList<JSONObject> items=plan.on(d);boolean today=same(d,now());
            LinearLayout box=col(a);Ui.act(box,PAPER,14,false,v->select(a,s,d));pad(box,12,compact?8:11);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(a,compact?5:8);sheet.addView(box,lp);
            LinearLayout head=row(a);box.addView(head);LinearLayout name=col(a);head.addView(name,weight());
            name.addView(txt(a,DAYS[i]+", "+fmt(d,"d MMM"),16,today?MINT:TEXT,true));
            head.addView(mono(a,items.isEmpty()?"—":Integer.toString(items.size()),14,MUTED));gap(head,8);
            head.addView(txt(a,"›",19,MINT,true));box.setContentDescription(DAYS[i]+", "+fmt(d,"d MMMM")+", "+countText(items.size())+". Открыть день");
            // Focusable children take TalkBack through the actual schedule; the parent remains the day action.
            box.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            if(items.isEmpty()){box.addView(txt(a,"Пар нет",13,MUTED,false));continue;}
            int limit=Math.min(items.size(),6);
            StringBuilder description=new StringBuilder(DAYS[i]+", "+fmt(d,"d MMMM")+", "+countText(items.size()));
            for(int j=0;j<limit;j++){
                JSONObject x=items.get(j);gap(box,compact?3:5);LinearLayout line=row(a);box.addView(line);
                TextView stamp=mono(a,x.optString("start"),12,MINT);line.addView(stamp);gap(line,7);
                String sub=x.optString("subject"),room=roomText(x.optString("room",""));
                TextView detail=txt(a,sub+(room.isEmpty()?"":" · "+room),13,TEXT,false);line.addView(detail,weight());
                description.append("; ").append(x.optString("start")).append(" ").append(sub).append(" ").append(room);
            }
            if(items.size()>limit){int rest=items.size()-limit;box.addView(txt(a,"Ещё "+countText(rest)+" · открыть день",12,MUTED,false));}
            box.setContentDescription(description+". Открыть день");
        }
    }

    /** Updates only its own labels while attached; never rebuilds or scrolls the screen on a timer. */
    private static void livePanel(MainActivity a,LinearLayout sheet,WeekOverview.Plan plan){
        LinearLayout box=card(sheet,0);TextView label=mono(a,"",11,MINT);box.addView(label);gap(box,5);
        TextView name=txt(a,"",17,TEXT,true),meta=txt(a,"",13,MUTED,false);box.addView(name);box.addView(meta);
        ProgressBar bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);
        bar.setProgressTintList(ColorStateList.valueOf(MINT));bar.setProgressBackgroundTintList(ColorStateList.valueOf(EDGE));
        LinearLayout.LayoutParams param=new LinearLayout.LayoutParams(-1,dp(a,5));param.topMargin=dp(a,6);box.addView(bar,param);
        Calendar selected=now();Runnable draw=new Runnable(){public void run(){
            Calendar time=WeekOverview.iso(Calendar.getInstance());
            if(!same(selected,time)){box.setVisibility(View.GONE);return;}
            WeekOverview.Moment m=plan.at(time);if(m==null){box.setVisibility(View.GONE);return;}box.setVisibility(View.VISIBLE);
            JSONObject item=m.entry.lesson;String room=roomText(item.optString("room","")),start=item.optString("start"),end=item.optString("end");
            String tag=m.live?"СЕЙЧАС · ДО КОНЦА "+remaining(m.minutes):same(m.date,time)?"ДАЛЬШЕ · ЧЕРЕЗ "+remaining(m.minutes):"СЛЕДУЮЩАЯ ПАРА · "+fmt(m.date,"EEE, d MMM");
            label.setText(tag.toUpperCase(RU));name.setText(item.optString("subject"));meta.setText(start+" – "+end+(room.isEmpty()?"":" · "+room));
            bar.setVisibility(m.live?View.VISIBLE:View.GONE);if(m.live){bar.setProgress(m.progress);bar.setContentDescription("Прошло "+m.progress+" процентов пары");}
        }};
        draw.run();
        Runnable tick=new Runnable(){public void run(){if(!box.isAttachedToWindow())return;draw.run();if(box.getVisibility()==View.VISIBLE)box.postDelayed(this,60020L-System.currentTimeMillis()%60000L);}};
        box.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){v.removeCallbacks(tick);v.post(tick);}
            public void onViewDetachedFromWindow(View v){v.removeCallbacks(tick);}
        });
        if(box.isAttachedToWindow())box.post(tick);
        gap(sheet,10);
    }

    /** Semester-independent, local search over each recurrence rule exactly once. */
    private static void search(MainActivity a,State s,WeekOverview.Plan plan){
        LinearLayout form=col(a);pad(form,14,8);form.setFocusableInTouchMode(true);
        EditText q=new EditText(a);q.setSingleLine(true);q.setTextSize(15);q.setTextColor(TEXT);q.setHintTextColor(MUTED);
        q.setHint("Предмет, преподаватель или аудитория");q.setContentDescription("Запрос: предмет, преподаватель или аудитория");
        q.setInputType(InputType.TYPE_CLASS_TEXT);q.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});
        q.setBackground(bg(a,INSET,EDGE,10));pad(q,10,6);q.setMinHeight(dp(a,48));form.addView(q);
        gap(form,4);Spinner filter=new Spinner(a);String[] options={"Любая неделя","Чётная неделя","Нечётная неделя"};
        ArrayAdapter<String> filters=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,options);
        filters.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);filter.setAdapter(filters);filter.setContentDescription("Чётность недели");form.addView(filter);
        TextView msg=txt(a,"",13,MUTED,false);form.addView(msg);gap(form,3);
        ListView list=new ListView(a);list.setDividerHeight(dp(a,1));list.setCacheColorHint(Color.TRANSPARENT);int h=a.getResources().getDisplayMetrics().heightPixels;
        form.addView(list,new LinearLayout.LayoutParams(-1,Math.max(dp(a,85),Math.min(dp(a,320),h/3))));
        ArrayList<JSONObject> hits=new ArrayList<>();String[] weeks={"any","even","odd"};
        ArrayAdapter<JSONObject> adapter=new ArrayAdapter<JSONObject>(a,android.R.layout.simple_list_item_1,hits){
            @Override public View getView(int pos,View recycled,ViewGroup parent){
                JSONObject j=getItem(pos);LinearLayout item=col(a);pad(item,3,7);item.setMinimumHeight(dp(a,54));
                int weekday=j.optInt("day",1)-1;String detail=SHORT[weekday]+" · "+j.optString("start")+" – "+j.optString("end");
                String room=roomText(j.optString("room","")),teacher=j.optString("teacher","");
                item.addView(txt(a,j.optString("subject"),16,TEXT,true));item.addView(txt(a,detail+(room.isEmpty()?"":" · "+room),13,MUTED,false));
                String repeats=recurrence(j.optString("week","all"));item.addView(txt(a,repeats+(teacher.isEmpty()?"":" · "+teacher),12,MUTED,false));return item;
            }
        };
        list.setAdapter(adapter);
        Runnable update=()->{int i=filter.getSelectedItemPosition();String week=i>=0&&i<3?weeks[i]:"any";hits.clear();
            hits.addAll(plan.search(q.getText().toString(),week));adapter.notifyDataSetChanged();
            msg.setText(hits.isEmpty()?"Совпадений нет. Попробуй другую неделю или часть названия.":"Найдено: "+hits.size()+". Нажми, чтобы открыть пару.");};
        q.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence t,int a,int c,int f){}public void onTextChanged(CharSequence t,int a,int b,int c){update.run();}public void afterTextChanged(Editable e){}});
        filter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> v,View row,int pos,long id){update.run();}public void onNothingSelected(AdapterView<?> v){}});
        update.run();AlertDialog dlg=new AlertDialog.Builder(a,dialogTheme()).setTitle("Поиск по расписанию").setView(form).setNegativeButton("Закрыть",null).create();
        list.setOnItemClickListener((parent,view,pos,id)->{
            if(pos<0||pos>=hits.size())return;JSONObject j=hits.get(pos);int i=filter.getSelectedItemPosition();Calendar date=WeekOverview.Plan.occurrence(j,s.selected,i>=0&&i<3?weeks[i]:"any");
            if(date==null)return;dlg.dismiss();select(a,s,date);editor(a,s,j);
        });
        dlg.show();if(dlg.getWindow()!=null)dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
    }

    private static TextView label(Context c,String s){return txt(c,s,13,MUTED,true);}
    private static EditText field(LinearLayout p,String caption,String value,String hint,int max){
        Context c=p.getContext();p.addView(label(c,caption));gap(p,4);EditText e=new EditText(c);e.setSingleLine(true);e.setTextSize(16);e.setText(value);e.setHint(hint);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);e.setBackground(bg(c,INSET,EDGE,10));pad(e,11,7);e.setMinHeight(dp(c,46));e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});p.addView(e);gap(p,10);return e;
    }
    private static TextView choice(LinearLayout p,MainActivity a,String title,String[] choices,int[] at){
        p.addView(label(a,title));gap(p,4);TextView b=txt(a,choices[at[0]]+"   ▾",15,TEXT,true);pad(b,12,8);b.setGravity(Gravity.CENTER_VERTICAL);b.setMinHeight(dp(a,46));b.setBackground(bg(a,INSET,EDGE,10));b.setFocusable(true);p.addView(b);gap(p,10);
        b.setOnClickListener(v->new AlertDialog.Builder(a,dialogTheme()).setTitle(title).setSingleChoiceItems(choices,at[0],(d,i)->{at[0]=i;b.setText(choices[i]+"   ▾");d.dismiss();}).setNegativeButton("Отмена",null).show());return b;
    }
    private static TextView time(LinearLayout p,MainActivity a,String title,String[] val){
        LinearLayout col=col(a);p.addView(col,weight());col.addView(label(a,title));gap(col,4);TextView b=txt(a,val[0],17,MINT,true);b.setGravity(Gravity.CENTER);b.setMinHeight(dp(a,48));b.setBackground(bg(a,INSET,EDGE,10));b.setFocusable(true);b.setContentDescription(title+", "+val[0]);col.addView(b);b.setOnClickListener(v->{int t=Math.max(0,minute(val[0]));new TimePickerDialog(a,dialogTheme(),(view,h,m)->{val[0]=String.format(Locale.ROOT,"%02d:%02d",h,m);b.setText(val[0]);b.setContentDescription(title+", "+val[0]);},t/60,t%60,true).show();});return b;
    }
    private static void editor(MainActivity a,State s,JSONObject old){
        boolean update=old!=null;ScrollView scroll=new ScrollView(a);LinearLayout form=col(a);form.setFocusableInTouchMode(true);pad(form,20,12);scroll.addView(form);
        EditText subject=field(form,"Предмет *",update?old.optString("subject"):"","Например, математика",80);
        int[] day={Math.max(0,Math.min(6,(update?old.optInt("day",day(s.selected)):day(s.selected))-1))};
        String wk=update?old.optString("week","all"):"all";int[] which={"odd".equals(wk)?1:"even".equals(wk)?2:0};
        choice(form,a,"День недели",DAYS,day);
        String[] start={update?old.optString("start","09:00"):"09:00"},end={update?old.optString("end","10:30"):"10:30"};
        LinearLayout timeRow=row(a);form.addView(timeRow);time(timeRow,a,"Начало",start);gap(timeRow,8);time(timeRow,a,"Конец",end);gap(form,10);
        choice(form,a,"Повтор",WTEXT,which);
        form.addView(txt(a,"Чётность считаем по номеру недели года, с понедельника.",12,MUTED,false));gap(form,10);
        EditText room=field(form,"Аудитория",update?old.optString("room"):"","Например, 304",50);
        EditText teacher=field(form,"Преподаватель",update?old.optString("teacher"):"","Необязательно",90);
        form.requestFocus();
        AlertDialog.Builder builder=new AlertDialog.Builder(a,dialogTheme())
            .setTitle(update?"Изменить пару":"Новая пара").setView(scroll).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null);
        if(update)builder.setNeutralButton("Удалить",null);AlertDialog dialog=builder.create();dialog.show();
        if(update){Button del=dialog.getButton(AlertDialog.BUTTON_NEUTRAL);del.setTextColor(PINK);del.setOnClickListener(v->new AlertDialog.Builder(a,dialogTheme()).setTitle("Удалить пару?").setMessage("«"+old.optString("subject")+"» исчезнет из повторяющегося расписания.").setNegativeButton("Оставить",null).setPositiveButton("Удалить",(dd,ii)->{
                    JSONArray left=without(a,old.optString("id"));Store.save(a,KEY,left);dialog.dismiss();a.refresh();
                }).show());}
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String name=subject.getText().toString().trim();if(name.isEmpty()){subject.setError("Укажи название предмета");subject.requestFocus();return;}
            int from=minute(start[0]),to=minute(end[0]);if(from<0||to<=from){Toast.makeText(a,"Конец пары должен быть позже начала",Toast.LENGTH_LONG).show();return;}
            try{
                JSONObject record=new JSONObject();record.put("id",update?old.optString("id"):UUID.randomUUID().toString());record.put("day",day[0]+1);record.put("week",WKEY[which[0]]);record.put("start",start[0]);record.put("end",end[0]);record.put("subject",name);
                record.put("room",room.getText().toString().trim());record.put("teacher",teacher.getText().toString().trim());
                JSONArray data=update?without(a,old.optString("id")):Store.items(a,KEY);data.put(record);Store.save(a,KEY,data);
                s.weekView=false;s.selected=moved(monday(s.selected),day[0]);if(!shows(record,s.selected)){for(int i=0;i<2&&!shows(record,s.selected);i++)s.selected=moved(s.selected,7);}
                dialog.dismiss();a.refresh();
            }catch(org.json.JSONException e){Toast.makeText(a,"Не удалось сохранить пару",Toast.LENGTH_SHORT).show();}
        });
    }
    private static JSONArray without(Context a,String id){JSONArray raw=Store.items(a,KEY),out=new JSONArray();for(int i=0;i<raw.length();i++){JSONObject j=raw.optJSONObject(i);if(j!=null&&!id.equals(j.optString("id")))out.put(j);}return out;}
}
