package com.toha.college;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.text.TextWatcher;
import android.text.Editable;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import static com.toha.college.Ui.*;

/** Fast local cross-section search. Search does not transmit or modify student data. */
public final class SearchActivity extends Activity {
    private static final String[] KEYS={"lessons","tasks","notes","grades","grade_reports","exam_events","focus_sessions"};
    private static final String[] LABELS={"Расписание","Задание","Конспект","Оценка","Ведомость","Экзамен","Фокус"};
    private static final String[] TABS={"schedule","tasks","notes","grades","grades","home","home"};
    private static final String[] FILTERS={"Всё","Пары","Задачи","Конспекты","Оценки","Экзамены","Фокус"};
    private static final Locale RU=new Locale("ru","RU");
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private EditText query;private LinearLayout root,results,filters;private TextView status;
    private int category=0,generation;private boolean finished;private Runnable pending;
    private static final class Hit {final int type;final String id,title,detail,body;
        Hit(int t,String i,String h,String d,String b){type=t;id=i;title=h;detail=d;body=b;}}
    private static String norm(String text){return (text==null?"":text).toLowerCase(RU).replace('ё','е').trim();}
    private static boolean containsAll(String hay,String[] needles){String n=norm(hay);for(String q:needles)if(!n.contains(q))return false;return true;}
    private static String s(JSONObject j,String key){return j.optString(key,"");}
    private static String join(String... parts){StringBuilder b=new StringBuilder();for(String p:parts)if(p!=null&&!p.trim().isEmpty()){if(b.length()>0)b.append(" · ");b.append(p.trim());}return b.toString();}
    private static String day(int d){return d>=1&&d<=7?new String[]{"Понедельник","Вторник","Среда","Четверг","Пятница","Суббота","Воскресенье"}[d-1]:"";}
    private static String cut(String s,int max){if(s==null)return "";return s.length()>max?s.substring(0,max)+"…":s;}
    private static Hit hit(int type,JSONObject o){
        String id=s(o,"id"),subject=s(o,"subject"),title=s(o,"title"),note=s(o,"note");
        switch(type){
            case 0: return new Hit(type,id,subject,join(day(o.optInt("day")),s(o,"start")+"–"+s(o,"end"),s(o,"room")),join(s(o,"teacher"),"even".equals(s(o,"week"))?"Чётные недели":"odd".equals(s(o,"week"))?"Нечётные недели":"Каждую неделю"));
            case 1:return new Hit(type,id,title,join(subject,s(o,"due"),o.optBoolean("done")?"Готово":"В работе"),note);
            case 2:return new Hit(type,id,title,join(s(o,"date"),o.optBoolean("pinned")?"Закреплено":""),s(o,"text"));
            case 3:return new Hit(type,id,subject,join("Оценка "+s(o,"grade"),s(o,"date")),note);
            case 4: {StringBuilder b=new StringBuilder();JSONArray a=o.optJSONArray("rows");if(a!=null)for(int i=0;i<a.length();i++){JSONObject p=a.optJSONObject(i);if(p!=null)b.append(s(p,"subject")).append(": ").append(s(p,"grade")).append('\n');}return new Hit(type,id,title.isEmpty()?s(o,"month"):title,join("semester".equals(s(o,"kind"))?"Итог семестра":"Месячный итог",s(o,"month")),b.toString());}
            case 5:return new Hit(type,id,title,join(subject,s(o,"date"),o.optBoolean("done")?"Завершён":"Предстоит"),note);
            default:return new Hit(type,id,subject.isEmpty()?"Учебный фокус":subject,join(s(o,"date"),o.optInt("minutes")+" мин"),"");
        }
    }
    private static boolean categoryMatches(int category,int type){return category==0||category==1&&type==0||category==2&&type==1||category==3&&type==2||category==4&&(type==3||type==4)||category==5&&type==5||category==6&&type==6;}
    @Override public void onCreate(Bundle b){super.onCreate(b);Ui.load(this);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        root=col(this);root.setBackgroundColor(BG);root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});setContentView(root);
        LinearLayout page=col(this);pad(page,18,14);root.addView(page,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout top=row(this);TextView back=txt(this,"‹",28,ACCENT,true);back.setGravity(Gravity.CENTER);back.setContentDescription("Назад");act(back,SURFACE,12,false,v->finish());top.addView(back,new LinearLayout.LayoutParams(dp(this,44),dp(this,44)));hgap(top,12);
        LinearLayout copy=col(this);copy.addView(txt(this,"Поиск",30,INK,true));gap(copy,4);copy.addView(txt(this,"Пары, записи и задачи в одном месте",13,MUTED,false));top.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
        if(ThemePrefs.pictures(this)&&getResources().getConfiguration().screenWidthDp>=360&&getResources().getConfiguration().fontScale<=1.2f)top.addView(new CampusArt(this,"search",ACCENT,VIOLET),new LinearLayout.LayoutParams(dp(this,65),dp(this,54)));page.addView(top);gap(page,18);
        query=new EditText(this);query.setSingleLine(true);query.setHint("Например: физика, экзамен, ауд. 118");query.setTextColor(INK);query.setHintTextColor(MUTED);query.setTextSize(15);query.setBackground(bg(this,SURFACE,13));pad(query,14,12);query.setMinimumHeight(dp(this,52));query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);page.addView(query);gap(page,11);
        HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);filters=row(this);hs.addView(filters);page.addView(hs);renderFilters();gap(page,13);
        status=txt(this,"",13,MUTED,true);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);page.addView(status);gap(page,5);
        ScrollView sc=new ScrollView(this);sc.setFillViewport(false);sc.setVerticalScrollBarEnabled(false);results=col(this);sc.addView(results);page.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        query.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){schedule();}public void afterTextChanged(Editable e){}});
        if(b!=null){category=Math.max(0,Math.min(FILTERS.length-1,b.getInt("cat")));query.setText(b.getString("q",""));renderFilters();}else root.setFocusableInTouchMode(true);
        schedule();Ui.animateIn(page);
    }
    private void renderFilters(){filters.removeAllViews();for(int i=0;i<FILTERS.length;i++){final int cat=i;boolean on=category==i;TextView v=txt(this,FILTERS[i],13,on?DARK:MUTED,true);v.setGravity(Gravity.CENTER);pad(v,12,8);v.setMinHeight(dp(this,40));act(v,on?ACCENT:SURFACE,13,on,w->{category=cat;renderFilters();schedule();});filters.addView(v);hgap(filters,7);}}
    private void schedule(){final int ticket=++generation;final String q=query.getText().toString().trim();final int cat=category;if(pending!=null)main.removeCallbacks(pending);pending=()->worker.execute(()->{
        ArrayList<Hit> hits=new ArrayList<>();LinkedHashSet<String> subjects=new LinkedHashSet<>();String[] terms=norm(q).split("\\s+");int matches=0;
        for(int t=0;t<KEYS.length;t++){
            JSONArray a=Store.items(this,KEYS[t]);for(int i=0;i<a.length();i++){
                if(Thread.currentThread().isInterrupted())return;JSONObject o=a.optJSONObject(i);if(o==null)continue;String subject=s(o,"subject");if(!subject.isEmpty()&&subjects.size()<18)subjects.add(subject);
                if(q.isEmpty()||!categoryMatches(cat,t))continue;Hit h=hit(t,o);if(h.title.trim().isEmpty())continue;
                if(containsAll(join(h.title,h.detail,h.body,s(o,"subject")),terms)){matches++;if(hits.size()<75)hits.add(h);}
            }
        }final int amount=matches;main.post(()->{if(finished||ticket!=generation)return;if(q.isEmpty())suggestions(subjects);else show(hits,amount);});
        });main.postDelayed(pending,120);}
    private void suggestions(LinkedHashSet<String> subjects){results.removeAllViews();status.setText("Быстрые разделы");
        tool("Расписание","Пары и аудитории",()->navigate(0,""));tool("Экзамены","Календарь контрольных и зачётов",()->navigate(5,""));tool("Ведомости","Итоги по месяцам и семестрам",()->navigate(4,""));tool("Таймер фокуса","Учебные сессии",()->navigate(6,""));
        if(!subjects.isEmpty()){gap(results,15);results.addView(txt(this,"По предметам",18,INK,true));gap(results,6);for(String subject:subjects){TextView v=txt(this,subject,15,ACCENT,true);pad(v,12,11);act(v,SURFACE,10,false,w->{category=0;renderFilters();query.setText(subject);query.setSelection(query.length());});results.addView(v);gap(results,5);}}
    }
    private void tool(String title,String detail,Runnable go){LinearLayout item=card(this,SURFACE);pad(item,12,12);item.addView(txt(this,title,16,INK,true));gap(item,3);item.addView(txt(this,detail,13,MUTED,false));act(item,SURFACE,12,false,v->go.run());results.addView(item);gap(results,7);}
    private void show(ArrayList<Hit> hits,int count){results.removeAllViews();status.setText(count==0?"Ничего не найдено":count+" совпадений"+(count>hits.size()?" · первые "+hits.size():""));
        for(Hit h:hits){LinearLayout card=card(this,SURFACE);pad(card,13,12);card.addView(overline(this,LABELS[h.type],ACCENT));gap(card,5);card.addView(txt(this,cut(h.title,140),17,INK,true));if(!h.detail.isEmpty()){gap(card,4);card.addView(txt(this,cut(h.detail,180),13,MUTED,false));}if(!h.body.isEmpty()){gap(card,4);TextView body=txt(this,cut(h.body.replace('\n',' '),180),13,MUTED,false);body.setMaxLines(2);body.setEllipsize(android.text.TextUtils.TruncateAt.END);card.addView(body);}act(card,SURFACE,12,false,v->detail(h));results.addView(card);gap(results,8);}
        if(count==0)tool("Попробуй другое слово","Например, название предмета или дату.",()->query.requestFocus());
    }
    private void detail(Hit h){ScrollView sc=new ScrollView(this);LinearLayout box=col(this);pad(box,20,10);sc.addView(box);if(!h.detail.isEmpty()){box.addView(txt(this,h.detail,15,MUTED,false));gap(box,10);}if(!h.body.isEmpty())box.addView(txt(this,h.body,16,INK,false));
        new AlertDialog.Builder(this).setTitle(h.title).setView(sc).setNegativeButton("Назад",null).setPositiveButton(h.type==1||h.type==2?"Открыть запись":"Открыть раздел",(d,w)->navigate(h.type,h.id)).show();}
    private void navigate(int type,String id){Intent i;switch(type){case 4:i=new Intent(this,GradeReportsActivity.class);break;case 5:i=new Intent(this,ExamPlannerActivity.class);break;case 6:i=new Intent(this,FocusActivity.class);break;default:i=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("tab",TABS[type]);if((type==1||type==2)&&!id.isEmpty())i.putExtra("record_id",id);}
        startActivity(i);if(type<4)finish();}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("q",query.getText().toString());out.putInt("cat",category);}
    @Override protected void onDestroy(){finished=true;if(pending!=null)main.removeCallbacks(pending);worker.shutdownNow();super.onDestroy();}
}
