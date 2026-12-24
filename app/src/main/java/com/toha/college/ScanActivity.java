package com.toha.college;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.text.Editable;
import android.text.TextWatcher;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.InputFilter;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.*;
import org.json.*;

import static com.toha.college.Ui.*;

/** A local, editable OCR workflow: choose one page, review the result, explicitly save a note. */
public final class ScanActivity extends Activity {
    private static final int PICK=20,CAPTURE=21,LIMIT=50000;
    private static final int GRANT=Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static final String DEFAULT_TIP="Сними одну страницу ровно, при хорошем освещении. Русский и английский печатный текст распознаются без интернета; почерк может читаться хуже.";
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private LinearLayout rootBox;private TextView status,choose,camera,turn,save,retry;
    private boolean homework; private TextView sendAi,modeButton,reset,compare,confidence;
    private static final String[] MODES={"Авто · вся страница","Сплошной абзац","Отдельные подписи и формулы","Одна строка"};
    private int mode=0,score=-1;private boolean edited=false,internal=false,priorScan=false,stale=false;
    private LinearLayout cropTools;private ScrollView scroller;private int pendingRotation;private Uri pendingUri;private boolean pendingOcr;
    private RectF selected=new RectF(0,0,1,1);
    private CropPhoto image;private EditText title,text;private ProgressBar progress;
    private Uri capture;private File source;private int turns,seq;private boolean busy,dead;private Bitmap preview;
    private int dpn(int n){return dp(this,n);}
    private File workdir(){File d=new File(getCacheDir(),"scan-pages");d.mkdirs();return d;}
    @Override public void onCreate(Bundle b){
        super.onCreate(b); Ui.load(this); homework=getIntent().getBooleanExtra("scan_homework",false);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        ScrollView scroll=new ScrollView(this);scroller=scroll;scroll.setBackgroundColor(BG);scroll.setFillViewport(true);
        scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        rootBox=col(this);rootBox.setFocusableInTouchMode(true);rootBox.setPadding(dpn(18),dpn(12),dpn(18),dpn(30));scroll.addView(rootBox);setContentView(scroll);
        NotebookHeading.back(rootBox,"Назад",this::leave);
        gap(rootBox,14);NotebookHeading.add(rootBox,homework?"Фото задания":"Сканер конспектов","ФОТО  /  OCR","scan");rootBox.addView(txt(this,homework?"Сними условие и проверь формулы и знаки. Помощник получит только текст, который ты подтвердишь. Всё останется на телефоне.":DEFAULT_TIP,14,MUTED,false));
        gap(rootBox,18);LinearLayout actions=row(this);rootBox.addView(actions);
        choose=button("Из галереи",true,()->chooseSource(false));camera=button("Снять фото",false,()->chooseSource(true));
        actions.addView(choose,new LinearLayout.LayoutParams(0,-2,1));hgap(actions,8);actions.addView(camera,new LinearLayout.LayoutParams(0,-2,1));
        gap(rootBox,14);progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(ACCENT));rootBox.addView(progress,new LinearLayout.LayoutParams(-1,dpn(5)));progress.setVisibility(View.GONE);
        gap(rootBox,6);status=txt(this,"Выбери фото или сделай снимок",14,ACCENT,false);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);rootBox.addView(status);
        gap(rootBox,10);cropTools=col(this);rootBox.addView(cropTools);cropTools.setVisibility(View.GONE);
        NotebookHeading.marker(cropTools,"01  /  ОБЛАСТЬ ЧТЕНИЯ");
        image=new CropPhoto(this);image.changed=()->{selected=image.area();selectionChanged();};image.accessible=this::cropNumbers;cropTools.addView(image,new LinearLayout.LayoutParams(-1,dpn(285)));
        gap(cropTools,6);cropTools.addView(txt(this,"Потяни углы рамки к тексту. Внутри рамку можно передвинуть. Исходное фото не изменится.",13,MUTED,false));gap(cropTools,8);
        LinearLayout tools=row(this);cropTools.addView(tools);turn=button("Повернуть ↻",false,()->process(null,(turns+1)%4,false));reset=button("Вся страница",false,()->{selected=new RectF(0,0,1,1);image.setArea(selected);selectionChanged();});
        tools.addView(turn,new LinearLayout.LayoutParams(0,-2,1));hgap(tools,6);tools.addView(reset,new LinearLayout.LayoutParams(0,-2,1));
        gap(cropTools,6);TextView bounds=button("Задать границы в процентах",false,this::cropNumbers);cropTools.addView(bounds);
        gap(cropTools,10);NotebookHeading.marker(cropTools,"02  /  РЕЖИМ ЧТЕНИЯ");
        modeButton=button("Режим: "+MODES[mode]+"  ▾",false,()->new AlertDialog.Builder(this).setTitle("Что внутри рамки?").setSingleChoiceItems(MODES,mode,(dlg,n)->{dlg.dismiss();if(mode!=n){mode=n;modeButton.setText("Режим: "+MODES[mode]+"  ▾");selectionChanged();}}).setNegativeButton("Отмена",null).show());cropTools.addView(modeButton);
        gap(cropTools,6);retry=button("Распознать выделенное",true,this::confirmRetry);cropTools.addView(retry);
        gap(cropTools,4);cropTools.addView(txt(this,"Формулы и почерк нужно сверять вручную: особенно степени, дроби и знаки минуса.",13,MUTED,false));
        gap(cropTools,8);compare=button("Увеличить фото для сверки",false,this::compare);cropTools.addView(compare);
        confidence=txt(this,"",13,ACCENT,false);confidence.setTypeface(Typeface.MONOSPACE);confidence.setLineSpacing(dpn(2),1);confidence.setVisibility(View.GONE);rootBox.addView(confidence);gap(rootBox,5);
        title=field("Название конспекта",false,120);if(!homework){gap(rootBox,18);rootBox.addView(overline(this,"ЗАГОЛОВОК",MUTED));gap(rootBox,6);rootBox.addView(title);}
        gap(rootBox,14);rootBox.addView(overline(this,"ТЕКСТ · МОЖНО ИСПРАВИТЬ",MUTED));gap(rootBox,6);text=field("Здесь появится распознанный текст",true,LIMIT);rootBox.addView(text);
        text.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence v,int a,int c,int e){} public void onTextChanged(CharSequence v,int a,int b,int c){if(!internal){edited=true;updateConfidence();}}public void afterTextChanged(Editable e){}});
        gap(rootBox,14);save=button("Сохранить в конспекты",true,this::saveNote);
        if(!homework){rootBox.addView(save);gap(rootBox,8);}
        sendAi=button("Разобрать с ИИ",homework,this::passToAi);rootBox.addView(sendAi);rootBox.requestFocus();Ui.animateIn(rootBox);
        File d=workdir();File[] fs=d.listFiles();if(fs!=null)for(File f:fs)if(f.lastModified()<System.currentTimeMillis()-86400000L)f.delete();
        if(b!=null){
            String c=b.getString("capture"),name=b.getString("stage");
            if(c!=null)capture=Uri.parse(c);turns=b.getInt("turns",0);mode=Math.max(0,Math.min(3,b.getInt("mode",0)));modeButton.setText("Режим: "+MODES[mode]+"  ▾");
            selected=safeArea(b.getFloatArray("area"));title.setText(b.getString("heading",""));internal=true;text.setText(b.getString("body",""));internal=false;
            score=b.getInt("score",-1);priorScan=b.getBoolean("scanned");edited=b.getBoolean("edited");stale=b.getBoolean("stale");updateConfidence();
            if(name!=null&&name.matches("page-[0-9a-f-]+\\.img")){source=new File(d,name);if(!source.isFile())source=null;}
            String u=b.getString("pendingUri");Uri pending=u==null?null:Uri.parse(u);if(pending!=null&&!"content".equals(pending.getScheme()))pending=null;
            if(source!=null||pending!=null)process(pending,b.getInt("pendingRot",turns),b.getBoolean("pendingOcr"));

        }
    }
    private TextView button(String s,boolean accent,Runnable r){
        TextView v=txt(this,s,15,accent?PRIMARY_INK:INK,true);v.setGravity(Gravity.CENTER);v.setMinimumHeight(dpn(46));pad(v,12,10);NotebookHeading.control(v,accent?PRIMARY:SURFACE,accent,w->r.run());return v;
    }
    private EditText field(String hint,boolean multi,int max){
        EditText e=new EditText(this);e.setSingleLine(!multi);
        e.setInputType(InputType.TYPE_CLASS_TEXT|(multi?InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES:InputType.TYPE_TEXT_FLAG_CAP_SENTENCES));
        e.setHint(hint);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setTextSize(15);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});e.setBackground(NotebookHeading.input(this));e.setGravity(Gravity.TOP|Gravity.START);pad(e,14,12);if(multi){e.setMinLines(4);e.setMaxLines(12);e.setVerticalScrollBarEnabled(true);}return e;
    }
    private void chooseSource(boolean cam){
        if(busy)return;
        if(!text.getText().toString().trim().isEmpty()){
            new AlertDialog.Builder(this).setTitle("Открыть другую страницу?").setMessage("Текущий текст останется в редакторе. Заменить его можно после выбора области и повторного распознавания.").setNegativeButton("Отмена",null).setPositiveButton("Открыть",(d,w)->launch(cam)).show();
        }else launch(cam);
    }
    private void launch(boolean cam){
        try{
            if(cam){
                capture=ScanPhotoProvider.create(this);
                Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);i.putExtra(MediaStore.EXTRA_OUTPUT,capture);i.setClipData(ClipData.newRawUri("Страница",capture));i.addFlags(GRANT);startActivityForResult(i,CAPTURE);
            }else{
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(i,PICK);
            }
        }catch(Exception e){clearCapture();status.setText(cam?"Камера недоступна. Сними страницу обычной камерой и выбери фото из галереи.":"Не удалось открыть список фотографий.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==CAPTURE){Uri u=capture;
            if(u!=null){try{revokeUriPermission(u,GRANT);}catch(Exception ignored){}}
            if(result==RESULT_OK&&u!=null){process(u,0,false);}else clearCapture();
        }else if(request==PICK&&result==RESULT_OK&&data!=null&&data.getData()!=null&&"content".equals(data.getData().getScheme())){process(data.getData(),0,false);}
    }
    private void clearCapture(){if(capture!=null){try{revokeUriPermission(capture,GRANT);ScanPhotoProvider.file(this,capture).delete();}catch(Exception ignored){}capture=null;}}
    static RectF safeArea(float[] a){if(a==null||a.length!=4)return new RectF(0,0,1,1);for(float v:a)if(Float.isNaN(v)||Float.isInfinite(v)||v<0||v>1)return new RectF(0,0,1,1);
        return (a[2]-a[0]<.025f||a[3]-a[1]<.025f)?new RectF(0,0,1,1):new RectF(a[0],a[1],a[2],a[3]);}
    static Rect pixelRect(RectF area,int w,int h){int l=Math.max(0,Math.min(w-1,(int)Math.floor((double)area.left*w))),t=Math.max(0,Math.min(h-1,(int)Math.floor((double)area.top*h)));
        int r=Math.max(l+1,Math.min(w,(int)Math.ceil((double)area.right*w))),b=Math.max(t+1,Math.min(h,(int)Math.ceil((double)area.bottom*h)));return new Rect(l,t,r,b);}
    // Invert the transform also used by ScanOcr.load: EXIF first, user rotation second.
    static RectF toRaw(RectF displayed,int exif,int turns){
        float left=1,top=1,right=0,bottom=0;
        for(int i=0;i<4;i++){float u=i%2==0?displayed.left:displayed.right,v=i<2?displayed.top:displayed.bottom;
            for(int j=0;j<(turns&3);j++){float old=u;u=v;v=1-old;}
            float x,y;switch(exif){case 2:x=1-u;y=v;break;case 3:x=1-u;y=1-v;break;case 4:x=u;y=1-v;break;case 5:x=v;y=u;break;case 6:x=v;y=1-u;break;case 7:x=1-v;y=1-u;break;case 8:x=1-v;y=u;break;default:x=u;y=v;}
            left=Math.min(x,left);right=Math.max(x,right);top=Math.min(y,top);bottom=Math.max(y,bottom);}
        return new RectF(left,top,right,bottom);
    }
    private static Bitmap decodeRegion(File file,int turns,RectF roi){
        int exif=1;try{exif=new android.media.ExifInterface(file.getPath()).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,1);}catch(IOException ignored){}
        BitmapRegionDecoder decoder=null;Bitmap raw=null;
        try{decoder=BitmapRegionDecoder.newInstance(file.getPath(),false);
            if(decoder==null)return null;int width=decoder.getWidth(),height=decoder.getHeight();
            if(width<=0||height<=0||width>100000||height>100000)return null;
            Rect box=pixelRect(toRaw(roi,exif,turns),width,height);
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inPreferredConfig=Bitmap.Config.ARGB_8888;int sample=1;
            while(Math.max(box.width(),box.height())/sample>3100||((long)box.width()*box.height())/(sample*(long)sample)>5200000L)sample*=2;
            opts.inSampleSize=sample;raw=decoder.decodeRegion(box,opts);if(raw==null)return null;
            Matrix m=new Matrix();switch(exif){case 2:m.setScale(-1,1);break;case 3:m.setRotate(180);break;case 4:m.setScale(1,-1);break;
                case 5:m.setRotate(90);m.postScale(-1,1);break;case 6:m.setRotate(90);break;case 7:m.setRotate(-90);m.postScale(-1,1);break;case 8:m.setRotate(-90);break;default:break;}
            m.postRotate(90f*turns);Bitmap oriented=m.isIdentity()?raw:Bitmap.createBitmap(raw,0,0,raw.getWidth(),raw.getHeight(),m,true);
            if(oriented!=raw)raw.recycle();raw=null;return oriented;
        }catch(IOException|RuntimeException e){return null;}finally{if(raw!=null)raw.recycle();if(decoder!=null)decoder.recycle();}
    }
    private static RectF rotated(RectF a){return new RectF(1-a.bottom,a.left,1-a.top,a.right);}
    private void selectionChanged(){if(busy)return;if(priorScan||text.length()>0)stale=true;updateConfidence();status.setText("Область или режим изменены. Нажми «Распознать выделенное». Текст пока не заменён.");}
    private void cropNumbers(){
        if(source==null||busy)return;LinearLayout form=col(this);pad(form,18,8);String[] k={"Слева, %","Сверху, %","Справа, %","Снизу, %"};float[] x={selected.left,selected.top,selected.right,selected.bottom};EditText[] fields=new EditText[4];
        form.addView(txt(this,"Координаты от левого верхнего угла, от 0 до 100.",14,MUTED,false));gap(form,4);
        for(int i=0;i<4;i++){LinearLayout row=row(this);form.addView(row);row.addView(txt(this,k[i],14,INK,false),new LinearLayout.LayoutParams(0,-2,1));EditText e=field(k[i],false,3);e.setInputType(InputType.TYPE_CLASS_NUMBER);e.setText(String.valueOf(Math.round(x[i]*100)));e.setSelectAllOnFocus(true);e.setContentDescription(k[i]);row.addView(e,new LinearLayout.LayoutParams(dpn(74),-2));fields[i]=e;gap(form,4);}
        ScrollView sv=new ScrollView(this);sv.addView(form);AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Границы области").setView(sv).setPositiveButton("Применить",null).setNegativeButton("Отмена",null).create();dialog.show();
        dialog.getButton(-1).setOnClickListener(v->{float[] q=new float[4];for(int i=0;i<4;i++){try{int n=Integer.parseInt(fields[i].getText().toString());if(n<0||n>100)throw new NumberFormatException();q[i]=n/100f;}catch(NumberFormatException e){fields[i].setError("Число от 0 до 100");return;}}
            if(q[2]-q[0]<.029f||q[3]-q[1]<.029f){fields[2].setError("Ширина и высота не меньше 3%");return;}
            selected=new RectF(q[0],q[1],q[2],q[3]);image.setArea(selected);selectionChanged();dialog.dismiss();
        });
    }
    private void confirmRetry(){
        if(source==null||busy)return;Runnable run=()->process(null,turns,true);
        if(edited&&text.length()>0)new AlertDialog.Builder(this).setTitle("Заменить исправленный текст?").setMessage("После успешного чтения в редакторе появится новый результат. Если ничего не распознается, твои правки останутся.").setNegativeButton("Оставить правки",null).setPositiveButton("Распознать", (d,w)->run.run()).show();else run.run();
    }
    private void updateConfidence(){if(confidence==null)return;confidence.setVisibility(priorScan?View.VISIBLE:View.GONE);if(!priorScan)return;
        String t=score<0?"ОЦЕНКА OCR    нет данных":"УВЕРЕННОСТЬ OCR    "+score+" / 100";
        if(stale)t+=" · предыдущая область";else if(edited)t+=" · до ручных правок";else if(score>=0&&score<70)t+=" · проверь по фото";
        confidence.setText(t);int tint=stale||(score>=0&&score<70)?ALERT:ACCENT;confidence.setTextColor(tint);confidence.setBackground(NotebookHeading.outline(this,SURFACE,LINE));pad(confidence,12,9);}
    private void enable(boolean on){
        busy=!on;for(View v:new View[]{choose,camera,turn,retry,reset,compare,modeButton,image,save,sendAi,text,title})v.setEnabled(on);
        progress.setVisibility(on?View.GONE:View.VISIBLE);
    }
    private boolean alive(int n){return !dead&&!isFinishing()&&seq==n;}
    private void process(final Uri uri,final int rot,boolean doOcr){
        if(busy)return;final int n=++seq,oldRot=turns;final File orig=source;final boolean hadEdits=edited;final int chosenMode=mode;
        final RectF roi=uri!=null?new RectF(0,0,1,1):rot!=oldRot?rotated(selected):new RectF(selected);pendingUri=uri;pendingOcr=doOcr;pendingRotation=rot;
        enable(false);status.setText(doOcr?"Читаю выделенную область на телефоне…":"Открываю страницу…");
        worker.execute(()->{
            File f=orig,staged=null;Bitmap full=null,thumb=null,region=null;String out=null,err=null,warn="";int conf=-1;
            try{
                if(uri!=null){
                    staged=new File(workdir(),"page-"+UUID.randomUUID()+".img");
                    try(InputStream in=getContentResolver().openInputStream(uri);OutputStream os=new FileOutputStream(staged)){if(in==null)throw new IOException();ScanOcr.copy(in,os,ScanOcr.IMAGE_LIMIT);}f=staged;
                }
                if(f==null)throw new IOException();full=ScanOcr.load(f,rot);
                float scale=Math.min(1f,1600f/Math.max(full.getWidth(),full.getHeight()));Bitmap small=Bitmap.createScaledBitmap(full,Math.max(1,Math.round(full.getWidth()*scale)),Math.max(1,Math.round(full.getHeight()*scale)),true);thumb=(small==full)?full.copy(Bitmap.Config.ARGB_8888,false):small;
                if(doOcr){
                    // Decode a small box from the camera file before whole-page downsampling.
                    // This preserves fine print in, for example, one question on a 48 MP sheet.
                    if(roi.width()*roi.height()<.80f){full.recycle();full=null;region=decodeRegion(f,rot,roi);}
                    if(region==null){if(full==null)full=ScanOcr.load(f,rot);Rect px=pixelRect(roi,full.getWidth(),full.getHeight());region=Bitmap.createBitmap(full,px.left,px.top,px.width(),px.height());}
                    if(full!=null&&full!=region){full.recycle();full=null;}
                    if(region.getWidth()<8||region.getHeight()<8)throw new IOException("tiny");
                    ScanOcr.Result result=ScanOcr.recognizeDetailed(getApplicationContext(),region,chosenMode);out=result.text;conf=result.confidence;warn=result.warning;}

            }catch(OutOfMemoryError ex){err="Для этой страницы не хватает памяти. Сфотографируй половину страницы крупнее.";}
            catch(LinkageError ex){err="Модуль распознавания не загрузился на этом телефоне.";}
            catch(Exception ex){err="large".equals(ex.getMessage())?"Снимок больше 40 МБ. Уменьши его и попробуй снова.":"tiny".equals(ex.getMessage())?"В рамке слишком мало пикселей. Расширь область.":doOcr?"Не удалось прочитать область. Попробуй другую рамку или режим. Текст в редакторе сохранён.":"Не удалось открыть страницу. Выбери чёткое фото JPG или PNG.";}
            finally{if(region!=null&&region!=full)region.recycle();if(full!=null)full.recycle();}
            final File next=f,created=staged;final Bitmap pic=thumb;final String result=out,msg=err,quality=warn==null?"":warn.trim();final int certainty=conf;
            runOnUiThread(()->{
                if(!alive(n)){if(pic!=null)pic.recycle();if(created!=null)created.delete();return;}
                if(uri!=null&&uri.equals(capture))clearCapture();
                if(pic!=null){if(uri!=null){if(source!=null&&!source.equals(next))source.delete();source=next;}
                    turns=rot;selected=new RectF(roi);image.setPhoto(pic,selected);if(preview!=null&&preview!=pic)preview.recycle();preview=pic;
                    cropTools.setVisibility(View.VISIBLE);if((uri!=null||rot!=oldRot)&&text.length()>0)stale=true;
                }else if(created!=null)created.delete();
                if(msg!=null)status.setText(msg);
                else if(doOcr){
                    if(result!=null&&!result.trim().isEmpty()){
                        boolean truncated=result.length()>LIMIT;
                        internal=true;text.setText(truncated?result.substring(0,LIMIT):result);internal=false;edited=false;priorScan=true;stale=false;score=certainty;
                        if(title.length()==0){String line=result.split("\n",2)[0].trim();title.setText(line.substring(0,Math.min(70,line.length())));}
                        status.setText(truncated?"Показаны первые 50 000 знаков. Раздели материал на страницы.":!quality.isEmpty()?quality:score>=0&&score<70?"Низкая уверенность. Увеличь фото для сверки, исправь текст или уточни рамку.":"Готово. Сверь даты, формулы и имена с фото и поправь текст ниже.");
                    }else{edited=hadEdits;status.setText("Текст не найден. Редактор не изменён. Попробуй другой режим или сними крупнее.");}
                }else status.setText(text.length()>0?"Фото открыто. Текст остался в редакторе.":"Фото открыто. Выдели нужный фрагмент и нажми «Распознать выделенное».");
                pendingOcr=false;pendingUri=null;pendingRotation=turns;enable(true);updateConfidence();
            });
        });
    }
    private void compare(){if(preview==null||busy)return;
        LinearLayout box=col(this);pad(box,12,8);ZoomPhoto zoom=new ZoomPhoto(this,preview,selected);box.addView(zoom,new LinearLayout.LayoutParams(-1,dpn(260)));gap(box,6);
        box.addView(txt(this,"Два пальца меняют масштаб. Двойное касание увеличивает или сбрасывает вид.",13,MUTED,false));gap(box,8);
        box.addView(overline(this,"ТЕКУЩИЙ ТЕКСТ",MUTED));ScrollView reading=new ScrollView(this);TextView sample=txt(this,text.length()==0?"Пока нет текста":text.getText().toString(),15,INK,false);sample.setTextIsSelectable(true);reading.addView(sample);box.addView(reading,new LinearLayout.LayoutParams(-1,dpn(100)));
        new AlertDialog.Builder(this).setTitle("Фото и текст").setView(box).setPositiveButton("К редактору",(dlg,n)->{text.requestFocus();scroller.post(()->scroller.smoothScrollTo(0,text.getTop()));}).setNegativeButton("Закрыть",null).show();}
    private void leave(){
        if(!busy && text.getText().toString().trim().isEmpty() && title.getText().toString().trim().isEmpty()){finish();return;}
        new AlertDialog.Builder(this).setTitle(busy?"Прервать распознавание?":"Закрыть без сохранения?")
            .setMessage(busy?"Результат не будет сохранён.":"Текст в редакторе ещё не сохранён как конспект.")
            .setNegativeButton("Остаться",null).setPositiveButton("Закрыть",(d,w)->finish()).show();
    }
    @Override public void onBackPressed(){leave();}
    private void passToAi(){
        if(busy)return;
        String t=text.getText().toString().trim();
        if(t.isEmpty()){text.setError("Нужно условие задания. Выбери фото или введи текст.");text.requestFocus();return;}
        Runnable send=()->sendText(t);
        if(source!=null)new AlertDialog.Builder(this).setTitle("Передать проверенный текст?").setMessage((stale?"После изменения снимка или рамки текст не был обновлён. ":"")+
           (score>=0&&score<70?"У OCR низкая уверенность. ":"")+"Помощник получит текст редактора, а не фото. Проверь степени, дроби и знаки.")
           .setPositiveButton("Передать текст",(dlg,n)->send.run()).setNegativeButton("Вернуться к тексту",(dlg,n)->text.requestFocus()).show();else send.run();
    }
    private void sendText(String t){
        Intent handoff=homework?new Intent():new Intent(this,AiActivity.class);
        handoff.putExtra("ai_mode","homework").putExtra("ai_source","Фото задания").putExtra("ai_prefill",t);
        if(homework){setResult(RESULT_OK,handoff);finish();}else{handoff.putExtra("ai_generate",true);startActivity(handoff);}
    }
    private void saveNote(){
        if(busy)return;String body=text.getText().toString().trim();if(body.isEmpty()){text.setError("Сначала распознай или введи текст");return;}
        String heading=title.getText().toString().trim();if(heading.isEmpty())heading="Конспект · "+LocalDate.now();
        try{JSONObject note=new JSONObject().put("id",UUID.randomUUID().toString()).put("title",heading).put("text",body).put("date",LocalDate.now().toString());
            JSONArray notes=Store.items(this,"notes");notes.put(note);Store.save(this,"notes",notes);Toast.makeText(this,"Конспект сохранён",Toast.LENGTH_SHORT).show();setResult(RESULT_OK);finish();
        }catch(Exception e){status.setText("Не удалось сохранить конспект. Текст остался в редакторе.");}
    }
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);if(capture!=null)b.putString("capture",capture.toString());if(source!=null)b.putString("stage",source.getName());b.putInt("turns",turns);b.putString("heading",title.getText().toString());b.putString("body",text.getText().toString());b.putInt("mode",mode);b.putInt("score",score);b.putBoolean("edited",edited);b.putBoolean("scanned",priorScan);b.putBoolean("stale",stale);b.putFloatArray("area",new float[]{selected.left,selected.top,selected.right,selected.bottom});b.putBoolean("pendingOcr",busy&&pendingOcr);b.putInt("pendingRot",busy?pendingRotation:turns);if(busy&&pendingUri!=null)b.putString("pendingUri",pendingUri.toString());}
    @Override protected void onDestroy(){dead=true;seq++;worker.shutdownNow();image.setPhoto(null,selected);if(preview!=null){preview.recycle();preview=null;}if(isFinishing()){clearCapture();if(source!=null)source.delete();}super.onDestroy();}
}

