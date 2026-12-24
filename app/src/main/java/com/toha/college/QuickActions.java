package com.toha.college;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import static com.toha.college.Ui.*;

/** Home favourites and one searchable tool drawer. Keys are independent of labels and college data. */
final class QuickActions {
    private QuickActions(){}
    static final int CAP=4;
    private static final String STORE="college.home.tools.v1", KEY="ordered";
    private static final String[] DEFAULTS={"focus","exams","scan","search"};
    private static final String[] GROUPS={"Учёба","Органайзер","Приложение"};
    private static final class Tool {
        final String id,icon,title,brief,detail;final int group;final boolean pinnable;
        Tool(String id,String icon,String title,String brief,String detail,int group,boolean pin){
            this.id=id;this.icon=icon;this.title=title;this.brief=brief;this.detail=detail;this.group=group;pinnable=pin;
        }
    }
    private static final Tool[] TOOLS={
        new Tool("focus","focus","Фокус","Фокус","Таймер для самостоятельной работы",0,true),
        new Tool("exams","exam","План экзаменов","Экзамены","Даты, предметы и план подготовки",0,true),
        new Tool("scan","scan","Сканер конспектов","Сканер","В текст со снимка или файла",0,true),
        new Tool("search","search","Общий поиск","Поиск","Найти запись в своём колледже",0,true),
        new Tool("study","book","Карточки и тесты","Карточки","Повторение материала перед зачётом",0,true),
        new Tool("lecture","mic","Диктофон лекций","Диктофон","Запись лекции и работа с расшифровкой",0,true),
        new Tool("ai","spark","Учебный ИИ-помощник","Помощник","Разбор задания и сокращение текста",0,true),
        new Tool("newtask","tasks","Новое задание","Добавить дело","Записать работу и срок сдачи",1,true),
        new Tool("newnote","book","Новый конспект","Новая запись","Сразу открыть чистую запись",1,true),
        new Tool("schedule","schedule","Расписание пар","Пары","Предметы, аудитории и преподаватели",1,true),
        new Tool("tasks","tasks","Мои задания","Задания","Открытые и выполненные работы",1,true),
        new Tool("notes","book","Мои конспекты","Конспекты","Все записи и поиск по тексту",1,true),
        new Tool("grades","grades","Журнал оценок","Оценки","Личные оценки и средний балл",1,true),
        new Tool("reports","grades","Месячные ведомости","Ведомости","Архив результатов за месяц и семестр",1,true),
        new Tool("widgets","palette","Конструктор виджетов","Виджеты","Свободный холст, шаблоны и сохранённые макеты",2,true),
        new Tool("widgethelp","home","Как добавить виджет","Виджет на экран","Расписание, таймер или свой макет на рабочем столе",2,false),
        new Tool("appearance","palette","Оформление","Оформление","Палитра, иллюстрации и плавность переходов",2,false),
        new Tool("shortcuts","settings","Быстрые действия","Под рукой","Выбрать ярлыки главного экрана и их порядок",2,false),
        new Tool("backup","notes","Резервная копия и перенос","Копия данных","Сохранить данные или восстановить из файла",2,true),
        new Tool("about","book","О приложении","О приложении","Как Колледж+ хранит и обрабатывает данные",2,false)
    };
    private static Tool get(String id){for(Tool t:TOOLS)if(t.id.equals(id))return t;return null;}
    static ArrayList<String> decode(String raw){
        ArrayList<String> chosen=new ArrayList<>();String[] parts=raw==null?DEFAULTS:raw.split(",");
        for(String id:parts){Tool t=get(id.trim());if(t!=null&&t.pinnable&&!chosen.contains(t.id))chosen.add(t.id);if(chosen.size()==CAP)break;}
        return chosen;
    }
    private static ArrayList<String> load(Context c){return decode(c.getSharedPreferences(STORE,Context.MODE_PRIVATE).getString(KEY,null));}
    static boolean move(ArrayList<String> chosen,int i,int delta){
        int j=i+delta;if(i<0||i>=chosen.size()||j<0||j>=chosen.size()||Math.abs(delta)!=1)return false;
        Collections.swap(chosen,i,j);return true;
    }
    private static boolean matches(Tool t,String query){
        String q=query.toLowerCase(Locale.ROOT).replace('ё','е').trim();if(q.isEmpty())return true;
        String where=(t.title+" "+t.brief+" "+t.detail+" "+GROUPS[t.group]).toLowerCase(Locale.ROOT).replace('ё','е');
        for(String k:q.split("\\s+"))if(!where.contains(k))return false;return true;
    }
    private static LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,-2,1);}
    private static LinearLayout.LayoutParams fill(){return new LinearLayout.LayoutParams(-1,-2);}
    private static void rule(LinearLayout p){View r=new View(p.getContext());r.setBackgroundColor(LINE);r.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);p.addView(r,new LinearLayout.LayoutParams(-1,Math.max(1,dp(p.getContext(),.55f))));}
    private static TextView link(MainActivity a,String title,int fill,int color,Runnable go){
        TextView t=txt(a,title,14,color,true);t.setGravity(Gravity.CENTER);t.setMinimumHeight(dp(a,44));pad(t,8,4);
        act(t,fill,8,fill==ACCENT,v->go.run());return t;
    }
    private static FrameLayout iconAction(MainActivity a,String key,String description,Runnable go){
        FrameLayout f=new FrameLayout(a);act(f,BG,8,false,v->go.run());f.setContentDescription(description);
        f.addView(icon(a,key,MUTED),new FrameLayout.LayoutParams(dp(a,18),dp(a,18),Gravity.CENTER));return f;
    }
    static void shelf(MainActivity a,LinearLayout parent){
        LinearLayout header=row(a);header.addView(txt(a,"Под рукой",19,INK,true),weight());header.addView(link(a,"Все инструменты",BG,ACCENT,()->tools(a)));
        header.addView(iconAction(a,"settings","Настроить быстрые действия",()->customize(a)),new LinearLayout.LayoutParams(dp(a,44),dp(a,44)));parent.addView(header,fill());
        ArrayList<String> ids=load(a);
        if(ids.isEmpty()){TextView empty=link(a,"＋ Выбрать быстрые действия",SURFACE,ACCENT,()->customize(a));parent.addView(empty,fill());return;}
        boolean narrow=a.getResources().getConfiguration().fontScale>1.35f||a.getResources().getConfiguration().screenWidthDp<310;
        int cols=narrow?1:2;
        LinearLayout shelf=col(a);shelf.setBackground(bg(a,SURFACE,14));pad(shelf,8,1);
        for(int i=0;i<ids.size();i+=cols){
            if(i>0)rule(shelf);LinearLayout row=row(a);shelf.addView(row,fill());
            for(int j=0;j<cols;j++){
                if(i+j>=ids.size()){row.addView(new View(a),weight());continue;}
                Tool t=get(ids.get(i+j));if(j>0){View divider=new View(a);divider.setBackgroundColor(LINE);row.addView(divider,new LinearLayout.LayoutParams(Math.max(1,dp(a,.55f)),dp(a,24)));}
                LinearLayout tile=row(a);pad(tile,8,6);tile.setMinimumHeight(dp(a,48));
                act(tile,SURFACE,9,false,v->a.runTool(t.id));tile.addView(icon(a,t.icon,ACCENT),new LinearLayout.LayoutParams(dp(a,19),dp(a,19)));hgap(tile,9);
                tile.addView(txt(a,t.brief,15,INK,true),weight());tile.setContentDescription(t.title+". "+t.detail);tile.setOnLongClickListener(v->{customize(a);return true;});
                row.addView(tile,weight());
            }
        }
        parent.addView(shelf,fill());
    }
    private static final class Sheet {
        final MainActivity a;final Dialog dialog;final LinearLayout shell,list,footer,top;final ScrollView scroll;
        Sheet(MainActivity a,String title,String text){
            this.a=a;dialog=new Dialog(a);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);shell=col(a);
            shell.setBackground(bg(a,BG,17));pad(shell,15,10);shell.setFocusableInTouchMode(true);
            top=col(a);shell.addView(top,fill());LinearLayout head=row(a);head.addView(txt(a,title,23,INK,true),weight());head.addView(link(a,"Закрыть",BG,MUTED,dialog::dismiss));top.addView(head,fill());
            if(!text.isEmpty()){top.addView(txt(a,text,13,MUTED,false));gap(top,7);}
            scroll=new ScrollView(a);scroll.setVerticalScrollBarEnabled(false);list=col(a);scroll.addView(list);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            footer=row(a);shell.addView(footer,fill());dialog.setContentView(shell);dialog.setCanceledOnTouchOutside(true);
        }
        void show(){
            dialog.show();Window w=dialog.getWindow();if(w!=null){w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));int sw=a.getResources().getDisplayMetrics().widthPixels,sh=a.getResources().getDisplayMetrics().heightPixels;
                w.setLayout(Math.min(dp(a,520),sw-dp(a,18)),Math.min(dp(a,680),(int)(sh*.84)));w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);}
            shell.requestFocus();Ui.animateIn(shell);
        }
    }
    static void tools(MainActivity a){
        Sheet s=new Sheet(a,"Инструменты","");EditText input=new EditText(a);input.setSingleLine(true);input.setHint("Найти инструмент");input.setContentDescription("Фильтр инструментов");
        input.setTextSize(15);input.setTextColor(INK);input.setHintTextColor(MUTED);input.setBackground(bg(a,SURFACE,9));pad(input,12,8);input.setMinHeight(dp(a,44));input.setImeOptions(EditorInfo.IME_ACTION_DONE);s.top.addView(input,fill());gap(s.top,6);
        Runnable show=()->{s.list.removeAllViews();int found=0;String q=input.getText().toString();
            for(int g=0;g<GROUPS.length;g++){boolean first=true;for(Tool t:TOOLS)if(t.group==g&&matches(t,q)){
                if(first){gap(s.list,12);s.list.addView(overline(a,GROUPS[g].toUpperCase(Locale.ROOT),ACCENT));gap(s.list,3);first=false;}
                toolRow(a,s.list,t,t.detail,()->{s.dialog.dismiss();a.runTool(t.id);});found++;
            }}if(found==0){gap(s.list,12);s.list.addView(txt(a,"Ничего не найдено. Попробуй «экзамен» или «оценки».",15,MUTED,false));}s.scroll.scrollTo(0,0);
        };
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence t,int a,int c,int f){}public void onTextChanged(CharSequence t,int start,int before,int count){show.run();}public void afterTextChanged(Editable e){}});
        show.run();s.show();
    }
    private static void toolRow(MainActivity a,LinearLayout p,Tool t,String detail,Runnable go){
        LinearLayout r=row(a);act(r,BG,7,false,v->go.run());pad(r,2,9);r.setMinimumHeight(dp(a,46));r.addView(icon(a,t.icon,ACCENT),new LinearLayout.LayoutParams(dp(a,19),dp(a,19)));hgap(r,12);
        LinearLayout words=col(a);words.addView(txt(a,t.title,15,INK,true));if(detail!=null&&!detail.isEmpty()){gap(words,2);words.addView(txt(a,detail,12,MUTED,false));}r.addView(words,weight());
        TextView goHint=txt(a,detail==null?"＋":"›",19,MUTED,false);goHint.setGravity(Gravity.CENTER);r.addView(goHint,new LinearLayout.LayoutParams(dp(a,25),-2));p.addView(r,fill());rule(p);
    }
    static void customize(MainActivity a){
        Sheet s=new Sheet(a,"Быстрые действия","Выбери до четырёх инструментов. Порядок в этом списке совпадает с порядком на главном экране.");
        Editor e=new Editor(a,s);e.render();s.footer.addView(link(a,"По умолчанию",BG,MUTED,()->{e.selected.clear();e.selected.addAll(Arrays.asList(DEFAULTS));e.render();}),weight());
        hgap(s.footer,6);s.footer.addView(link(a,"Сохранить",ACCENT,DARK,()->{
            a.getSharedPreferences(STORE,Context.MODE_PRIVATE).edit().putString(KEY,android.text.TextUtils.join(",",e.selected)).apply();
            s.dialog.dismiss();a.quickChanged();}),weight());s.show();
    }
    private static final class Editor {
        final MainActivity a;final Sheet sheet;final ArrayList<String> selected;
        Editor(MainActivity a,Sheet sheet){this.a=a;this.sheet=sheet;selected=load(a);}
        void render(){
            LinearLayout p=sheet.list;p.removeAllViews();gap(p,8);p.addView(overline(a,"ЗАКРЕПЛЕНО  "+selected.size()+" / "+CAP,ACCENT));
            if(selected.isEmpty()){gap(p,8);p.addView(txt(a,"Пока ничего не закреплено.",14,MUTED,false));}
            for(int i=0;i<selected.size();i++){
                final int at=i;Tool t=get(selected.get(i));LinearLayout r=row(a);r.setMinimumHeight(dp(a,46));r.addView(txt(a,(i+1)+". "+t.brief,15,INK,true),weight());
                ctrl(r,"↑","Переместить выше: "+t.title,i>0,()->{move(selected,at,-1);render();});
                ctrl(r,"↓","Переместить ниже: "+t.title,i+1<selected.size(),()->{move(selected,at,1);render();});
                ctrl(r,"×","Открепить: "+t.title,true,()->{selected.remove(at);render();});p.addView(r,fill());rule(p);
            }
            gap(p,14);p.addView(overline(a,"ДОСТУПНЫЕ ИНСТРУМЕНТЫ",MUTED));gap(p,3);
            for(Tool t:TOOLS)if(t.pinnable&&!selected.contains(t.id))toolRow(a,p,t,null,()->{
                if(selected.size()<CAP){selected.add(t.id);render();sheet.scroll.smoothScrollTo(0,0);return;}
                String[] choices=new String[selected.size()];for(int i=0;i<choices.length;i++)choices[i]=(i+1)+". "+get(selected.get(i)).title;
                new AlertDialog.Builder(a).setTitle("Что заменить на «"+t.brief+"»?").setItems(choices,(d,which)->{
                    selected.set(which,t.id);render();sheet.scroll.smoothScrollTo(0,0);}).setNegativeButton("Отмена",null).show();
            });
        }
        void ctrl(LinearLayout r,String text,String desc,boolean enabled,Runnable go){
            TextView control=link(a,text,BG,enabled?ACCENT:MUTED,go);control.setContentDescription(desc);control.setEnabled(enabled);control.setAlpha(enabled?1f:.3f);r.addView(control,new LinearLayout.LayoutParams(dp(a,42),dp(a,44)));
        }
    }
}
