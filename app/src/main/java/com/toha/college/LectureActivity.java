package com.toha.college;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.media.AudioRecord;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.AtomicFile;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import static com.toha.college.Ui.*;

/** Foreground-only recorder. Raw audio and editable transcripts never leave private storage. */
public final class LectureActivity extends Activity {
    private static final int MIC=61,PICK=62,MAX_NOTE=50000;
    private static final int IDLE=0,RECORD=1,PLAY=2,ASR=3,MODEL=4;
    private final Locale ru=new Locale("ru","RU");
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final List<VoiceModels.Model> models=VoiceModels.options();
    private AtomicBoolean cancel=new AtomicBoolean(false);
    private AudioRecord mic; private int state=IDLE,token; private boolean resumed,permissionGrantedPending,disposed,internal,dirty;
    private String speechLang="ru";private File dir,selected;private VoiceModels.Model model,pickModel;
    private TextView record,previous,status,audioLabel,play,trash,modelBtn,languageBtn,install,importBtn,recognize,stopBtn,save,summary;
    private EditText editor;
    private final Runnable saveLater=()->flushEdits();
    private final Runnable cap=()->{if(state==RECORD)stopWork();};
    private final BroadcastReceiver locked=new BroadcastReceiver(){public void onReceive(Context c,Intent i){if(state==RECORD||state==PLAY)stopWork();}};

