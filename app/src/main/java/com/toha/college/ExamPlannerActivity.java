package com.toha.college;

import android.app.*;
import android.content.Context;
import android.os.Bundle;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import static com.toha.college.Ui.*;

/** Personal dates shared with backups; historical grades and practice decks are not modified here. */
public final class ExamPlannerActivity extends JourneyPage {
    private static final String KEY="exam_events";
    private enum Page{LIST,EDIT}
    private Page page=Page.LIST;private boolean finished;private int limit=16;
    private String editId="",initialTitle="",initialSubject="",initialNote="";
    private EditText title,subject,note;private TextView dateButton;private LocalDate date,initialDate,shownDay;
    @Override public void onCreate(Bundle bundle){super.onCreate(bundle);init();
        if(bundle!=null){finished=bundle.getBoolean("finished");limit=Math.max(16,bundle.getInt("limit",16));}
        if(bundle!=null&&bundle.getBoolean("editing")){
            String id=bundle.getString("id","");JSONObject prev=id.isEmpty()?null:find(id);
            if(id.isEmpty()||prev!=null){edit(prev);title.setText(bundle.getString("title",""));subject.setText(bundle.getString("subject",""));note.setText(bundle.getString("note",""));date=parse(bundle.getString("date",""),date);updateDate();return;}
        }list(false);Ui.animateIn(body);
    }
    @Override protected void onResume(){super.onResume();if(page==Page.LIST&&!LocalDate.now().equals(shownDay))list(false);}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putBoolean("finished",finished);b.putInt("limit",limit);b.putBoolean("editing",page==Page.EDIT);
        if(page==Page.EDIT&&title!=null){b.putString("id",editId);b.putString("title",title.getText().toString());b.putString("subject",subject.getText().toString());b.putString("note",note.getText().toString());b.putString("date",date.toString());}}
    @Override public void onBackPressed(){if(page==Page.LIST){super.onBackPressed();return;}
        boolean changed=!initialTitle.contentEquals(title.getText())||!initialSubject.contentEquals(subject.getText())||!initialNote.contentEquals(note.getText())||!initialDate.equals(date);
        if(!changed){list(true);return;}new AlertDialog.Builder(this).setTitle("Оставить изменения?")
            .setMessage("Можно вернуться к редактированию или закрыть форму без сохранения.").setNegativeButton("Продолжить",null)
            .setPositiveButton("Не сохранять",(d,w)->list(true)).show();}
    private static LocalDate parse(String v,LocalDate fallback){try{return LocalDate.parse(v);}catch(Exception e){return fallback;}}
    static String days(long n){long a=Math.abs(n),f=a%10,q=a%100;return a+" "+(q>=11&&q<=14?"дней":f==1?"день":f>=2&&f<=4?"дня":"дней");}
    static String countdown(LocalDate now,LocalDate d){
        long n=ChronoUnit.DAYS.between(now,d);if(n==0)return "Сегодня";if(n==1)return "Завтра";if(n==-1)return "Вчера";return n>0?"Через "+days(n):days(n)+" назад";
    }
    private JSONObject find(String id){JSONArray a=Store.items(this,KEY);for(int i=0;i<a.length();i++){JSONObject j=a.optJSONObject(i);if(j!=null&&id.equals(j.optString("id")))return j;}return null;}
    private void saveEvent(JSONObject row){JSONArray a=Store.items(this,KEY),out=new JSONArray();boolean seen=false;for(int i=0;i<a.length();i++){JSONObject j=a.optJSONObject(i);if(j==null)continue;if(j.optString("id").equals(row.optString("id"))){if(!seen){out.put(row);seen=true;}}else out.put(j);}if(!seen)out.put(row);Store.save(this,KEY,out);}
    private void remove(String id){JSONArray a=Store.items(this,KEY),out=new JSONArray();for(int i=0;i<a.length();i++){JSONObject j=a.optJSONObject(i);if(j!=null&&!id.equals(j.optString("id")))out.put(j);}Store.save(this,KEY,out);}
    private ArrayList<JSONObject> valid(){ArrayList<JSONObject> list=new ArrayList<>();JSONArray a=Store.items(this,KEY);
        for(int i=0;i<a.length();i++){JSONObject j=a.optJSONObject(i);if(j!=null&&!j.optString("id").isEmpty()&&!j.optString("title").trim().isEmpty()&&parse(j.optString("date"),null)!=null)list.add(j);}return list;}
    private void list(boolean transition){
        android.view.View v=getCurrentFocus();if(v!=null){InputMethodManager im=(InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);if(im!=null)im.hideSoftInputFromWindow(v.getWindowToken(),0);}
        page=Page.LIST;body.removeAllViews();dateButton=null;shownDay=LocalDate.now();
        heading("МОЯ УЧЁБА","Экзамены и зачёты","exam");text(body,"Даты сдачи, предметы и план подготовки в одном месте.",14,MUTED,false);
        ArrayList<JSONObject> all=valid(),open=new ArrayList<>(),closed=new ArrayList<>();
        for(JSONObject j:all)(j.optBoolean("done")?closed:open).add(j);
        Comparator<JSONObject> order=Comparator.comparing(o->o.optString("date"));open.sort(order);closed.sort(order.reversed());
        if(!finished){
            JSONObject next=null;int overdue=0;
            for(JSONObject j:open){LocalDate d=parse(j.optString("date"),shownDay);if(d.isBefore(shownDay)){overdue++;continue;}if(next==null)next=j;}
            if(next!=null){final JSONObject item=next;LocalDate d=parse(item.optString("date"),shownDay);LinearLayout hero=plate(body);
                hero.addView(overline(this,"БЛИЖАЙШАЯ СДАЧА",ACCENT));gap(hero,5);text(hero,countdown(shownDay,d),27,INK,true);
                text(hero,item.optString("title"),19,INK,true);text(hero,show(d)+(item.optString("subject").isEmpty()?"":"  ·  "+item.optString("subject")),14,MUTED,false);
                button(hero,"Открыть план",false,()->details(item.optString("id")));}
            if(overdue>0)text(body,"Прошедших дат без отметки о сдаче: "+overdue,14,ALERT,false);
        }
        button(body,"+  Добавить дату",true,()->edit(null));gap(body,11);
        LinearLayout filters=row(this);body.addView(filters);filter(filters,"Предстоит · "+open.size(),false);hgap(filters,7);filter(filters,"Сдано · "+closed.size(),true);
        ArrayList<JSONObject> list=finished?closed:open;
        if(list.isEmpty()){LinearLayout empty=plate(body);text(empty,finished?"Здесь будут завершённые сдачи":"Пока нет дат",19,INK,true);
            text(empty,finished?"Открой экзамен и нажми «Отметить сданным».":"Добавь первую дату, например экзамен по предмету. До сдачи здесь будет виден обратный отсчёт.",14,MUTED,false);}
        for(int i=0;i<Math.min(limit,list.size());i++){JSONObject j=list.get(i);LinearLayout tile=plate(body);LocalDate date=parse(j.optString("date"),shownDay);
            tile.addView(overline(this,finished?"СДАНО":countdown(shownDay,date).toUpperCase(new Locale("ru")),!finished&&date.isBefore(shownDay)?ALERT:ACCENT));gap(tile,3);
            text(tile,j.optString("title"),19,INK,true);text(tile,show(date)+(j.optString("subject").isEmpty()?"":"  ·  "+j.optString("subject")),14,MUTED,false);
            if(!j.optString("note").trim().isEmpty()){TextView excerpt=text(tile,j.optString("note"),14,MUTED,false);excerpt.setMaxLines(2);excerpt.setEllipsize(android.text.TextUtils.TruncateAt.END);}
            act(tile,SURFACE,14,false,x->details(j.optString("id")));
        }
        if(limit<list.size())button(body,"Показать ещё",false,()->{int y=scroll.getScrollY();limit+=16;list(false);scroll.post(()->scroll.scrollTo(0,y));});
        if(transition){scroll.scrollTo(0,0);Ui.animateIn(body);}
    }
    private void filter(LinearLayout f,String s,boolean done){boolean selected=finished==done;TextView v=txt(this,s,14,selected?DARK:INK,true);v.setMinHeight(dp(this,44));v.setGravity(Gravity.CENTER);pad(v,4,8);
        act(v,selected?ACCENT:SURFACE2,10,selected,x->{if(finished!=done){finished=done;limit=16;list(true);}});v.setSelected(selected);f.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    private void details(String id){JSONObject j=find(id);if(j==null){list(false);return;}
        LocalDate d=parse(j.optString("date"),shownDay);LinearLayout layout=col(this);pad(layout,20,9);
        text(layout,show(d)+"  ·  "+(j.optBoolean("done")?"Сдано":countdown(LocalDate.now(),d)),17,ACCENT,true);
        if(!j.optString("subject").isEmpty())text(layout,j.optString("subject"),16,INK,true);
        String plan=j.optString("note");text(layout,plan.isEmpty()?"План подготовки пока не записан.":plan,16,plan.isEmpty()?MUTED:INK,false);
        ScrollView sc=new ScrollView(this);sc.addView(layout);AlertDialog dialog=new AlertDialog.Builder(this).setTitle(j.optString("title")).setView(sc).setNegativeButton("Закрыть",null).create();
        button(layout,j.optBoolean("done")?"Вернуть в предстоящие":"Отметить сданным",true,()->{dialog.dismiss();JSONObject current=find(id);if(current==null){list(true);return;}
            try{boolean n=!current.optBoolean("done");current.put("done",n);saveEvent(current);finished=n;limit=16;list(true);message(n?"Отмечено как сданное":"Возвращено в предстоящие");}catch(JSONException e){message("Не удалось сохранить");}});
        button(layout,"Изменить",false,()->{dialog.dismiss();edit(j);});
        button(layout,"Удалить…",false,()->{dialog.dismiss();new AlertDialog.Builder(this).setTitle("Удалить дату?").setMessage("«"+j.optString("title")+"» и его план подготовки будут удалены.")
            .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(dd,ww)->{remove(id);list(true);message("Дата удалена");}).show();});dialog.show();
    }
    private void edit(JSONObject j){
        if(j==null&&Store.items(this,KEY).length()>=2000){message("Достигнут предел: 2000 событий.");return;}
        page=Page.EDIT;editId=j==null?"":j.optString("id");initialTitle=j==null?"":j.optString("title");initialSubject=j==null?"":j.optString("subject");initialNote=j==null?"":j.optString("note");
        date=initialDate=j==null?LocalDate.now():parse(j.optString("date"),LocalDate.now());
        body.removeAllViews();heading("ЭКЗАМЕНЫ И ЗАЧЁТЫ",j==null?"Новая дата":"Изменить дату","exam");
        LinearLayout f=plate(body);title=field(f,"Название сдачи",initialTitle,100,false);title.setHint("Например, защита проекта");
        subject=field(f,"Предмет · необязательно",initialSubject,100,false);subject.setHint("Название предмета");
        text(f,"Дата сдачи",14,MUTED,false);dateButton=button(f,"",false,()->{DatePickerDialog pick=new DatePickerDialog(this,(pv,y,m,day)->{date=LocalDate.of(y,m+1,day);updateDate();},date.getYear(),date.getMonthValue()-1,date.getDayOfMonth());pick.show();});updateDate();
        gap(f,8);note=field(f,"План подготовки · необязательно",initialNote,1000,true);note.setHint("Что повторить, что взять с собой");
        button(body,"Сохранить дату",true,this::submit);button(body,"Отмена",false,this::onBackPressed);scroll.scrollTo(0,0);Ui.animateIn(body);
    }
    private void updateDate(){if(dateButton!=null)dateButton.setText(show(date)+"   ›");}
    private void submit(){
        String name=title.getText().toString().trim();if(name.isEmpty()){title.setError("Укажи название сдачи");title.requestFocus();return;}
        JSONObject prev=editId.isEmpty()?null:find(editId);
        if(!editId.isEmpty()&&prev==null){message("Эта дата уже удалена.");list(true);return;}
        try{JSONObject j=new JSONObject();j.put("id",editId.isEmpty()?UUID.randomUUID().toString():editId);j.put("title",name);
            j.put("subject",subject.getText().toString().trim());j.put("date",date.toString());j.put("note",note.getText().toString().trim());j.put("done",prev!=null&&prev.optBoolean("done"));
            saveEvent(j);finished=j.optBoolean("done");list(true);message("Дата сохранена");}catch(JSONException e){message("Не удалось сохранить дату");}
    }
}