/** Geometry is always in the orientation-corrected image, never in the letterboxed view. */
final class CropPhoto extends View {
    private Bitmap photo;private final RectF whole=new RectF(),crop=new RectF(0,0,1,1),orig=new RectF(),box=new RectF();
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private float downX,downY;private int touch;private boolean moved;Runnable changed,accessible;
    CropPhoto(Context c){super(c);setBackground(NotebookHeading.outline(c,BG,LINE));setClickable(true);setFocusable(true);describe();}
    void setPhoto(Bitmap b,RectF selection){photo=b;setArea(selection);}
    void setArea(RectF selection){crop.set(selection);describe();invalidate();}
    RectF area(){return new RectF(crop);}
    private void describe(){setContentDescription("Область чтения. Слева "+Math.round(crop.left*100)+", сверху "+Math.round(crop.top*100)+", справа "+Math.round(crop.right*100)+", снизу "+Math.round(crop.bottom*100)+" процентов. Нажми, чтобы задать числа.");}
    private void geometry(){if(photo==null)return;
        float unit=getResources().getDisplayMetrics().density,pad=13*unit,foot=24*unit,w=Math.max(1,getWidth()-2*pad),h=Math.max(1,getHeight()-pad-foot),f=Math.min(w/photo.getWidth(),h/photo.getHeight());
        float ww=photo.getWidth()*f,hh=photo.getHeight()*f,cx=getWidth()*.5f,cy=pad+h*.5f;
        whole.set(cx-ww/2,cy-hh/2,cx+ww/2,cy+hh/2);box.set(whole.left+crop.left*ww,whole.top+crop.top*hh,whole.left+crop.right*ww,whole.top+crop.bottom*hh);
    }
    @Override public void onDraw(Canvas c){
        super.onDraw(c);if(photo==null||photo.isRecycled())return;geometry();final float u=getResources().getDisplayMetrics().density;
        p.setStyle(Paint.Style.FILL);p.setColor(BG);c.drawRect(1,1,getWidth()-1,getHeight()-1,p);
        p.setStrokeWidth(Math.max(1,u*.7f));p.setColor(LINE);
        float pitch=13*u;
        for(int i=1;i*pitch<getWidth()-u*9;i++){float x=i*pitch;c.drawLine(x,2*u,x,(i%4==0?8:5)*u,p);}
        for(int i=1;i*pitch<getHeight()-u*25;i++){float y=i*pitch;c.drawLine(2*u,y,(i%4==0?8:5)*u,y,p);}
        p.setColor(Color.WHITE);c.drawBitmap(photo,null,whole,p);
        p.setColor(0xa2111720);c.drawRect(whole.left,whole.top,whole.right,box.top,p);c.drawRect(whole.left,box.bottom,whole.right,whole.bottom,p);c.drawRect(whole.left,box.top,box.left,box.bottom,p);c.drawRect(box.right,box.top,whole.right,box.bottom,p);
        // High-contrast outline and square handles stay readable over white paper AND dark photos.
        p.setStyle(Paint.Style.STROKE);p.setColor(0xff14191e);p.setStrokeWidth(3.2f*u);c.drawRect(box,p);
        p.setStrokeWidth(1.6f*u);p.setColor(ACCENT);c.drawRect(box,p);
        for(int i=0;i<4;i++){float x=(i%2==0?box.left:box.right),y=i<2?box.top:box.bottom,r=3.6f*u;
            p.setStyle(Paint.Style.FILL);p.setColor(BG);c.drawRect(x-r,y-r,x+r,y+r,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.7f*u);p.setColor(ACCENT);c.drawRect(x-r,y-r,x+r,y+r,p);}
        p.setStyle(Paint.Style.FILL);p.setTypeface(Typeface.MONOSPACE);p.setTextSize(10*u);p.setColor(MUTED);
        String geometryLabel="X "+Math.round(crop.left*100)+"%   Y "+Math.round(crop.top*100)+"%    /    Ш "+Math.round(crop.width()*100)+"%   В "+Math.round(crop.height()*100)+"%";
        c.drawText(geometryLabel,12*u,getHeight()-7*u,p);
    }
    private static float clamp(float x,float a,float b){return Math.max(a,Math.min(x,b));}
    @Override public boolean onTouchEvent(android.view.MotionEvent e){if(!isEnabled()||photo==null)return false;geometry();float x=e.getX(),y=e.getY();int what=e.getActionMasked();
        if(what==MotionEvent.ACTION_DOWN){
            float slop=dp(getContext(),28);float best=slop*slop;touch=0;
            for(int i=0;i<4;i++){float dx=x-(i%2==0?box.left:box.right),dy=y-(i<2?box.top:box.bottom);float ds=dx*dx+dy*dy;if(ds<=best){touch=i+1;best=ds;}}
            if(touch==0){if(!box.contains(x,y))return false;
                if(Math.abs(x-box.left)<slop*.55f)touch=6;else if(Math.abs(x-box.right)<slop*.55f)touch=7;else if(Math.abs(y-box.top)<slop*.55f)touch=8;else if(Math.abs(y-box.bottom)<slop*.55f)touch=9;else touch=5;}
            downX=x;downY=y;orig.set(crop);moved=false;if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);return true;
        }
        if(touch==0)return false;
        if(what==MotionEvent.ACTION_MOVE){float dx=(x-downX)/whole.width(),dy=(y-downY)/whole.height();
            if(Math.abs(x-downX)+Math.abs(y-downY)>dp(getContext(),3))moved=true;if(!moved)return true;
            if(touch==5){crop.set(orig);crop.offset(clamp(dx,-orig.left,1-orig.right),clamp(dy,-orig.top,1-orig.bottom));}
            else{float mw=.03f,mh=.03f;
                if(touch==1||touch==3||touch==6)crop.left=clamp(orig.left+dx,0,orig.right-mw);
                if(touch==2||touch==4||touch==7)crop.right=clamp(orig.right+dx,orig.left+mw,1);
                if(touch==1||touch==2||touch==8)crop.top=clamp(orig.top+dy,0,orig.bottom-mh);
                if(touch==3||touch==4||touch==9)crop.bottom=clamp(orig.bottom+dy,orig.top+mh,1);
            }invalidate();return true;
        }
        if(what==MotionEvent.ACTION_UP||what==MotionEvent.ACTION_CANCEL){getParent().requestDisallowInterceptTouchEvent(false);touch=0;if(what==MotionEvent.ACTION_CANCEL){crop.set(orig);invalidate();return true;}
            describe();if(moved&&!crop.equals(orig)&&changed!=null)changed.run();else if(!moved)performClick();return true;}return true;
    }
    @Override public boolean performClick(){super.performClick();if(accessible!=null)accessible.run();return true;}
}

