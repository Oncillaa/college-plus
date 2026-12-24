package com.toha.college;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import static com.toha.college.Ui.*;

/** Offline study workspace; the only network action is the explicitly confirmed model download. */
public final class AiActivity extends Activity {
    private static final String[] MODES={AiStudyPrompts.HOMEWORK,AiStudyPrompts.SUMMARY,AiStudyPrompts.QUIZ};
    private static final String[] TITLES={"Домашка","Конспект","Тесты"};
    private static final String[] HINTS={"Например: объясни, как решать квадратные уравнения, и проверь мой первый шаг…","Вставь текст лекции или выбери свой конспект. Помощник выделит главное.","Вставь материал для теста или выбери свой конспект. Вопросы будут составлены по этому тексту."};
    private static final String[] CTA={"Разобрать задание","Сжать конспект","Составить тест"};
    private static final int PICK_FILE=6031, SCAN_HOMEWORK=6032, EDIT_LIMIT=50000;
    private static final String DRAFT_PREF="college.ai.material.draft";
    private TextView btnPhoto,btnClearDraft;
    private String lastBatch="";
    private boolean materialDraft;
    // Serial across configuration changes. A fresh Activity never starts another mmap while a cancelled inference shuts down.
    private static final ExecutorService QUEUE=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"College-Study-AI");t.setDaemon(true);return t;});
    private int mode,answerMode,quizCount=5,answerCount=5,taskNo;
    private AiStudyPrompts.Prompt lastPrompt;
    private volatile boolean destroyed;
    private AtomicBoolean cancel;
    private boolean generating,managerOpen,supported;
    private long ram;
    private String answer="",notice="",transferNotice="",sourceTitle="",pendingImport="",answerSource="";
    private List<AiModels.Model> models;
    private AiModels.Model selected;
    private LinearLayout shell,body,manager,modelActions,answerCard;
    private EditText input;
    private TextView state,summary,modelDetails,transferStatus,btnModel,btnChoose,btnDownload,btnImport,btnRemove,btnCancel,subtitle,btnSource,btnQuizCount,btnRun,answerLabel,output,btnStop,btnRetry,btnSave,btnDeck,btnClear;
    private final TextView[] tabs=new TextView[3];
    private ScrollView scroll;
    private ProgressBar progress;
    private int d(int n){return dp(this,n);}
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
    private long memory(){ActivityManager a=(ActivityManager)getSystemService(ACTIVITY_SERVICE);if(a==null)return 0;ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();a.getMemoryInfo(info);return info.totalMem;}
    private String size(long n){if(n<0)return "неизвестно";return n>=1000000000L?String.format(new Locale("ru"),"%.1f ГБ",n/1e9):String.format(new Locale("ru"),"%.0f МБ",n/1e6);}
    private static String cap(String s,int max){if(s==null)return "";return s.length()>max?s.substring(0,max):s;}
    private static String failure(Throwable e){String m=e.getMessage();return m==null||m.trim().isEmpty()?"Не удалось завершить. Попробуй снова.":cap(m,500);}
    private AiModels.Model find(String id){for(AiModels.Model m:models)if(m.id.equals(id))return m;return null;}
    private AiModels.Model recommended(){return AiModels.suggested(ram);}
    private ActivityManager.MemoryInfo memoryNow(){
        ActivityManager m=(ActivityManager)getSystemService(ACTIVITY_SERVICE);
        if(m==null)return null;ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();m.getMemoryInfo(info);return info;
    }
    private String tradeoff(AiModels.Model m){
        if(m.isQwen3())return "Большая модель для подробных разборов. Кроме файла ей нужна свободная оперативная память; на CPU ответ может идти долго. Если телефон выгружает приложение, выбери 1.5B.";
        return "qwen15".equals(m.id)?"Средний размер: меньше нагрузка на телефон, чем у 4B.":"Самая лёгкая модель; лучше для коротких вопросов.";
    }
    private boolean installed(){return selected!=null&&AiModels.installed(this,selected);}
    private boolean busy(){return cancel!=null;}
    private void eligible(View v,boolean yes){v.setEnabled(yes);v.setAlpha(yes?1:.45f);}
    private void visible(View v,boolean yes){v.setVisibility(yes?View.VISIBLE:View.GONE);}
    private void label(LinearLayout p,String text){NotebookHeading.marker(p,text);}
    private TextView copy(LinearLayout p,String text){TextView v=txt(this,text,14,MUTED,false);v.setLineSpacing(d(2),1);p.addView(v);return v;}
    private TextView button(LinearLayout p,String text,boolean primary,Runnable cb){TextView t=txt(this,text,15,primary?PRIMARY_INK:INK,true);t.setGravity(Gravity.CENTER);pad(t,10,9);t.setMinHeight(d(46));NotebookHeading.control(t,primary?PRIMARY:SURFACE2,primary,v->cb.run());p.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;}
    private TextView buttonInRow(LinearLayout p,String text,boolean primary,Runnable r){TextView t=button(p,text,primary,r);t.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));return t;}
    private void toggle(TextView t,int color,int ink,Runnable cb){t.setTextColor(ink);NotebookHeading.control(t,color,color==PRIMARY,v->cb.run());}
    private EditText field(String hint,int limit,boolean multiline){EditText e=new EditText(this);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setTextSize(16);e.setHint(hint);e.setSingleLine(!multiline);e.setInputType(InputType.TYPE_CLASS_TEXT|(multiline?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0)|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);e.setBackground(NotebookHeading.input(this));pad(e,13,12);e.setGravity(Gravity.START|Gravity.TOP);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});if(multiline)e.setMinLines(4);return e;}
    private void confirm(String title,String message,String action,Runnable r){new AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton("Не сейчас",null).setPositiveButton(action,(x,y)->r.run()).show();}

    @Override public void onCreate(Bundle b){super.onCreate(b); Ui.load(this); models=AiModels.options();ram=memory();try{supported=LocalAi.supported();}catch(LinkageError e){supported=false;}
        if(models==null||models.isEmpty()){toast("Не заданы доступные модели");finish();return;}
        selected=find(getSharedPreferences("college.ai",MODE_PRIVATE).getString("model",""));if(selected==null){selected=recommended();for(AiModels.Model m:models)if(!installed()&&AiModels.installed(this,m))selected=m;}
        managerOpen=!installed();if(b!=null){mode=Math.max(0,Math.min(2,b.getInt("mode")));answerMode=b.getInt("am",mode);quizCount=b.getInt("q",5);answerCount=b.getInt("answerCount",5);String replay=b.getString("replay","");if(!replay.trim().isEmpty()&&answerMode>=0&&answerMode<3)lastPrompt=AiStudyPrompts.make(MODES[answerMode],replay,answerCount);answer=b.getString("answer","");sourceTitle=b.getString("source","");answerSource=b.getString("answerSource","");pendingImport=b.getString("picker","");managerOpen=b.getBoolean("manager",managerOpen);notice=b.getBoolean("gen")?"Генерация остановлена при закрытии экрана. Можно повторить запрос.":b.getString("notice","");transferNotice=b.getBoolean("transfer")?"Операция остановлена. Можно попробовать снова.":"";}
        Window w=getWindow();w.setStatusBarColor(Color.TRANSPARENT);w.setNavigationBarColor(BG);w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        shell=col(this);shell.setBackgroundColor(BG);shell.setFocusableInTouchMode(true);shell.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});setContentView(shell);
        scroll=new ScrollView(this);scroll.setFillViewport(true);shell.addView(scroll,new LinearLayout.LayoutParams(-1,-1));body=col(this);pad(body,18,16);scroll.addView(body);
        NotebookHeading.back(body,"Назад",this::onBackPressed);gap(body,14);
        NotebookHeading.add(body,"ИИ-помощник","УЧЁБА  /  ТЕКСТ","computer");copy(body,"Здесь можно разобрать задачу, сократить лекцию или составить вопросы для зачёта.");gap(body,16);
        btnPhoto=button(body,"Открыть фото задания",false,this::photoHomework);gap(body,8);
        LinearLayout modelCard=NotebookHeading.panel(this);body.addView(modelCard);label(modelCard,"МОДЕЛЬ НА ТЕЛЕФОНЕ");state=txt(this,"",18,INK,true);modelCard.addView(state);gap(modelCard,5);summary=copy(modelCard,"");gap(modelCard,10);btnModel=button(modelCard,"",false,()->{managerOpen=!managerOpen;refresh();});
        manager=col(this);modelCard.addView(manager);gap(manager,10);modelDetails=copy(manager,"");gap(manager,5);btnChoose=button(manager,"Выбрать модель",false,this::chooseModel);gap(manager,7);modelActions=col(this);manager.addView(modelActions);btnDownload=button(modelActions,"",true,this::download);btnImport=button(modelActions,"Импортировать файл GGUF",false,this::pickFile);btnRemove=button(modelActions,"Удалить с телефона",false,this::removeModel);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(PRIMARY));progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(ACCENT));manager.addView(progress,new LinearLayout.LayoutParams(-1,d(12)));transferStatus=copy(manager,"");btnCancel=button(manager,"Отменить операцию",false,this::stop);
        gap(body,14);LinearLayout editor=NotebookHeading.panel(this);body.addView(editor);label(editor,"ЧТО РАЗБИРАЕМ");LinearLayout row=row(this);editor.addView(row);for(int i=0;i<3;i++){final int ix=i;if(i>0)hgap(row,4);tabs[i]=buttonInRow(row,TITLES[i],false,()->setMode(ix));}gap(editor,12);subtitle=copy(editor,"");gap(editor,6);input=field(HINTS[mode],EDIT_LIMIT,true);input.setMaxLines(8);input.setVerticalScrollBarEnabled(true);
        // Long transcripts scroll inside the editor without pushing the action thousands of lines down.
        input.setOnTouchListener((v,e)->{if(input.canScrollVertically(-1)||input.canScrollVertically(1)){int action=e.getActionMasked();v.getParent().requestDisallowInterceptTouchEvent(action!=android.view.MotionEvent.ACTION_UP&&action!=android.view.MotionEvent.ACTION_CANCEL);}return false;});editor.addView(input,new LinearLayout.LayoutParams(-1,-2));if(b!=null)input.setText(b.getString("input",""));gap(editor,5);btnSource=button(editor,"Из моих конспектов",false,this::pickNote);btnClearDraft=button(editor,"Удалить черновик с телефона",false,()->confirm("Удалить черновик?","Текст из поля задания будет удалён с этого устройства. Исходные конспекты и фотографии не изменятся.","Удалить",()->{materialDraft=false;input.setText("");sourceTitle="";getSharedPreferences(DRAFT_PREF,MODE_PRIVATE).edit().clear().apply();refresh();}));btnQuizCount=button(editor,"",false,this::chooseQuizCount);gap(editor,9);btnRun=button(editor,"",true,this::askGenerate);gap(editor,7);copy(editor,"Ответ создаётся на телефоне. Маленькая модель может ошибаться: проверяй факты и вычисления.");
        gap(body,14);answerCard=NotebookHeading.panel(this);body.addView(answerCard);label(answerCard,"ОТВЕТ");answerLabel=copy(answerCard,"");gap(answerCard,9);output=txt(this,answer,17,INK,false);output.setTextIsSelectable(true);
        output.setGravity(Gravity.START|Gravity.TOP);output.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY);
        output.setLineSpacing(d(3),1.04f);pad(output,0,4);answerCard.addView(output);gap(answerCard,8);NotebookHeading.rule(answerCard);gap(answerCard,6);btnStop=button(answerCard,"Остановить ответ",false,this::stop);gap(answerCard,8);btnSave=button(answerCard,"Сохранить в новый конспект",true,this::saveNote);btnDeck=button(answerCard,"Проверить и сохранить карточки",false,this::saveDeck);btnRetry=button(answerCard,"Повторить этот запрос",false,()->{if(!lastBatch.isEmpty())confirmSections(lastBatch,answerSource);else if(lastPrompt!=null)generate(lastPrompt,answerMode,answerSource,answerCount);});btnClear=button(answerCard,"Очистить результат",false,()->confirm("Очистить результат?","Сохранённые конспекты и карточки останутся.","Очистить",()->{answer="";notice="";output.setText("");refresh();}));gap(body,12);
        if(b!=null){materialDraft=b.getBoolean("materialDraft",false);lastBatch=b.getString("lastBatch","");}
        else if(getIntent().hasExtra("ai_prefill")||getIntent().hasExtra("ai_note_id")){
            acceptMaterial(getIntent(), getIntent().getBooleanExtra("ai_generate",false));
        }else{
            android.content.SharedPreferences pref=getSharedPreferences(DRAFT_PREF,MODE_PRIVATE);
            String v=pref.getString("material","");
            if(!v.isEmpty()){materialDraft=true;mode=Math.max(0,Math.min(2,pref.getInt("mode",0)));sourceTitle=pref.getString("source","Черновик");input.setText(v);input.setSelection(0);managerOpen=false;}
        }
        refresh();shell.requestFocus();Ui.animateIn(body);}

    private void refresh(){boolean have=installed(),work=busy();state.setText(!supported?"ИИ недоступен на устройстве":have?"Готов к работе офлайн":"Сначала выбери модель");summary.setText((have?"Установлена: ":"Выбрана: ")+selected.label+" · "+size(selected.bytes)+(ram>0?"\nФизическая ОЗУ: "+size(ram):"")+(have&&!selected.isQwen3()&&recommended().isQwen3()?"\nМожно выбрать более крупную Qwen3 4B. Текущая модель останется.":""));btnModel.setText(managerOpen?"Свернуть настройки модели":"Управление моделями");visible(manager,managerOpen);eligible(btnModel,!work);modelDetails.setText(!supported?"Локальный ИИ требует поддержки 64-битного движка на устройстве. Остальные функции приложения доступны.":"Ориентир по ОЗУ: "+recommended().label+". "+tradeoff(selected)+"\nНа диске свободно "+size(getFilesDir().getUsableSpace())+". После загрузки задания обрабатываются без интернета.");eligible(btnChoose,!work);btnDownload.setText("Скачать · "+size(selected.bytes));visible(btnDownload,!have);visible(btnImport,!have);visible(btnRemove,have);eligible(btnDownload,supported&&!work);eligible(btnImport,supported&&!work);eligible(btnRemove,!work);visible(progress,work&&!generating);visible(transferStatus,!transferNotice.isEmpty());transferStatus.setText(transferNotice);visible(btnCancel,work&&!generating);eligible(btnCancel,!work||!cancel.get());
        visible(btnPhoto,mode==0);eligible(btnPhoto,!work);visible(btnClearDraft,materialDraft);eligible(btnClearDraft,!work);for(int i=0;i<tabs.length;i++){final int ix=i;toggle(tabs[i],mode==i?PRIMARY:SURFACE2,mode==i?PRIMARY_INK:INK,()->setMode(ix));tabs[i].setSelected(i==mode);eligible(tabs[i],!work);}subtitle.setText(mode==0?"В чём нужна подсказка?":mode==1?"Какой материал сократить?":"По чему составить вопросы?");input.setHint(HINTS[mode]);input.setEnabled(!work);btnSource.setText(sourceTitle.isEmpty()?"Из моих конспектов":"Источник: "+cap(sourceTitle,52)+" · изменить");eligible(btnSource,!work);visible(btnQuizCount,mode==2);btnQuizCount.setText("Число вопросов: "+quizCount+"  ›");eligible(btnQuizCount,!work);btnRun.setText(!supported?"Модель недоступна":!have?"Настроить модель":CTA[mode]);eligible(btnRun,supported&&!work);
        boolean hasAnswer=!answer.trim().isEmpty();visible(answerCard,hasAnswer||!notice.isEmpty()||generating);answerLabel.setText(notice);visible(btnStop,work&&generating);eligible(btnStop,!work||!cancel.get());visible(btnSave,hasAnswer&&!work);visible(btnDeck,hasAnswer&&!work&&answerMode==2&&!AiStudyPrompts.parseQuiz(answer,answerCount).isEmpty());visible(btnRetry,!work&&have&&supported&&(lastPrompt!=null||!lastBatch.isEmpty()));visible(btnClear,!work);}
    private void setMode(int index){if(busy()||mode==index)return;mode=index;refresh();}
    private void chooseQuizCount(){String[] a={"3 вопроса","5 вопросов","8 вопросов"};int[] n={3,5,8};new AlertDialog.Builder(this).setTitle("Размер теста").setSingleChoiceItems(a,quizCount==3?0:quizCount==8?2:1,(dlg,ix)->{quizCount=n[ix];dlg.dismiss();refresh();}).setNegativeButton("Отмена",null).show();}
    private void chooseModel(){if(busy())return;String[] s=new String[models.size()];int hit=0;for(int i=0;i<s.length;i++){AiModels.Model m=models.get(i);if(m.id.equals(selected.id))hit=i;s[i]=m.label+" · "+size(m.bytes)+(m.id.equals(recommended().id)?"\nОриентир по объёму ОЗУ":"")+(AiModels.installed(this,m)?" · установлена":"");}new AlertDialog.Builder(this).setTitle("Локальная модель").setSingleChoiceItems(s,hit,(dlg,i)->{selected=models.get(i);getSharedPreferences("college.ai",MODE_PRIVATE).edit().putString("model",selected.id).apply();dlg.dismiss();transferNotice="";refresh();}).setNegativeButton("Закрыть",null).show();}
    private void download(){if(busy()||!supported)return;AiModels.Model m=selected;confirm("Скачать "+m.label+"?","Будет загружен файл размером "+size(m.bytes)+". Лучше использовать Wi-Fi. Во внутренней памяти свободно "+size(getFilesDir().getUsableSpace())+". Источник: официальный репозиторий Qwen на Hugging Face. Конспекты и вопросы никуда не отправляются.\n\n"+tradeoff(m),"Скачать",()->startTransfer(m,null));}
    private void pickFile(){if(busy()||!supported)return;AiModels.Model m=selected;confirm("Импортировать "+m.label+"?","Нужен официальный файл «"+m.name+"». В приложении сохранится копия размером "+size(m.bytes)+". Свободно "+size(getFilesDir().getUsableSpace())+".","Выбрать файл",()->{pendingImport=m.id;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);try{startActivityForResult(i,PICK_FILE);}catch(android.content.ActivityNotFoundException e){pendingImport="";toast("Не удалось открыть приложение «Файлы»");}});}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==SCAN_HOMEWORK){if(result==RESULT_OK&&data!=null&&!busy())acceptMaterial(data,true);return;}if(request!=PICK_FILE)return;AiModels.Model m=find(pendingImport);pendingImport="";if(result==RESULT_OK&&data!=null&&data.getData()!=null&&m!=null&&!busy()){startTransfer(m,data.getData());}}
    private void removeModel(){if(busy())return;AiModels.Model m=selected;confirm("Удалить модель?",m.label+" освободит "+size(m.bytes)+". Конспекты, карточки и другие модели не изменятся.","Удалить",()->{File f=AiModels.file(this,m);transferNotice=!f.exists()||f.delete()?"Модель удалена.":"Не удалось удалить файл модели.";refresh();});}
    private void post(int id,Runnable r){if(!destroyed)runOnUiThread(()->{if(!destroyed&&taskNo==id&&!isFinishing())r.run();});}
    private void stop(){if(cancel==null)return;cancel.set(true);if(generating)notice="Останавливаем ответ…";else transferNotice="Останавливаем операцию…";refresh();}
    private void startTransfer(AiModels.Model m,Uri uri){if(busy()||!supported)return;selected=m;final Context app=getApplicationContext();final AtomicBoolean flag=new AtomicBoolean();cancel=flag;generating=false;final int id=++taskNo;managerOpen=true;transferNotice=uri==null?"Соединяемся с источником модели…":"Открываем файл…";progress.setIndeterminate(true);refresh();QUEUE.execute(()->{final long[] last={0};String trouble=null;try{AiModels.Progress update=(bytes,total)->{long now=SystemClock.elapsedRealtime();if(now-last[0]<250&&bytes!=total)return;last[0]=now;post(id,()->{if(flag.get())return;progress.setIndeterminate(total<=0);if(total>0&&bytes>=0)progress.setProgress((int)Math.min(100,bytes*100.0/total));transferNotice=bytes>=0?(uri==null?"Загрузка: ":"Импорт: ")+size(bytes)+" из "+size(total)+". Затем проверим файл.":"Проверяем модель…";transferStatus.setText(transferNotice);});};if(!flag.get()){if(uri==null)AiModels.download(app,m,flag,update);else AiModels.importModel(app,m,uri,flag,update);}}catch(Exception|LinkageError|OutOfMemoryError e){trouble=failure(e);}final String error=trouble;post(id,()->{cancel=null;generating=false;if(AiModels.installed(app,m)){transferNotice="Модель проверена и готова. Теперь можно работать без интернета.";managerOpen=false;toast("Модель готова");}else transferNotice=flag.get()?"Операция отменена. Задания и конспекты не изменились.":"Не удалось установить: "+(error==null?"нет готового файла":error);refresh();});});}
    private void photoHomework(){
        Runnable open=()->startActivityForResult(new Intent(this,ScanActivity.class).putExtra("scan_homework",true),SCAN_HOMEWORK);
        if(input.length()>0)confirm("Открыть фото задания?","Когда ты подтвердишь распознанный текст, он заменит нынешний черновик. Если закроешь сканер, черновик не изменится.","Открыть",open);else open.run();
    }
    private void acceptMaterial(Intent data,boolean run){
        final String key=data.getStringExtra("ai_note_id");
        String raw=data.getStringExtra("ai_prefill"),label=data.getStringExtra("ai_source");
        if(key!=null&&!key.isEmpty()){
            JSONArray list=Store.items(this,"notes");boolean found=false;
            for(int i=0;i<list.length();i++){JSONObject n=list.optJSONObject(i);if(n!=null&&key.equals(n.optString("id"))){raw=n.optString("text");if(label==null)label=n.optString("title");found=true;break;}}
            if(!found&&(raw==null||raw.trim().isEmpty())){toast("Исходный конспект не найден");return;}
        }
        if(raw==null||raw.trim().isEmpty()){toast("Нет текста для разбора");return;}
        String m=data.getStringExtra("ai_mode");final int target="summary".equals(m)?1:"quiz".equals(m)?2:0;
        final String source=label==null||label.trim().isEmpty()?(target==1?"Запись лекции":"Фото задания"):cap(label.trim(),120);
        final String material=raw;
        if(material.length()>EDIT_LIMIT){
            // A note may have been imported from outside the text editor. Never trim a lecture silently.
            List<String> pieces=splitParts(material,EDIT_LIMIT);String[] choices=new String[pieces.size()];
            for(int i=0;i<choices.length;i++)choices[i]="Фрагмент "+(i+1)+" из "+pieces.size()+" · "+pieces.get(i).length()+" знаков";
            new AlertDialog.Builder(this).setTitle("Материал длиннее 50 000 знаков").setItems(choices,(d,i)->putMaterial(target,source+" · "+(i+1),pieces.get(i),run)).setNegativeButton("Отмена",null).show();
        }else putMaterial(target,source,material,run);
    }
    private void putMaterial(int target,String source,String material,boolean run){
        mode=target;materialDraft=true;sourceTitle=source;input.setText(material);input.setSelection(0);managerOpen=false;storeDraft();
        refresh();
        if(run&&supported&&installed())shell.post(()->{if(!destroyed&&!isFinishing())askGenerate();});
        else if(!supported)toast("Текст сохранён. Локальный движок ИИ недоступен на этом устройстве.");
        else if(!installed())toast("Текст сохранён на телефоне. Настрой модель, затем нажми кнопку разбора.");
    }
    private void storeDraft(){if(!materialDraft||input==null)return;String t=input.getText().toString();
        android.content.SharedPreferences.Editor e=getSharedPreferences(DRAFT_PREF,MODE_PRIVATE).edit();if(t.trim().isEmpty())e.clear();else e.putString("material",t).putString("source",sourceTitle).putInt("mode",mode);e.apply();
    }
    @Override protected void onStop(){super.onStop();storeDraft();}
    private void pickNote(){if(busy())return;JSONArray notes=Store.items(this,"notes");List<JSONObject> good=new ArrayList<>();for(int i=notes.length()-1;i>=0;i--){JSONObject n=notes.optJSONObject(i);if(n!=null&&!n.optString("text").trim().isEmpty())good.add(n);}if(good.isEmpty()){toast("Пока нет конспектов с текстом. Можно вставить материал вручную.");return;}String[] labels=new String[good.size()];for(int i=0;i<labels.length;i++)labels[i]=good.get(i).optString("title","Конспект")+"\n"+good.get(i).optString("date","");new AlertDialog.Builder(this).setTitle("Мои конспекты").setItems(labels,(dlg,i)->{JSONObject n=good.get(i);Runnable apply=()->{sourceTitle=n.optString("title","Конспект");input.setText(cap(n.optString("text"),50000));input.setSelection(0);refresh();};if(input.length()>0&&!input.getText().toString().equals(n.optString("text")))confirm("Подставить конспект?","Текущий текст в поле задания будет заменён. Сам конспект не изменится.","Подставить",apply);else apply.run();}).setNegativeButton("Отмена",null).show();}
    private void askGenerate(){if(busy()||!supported)return;if(!installed()){managerOpen=true;refresh();scroll.smoothScrollTo(0,0);return;}String raw=input.getText().toString().trim();if(raw.isEmpty()){input.setError("Добавь текст задания или выбери конспект");input.requestFocus();return;}
        if(mode==0&&AiStudyPrompts.unclearMath(raw)){
            new AlertDialog.Builder(this).setTitle("Проверить условие?")
                .setMessage("В тексте виден пропуск или оборванный знак. Сверь условие с оригиналом: потерянная степень, корень или минус меняют ответ.")
                .setNegativeButton("Исправить текст",(dlg,i)->{input.requestFocus();scroll.post(()->scroll.smoothScrollTo(0,input.getTop()));})
                .setPositiveButton("Оставить как есть",(dlg,i)->prepare(raw)).show();return;
        }
        prepare(raw);
    }
    private void prepare(String raw){AiStudyPrompts.Prompt p;try{p=AiStudyPrompts.make(MODES[mode],raw,quizCount);}catch(IllegalArgumentException ex){toast(failure(ex));return;}if(p.truncated&&mode==1)confirmSections(raw,sourceTitle);
        else if(p.truncated)confirm("Использовать часть материала?","Для этой модели поместится "+p.usedChars+" из "+p.totalChars+" знаков. Ты можешь изменить текст и начать с другой части. Исходная запись останется целой.","Использовать начало",()->generate(p,mode,sourceTitle,quizCount));
        else generate(p,mode,sourceTitle,quizCount);
    }
    // Break only at safe UTF-16 boundaries; no content is discarded between sections.
    static List<String> splitParts(String raw,int limit){
        if(limit<2)throw new IllegalArgumentException("limit");
        List<String> a=new ArrayList<>();int start=0;
        while(start<raw.length()){int end=start+Math.min(limit,raw.length()-start);
            if(end<raw.length()){
                if(Character.isHighSurrogate(raw.charAt(end-1))&&Character.isLowSurrogate(raw.charAt(end)))end--;
                int threshold=start+(end-start)*2/3;
                for(int i=end;i>threshold;i--){char c=raw.charAt(i-1);if(c=='\n'||c=='.'||c=='!'||c=='?'){end=i;break;}}
                if(!Character.isWhitespace(raw.charAt(end-1))&&".!?".indexOf(raw.charAt(end-1))<0)
                    for(int i=end;i>threshold;i--)if(Character.isWhitespace(raw.charAt(i-1))){end=i;break;}
            }
            a.add(raw.substring(start,end));start=end;
        }
        return a;
    }
    private void confirmSections(String raw,String source){
        List<String> chunks=splitParts(raw,AiStudyPrompts.MAX_INPUT_CHARS);
        List<AiStudyPrompts.Prompt> prompts=new ArrayList<>();
        for(String c:chunks)if(!c.trim().isEmpty())prompts.add(AiStudyPrompts.make("summary",c));
        if(prompts.isEmpty()){toast("Нет текста для сокращения");return;}
        confirm("Сократить лекцию по частям?","Весь текст ("+raw.length()+" знаков) будет обработан на телефоне. Частей: "+prompts.size()+". Результат появится по разделам. Это может занять время; можно остановить в любой момент.","Сократить всё",()->generateParts(prompts,1,source,quizCount,raw));
    }
    private void generate(AiStudyPrompts.Prompt p,int ix,String from,int count){
        generateParts(java.util.Collections.singletonList(p),ix,from,count,"");
    }
    private void generateParts(List<AiStudyPrompts.Prompt> parts,int ix,String from,int count,String replay){
        if(busy()||!supported||!installed()||parts.isEmpty())return;
        final boolean direct=selected.isQwen3();
        if(direct){ActivityManager.MemoryInfo mi=memoryNow();if(mi!=null&&mi.lowMemory){
            notice="Android сообщает о нехватке оперативной памяти. Закрой другие приложения или выбери Qwen2.5 1.5B.";managerOpen=true;refresh();toast(notice);return;
        }}
        final String modelFile=AiModels.file(this,selected).getAbsolutePath();
        final int threads=Math.min(ram>0&&ram<4000000000L?2:4,Math.max(1,Runtime.getRuntime().availableProcessors()-1));
        final boolean multi=parts.size()>1;
        final int max=multi?288:ix==2?704:direct?704:512;
        final int contextTokens=direct?2560:2048;
        final AtomicBoolean flag=new AtomicBoolean();cancel=flag;generating=true;final int id=++taskNo;lastBatch=replay;lastPrompt=replay.isEmpty()?parts.get(0):null;answerMode=ix;answerSource=from;answerCount=count;answer="";output.setText("");notice="Загружаем модель. Первый ответ может занять время…";refresh();
        android.view.inputmethod.InputMethodManager ime=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);if(ime!=null)ime.hideSoftInputFromWindow(input.getWindowToken(),0);shell.requestFocus();scroll.post(()->{if(!destroyed)scroll.smoothScrollTo(0,Math.max(0,answerCard.getTop()-d(18)));});
        QUEUE.execute(()->{
            String trouble=null;StringBuilder finished=new StringBuilder();String[] seen={""};int processed=0;
            try{
                for(int i=0;i<parts.size()&&!flag.get();i++){
                    final int n=i+1;final String heading=multi?"Раздел "+n+" из "+parts.size()+"\n":"";
                    if(finished.length()>0)finished.append("\n\n");finished.append(heading);final String prior=finished.toString();seen[0]="";
                    String status=multi?"Сокращаю часть "+n+" из "+parts.size()+"…":"Модель печатает…";post(id,()->{notice=status;answerLabel.setText(status);});
                    final long[] last={0};AiStudyPrompts.Prompt p=parts.get(i);
                    String out=LocalAi.generate(modelFile,p.system,AiStudyPrompts.forDirectAnswer(p.user,direct),max,contextTokens,threads,flag,s->{
                        if(s==null)return;
                        // Qwen3 can stream a tagged reasoning block before its public answer; buffer it, never save it.
                        if(direct&&!s.contains("</think>"))return;
                        final String display=direct?AiStudyPrompts.finalText(s):s;if(display.isEmpty())return;
                        seen[0]=display;long now=SystemClock.elapsedRealtime();if(now-last[0]<180)return;last[0]=now;
                        post(id,()->{if(flag.get())return;answer=cap(prior+display,50000);output.setText(answer);});
                    });
                    String result=(out==null||out.isEmpty()?seen[0]:(direct?AiStudyPrompts.finalText(out):out)).trim();seen[0]="";
                    if(result.isEmpty()){if(!flag.get())trouble="Модель не вернула текст"+(multi?" для части "+n:"")+". Попробуй упростить запрос.";break;}
                    finished.append(result);if(!flag.get())processed++;
                    if(finished.length()>50000){trouble="Достигнут предел результата в 50 000 знаков. Сохрани этот текст и обработай оставшуюся часть отдельно.";break;}
                }
            }catch(Exception|LinkageError|OutOfMemoryError e){trouble=failure(e);}
            final String result=cap(finished.toString()+seen[0],50000).trim();final String error=trouble;final int done=processed;
            post(id,()->{cancel=null;generating=false;answer=result;output.setText(result);
                notice=flag.get()?(answer.isEmpty()?"Ответ остановлен.":"Ответ остановлен. Ниже незаконченный текст."):error!=null?"Не удалось закончить: "+error:result.isEmpty()?"Модель не вернула текст.":"Ответ готов · "+TITLES[ix]+(parts.get(0).truncated?" · по части текста":"");
                if(multi)notice+=" · Готово частей: "+done+" из "+parts.size();refresh();
            });
        });
    }
    private void saveNote(){if(busy()||answer.trim().isEmpty())return;LinearLayout form=col(this);pad(form,20,10);copy(form,"Будет создан отдельный конспект. Исходная запись не изменится.");gap(form,8);EditText title=field("Заголовок",120,false);String suffix=answerSource.isEmpty()?"":": "+answerSource;title.setText(cap((answerMode==0?"Разбор задания":answerMode==1?"Краткий конспект":"Вопросы для подготовки")+suffix,120));form.addView(title);gap(form,8);EditText result=field("Текст конспекта",50000,true);result.setMaxLines(5);result.setText(answer);form.addView(result);ScrollView wrap=new ScrollView(this);wrap.addView(form);AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Новый конспект").setView(wrap).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(o->{String name=title.getText().toString().trim(),value=result.getText().toString().trim();if(name.isEmpty()){title.setError("Введи заголовок");return;}if(value.isEmpty()){result.setError("Нужен текст конспекта");return;}try{JSONArray notes=Store.items(this,"notes");JSONObject n=new JSONObject();n.put("id",UUID.randomUUID().toString()).put("title",name).put("text",value).put("date",java.time.LocalDate.now().toString());notes.put(n);Store.save(this,"notes",notes);dialog.dismiss();toast("Сохранено в «Конспекты»");}catch(Exception e){toast("Не удалось сохранить: "+failure(e));}}));dialog.show();}
    private void saveDeck(){if(busy())return;List<AiStudyPrompts.Pair> pairs=AiStudyPrompts.parseQuiz(answer,answerCount);if(pairs.isEmpty()){toast("Не удалось выделить пары. Можно сохранить ответ конспектом.");return;}LinearLayout form=col(this);pad(form,20,10);copy(form,"Проверь ответы модели. После подтверждения карточки появятся в разделе «Карточки и тесты».");gap(form,8);EditText title=field("Название набора",100,false);title.setText(cap(answerSource.isEmpty()?"Мой тест":answerSource,100));form.addView(title);int i=0;for(AiStudyPrompts.Pair p:pairs){gap(form,12);form.addView(txt(this,(++i)+". "+p.question,15,INK,true));gap(form,4);copy(form,p.answer);}ScrollView s=new ScrollView(this);s.addView(form);AlertDialog dlg=new AlertDialog.Builder(this).setTitle("Проверка карточек · "+pairs.size()).setView(s).setNegativeButton("Не сохранять",null).setPositiveButton("Создать набор",null).create();dlg.setOnShowListener(v->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(o->{String name=title.getText().toString().trim();if(name.isEmpty()){title.setError("Нужно название");return;}try{AiStudyPrompts.saveQuiz(this,name,pairs);dlg.dismiss();toast("Создан новый набор карточек");}catch(Exception e){toast("Не удалось сохранить: "+failure(e));}}));dlg.show();}
    @Override public void onBackPressed(){if(busy()){confirm("Прервать работу и выйти?",generating?"Генерация остановится. Ответ не будет сохранён автоматически.":"Операция с файлом модели будет остановлена.","Выйти",()->{stop();finish();});}else super.onBackPressed();}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("lastBatch",cap(lastBatch,EDIT_LIMIT));b.putBoolean("materialDraft",materialDraft);b.putInt("mode",mode);b.putInt("am",answerMode);b.putInt("q",quizCount);b.putInt("answerCount",answerCount);if(lastPrompt!=null){int sep=lastPrompt.user.indexOf('\n');if(sep>=0)b.putString("replay",cap(lastPrompt.user.substring(sep+1),AiStudyPrompts.MAX_INPUT_CHARS));}b.putString("answer",cap(answer,50000));b.putString("source",sourceTitle);b.putString("answerSource",answerSource);b.putString("picker",pendingImport);b.putString("input",input==null?"":cap(input.getText().toString(),50000));b.putString("notice",cap(notice,800));b.putBoolean("manager",managerOpen);b.putBoolean("gen",busy()&&generating);b.putBoolean("transfer",busy()&&!generating);}
    @Override protected void onDestroy(){destroyed=true;if(cancel!=null)cancel.set(true);super.onDestroy();}
}