    @Override public void onCreate(Bundle b){
        super.onCreate(b); Ui.load(this); getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        dir=new File(getNoBackupFilesDir(),"lectures");dir.mkdirs();
        model=models.get(0);speechLang="en".equals(getPreferences(0).getString("lecture_lang","ru"))?"en":"ru";
        String modelId=getPreferences(0).getString("model","");
        for(VoiceModels.Model m:models)if(m.id.equals(modelId))model=m;
        if(!VoiceModels.installed(this,model))for(VoiceModels.Model m:models)if(VoiceModels.installed(this,m)){model=m;break;}
        if(b!=null && b.getString("pick_model")!=null)for(VoiceModels.Model m:models)if(m.id.equals(b.getString("pick_model")))pickModel=m;
        assemble();reselect();refresh();
        if(Build.VERSION.SDK_INT>=33)registerReceiver(locked,new IntentFilter(Intent.ACTION_SCREEN_OFF),Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(locked,new IntentFilter(Intent.ACTION_SCREEN_OFF));
    }
    private void assemble(){
        LinearLayout shell=col(this);shell.setFocusableInTouchMode(true);shell.setBackgroundColor(BG);
        shell.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        setContentView(shell);ScrollView sc=new ScrollView(this);shell.addView(sc,new LinearLayout.LayoutParams(-1,-1));LinearLayout body=col(this);pad(body,18,14);sc.addView(body);
        NotebookHeading.back(body,"К учёбе",this::finish);
        gap(body,14);NotebookHeading.add(body,"Запись лекции","С ПАРЫ  /  АУДИО","audio");
        body.addView(txt(this,"Запись и расшифровка остаются на телефоне. Интернет нужен только для загрузки модели.",15,MUTED,false));
        LinearLayout a=section(body,"01","Диктофон");
        a.addView(txt(this,"Записывай только с разрешения преподавателя. Микрофон выключается при сворачивании приложения и блокировке экрана. До 90 минут (около 173 МБ за полную пару).",14,MUTED,false));
        record=button(a,"Начать запись",true,()->recordTap());
        previous=button(a,"Мои записи",false,()->chooseFile());
        audioLabel=line(a,"");play=button(a,"Послушать запись",false,()->play());trash=button(a,"Удалить запись…",false,()->delete());
        LinearLayout v=section(body,"02","Расшифровка");
        v.addView(txt(this,"Аудио обрабатывается на телефоне. Модель речи скачивается один раз и отличается от текстовой модели помощника.",14,MUTED,false));
        modelBtn=button(v,"Модель",false,()->chooseModel());languageBtn=button(v,"Язык речи",false,()->chooseLanguage());install=button(v,"Скачать модель",false,()->confirmDownload());
        importBtn=button(v,"Выбрать файл модели",false,()->pick());recognize=button(v,"Распознать на телефоне",true,()->confirmTranscribe());
        status=line(v,"");status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        stopBtn=button(v,"Отменить операцию",false,()->stopWork());
        LinearLayout e=section(body,"03","Текст лекции");
        e.addView(txt(this,"Проверь имена, формулы и термины. Правки автоматически сохраняются рядом с аудио.",14,MUTED,false));gap(e,10);
        editor=new EditText(this);editor.setSaveEnabled(false);editor.setTextColor(INK);editor.setHintTextColor(MUTED);editor.setTextSize(16);editor.setMinLines(4);editor.setMaxLines(14);
        editor.setGravity(Gravity.TOP|Gravity.START);editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editor.setHint("Здесь появится расшифровка");editor.setBackground(NotebookHeading.input(this));pad(editor,12,10);e.addView(editor,new LinearLayout.LayoutParams(-1,-2));
        editor.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int p,int c){
            if(internal||selected==null)return;dirty=true;main.removeCallbacks(saveLater);main.postDelayed(saveLater,650);editButtons();
        }public void afterTextChanged(Editable s){}});
        save=button(e,"Сохранить в конспекты",false,()->saveNotes());summary=button(e,"Сократить в ИИ-помощнике",true,()->summarize());gap(body,24);Ui.animateIn(body);
    }
    private LinearLayout section(LinearLayout body,String tag,String title){gap(body,16);LinearLayout a=NotebookHeading.panel(this);body.addView(a,new LinearLayout.LayoutParams(-1,-2));LinearLayout line=row(this);a.addView(line);line.addView(overline(this,tag+"  /",ACCENT));hgap(line,8);line.addView(txt(this,title,20,INK,true));gap(a,10);return a;}
    private TextView line(LinearLayout a,String text){gap(a,10);TextView t=txt(this,text,14,MUTED,false);a.addView(t);return t;}
    private TextView button(LinearLayout a,String label,boolean primary,Runnable run){gap(a,7);TextView t=txt(this,label,15,primary?PRIMARY_INK:INK,true);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(this,46));pad(t,8,7);NotebookHeading.control(t,primary?PRIMARY:SURFACE2,primary,v->run.run());a.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;}
    private void enable(TextView b,boolean on){b.setEnabled(on);b.setAlpha(on?1:.46f);}
    private void text(String s){status.setText(s);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private static String time(long sec){return String.format(Locale.ROOT,"%02d:%02d",sec/60,sec%60);}
    private String label(File f){try{long t=Long.parseLong(f.getName().substring(0,f.getName().indexOf('-')));return "Лекция · "+new SimpleDateFormat("d MMM, HH:mm",ru).format(new Date(t));}catch(Exception e){return "Лекция";}}
    private String desc(File f){return label(f)+"   ·   "+time(f.length()/LectureAudio.BYTES_PER_SEC);}
    private File[] records(){File[] files=dir.listFiles((d,n)->n.matches("[0-9]{10,16}-[a-f0-9-]{36}\\.pcm"));if(files==null)return new File[0];Arrays.sort(files,(a,b)->b.getName().compareTo(a.getName()));return files;}
    private void reselect(){File[] files=records();if(files.length==0){load(null);return;}String chosen=getPreferences(0).getString("selected","");for(File f:files)if(f.getName().equals(chosen)&&f.length()>0){load(f);return;}for(File f:files)if(f.length()>0){load(f);return;}load(null);}
    private AtomicFile sidecar(File f){return new AtomicFile(new File(dir,f.getName()+".txt"));}
    private void load(File f){selected=f;String txt="";if(f!=null){getPreferences(0).edit().putString("selected",f.getName()).apply();
        try{txt=new String(sidecar(f).readFully(),StandardCharsets.UTF_8);}catch(FileNotFoundException missing){}catch(IOException ex){toast("Не удалось открыть сохранённый текст.");}}
        setDraft(txt);if(status!=null)text(f!=null?"Запись готова к прослушиванию.":"Сначала запиши лекцию.");}
    private void setDraft(String s){internal=true;try{editor.setText(s);editor.setSelection(0);}finally{internal=false;}dirty=false;editButtons();}
    private static void write(AtomicFile af,String s)throws IOException{FileOutputStream stream=null;try{stream=af.startWrite();stream.write(s.getBytes(StandardCharsets.UTF_8));af.finishWrite(stream);}catch(IOException e){if(stream!=null)af.failWrite(stream);throw e;}}
    private boolean flushEdits(){main.removeCallbacks(saveLater);if(!dirty||selected==null)return true;
        try{write(sidecar(selected),editor.getText().toString());dirty=false;return true;}catch(IOException e){text("Не удалось сохранить черновик. Освободи место и повтори.");return false;}}
    private void refresh(){
        boolean idle=state==IDLE,has=selected!=null&&selected.length()>0,ready=VoiceModels.installed(this,model);
        record.setText(state==RECORD?"■  Остановить запись":"●  Начать запись");enable(record,idle||state==RECORD);enable(previous,idle&&records().length>0);
        audioLabel.setText(state==RECORD?"Микрофон включён":has?desc(selected): "Записи пока нет");
        if(idle)audioLabel.append("  ·  Свободно "+mb(dir.getUsableSpace()));
        play.setText(state==PLAY?"■  Остановить воспроизведение":"▶  Послушать запись");enable(play,(idle&&has)||state==PLAY);enable(trash,idle&&has);
        modelBtn.setText("Модель: "+model.label+"  ▾");enable(modelBtn,idle);languageBtn.setText("Язык лекции: "+("en".equals(speechLang)?"английский":"русский")+"  ▾");enable(languageBtn,idle);
        install.setText(ready?"Модель установлена":"Скачать · "+mb(model.bytes));enable(install,idle&&!ready);
        enable(importBtn,idle&&!ready);enable(recognize,idle&&has&&ready&&LocalSpeech.supported());
        stopBtn.setVisibility(state==MODEL||state==ASR?android.view.View.VISIBLE:android.view.View.GONE);
        editor.setEnabled(idle&&has);editButtons();
        if(idle&&!LocalSpeech.supported())text("Распознавание речи недоступно на этой архитектуре. Запись и прослушивание работают.");
    }
    private void editButtons(){if(save==null||summary==null)return;boolean ok=state==IDLE&&selected!=null&&editor.length()>0;enable(save,ok);enable(summary,ok);}
    private static String mb(long bytes){return String.format(Locale.ROOT,"%.1f МБ",bytes/1000000.0);}
    private void chooseFile(){if(!flushEdits())return;File[] fs=records();ArrayList<File> valid=new ArrayList<>();for(File f:fs)if(f.length()>0)valid.add(f);
        if(valid.isEmpty()){toast("Сохранённых записей пока нет.");return;}String[] labels=new String[valid.size()];for(int i=0;i<labels.length;i++)labels[i]=desc(valid.get(i));
        new AlertDialog.Builder(this).setTitle("Мои записи").setItems(labels,(d,w)->{load(valid.get(w));refresh();}).setNegativeButton("Назад",null).show();}
    private void delete(){if(selected==null)return;final File f=selected;new AlertDialog.Builder(this).setTitle("Удалить запись?").setMessage(desc(f)+"\nАудио и черновик будут удалены с телефона. Уже добавленные конспекты останутся.")
        .setNegativeButton("Оставить",null).setPositiveButton("Удалить",(d,w)->{if(!f.delete()){toast("Не удалось удалить аудио.");return;}main.removeCallbacks(saveLater);dirty=false;sidecar(f).delete();reselect();refresh();}).show();}
    private void chooseModel(){String[] names=new String[models.size()];for(int i=0;i<names.length;i++){VoiceModels.Model m=models.get(i);names[i]=m.label+" · "+mb(m.bytes)+(VoiceModels.installed(this,m)?" ✓":"");}
        new AlertDialog.Builder(this).setTitle("Модель для русского языка").setItems(names,(d,w)->{model=models.get(w);getPreferences(0).edit().putString("model",model.id).apply();refresh();}).setNegativeButton("Закрыть",null).show();}
    private void chooseLanguage(){
        new AlertDialog.Builder(this).setTitle("На каком языке лекция?").setSingleChoiceItems(new String[]{"Русский","Английский"},"en".equals(speechLang)?1:0,(d,w)->{speechLang=w==1?"en":"ru";getPreferences(0).edit().putString("lecture_lang",speechLang).apply();d.dismiss();refresh();}).setNegativeButton("Назад",null).show();}
    private void confirmDownload(){VoiceModels.Model m=model;new AlertDialog.Builder(this).setTitle("Скачать "+m.label+"?").setMessage("Однократная загрузка: "+mb(m.bytes)+". Используй Wi-Fi. Твои записи никуда не отправляются.")
        .setNegativeButton("Не сейчас",null).setPositiveButton("Скачать",(d,w)->transfer(m,null)).show();}
    private void pick(){pickModel=model;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
        try{startActivityForResult(i,PICK);}catch(RuntimeException ex){pickModel=null;toast("На телефоне нет выбора файлов.");}}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
        if(request==PICK){VoiceModels.Model m=pickModel;pickModel=null;if(m!=null&&state==IDLE&&result==RESULT_OK&&data!=null&&data.getData()!=null)transfer(m,data.getData());}}
    private int begin(int type){state=type;cancel=new AtomicBoolean(false);int t=++token;refresh();return t;}
    private void post(int t,Runnable r){main.post(()->{if(!disposed&&t==token)r.run();});}
    private void done(int t,String message){post(t,()->{main.removeCallbacks(cap);mic=null;getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);state=IDLE;refresh();text(message);});}
    private String error(Throwable e){String m=e.getMessage();return m==null||m.isEmpty()?"Не удалось завершить. Попробуй ещё раз.":m;}
    private void transfer(VoiceModels.Model m,Uri uri){if(state!=IDLE)return;int t=begin(MODEL);AtomicBoolean c=cancel;text(uri==null?"Загрузка модели…":"Проверка файла…");
        worker.execute(()->{try{final long[] last={-1};VoiceModels.Progress p=(n,total)->{long percent=total>0?n*100/total:0;if(percent!=last[0]){last[0]=percent;post(t,()->text((uri==null?"Загрузка: ":"Импорт: ")+percent+"%"));}};
            if(uri==null)VoiceModels.download(getApplicationContext(),m,c,p);else VoiceModels.importModel(getApplicationContext(),m,uri,c,p);
            done(t,"Модель речи готова. Теперь можно распознать запись.");}catch(Exception e){done(t,c.get()?"Операция отменена.":"Модель не установлена: "+error(e));}});}
    private void recordTap(){if(state==RECORD){stopWork();return;}if(state!=IDLE||!flushEdits())return;
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED){startCapture();return;}
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);}
    @Override public void onRequestPermissionsResult(int req,String[] ps,int[] gs){super.onRequestPermissionsResult(req,ps,gs);if(req!=MIC)return;
        if(gs.length>0&&gs[0]==PackageManager.PERMISSION_GRANTED){permissionGrantedPending=true;if(resumed)startPending();}
        else{permissionGrantedPending=false;text("Без микрофона запись недоступна. Остальные функции работают.");new AlertDialog.Builder(this).setTitle("Нужен доступ к микрофону").setMessage("Разреши микрофон для «Колледж+» в настройках Android. Он используется только после нажатия «Начать запись».").setNegativeButton("Позже",null).setPositiveButton("Настройки приложения",(d,w)->{try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}catch(Exception ignored){}}).show();}}
    private void startPending(){if(permissionGrantedPending&&resumed&&!disposed){permissionGrantedPending=false;startCapture();}}
    private void startCapture(){if(state!=IDLE||!resumed||!flushEdits())return;
        final AudioRecord r;try{r=LectureAudio.open(dir);}catch(Exception e){text("Не удалось начать запись: "+error(e));return;}
        mic=r;File f=new File(dir,System.currentTimeMillis()+"-"+UUID.randomUUID()+".pcm");int t=begin(RECORD);AtomicBoolean c=cancel;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);main.postDelayed(cap,LectureAudio.LIMIT_SEC*1000L);text("Идёт запись. Экран останется включённым.");
        worker.execute(()->{String msg="Запись сохранена.";
            try{if(LectureAudio.capture(r,f,c,s->post(t,()->audioLabel.setText("●  Запись   "+time(s)+" / 90:00"))))msg="90 минут: запись сохранена. Можно начать следующую.";}
            catch(Exception e){msg="Запись остановлена: "+error(e);}final String result=msg;
            post(t,()->{main.removeCallbacks(cap);mic=null;getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);state=IDLE;
                if(f.length()>0)load(f);refresh();text(f.length()>0?result:"Запись не сохранена: звука не получено.");});});}
    private void play(){if(state==PLAY){stopWork();return;}if(state!=IDLE||selected==null||!flushEdits())return;
        File f=selected;int t=begin(PLAY);AtomicBoolean c=cancel;text("Воспроизведение…");worker.execute(()->{try{LectureAudio.play(f,c,s->post(t,()->text("Прослушивание: "+time(s)+" / "+time(f.length()/LectureAudio.BYTES_PER_SEC))));done(t,c.get()?"Воспроизведение остановлено.":"Запись прослушана.");}catch(Exception e){done(t,error(e));}});}
    private void stopWork(){if(state==IDLE)return;cancel.set(true);if(state==RECORD){LectureAudio.stop(mic);main.removeCallbacks(cap);}text("Остановка…");}
    private void confirmTranscribe(){if(state!=IDLE||selected==null||!flushEdits())return;
        if(editor.length()==0){transcribe();return;}
        new AlertDialog.Builder(this).setTitle("Заменить черновик?").setMessage("После успешного распознавания новый текст заменит текущий. Отмена или ошибка оставят черновик без изменений.").setNegativeButton("Нет",null).setPositiveButton("Распознать",(d,w)->transcribe()).show();}
    private void transcribe(){if(state!=IDLE||selected==null)return;File f=selected;File weights=VoiceModels.file(this,model);
        final String language=speechLang;int t=begin(ASR);AtomicBoolean c=cancel;text("Подготовка модели. Длинная запись может обрабатываться несколько минут…");
        worker.execute(()->{try{String result=LocalSpeech.transcribe(weights.getAbsolutePath(),f.getAbsolutePath(),language,Math.max(1,Math.min(4,Runtime.getRuntime().availableProcessors()-1)),c,
            (acc,pct)->post(t,()->{if(!c.get()){String tail=acc==null?"":acc.trim();if(tail.length()>150)tail="…"+tail.substring(tail.length()-150);text("Распознавание: "+Math.max(0,Math.min(100,pct))+"%"+(tail.isEmpty()?"":"\n"+tail));}}));
            if(c.get()){done(t,"Распознавание отменено. Оригинальная запись не изменена.");return;}
            if(result==null||result.trim().isEmpty()){done(t,"Разборчивой речи не найдено. Аудио и прежний черновик сохранены.");return;}
            String resultText=result.trim();write(sidecar(f),resultText);post(t,()->{state=IDLE;setDraft(resultText);refresh();text("Готово. Проверь текст, прежде чем сохранять конспект.");});
        }catch(Exception|LinkageError e){done(t,c.get()?"Распознавание отменено.":"Не удалось распознать: "+error(e));}});}
    private static List<String> split(String s){ArrayList<String> chunks=new ArrayList<>();int off=0;
        while(off<s.length()){int end=Math.min(s.length(),off+MAX_NOTE);if(end<s.length()){
            if(Character.isHighSurrogate(s.charAt(end-1)))end--;
            for(int i=end-1;i>=Math.max(off+1,end-700);i--){if(Character.isWhitespace(s.charAt(i))){end=i+1;break;}}}
            chunks.add(s.substring(off,end));off=end;}return chunks;}
    private void saveNotes(){if(!flushEdits()||selected==null)return;String s=editor.getText().toString();if(s.trim().isEmpty())return;
        List<String> pieces=split(s);EditText title=new EditText(this);title.setSingleLine(true);title.setText(label(selected));title.selectAll();title.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(160)});
        new AlertDialog.Builder(this).setTitle("Сохранить в конспекты").setMessage(pieces.size()==1?"Название нового конспекта:":"Текст будет целиком сохранён в "+pieces.size()+" частях. Название:")
            .setView(title).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,w)->{
                JSONArray notes=Store.items(this,"notes");if(notes.length()+pieces.size()>5000){toast("Слишком много конспектов. Запись и черновик сохранены.");return;}
                String name=title.getText().toString().trim();if(name.isEmpty())name=label(selected);String day=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date());
                try{for(int j=0;j<pieces.size();j++)notes.put(new JSONObject().put("id",UUID.randomUUID().toString()).put("title",name+(pieces.size()>1?" · "+(j+1)+"/"+pieces.size():"")).put("text",pieces.get(j)).put("date",day));Store.save(this,"notes",notes);text("Сохранено в конспекты: "+name);toast("Конспект сохранён");}catch(Exception ex){text("Не удалось сохранить конспект: "+error(ex));}
            }).show();}
    private void summarize(){if(!flushEdits()||selected==null)return;String s=editor.getText().toString();if(s.trim().isEmpty())return;List<String> ps=split(s);
        if(ps.size()==1){openAi(s);return;}String[] labels=new String[ps.size()];for(int i=0;i<labels.length;i++)labels[i]="Часть "+(i+1)+" / "+ps.size()+" · "+ps.get(i).length()+" знаков";
        new AlertDialog.Builder(this).setTitle("Какую часть сократить?").setMessage(null).setItems(labels,(d,w)->openAi(ps.get(w))).setNegativeButton("Назад",null).show();toast("Полная расшифровка остаётся в записи. Помощник откроет выбранную часть.");}
    private void openAi(String s){startActivity(new Intent(this,AiActivity.class).putExtra("ai_mode","summary").putExtra("ai_prefill",s).putExtra("ai_source",label(selected)));}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);if(pickModel!=null)out.putString("pick_model",pickModel.id);}
    @Override protected void onResume(){super.onResume();resumed=true;startPending();}
    @Override protected void onPause(){resumed=false;if(state==RECORD||state==PLAY)stopWork();flushEdits();super.onPause();}
    @Override protected void onDestroy(){disposed=true;cancel.set(true);LectureAudio.stop(mic);main.removeCallbacksAndMessages(null);worker.shutdown();unregisterReceiver(locked);getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);super.onDestroy();}
}