/** Zoom in-place on the chosen piece of the original preview, without creating any more bitmaps. */
final class ZoomPhoto extends View {
    private final Bitmap bmp;private final Rect src;private final RectF dst=new RectF();private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final ScaleGestureDetector pinch;private final GestureDetector taps;private float factor=1,tx=0,ty=0;
    ZoomPhoto(Context c,Bitmap b,RectF selection){super(c);bmp=b;src=ScanActivity.pixelRect(selection,b.getWidth(),b.getHeight());setBackgroundColor(SURFACE);setClickable(true);setFocusable(true);setContentDescription("Выделенный фрагмент фото. Нажми, чтобы переключить увеличение.");
        pinch=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){@Override public boolean onScale(ScaleGestureDetector d){scaleTo(factor*d.getScaleFactor(),d.getFocusX(),d.getFocusY());return true;}});
        taps=new GestureDetector(c,new GestureDetector.SimpleOnGestureListener(){@Override public boolean onDown(MotionEvent e){return true;}@Override public boolean onDoubleTap(MotionEvent e){scaleTo(factor>1.1f?1:2.5f,e.getX(),e.getY());return true;}@Override public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy){if(!pinch.isInProgress()){tx-=dx;ty-=dy;bound();invalidate();}return true;}});
    }
    private void scaleTo(float f,float x,float y){f=Math.max(1,Math.min(7,f));float ratio=f/factor,dx=x-getWidth()/2f,dy=y-getHeight()/2f;tx=dx-(dx-tx)*ratio;ty=dy-(dy-ty)*ratio;factor=f;bound();invalidate();}
    private float fit(){return Math.min(getWidth()/(float)src.width(),getHeight()/(float)src.height());}
    private void bound(){float s=fit()*factor,mx=Math.max(0,(src.width()*s-getWidth())/2f),my=Math.max(0,(src.height()*s-getHeight())/2f);tx=Math.min(mx,Math.max(-mx,tx));ty=Math.min(my,Math.max(-my,ty));}
    @Override public void onDraw(Canvas c){if(bmp.isRecycled())return;float s=fit()*factor,w=src.width()*s,h=src.height()*s,x=(getWidth()-w)/2f+tx,y=(getHeight()-h)/2f+ty;dst.set(x,y,x+w,y+h);c.drawBitmap(bmp,src,dst,paint);}
    @Override public boolean onTouchEvent(MotionEvent e){pinch.onTouchEvent(e);taps.onTouchEvent(e);return true;}
    @Override public boolean performClick(){super.performClick();scaleTo(factor>1.1?1:2.5f,getWidth()/2f,getHeight()/2f);return true;}
}
