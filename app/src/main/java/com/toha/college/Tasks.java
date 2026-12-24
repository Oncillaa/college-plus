package com.toha.college;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.*;

public final class Tasks {
    private static final Locale RU=new Locale("ru","RU");
    private static final int MATCH=ViewGroup.LayoutParams.MATCH_PARENT, WRAP=ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final String[] FILTERS={"В работе","Готовые","Все"};
    private static final WeakHashMap<MainActivity,Integer> active=new WeakHashMap<>();
    private static final String[] PR={"low","normal","high"}, PR_LABEL={"Без спешки","Обычный","Высокий"};
    private static final WeakHashMap<MainActivity,String> query=new WeakHashMap<>();private static final WeakHashMap<MainActivity,Integer> prFilter=new WeakHashMap<>();
    static void create(MainActivity a){edit(a,null);}
    static void open(MainActivity a,String id){if(id!=null&&find(Store.items(a,"tasks"),id)>=0)edit(a,id);else info(a,"Задание не найдено");}
    static int priority(JSONObject t){String p=t.optString("priority","normal");return p.equals("high")?2:p.equals("low")?0:1;}
    private static String key(String v){return v.toLowerCase(RU).replace('ё','е').trim();}
    static boolean matches(JSONObject t,String query,int wanted){
        if(wanted>=0&&priority(t)!=wanted)return false;String q=key(query);if(q.isEmpty())return true;
        StringBuilder text=new StringBuilder(t.optString("title")).append(' ').append(t.optString("subject")).append(' ').append(t.optString("note"));
        JSONArray steps=t.optJSONArray("subtasks");if(steps!=null)for(int i=0;i<Math.min(32,steps.length());i++){JSONObject x=steps.optJSONObject(i);if(x!=null)text.append(' ').append(x.optString("title"));}
        String hay=key(text.toString());for(String token:q.split("\\s+"))if(!hay.contains(token))return false;return true;
    }
    static JSONArray stepsFrom(String lines,JSONArray old)throws JSONException{
        LinkedHashMap<String,Boolean> states=new LinkedHashMap<>();if(old!=null)for(int i=0;i<old.length();i++){JSONObject r=old.optJSONObject(i);if(r!=null)states.put(key(r.optString("title")),r.optBoolean("done"));}
        JSONArray out=new JSONArray();HashSet<String> seen=new HashSet<>();for(String ln:lines.split("\\r?\\n")){
            String val=ln.trim();if(val.isEmpty())continue;if(out.length()>=32||val.length()>160)throw new IllegalArgumentException("До 32 шагов, не больше 160 знаков в строке.");
            String k=key(val);if(!seen.add(k))throw new IllegalArgumentException("У шагов должны быть разные названия.");
            out.put(new JSONObject().put("title",val).put("done",Boolean.TRUE.equals(states.get(k))));}return out;
    }
    private static String stepText(JSONArray steps){StringBuilder s=new StringBuilder();if(steps!=null)for(int i=0;i<Math.min(32,steps.length());i++){JSONObject p=steps.optJSONObject(i);if(p!=null){if(s.length()>0)s.append('\n');s.append(p.optString("title"));}}return s.toString();}
    private static void quickCheck(MainActivity a,String id){
        JSONArray all=Store.items(a,"tasks");int ix=find(all,id);if(ix<0)return;JSONObject task=all.optJSONObject(ix);JSONArray st=task.optJSONArray("subtasks");if(st==null||st.length()==0)return;
        int n=Math.min(32,st.length());String[] labels=new String[n];boolean[] checked=new boolean[n];for(int i=0;i<n;i++){JSONObject r=st.optJSONObject(i);if(r==null)return;labels[i]=r.optString("title");checked[i]=r.optBoolean("done");}
        new AlertDialog.Builder(a,StudyUi.dialogTheme()).setTitle(task.optString("title")).setMultiChoiceItems(labels,checked,(d,j,on)->checked[j]=on).setNegativeButton("Отмена",null).setPositiveButton("Применить",(dlg,w)->{
            JSONArray current=Store.items(a,"tasks");int index=find(current,id);if(index<0)return;JSONArray steps=current.optJSONObject(index).optJSONArray("subtasks");if(steps==null)return;
            Map<String,Boolean> chosen=new HashMap<>();for(int i=0;i<n;i++)chosen.put(key(labels[i]),checked[i]);
            try{for(int j=0;j<steps.length();j++){JSONObject r=steps.optJSONObject(j);if(r!=null&&chosen.containsKey(key(r.optString("title"))))r.put("done",chosen.get(key(r.optString("title"))));}Store.save(a,"tasks",current);a.refresh();}catch(JSONException e){info(a,"Не удалось обновить шаги.");}
        }).show();
    }
    private static void filters(MainActivity a){LinearLayout form=col(a);Ui.pad(form,18,8);String q=query.get(a);int chosen=prFilter.containsKey(a)?prFilter.get(a):-1;
        EditText search=entry(a,"Предмет, задание или шаг",q==null?"":q,120,false);caption(form,"Поиск");block(form,search,3);caption(form,"Приоритет");
        final int[] pick={chosen};String[] opts={"Любой","Без спешки","Обычный","Высокий"};TextView select=action(a,opts[chosen+1]+" ▾",Ui.SURFACE2,Ui.INK,null);block(form,select,4);
        select.setOnClickListener(v->new AlertDialog.Builder(a,StudyUi.dialogTheme()).setTitle("Приоритет").setSingleChoiceItems(opts,pick[0]+1,(d,j)->{pick[0]=j-1;select.setText(opts[j]+" ▾");d.dismiss();}).show());
        new AlertDialog.Builder(a,StudyUi.dialogTheme()).setTitle("Найти задание").setView(form).setPositiveButton("Показать",(d,w)->{query.put(a,search.getText().toString().trim());prFilter.put(a,pick[0]);a.refresh();}).setNegativeButton("Назад",null).setNeutralButton("Сбросить",(d,w)->{query.remove(a);prFilter.remove(a);a.refresh();}).show();
    }
    private static int d(Context c,int v) { return Math.round(v*c.getResources().getDisplayMetrics().density); }
    private static GradientDrawable bg(Context c,int col,int radius,boolean line) {
        GradientDrawable g=new GradientDrawable();g.setColor(col);g.setCornerRadius(d(c,radius));if(line)g.setStroke(d(c,1),Ui.LINE);return g;
    }
    private static TextView label(Context c,String str,int sp,int col,boolean bold) {
        TextView t=new TextView(c);t.setText(str);t.setTextSize(sp);t.setTextColor(col);
        t.setTypeface(Typeface.create("sans-serif"+(bold?"-medium":""),Typeface.NORMAL));t.setGravity(Gravity.CENTER_VERTICAL);return t;
    }
    private static TextView action(Context c,String txt,int fill,int color,View.OnClickListener tap) {
        TextView v=label(c,txt,15,color,true);v.setGravity(Gravity.CENTER);v.setMinHeight(d(c,48));v.setPadding(d(c,15),d(c,6),d(c,15),d(c,6));
        Ui.act(v,fill,13,fill==Ui.ACCENT,tap);return v;
    }
    private static LinearLayout col(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private static void block(LinearLayout p,View v,int gap) {LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(MATCH,WRAP);lp.topMargin=d(p.getContext(),gap);p.addView(v,lp);}
    private static LinearLayout card(Context c) {LinearLayout l=col(c);l.setPadding(d(c,16),d(c,ThemePrefs.compact(c)?10:16),d(c,16),d(c,ThemePrefs.compact(c)?10:16));l.setBackground(bg(c,Ui.SURFACE,18,true));return l;}
    private static String today(){return new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date());}
    private static String friendly(String day,boolean full) {
        long ms=ReminderReceiver.dueMillis(day,"12:00");
        if(ms<=0)return "Без срока";
        return new SimpleDateFormat(full?"d MMMM yyyy":"d MMM",RU).format(new Date(ms));
    }
    private static int find(JSONArray all,String id) {
        for(int i=0;i<all.length();i++){JSONObject t=all.optJSONObject(i);if(t!=null && id.equals(t.optString("id"))) return i;}
        return -1;
    }
    private static String deadline(JSONObject t,String now) {
        String day=t.optString("due");
        if(day.isEmpty())return "Без срока";
        if(now.equals(day))return "На сегодня";
        Calendar c=Calendar.getInstance(); c.add(Calendar.DATE,1);
        String tomorrow=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(c.getTime());
        if(day.equals(tomorrow))return "На завтра";
        return (day.compareTo(now)<0 && !t.optBoolean("done")?"Просрочено · ":"До ")+friendly(day,false);
    }
    private static void info(Context c,String text){Toast.makeText(c,text,Toast.LENGTH_SHORT).show();}
    public static void render(MainActivity a,LinearLayout body) {
        int f=active.containsKey(a)?active.get(a):0;
        String q=query.containsKey(a)?query.get(a):"";int pr=prFilter.containsKey(a)?prFilter.get(a):-1;boolean filtered=pr>=0||!q.isEmpty();
        JSONArray items=Store.items(a,"tasks"); String now=today();int pending=0,late=0;
        List<JSONObject> shown=new ArrayList<>();
        for(int i=0;i<items.length();i++){JSONObject t=items.optJSONObject(i);if(t==null)continue;boolean done=t.optBoolean("done");String day=t.optString("due");
            if(!done){pending++;if(!day.isEmpty()&&day.compareTo(now)<0)late++;}
            if(((f==0&&!done)||(f==1&&done)||f==2)&&matches(t,q,pr))shown.add(t);}
        Collections.sort(shown,new Comparator<JSONObject>() {public int compare(JSONObject x,JSONObject y){
            boolean xd=x.optBoolean("done"),yd=y.optBoolean("done");if(xd!=yd)return xd?1:-1;
            String sx=x.optString("due"),sy=y.optString("due");int date=(sx.isEmpty()?"9999":sx).compareTo(sy.isEmpty()?"9999":sy);
            int ranked=priority(y)-priority(x);return date!=0?date:ranked!=0?ranked:x.optString("title").compareToIgnoreCase(y.optString("title"));}});
        StudyUi.heading(a,body,"Задания",late>0?"Срок прошёл: "+late:pending>0?"Открыто: "+pending:"Список дел для учёбы");
        block(body,action(a,"+   Добавить задание",Ui.ACCENT,Ui.DARK,v->edit(a,null)),0);
        HorizontalScrollView hs=new HorizontalScrollView(a);hs.setHorizontalScrollBarEnabled(false);
        LinearLayout filters=new LinearLayout(a); hs.addView(filters);
        for(int i=0;i<FILTERS.length;i++){final int ix=i;TextView b=action(a,FILTERS[i]+"  "+(i==0?pending:i==1?items.length()-pending:items.length()),f==i?Ui.INK:Ui.SURFACE2,f==i?Ui.BG:Ui.MUTED,
                v->{active.put(a,ix);a.refresh();}); b.setSelected(f==i);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(WRAP,WRAP);p.rightMargin=d(a,6);filters.addView(b,p);}
        block(body,hs,12);
        if(items.length()>0||filtered){TextView search=action(a,filtered?("Поиск: "+(q.isEmpty()?"все слова":q)+(pr<0?"":" · "+PR_LABEL[pr])+"  ▾"):"Найти или отфильтровать  ▾",Ui.BG,filtered?Ui.ACCENT:Ui.MUTED,v->filters(a));search.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);android.text.TextUtils.TruncateAt end=android.text.TextUtils.TruncateAt.END;search.setSingleLine(true);search.setEllipsize(end);block(body,search,1);}

