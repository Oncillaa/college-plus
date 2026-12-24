package com.toha.college;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import static com.toha.college.Ui.*;

/** A completely local deck library, flashcard training and a scored quiz. */
public final class StudyActivity extends Activity {
    private static final String DECKS="study_decks", CARDS="study_cards";
    private static final String LIBRARY="library", DECK="deck", STUDY="study", QUIZ="quiz", FINISH="finish";
    private String mode=LIBRARY, deck="", selection="";
    private ArrayList<String> order=new ArrayList<>(), choices=new ArrayList<>();
    private boolean revealed=false, resultCorrect=false, completedQuiz=false;
    private int index=0, score=0, page=0, libraryPage=0;
    private final Random rng=new Random();
    private LinearLayout shell,body;
    private ScrollView scroll;
    private String previousPage="";

    @Override public void onCreate(Bundle b){
        super.onCreate(b); Ui.load(this); 
        if(b!=null){
            mode=b.getString("mode",LIBRARY);deck=b.getString("deck","");selection=b.getString("selection","");
            order=b.getStringArrayList("order");choices=b.getStringArrayList("choices");
            if(order==null)order=new ArrayList<>();if(choices==null)choices=new ArrayList<>();
            revealed=b.getBoolean("revealed");resultCorrect=b.getBoolean("correct");completedQuiz=b.getBoolean("cq");
            index=b.getInt("index");score=b.getInt("score");page=b.getInt("page");libraryPage=b.getInt("lp");
        }
        Window w=getWindow();w.setStatusBarColor(Color.TRANSPARENT);w.setNavigationBarColor(BG);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        shell=col(this);shell.setBackgroundColor(BG);
        shell.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        setContentView(shell);draw();
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putString("mode",mode);b.putString("deck",deck);b.putString("selection",selection);
        b.putStringArrayList("order",order);b.putStringArrayList("choices",choices);b.putBoolean("revealed",revealed);
        b.putBoolean("correct",resultCorrect);b.putBoolean("cq",completedQuiz);b.putInt("index",index);b.putInt("score",score);b.putInt("page",page);b.putInt("lp",libraryPage);
    }
    @Override public void onBackPressed(){goBack();}
    private void goBack(){
        if(QUIZ.equals(mode)||STUDY.equals(mode)){
            new AlertDialog.Builder(this).setTitle("Выйти из занятия?").setMessage("Текущий раунд завершится. Отметки на карточках сохранятся.")
            .setNegativeButton("Продолжить",null).setPositiveButton("Выйти",(d,w)->{mode=DECK;draw();}).show();return;
        }
        if(FINISH.equals(mode)){mode=DECK;draw();return;}
        if(DECK.equals(mode)){mode=LIBRARY;deck="";draw();return;}finish();
    }
    private JSONObject row(String key,String id){
        JSONArray arr=Store.items(this,key);
        for(int i=0;i<arr.length();i++){JSONObject j=arr.optJSONObject(i);if(j!=null&&id.equals(j.optString("id")))return j;}
        return null;
    }
    private ArrayList<StudyEngine.Card> cards(){
        ArrayList<StudyEngine.Card> list=new ArrayList<>(); JSONArray arr=Store.items(this,CARDS);
        for(int i=0;i<arr.length();i++){
            JSONObject j=arr.optJSONObject(i);if(j==null||!deck.equals(j.optString("deckId")))continue;
            list.add(new StudyEngine.Card(j.optString("id"),deck,j.optString("question"),j.optString("answer"),j.optBoolean("known")));
        }return list;
    }
    private void upsert(String key,JSONObject obj){
        JSONArray arr=Store.items(this,key),out=new JSONArray();boolean seen=false;
        for(int i=0;i<arr.length();i++){JSONObject j=arr.optJSONObject(i);if(j==null)continue;if(j.optString("id").equals(obj.optString("id"))){out.put(obj);seen=true;}else out.put(j);}
        if(!seen)out.put(obj);Store.save(this,key,out);
    }
    private void remove(String key,String field,String value){
        JSONArray arr=Store.items(this,key),out=new JSONArray();
        for(int i=0;i<arr.length();i++){JSONObject j=arr.optJSONObject(i);if(j!=null&&!value.equals(j.optString(field)))out.put(j);}
        Store.save(this,key,out);
    }
    private static String uuid(){return UUID.randomUUID().toString();}
    private JSONObject make(String... pairs){
        JSONObject obj=new JSONObject();try{for(int i=0;i<pairs.length;i+=2)obj.put(pairs[i],pairs[i+1]);}catch(JSONException e){throw new IllegalStateException(e);}return obj;
    }
    private void setKnown(JSONObject card,boolean known){
        try{card.put("known",known);}catch(JSONException e){throw new IllegalStateException(e);}upsert(CARDS,card);
    }
    private void text(LinearLayout p,String value,int size,int color,boolean bold){
        p.addView(txt(this,value,size,color,bold));gap(p,7);
    }
    private void hint(String s){text(body,s,14,MUTED,false);}
    private void tag(LinearLayout p,String s){NotebookHeading.marker(p,s);}
    private void button(LinearLayout p,String s,boolean main,Runnable run){
        TextView t=txt(this,s,15,main?PRIMARY_INK:INK,true);NotebookHeading.control(t,main?PRIMARY:SURFACE2,main,v->run.run());t.setGravity(main?Gravity.CENTER:Gravity.CENTER_VERTICAL|Gravity.START);pad(t,16,11);t.setMinimumHeight(dp(this,47));p.addView(t,new LinearLayout.LayoutParams(-1,-2));gap(p,8);
    }
    private void draw(){
        JSONObject d=deck.isEmpty()?null:row(DECKS,deck);
        if(!LIBRARY.equals(mode)&&d==null){mode=LIBRARY;deck="";}
        shell.removeAllViews();
        LinearLayout bar=Ui.row(this);pad(bar,15,6);shell.addView(bar,new LinearLayout.LayoutParams(-1,-2));
        TextView back=txt(this,"‹  Назад",16,ACCENT,true);act(back,BG,2,false,v->goBack());pad(back,5,12);back.setMinimumHeight(dp(this,48));bar.addView(back);hgap(bar,12);
        bar.addView(overline(this,"УЧЁБА  /  ПОДГОТОВКА",MUTED));NotebookHeading.rule(shell);
        scroll=new ScrollView(this);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));body=col(this);pad(body,18,12);scroll.addView(body);
        if(!mode.equals(previousPage)){Ui.animateIn(body);previousPage=mode;}
        if(LIBRARY.equals(mode)){library();return;}
        if(DECK.equals(mode)){detail(d);return;}
        if(FINISH.equals(mode)){finishRound(d);return;}
        if(index<0||index>=order.size()||row(CARDS,order.get(index))==null){mode=DECK;draw();return;}
        round(d);
    }
    private void library(){
        NotebookHeading.add(body,"Мои карточки","К ЭКЗАМЕНУ","study");hint("Выбери набор, чтобы вспомнить ответы или пройти тест.");
        button(body,"+  Создать набор",true,()->editDeck(null));
        JSONArray ds=Store.items(this,DECKS),cs=Store.items(this,CARDS);
        java.util.HashMap<String,int[]> counts=new java.util.HashMap<>();
        for(int i=0;i<cs.length();i++){JSONObject j=cs.optJSONObject(i);if(j==null)continue;String k=j.optString("deckId");int[] n=counts.get(k);if(n==null){n=new int[2];counts.put(k,n);}n[0]++;if(j.optBoolean("known"))n[1]++;}
        if(ds.length()==0){
            LinearLayout empty=NotebookHeading.panel(this);text(empty,"С чего начать?",20,INK,true);
            text(empty,"Создай набор по предмету и добавь первый вопрос. Или открой пример ниже.",15,MUTED,false);
            button(empty,"Попробовать на примере",false,this::demo);body.addView(empty);return;
        }
        libraryPage=clampPage(libraryPage,ds.length());
        for(int i=libraryPage*20;i<Math.min(ds.length(),libraryPage*20+20);i++){
            JSONObject j=ds.optJSONObject(i);if(j==null)continue;String id=j.optString("id");int[] n=counts.get(id);if(n==null)n=new int[2];
            LinearLayout tile=NotebookHeading.panel(this);NotebookHeading.control(tile,SURFACE,false,v->{deck=id;page=0;mode=DECK;draw();});
            text(tile,j.optString("title"),21,INK,true);text(tile,"Изучено: "+n[1]+" из "+n[0],14,MUTED,false);
            body.addView(tile);gap(body,9);
        }
        pager(ds.length(),libraryPage,true);
    }
    private int clampPage(int p,int total){return Math.max(0,Math.min(p,Math.max(0,(total-1)/20)));}
    private void pager(int total,int cur,boolean lib){
        if(total<=20)return;hint("Страница "+(cur+1)+" из "+((total+19)/20));
        if(cur>0)button(body,"Предыдущая страница",false,()->{if(lib)libraryPage--;else page--;draw();});
        if((cur+1)*20<total)button(body,"Следующая страница",false,()->{if(lib)libraryPage++;else page++;draw();});
    }
    private void detail(JSONObject d){
        ArrayList<StudyEngine.Card> all=cards();int known=0;for(StudyEngine.Card c:all)if(c.known)known++;
        tag(body,"НАБОР КАРТОЧЕК");text(body,d.optString("title"),28,INK,true);hint("Изучено: "+known+" из "+all.size());
        button(body,"+  Добавить карточку",true,()->editCard(null));
        if(!all.isEmpty()){
            button(body,"Учить карточки",false,()->choose(false));
            button(body,"Пройти тест",false,()->choose(true));
        }else hint("Для начала добавь вопрос и ответ. Они станут материалом и для тренировки, и для теста.");
        button(body,"Изменить название или удалить набор",false,()->editDeck(d));
        if(!all.isEmpty()){gap(body,8);text(body,"Карточки",20,INK,true);hint("Нажми на карточку, чтобы изменить её.");}
        page=clampPage(page,all.size());
        for(int k=page*20;k<Math.min(all.size(),page*20+20);k++){
            StudyEngine.Card c=all.get(k);LinearLayout tile=NotebookHeading.panel(this);
            tag(tile,c.known?"ИЗУЧЕНО":"НА ПОВТОР");text(tile,c.question,17,INK,true);
            TextView preview=txt(this,c.answer,14,MUTED,false);preview.setMaxLines(2);preview.setEllipsize(android.text.TextUtils.TruncateAt.END);tile.addView(preview);
            NotebookHeading.control(tile,SURFACE,false,v->editCard(row(CARDS,c.id)));body.addView(tile);gap(body,8);
        }
        pager(all.size(),page,false);
    }
    private void choose(boolean quiz){
        final String[] opts={"Все · в случайном порядке","Только на повтор · в случайном порядке","Все · по порядку"};
        new AlertDialog.Builder(this).setTitle(quiz?"Тест · до 20 вопросов":"Тренировка · до 20 карточек").setItems(opts,(dlg,pos)->startRound(quiz,pos==1,pos!=2)).show();
    }
    private void startRound(boolean quiz,boolean unknownOnly,boolean shuffled){
        order=StudyEngine.ids(cards(),deck,unknownOnly,shuffled,rng);
        if(order.isEmpty()){toast("Все карточки набора уже изучены");return;}
        mode=quiz?QUIZ:STUDY;index=0;score=0;completedQuiz=quiz;prepare();draw();
    }
    private void prepare(){
        revealed=false;selection="";resultCorrect=false;choices.clear();
        if(QUIZ.equals(mode)&&index<order.size()){
            List<StudyEngine.Card> all=cards();for(StudyEngine.Card c:all)if(c.id.equals(order.get(index))){choices=StudyEngine.options(c,all,rng);break;}
        }
    }
    private void round(JSONObject d){
        JSONObject c=row(CARDS,order.get(index));boolean quiz=QUIZ.equals(mode);
        tag(body,(quiz?"ТЕСТ":"ТРЕНИРОВКА")+"  /  "+(index+1)+" ИЗ "+order.size());text(body,d.optString("title"),23,INK,true);NotebookHeading.track(body,index+1,order.size());
        LinearLayout tile=NotebookHeading.panel(this);tag(tile,"ВОПРОС");text(tile,c.optString("question"),22,INK,true);body.addView(tile);gap(body,13);
        if(revealed){
            LinearLayout reply=NotebookHeading.panel(this);
            tag(reply,quiz?(resultCorrect?"ВЕРНО":"НЕВЕРНО"):"ОТВЕТ");
            if(quiz&&!resultCorrect)text(reply,selection.isEmpty()?"Ответ пропущен":"Твой ответ: "+selection,14,MUTED,false);
            text(reply,c.optString("answer"),20,INK,true);body.addView(reply);gap(body,12);
            if(quiz)button(body,index+1==order.size()?"Посмотреть результат":"Следующий вопрос",true,this::next);
            else {button(body,"Запомнил",true,()->{setKnown(c,true);score++;next();});button(body,"Оставить на повтор",false,()->{setKnown(c,false);next();});}
        }else if(!quiz){button(body,"Показать ответ",true,()->{revealed=true;draw();});}
        else if(!choices.isEmpty()){
            hint("Выбери один вариант.");for(String s:choices)button(body,s,false,()->answer(c,s,false));
        }else{
            hint("Введи ответ. Регистр букв и лишние пробелы не важны.");
            EditText input=field("Твой ответ","",1000,true);body.addView(input);gap(body,8);
            button(body,"Проверить",true,()->{String s=input.getText().toString().trim();if(s.isEmpty()){input.setError("Введи ответ");return;}answer(c,s,true);});
            button(body,"Пропустить",false,()->answer(c,"",true));
        }
    }
    private void answer(JSONObject current,String user,boolean typed){
        if(revealed)return;
        selection=user;StudyEngine.Card card=new StudyEngine.Card(current.optString("id"),deck,current.optString("question"),current.optString("answer"),false);
        resultCorrect=typed?StudyEngine.acceptedTyped(card,cards(),user):StudyEngine.correct(user,card.answer);
        if(resultCorrect)score++;revealed=true;draw();
    }
    private void next(){index++;if(index>=order.size())mode=FINISH;else prepare();draw();}
    private void finishRound(JSONObject d){
        tag(body,completedQuiz?"ТЕСТ ЗАВЕРШЁН":"ТРЕНИРОВКА ЗАВЕРШЕНА");text(body,d.optString("title"),28,INK,true);
        LinearLayout r=NotebookHeading.panel(this);text(r,(completedQuiz?"Верно: ":"Запомнил: ")+score+" из "+order.size(),25,ACCENT,true);
        text(r,completedQuiz?"Результат тренировки не добавляется в оценки.":"Карточки, которые ты оставил на повтор, доступны в следующей тренировке.",15,MUTED,false);
        body.addView(r);gap(body,12);button(body,"Ещё один раунд",true,()->choose(completedQuiz));button(body,"Вернуться к набору",false,()->{mode=DECK;draw();});
    }
    private EditText field(String hint,String initial,int max,boolean multiline){
        EditText e=new EditText(this);e.setSingleLine(!multiline);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setTextSize(16);e.setBackground(NotebookHeading.input(this));pad(e,12,10);
        if(multiline){e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|InputType.TYPE_TEXT_FLAG_MULTI_LINE);e.setMaxLines(7);}
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});e.setHint(hint);e.setText(initial);return e;
    }
    private ScrollView form(LinearLayout p){pad(p,18,8);ScrollView s=new ScrollView(this);s.addView(p);return s;}
    private void editDeck(JSONObject old){
        LinearLayout p=col(this);EditText title=field("Название предмета или темы",old==null?"":old.optString("title"),100,false);
        p.addView(title);
        AlertDialog.Builder ab=new AlertDialog.Builder(this).setTitle(old==null?"Новый набор":"Настроить набор").setView(form(p)).setPositiveButton("Сохранить",null).setNegativeButton("Отмена",null);
        if(old!=null)ab.setNeutralButton("Удалить",null);AlertDialog dialog=ab.create();dialog.show();
        dialog.getButton(-1).setOnClickListener(v->{String s=title.getText().toString().trim();if(s.isEmpty()){title.setError("Нужно название");return;}
            if(old==null&&Store.items(this,DECKS).length()>=5000){toast("Достигнут предел наборов");return;}
            String id=old==null?uuid():old.optString("id");upsert(DECKS,make("id",id,"title",s));deck=id;mode=DECK;page=0;dialog.dismiss();draw();});
        if(old!=null)dialog.getButton(-3).setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Удалить набор?").setMessage("Все карточки этого набора тоже будут удалены.").setNegativeButton("Отмена",null).setPositiveButton("Удалить",(dd,ww)->{
            remove(CARDS,"deckId",deck);remove(DECKS,"id",deck);deck="";mode=LIBRARY;dialog.dismiss();draw();}).show());
    }
    private void editCard(JSONObject old){
        LinearLayout p=col(this);text(p,"Лицевая сторона",13,MUTED,true);EditText q=field("Вопрос",old==null?"":old.optString("question"),1000,true);p.addView(q);gap(p,12);
        text(p,"Обратная сторона",13,MUTED,true);EditText a=field("Ответ",old==null?"":old.optString("answer"),1000,true);p.addView(a);
        AlertDialog.Builder ab=new AlertDialog.Builder(this).setTitle(old==null?"Новая карточка":"Изменить карточку").setView(form(p)).setPositiveButton("Сохранить",null).setNegativeButton("Отмена",null);
        if(old!=null)ab.setNeutralButton("Удалить",null);AlertDialog dialog=ab.create();dialog.show();
        dialog.getButton(-1).setOnClickListener(v->{String question=q.getText().toString().trim(),answer=a.getText().toString().trim();
            if(question.isEmpty()){q.setError("Нужен вопрос");return;}if(answer.isEmpty()){a.setError("Нужен ответ");return;}
            if(old==null&&Store.items(this,CARDS).length()>=5000){toast("Достигнут предел карточек");return;}
            JSONObject j=make("id",old==null?uuid():old.optString("id"),"deckId",deck,"question",question,"answer",answer);
            boolean keep=old!=null&&old.optString("question").equals(question)&&old.optString("answer").equals(answer)&&old.optBoolean("known");
            setKnown(j,keep);dialog.dismiss();draw();});
        if(old!=null)dialog.getButton(-3).setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Удалить карточку?").setNegativeButton("Отмена",null).setPositiveButton("Удалить",(d,w)->{remove(CARDS,"id",old.optString("id"));dialog.dismiss();draw();}).show());
    }
    private void demo(){
        deck=uuid();upsert(DECKS,make("id",deck,"title","Пример · Информатика"));
        String[][] examples={{"Сколько бит в одном байте?","8"},{"Как называется наименьшая единица измерения количества информации?","Бит"},{"Как называется последовательность шагов для решения задачи?","Алгоритм"},{"Как называется именованная область для хранения значения в программе?","Переменная"}};
        JSONArray arr=Store.items(this,CARDS);
        for(String[] pair:examples){JSONObject j=make("id",uuid(),"deckId",deck,"question",pair[0],"answer",pair[1]);try{j.put("known",false);}catch(JSONException e){throw new IllegalStateException(e);}arr.put(j);}
        Store.save(this,CARDS,arr);mode=DECK;page=0;draw();
    }
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_SHORT).show();}
}