        if(shown.isEmpty()){
            String h=filtered?"Ничего не найдено":f==1?"Пока ничего не сдано":pending==0&&items.length()>0?"Всё сдано":"Заданий пока нет";
            String hint=filtered?"Измени слова поиска, приоритет или вкладку.":f==1?"Отметь готовую работу в списке.":pending==0&&items.length()>0?"Выполненные работы лежат во вкладке «Готовые».":"Добавь первую работу и выбери, когда её сдавать.";
            StudyUi.illustratedEmpty(a,body,"tasks",h,hint);return;}
        String lastGroup=null;
        for(JSONObject t:shown) {
            final String id=t.optString("id");final boolean done=t.optBoolean("done");String day=t.optString("due"),subject=t.optString("subject");
            String group=done?"Сдано":day.isEmpty()?"Без срока":day.compareTo(now)<0?"Просрочено":day.equals(now)?"Сегодня":"Предстоит";
            if(!group.equals(lastGroup)){StudyUi.section(a,body,group);lastGroup=group;}
            LinearLayout tile=card(a), line=Ui.row(a);
            String dueLabel=day.isEmpty()?"Без срока":friendly(day,false);
            int color=done?Ui.MUTED:!day.isEmpty()&&day.compareTo(now)<0?Ui.ALERT:Ui.ACCENT;
            TextView date=label(a,dueLabel.toUpperCase(RU),11,color,true);date.setLetterSpacing(.08f);line.addView(date);
            if(!subject.isEmpty()){TextView sub=label(a,"  /  "+subject,13,Ui.MUTED,false);line.addView(sub,new LinearLayout.LayoutParams(0,WRAP,1));}
            if(priority(t)!=1){TextView tag=label(a,(priority(t)==2?"↑ ":"↓ ")+PR_LABEL[priority(t)],12,priority(t)==2?Ui.ALERT:Ui.MUTED,true);tag.setPadding(d(a,5),0,0,0);line.addView(tag);}
            block(tile,line,0);
            TextView tt=label(a,t.optString("title"),ThemePrefs.compact(a)?18:21,Ui.INK,true);
            if(done)tt.setPaintFlags(tt.getPaintFlags()|android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            block(tile,tt,4);
            String n=t.optString("note");if(!n.isEmpty()){TextView sub=label(a,n,14,Ui.MUTED,false);sub.setMaxLines(2);sub.setEllipsize(android.text.TextUtils.TruncateAt.END);block(tile,sub,5);}
            if(t.optBoolean("remind")&&!done){String tm=t.optString("remindTime",ReminderReceiver.DEFAULT_TIME);String desc=ReminderReceiver.permitted(a)
                    ? "Напомнить в "+tm : "Уведомления выключены";block(tile,label(a,desc,13,Ui.MUTED,false),5);}
            JSONArray steps=t.optJSONArray("subtasks");if(steps!=null&&steps.length()>0){int count=0;for(int z=0;z<Math.min(32,steps.length());z++){JSONObject row=steps.optJSONObject(z);if(row!=null&&row.optBoolean("done"))count++;}
                TextView check=action(a,"Шаги: "+count+" из "+Math.min(32,steps.length())+"  ›",Ui.SURFACE2,Ui.ACCENT,v->quickCheck(a,id));check.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);block(tile,check,7);}
            LinearLayout bar=Ui.row(a);TextView toggle=action(a,done?"Вернуть в работу":"Готово",Ui.SURFACE2,done?Ui.MUTED:Ui.ACCENT,v->toggle(a,id));
            toggle.setContentDescription((done?"Вернуть задание в работу: ":"Отметить выполненным: ")+t.optString("title"));
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(WRAP,WRAP);bp.rightMargin=d(a,8);bar.addView(toggle,bp);
            bar.addView(action(a,"Изменить",Ui.SURFACE2,Ui.INK,v->edit(a,id)),new LinearLayout.LayoutParams(WRAP,WRAP));block(tile,bar,ThemePrefs.compact(a)?5:10);block(body,tile,7);
        }
    }

    private static void toggle(MainActivity a,String id) {
        JSONArray arr=Store.items(a,"tasks");int ix=find(arr,id);if(ix<0)return;JSONObject t=arr.optJSONObject(ix);
        try{t.put("done",!t.optBoolean("done"));}catch(JSONException bad){return;}Store.save(a,"tasks",arr);
        ReminderReceiver.sync(a,t);a.refresh();
    }
    private static EditText entry(Context c,String hint,String value,int max,boolean multi){
        EditText e=new EditText(c);e.setTextColor(Ui.INK);e.setHintTextColor(Ui.MUTED);e.setTextSize(16);e.setHint(hint);
        e.setSingleLine(!multi);
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|(multi?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0));
        if(multi){e.setMinLines(2);e.setMaxLines(6);}e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        e.setBackground(bg(c,Ui.SURFACE2,10,true));e.setPadding(d(c,12),d(c,10),d(c,12),d(c,10));e.setText(value);return e;
    }
    private static void caption(LinearLayout c,String s){block(c,label(c.getContext(),s,13,Ui.MUTED,true),12);}
    private static boolean canAsk(MainActivity a){return Build.VERSION.SDK_INT>=33&&a.checkSelfPermission(ReminderReceiver.PERMISSION)!=PackageManager.PERMISSION_GRANTED;}
    private static void settings(MainActivity a){
        try {
            Intent i=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,a.getPackageName());
            a.startActivity(i);
        } catch(Exception ignored) { info(a,"Разреши уведомления в настройках приложения."); }
    }
    private static void edit(MainActivity a,String id) {
        JSONArray original=Store.items(a,"tasks");int index=id==null?-1:find(original,id);
        if(id!=null&&index<0)return; JSONObject src=index<0?new JSONObject():original.optJSONObject(index);
        ScrollView scroll=new ScrollView(a);LinearLayout form=col(a);int pad=d(a,18);form.setPadding(pad,0,pad,d(a,12));scroll.addView(form);
        caption(form,"Что нужно сделать");EditText title=entry(a,"Например, решить задачи 1–5",src.optString("title"),160,false);block(form,title,4);
        caption(form,"Предмет · необязательно");EditText subject=entry(a,"Например, математика",src.optString("subject"),80,false);block(form,subject,4);
        caption(form,"Дата сдачи");final String[] day={src.optString("due",today())};if(ReminderReceiver.dueMillis(day[0],"12:00")<=0)day[0]=today();
        TextView date=action(a,friendly(day[0],true),Ui.SURFACE2,Ui.INK,null);
        date.setOnClickListener(v->{Calendar cal=Calendar.getInstance();cal.setTimeInMillis(ReminderReceiver.dueMillis(day[0],"12:00"));
            new DatePickerDialog(a,StudyUi.dialogTheme(),(picker,y,m,n)->{day[0]=String.format(Locale.ROOT,"%04d-%02d-%02d",y,m+1,n);date.setText(friendly(day[0],true));},cal.get(Calendar.YEAR),cal.get(Calendar.MONTH),cal.get(Calendar.DAY_OF_MONTH)).show();});block(form,date,4);
        caption(form,"Подробности · необязательно");EditText note=entry(a,"Условия, страница, что принести…",src.optString("note"),2000,true);block(form,note,4);
        final int[] pr={priority(src)};JSONArray initialSteps=src.optJSONArray("subtasks");
        LinearLayout details=col(a);TextView more=action(a,"Приоритет и шаги  ▾",Ui.SURFACE2,Ui.INK,null);block(form,more,9);block(form,details,0);details.setVisibility(initialSteps!=null&&initialSteps.length()>0||pr[0]!=1?View.VISIBLE:View.GONE);
        more.setOnClickListener(v->{boolean open=details.getVisibility()==View.GONE;details.setVisibility(open?View.VISIBLE:View.GONE);more.setText(open?"Приоритет и шаги  ▴":"Приоритет и шаги  ▾");if(open)Ui.animateIn(details);});
        caption(details,"Приоритет");TextView rank=action(a,PR_LABEL[pr[0]]+" ▾",Ui.SURFACE2,Ui.ACCENT,null);block(details,rank,4);
        rank.setOnClickListener(v->new AlertDialog.Builder(a,StudyUi.dialogTheme()).setTitle("Приоритет").setSingleChoiceItems(PR_LABEL,pr[0],(d,i)->{pr[0]=i;rank.setText(PR_LABEL[i]+" ▾");d.dismiss();}).show());
        caption(details,"Чек-лист · один шаг на строку");EditText stepEditor=entry(a,"Прочитать параграф\nРешить примеры",stepText(initialSteps),32*162,true);block(details,stepEditor,4);
        final String[] time={src.optString("remindTime",ReminderReceiver.DEFAULT_TIME)};
        if(ReminderReceiver.dueMillis("2026-03-01",time[0])<0)time[0]=ReminderReceiver.DEFAULT_TIME;
        CheckBox remind=new CheckBox(a);remind.setText("Напомнить в день сдачи");remind.setTextColor(Ui.INK);remind.setMinHeight(d(a,48));
        remind.setTextSize(16);remind.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{Ui.ACCENT,Ui.MUTED}));
        boolean alreadyDone=src.optBoolean("done");remind.setChecked(src.optBoolean("remind"));block(form,remind,7);
        TextView timeBtn=action(a,"Около "+time[0],Ui.SURFACE2,Ui.ACCENT,null);
        timeBtn.setOnClickListener(v->{String[] hhmm=time[0].split(":");int h=Integer.parseInt(hhmm[0]),m=Integer.parseInt(hhmm[1]);
            new TimePickerDialog(a,StudyUi.dialogTheme(),(picker,h2,m2)->{time[0]=String.format(Locale.ROOT,"%02d:%02d",h2,m2);timeBtn.setText("Около "+time[0]);},h,m,true).show();});block(form,timeBtn,1);
        TextView help=label(a,alreadyDone?"Для выполненной работы уведомления не отправляются.":"Время местное. Android может доставить уведомление чуть позже.",13,Ui.MUTED,false);block(form,help,4);
        Runnable vis=()->{timeBtn.setVisibility(remind.isChecked()?View.VISIBLE:View.GONE);help.setVisibility(remind.isChecked()?View.VISIBLE:View.GONE);};vis.run();
        remind.setOnCheckedChangeListener((b,on)->{vis.run();if(on && !alreadyDone){ReminderReceiver.ensureChannel(a);if(canAsk(a)) a.requestPermissions(new String[]{ReminderReceiver.PERMISSION},7373);}});
        AlertDialog.Builder builder=new AlertDialog.Builder(a,StudyUi.dialogTheme()).setTitle(id==null?"Новое задание":"Изменить задание").setView(scroll).setPositiveButton("Сохранить",null).setNegativeButton("Отмена",null);
        if(id!=null)builder.setNeutralButton("Удалить",null);
        AlertDialog dlg=builder.create();dlg.setOnShowListener(x->{
            if(id!=null) dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->
                new AlertDialog.Builder(a,StudyUi.dialogTheme()).setTitle("Удалить задание?").setMessage(src.optString("title")).setNegativeButton("Оставить",null)
                  .setPositiveButton("Удалить",(di,wh)->{JSONArray arr=Store.items(a,"tasks");int ix=find(arr,id);
                      if(ix>=0){arr.remove(ix);Store.save(a,"tasks",arr);ReminderReceiver.cancel(a,id);}dlg.dismiss();a.refresh();}).show());
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String val=title.getText().toString().trim();if(val.isEmpty()){title.setError("Введи название");title.requestFocus();return;}
                JSONArray savedSteps;try{savedSteps=stepsFrom(stepEditor.getText().toString(),initialSteps);}catch(Exception issue){details.setVisibility(View.VISIBLE);stepEditor.setError(issue.getMessage());stepEditor.requestFocus();return;}
                boolean wants=remind.isChecked();
                boolean unchangedPast=id!=null&&src.optBoolean("remind")&&day[0].equals(src.optString("due"))&&time[0].equals(src.optString("remindTime",ReminderReceiver.DEFAULT_TIME));
                if(wants&&!alreadyDone&&!unchangedPast&&ReminderReceiver.dueMillis(day[0],time[0])<=System.currentTimeMillis()){info(a,"Выбери будущее время или выключи напоминание.");return;}
                if(wants&&!alreadyDone&&!ReminderReceiver.permitted(a)){new AlertDialog.Builder(a,StudyUi.dialogTheme()).setTitle("Уведомления выключены").setMessage("Разреши уведомления в настройках Android или сохрани задание без напоминания.").setNegativeButton("Назад",null)
                    .setNeutralButton("Без напоминания",(di,wh)->{remind.setChecked(false);dlg.getButton(AlertDialog.BUTTON_POSITIVE).performClick();})
                    .setPositiveButton("Настройки",(di,wh)->settings(a)).show();return;}
                JSONArray arr=Store.items(a,"tasks");int ix=id==null?-1:find(arr,id);JSONObject t=ix<0?new JSONObject():arr.optJSONObject(ix);
                try {t.put("id",id==null?UUID.randomUUID().toString():id);t.put("title",val);t.put("subject",subject.getText().toString().trim());
                    if(pr[0]!=1||t.has("priority"))t.put("priority",PR[pr[0]]);if(savedSteps.length()>0||t.has("subtasks"))t.put("subtasks",savedSteps);t.put("note",note.getText().toString().trim());t.put("due",day[0]);t.put("done",alreadyDone);t.put("remind",wants);t.put("remindTime",time[0]);if(ix<0)arr.put(t);}
                catch(JSONException e){info(a,"Не удалось сохранить задание");return;}
                Store.save(a,"tasks",arr);if(wants)ReminderReceiver.ensureChannel(a);
                boolean scheduled=ReminderReceiver.sync(a,t);
                if(!scheduled&&wants&&!alreadyDone&&!unchangedPast) info(a,"Задание сохранено. Проверь разрешение на уведомления.");
                if(id==null){active.put(a,0);query.remove(a);prFilter.remove(a);}dlg.dismiss();a.refresh();
            });
        });dlg.show();
    }
}
