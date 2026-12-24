package com.toha.college;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.res.ColorStateList;
import android.os.SystemClock;
import android.widget.Chronometer;
import android.widget.ProgressBar;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Locale;
import java.util.UUID;
import static com.toha.college.Ui.*;

/** A local workshop: the canvas is a projection of exactly one editable widget design. */
public final class WidgetStudioActivity extends Activity {
    private static final int NONE=AppWidgetManager.INVALID_APPWIDGET_ID, MAX=6;
    private static final Locale RU=new Locale("ru");
    private int widgetId=NONE,freeSelection=0;
    private WidgetCanvasEditor free;
    private WidgetDesign draft;
    private boolean dirty, dragging;
    private LinearLayout shell,content,canvas,toolbar;
    private ScrollView scroll;
    private final Handler clock=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){public void run(){
        if(free!=null)free.refreshClock();else if(!dragging&&canvas!=null)drawCanvas();
        clock.postDelayed(this,60100-System.currentTimeMillis()%60000);
    }};
    static final class Token {
        final String type;final int source;
        Token(String t,int n){type=t;source=n;}
    }
    private int px(int d){return dp(this,d);}
    private static LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,-2,1);}
    private static LinearLayout.LayoutParams fill(){return new LinearLayout.LayoutParams(-1,-2);}
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
    private static String freshId(){return UUID.randomUUID().toString();}
    private static WidgetDesign duplicate(WidgetDesign from,boolean keepId){
        WidgetDesign d=WidgetDesign.copy(from);if(!keepId)d.id=freshId();return d;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);Ui.load(this);
        widgetId=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,NONE);
        setResult(RESULT_CANCELED);
        boolean configuring=AppWidgetManager.ACTION_APPWIDGET_CONFIGURE.equals(getIntent().getAction())||getIntent().hasExtra(AppWidgetManager.EXTRA_APPWIDGET_ID);
        if(configuring&&!ownedWidget()){finish();return;}
        ScheduleSeed.ensure(this);GradeReports.seedIfAbsent(this);
        String bound=widgetId==NONE?null:WidgetDesign.binding(this,widgetId);
        WidgetDesign previous=bound==null||bound.isEmpty()?null:WidgetDesign.get(this,bound);
        draft=previous!=null?duplicate(previous,true):WidgetDesign.templateForMode(6,true);
        if(previous==null){draft.id=freshId();freeSelection=1;}
        if(state!=null&&state.containsKey("snapshot")){
            try{WidgetDesign restored=WidgetDesign.decode(new org.json.JSONObject(state.getString("snapshot","{}")));
                if(restored!=null){draft=restored;dirty=state.getBoolean("dirty");freeSelection=state.getInt("selected",0);}
            }catch(org.json.JSONException ignored){}
        }
        getWindow().setStatusBarColor(Color.TRANSPARENT);getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        shell=col(this);shell.setBackgroundColor(BG);
        shell.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        setContentView(shell);render(false);
        if(state!=null&&state.getInt("y")>0)scroll.post(()->scroll.scrollTo(0,state.getInt("y")));
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);if(draft==null||scroll==null)return;
        try{out.putString("snapshot",WidgetDesign.encode(draft).toString());}catch(org.json.JSONException ignored){}
        out.putBoolean("dirty",dirty);out.putInt("y",scroll.getScrollY());out.putInt("selected",free==null?freeSelection:free.selection());
    }
    @Override protected void onResume(){super.onResume();if(isFinishing())return;clock.removeCallbacks(tick);clock.post(tick);}
    @Override protected void onPause(){clock.removeCallbacks(tick);super.onPause();}
    @Override public void onBackPressed(){discardGate(this::finish);}
    private void discardGate(Runnable proceed){
        if(!dirty){proceed.run();return;}
        new AlertDialog.Builder(this).setTitle("Оставить изменения?").setMessage("Этот макет изменён. Сохранить его перед выходом из редактора?")
            .setPositiveButton("Сохранить",(d,w)->{if(store())proceed.run();})
            .setNegativeButton("Не сохранять",(d,w)->proceed.run()).setNeutralButton("Назад",null).show();
    }
    private TextView action(String label,int color,int ink,Runnable run){
        TextView t=txt(this,label,14,ink,true);t.setGravity(Gravity.CENTER);t.setMinHeight(px(44));pad(t,10,5);act(t,color,12,color==ACCENT,v->run.run());return t;
    }
    private void delimiter(LinearLayout p){
        View line=new View(this);line.setBackgroundColor(LINE);p.addView(line,new LinearLayout.LayoutParams(-1,px(1)));
    }
    private void render(boolean keep){
        int y=keep&&scroll!=null?scroll.getScrollY():0;if(free!=null)freeSelection=free.selection();free=null;canvas=null;shell.removeAllViews();
        LinearLayout bar=row(this);pad(bar,10,4);
        TextView back=action("‹",BG,INK,this::onBackPressed);back.setTextSize(27);back.setMinWidth(px(42));back.setContentDescription("Назад");bar.addView(back);
        TextView crumb=txt(this,"Мастерская  ⌄",15,MUTED,true);crumb.setMinHeight(px(45));crumb.setGravity(Gravity.CENTER_VERTICAL);
        crumb.setSingleLine(true);crumb.setEllipsize(TextUtils.TruncateAt.END);crumb.setContentDescription("Меню виджетов и мои макеты");
        act(crumb,BG,2,false,v->studioMenu());bar.addView(crumb,weight());hgap(bar,5);
        TextView done=action("Сохранить",PRIMARY,PRIMARY_INK,this::done);done.setContentDescription(widgetId==NONE?"Сохранить макет и закрыть":"Применить макет к виджету");bar.addView(done);
        shell.addView(bar,fill());delimiter(shell);
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        FrameLayout center=new FrameLayout(this);scroll.addView(center);
        content=col(this);pad(content,16,15);
        center.addView(content,new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels,px(620)),-2,Gravity.CENTER_HORIZONTAL));
        LinearLayout heading=row(this);TextView title=txt(this,"Мой виджет",30,INK,true);
        title.setTypeface(Typeface.create("serif",Typeface.NORMAL));heading.addView(title,weight());
        TextView gallery=action("Шаблоны",SURFACE2,ACCENT,this::templates);gallery.setContentDescription("Открыть галерею готовых виджетов");heading.addView(gallery);
        content.addView(heading);gap(content,3);
        TextView subtitle=txt(this,draft.name,15,MUTED,false);subtitle.setSingleLine(true);subtitle.setEllipsize(TextUtils.TruncateAt.END);
        subtitle.setContentDescription("Имя макета: "+draft.name+". Изменить");act(subtitle,BG,8,false,v->rename());
        content.addView(subtitle);gap(content,8);
        if(draft.freeform){
            free=new WidgetCanvasEditor(this,draft,freeSelection,()->dirty=true);content.addView(free,fill());
        }else{
        content.addView(action("Открыть свободный холст →",PRIMARY,PRIMARY_INK,()->{WidgetDesign.enableFreeform(draft);changed();}),fill());gap(content,10);
        LinearLayout cap=row(this);cap.addView(overline(this,"ПРЕДПРОСМОТР",MUTED),weight());
        cap.addView(overline(this,draft.blocks.size()+" / "+MAX,MUTED));content.addView(cap);gap(content,6);
        canvas=col(this);content.addView(canvas,fill());drawCanvas();
        gap(content,8);content.addView(txt(this,"Зажми блок и перенеси его на другое место. Касание откроет настройки блока. На рабочем столе растяни виджет, если не все блоки видны.",13,MUTED,false));
        gap(content,14);content.addView(txt(this,"Компоненты",19,INK,true));gap(content,3);
        content.addView(txt(this,"Коснись, чтобы добавить в конец, или перетащи на макет.",13,MUTED,false));gap(content,8);
        HorizontalScrollView tray=new HorizontalScrollView(this);tray.setHorizontalScrollBarEnabled(true);LinearLayout palette=row(this);
        for(String kind:WidgetDesign.TYPES){
            String k=kind;
            TextView part=action("＋ "+WidgetDesign.label(k),SURFACE2,INK,()->add(k,draft.blocks.size()));
            part.setContentDescription("Добавить: "+WidgetDesign.label(k));enableDrag(part,new Token(k,-1));palette.addView(part);hgap(palette,6);
        }
        tray.addView(palette);content.addView(tray,fill());
        }gap(content,16);
        content.addView(overline(this,"ПАРАМЕТРЫ МАКЕТА",MUTED));gap(content,6);
        if(widgetId==NONE)setting("На рабочий стол","Добавить этот виджет",this::pin);
        setting("Мои макеты","Сохранённые варианты",this::library);
        setting("Название",draft.name,this::rename);
        setting("Палитра",draft.theme<0?"Как в приложении":ThemePrefs.NAMES[draft.theme],this::theme);
        setting("Готовые шаблоны","Выбрать раскладку",this::templates);
        if(draft.freeform)setting("Режим сетки","Автоматические строки вместо свободного холста",this::switchGrid);
        gap(content,8);
        if(widgetId==NONE)content.addView(action("＋ Начать с пустого",SURFACE,MUTED,()->discardGate(()->newBlank())),fill());
        gap(content,10);
        delimiter(shell);toolbar=row(this);pad(toolbar,12,6);shell.addView(toolbar,fill());
        if(draft.freeform){
            TextView add=action("＋ Добавить слой",PRIMARY,PRIMARY_INK,()->{if(free!=null)free.addLayer();});
            add.setMinHeight(px(47));toolbar.addView(add,fill());
        }else toolbar.addView(action("＋ Добавить блок",PRIMARY,PRIMARY_INK,this::partsMenu),fill());
        if(y>0)scroll.post(()->scroll.scrollTo(0,y));if(!keep)Ui.animateIn(content);
    }
    private void done(){
        if(widgetId!=NONE){commitConfig();return;}
        if(store()){toast("Макет сохранён");finish();}
    }
    private void studioMenu(){
        ArrayList<String> labels=new ArrayList<>();ArrayList<Runnable> ops=new ArrayList<>();
        labels.add("Мои макеты");ops.add(this::library);
        if(widgetId==NONE){labels.add("На рабочий стол");ops.add(this::pin);}
        if(free!=null){labels.add("Инструменты холста");ops.add(free::toolsMenu);}
        labels.add("Имя макета");ops.add(this::rename);labels.add("Палитра");ops.add(this::theme);
        labels.add("Выбрать шаблон");ops.add(this::templates);labels.add("Сохранить");ops.add(()->{if(store())toast("Макет сохранён");});
        new AlertDialog.Builder(this).setTitle("Мастерская").setItems(labels.toArray(new String[0]),(d,n)->ops.get(n).run()).setNegativeButton("Назад",null).show();
    }
    private void setting(String title,String value,Runnable run){
        LinearLayout r=row(this);act(r,SURFACE,11,false,v->run.run());pad(r,12,9);r.setMinimumHeight(px(48));
        LinearLayout words=col(this);words.addView(txt(this,title,12,MUTED,false));gap(words,2);words.addView(txt(this,value,15,INK,true));r.addView(words,weight());
        hgap(r,6);r.addView(icon(this,"arrow",MUTED),new LinearLayout.LayoutParams(px(16),px(16)));content.addView(r,fill());gap(content,4);
    }
    private int[] paper(){return draft.theme<0?ThemePrefs.palette(this):ThemePrefs.colors(draft.theme);}
    private void drawCanvas(){
        int[] p=paper();canvas.removeAllViews();
        GradientDrawable page=bg(this,p[1],15);page.setStroke(px(1),p[6]);canvas.setBackground(page);pad(canvas,10,10);
        LinearLayout bar=row(this);View mark=icon(this,"book",p[3]);bar.addView(mark,new LinearLayout.LayoutParams(px(17),px(17)));hgap(bar,6);
        TextView title=txt(this,draft.name,15,p[4],true);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);bar.addView(title,weight());
        canvas.addView(bar);gap(canvas,8);
        for(int i=0;i<draft.blocks.size();){
            LinearLayout row=row(this);row.setGravity(Gravity.TOP);canvas.addView(row,fill());
            WidgetDesign.Block b=draft.blocks.get(i);int index=i++;
            View cell=cell(index,b,p);if(b.wide){row.addView(cell,fill());}
            else {
                row.addView(cell,weight());hgap(row,5);
                if(i<draft.blocks.size()&&!draft.blocks.get(i).wide){row.addView(cell(i,draft.blocks.get(i),p),weight());i++;}
                else {View blank=new View(this);row.addView(blank,weight());}
            }
            gap(canvas,4);
        }
        if(draft.blocks.isEmpty()){
            TextView empty=txt(this,"Положи сюда первый блок",16,p[5],true);empty.setGravity(Gravity.CENTER);empty.setMinHeight(px(76));canvas.addView(empty,fill());
        }
        TextView tail=txt(this,"＋  В конец",12,p[3],true);tail.setGravity(Gravity.CENTER);tail.setMinHeight(px(33));act(tail,p[1],6,false,v->partsMenu());canvas.addView(tail,fill());
        target(tail,draft.blocks.size(),true);target(canvas,draft.blocks.size(),true);
    }
    private View cell(int index,WidgetDesign.Block b,int[] p){
        LinearLayout cell=col(this);act(cell,p[2],8,false,v->blockMenu(index));pad(cell,8,7);cell.setMinimumHeight(px(55));
        String[] parts=preview(b);
        TextView head=overline(this,parts[0].toUpperCase(RU),p[3]);head.setTextSize(10);head.setMaxLines(2);head.setEllipsize(TextUtils.TruncateAt.END);
        cell.addView(head);gap(cell,4);
        long seconds="timer".equals(b.type)&&parts[0].toUpperCase(RU).startsWith("ДО ")?seconds(parts[1]):-1;
        if(seconds>0){
            Chronometer chrono=new Chronometer(this);chrono.setCountDown(true);chrono.setTextSize(15);chrono.setTextColor(p[4]);
            chrono.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));chrono.setIncludeFontPadding(false);
            chrono.setBase(SystemClock.elapsedRealtime()+seconds*1000L);cell.addView(chrono);chrono.start();
            chrono.setOnChronometerTickListener(c->{if(c.getBase()<=SystemClock.elapsedRealtime()){c.stop();if(!dragging&&c.isShown())canvas.post(this::drawCanvas);}});
        }else {TextView data=txt(this,parts[1],15,p[4],true);data.setMaxLines(3);data.setEllipsize(TextUtils.TruncateAt.END);cell.addView(data);}
        if("progress".equals(b.type)&&parts[1].matches("[0-9]+ из [0-9]+")){
            String[] count=parts[1].split(" из ");int n=Integer.parseInt(count[1]);if(n>0){
                ProgressBar meter=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);meter.setMax(n);meter.setProgress(Integer.parseInt(count[0]));
                meter.setProgressTintList(ColorStateList.valueOf(p[3]));meter.setProgressBackgroundTintList(ColorStateList.valueOf(p[6]));gap(cell,3);
                cell.addView(meter,new LinearLayout.LayoutParams(-1,px(3)));
            }
        }
        if(parts.length>2 && parts[2]!=null && !parts[2].isEmpty()){gap(cell,2);TextView extra=txt(this,parts[2],11,p[5],false);extra.setMaxLines(2);extra.setEllipsize(TextUtils.TruncateAt.END);cell.addView(extra);}
        cell.setContentDescription("Блок "+(index+1)+": "+parts[0]+". "+parts[1]+". Нажми для действий");
        enableDrag(cell,new Token(b.type,index));target(cell,index,false);return cell;
    }
    private static long seconds(String clock){
        String[] parts=clock.split(":");if(parts.length<2||parts.length>3)return -1;
        long value=0;for(String s:parts){if(!s.matches("[0-9]{1,3}"))return -1;value=value*60+Long.parseLong(s);}return value;
    }
    private void enableDrag(View v,Token tok){
        v.setOnLongClickListener(source->{ClipData clip=ClipData.newPlainText("Блок виджета",tok.type);
            boolean ok=source.startDragAndDrop(clip,new View.DragShadowBuilder(source),tok,0);if(ok)dragging=true;return ok;});
    }
    private void target(View view,int index,boolean append){
        view.setOnDragListener((v,event)->{
            if(!(event.getLocalState() instanceof Token))return false;
            switch(event.getAction()){
                case DragEvent.ACTION_DRAG_STARTED:return true;
                case DragEvent.ACTION_DRAG_ENTERED:v.setAlpha(.72f);return true;
                case DragEvent.ACTION_DRAG_EXITED:v.setAlpha(1f);return true;
                case DragEvent.ACTION_DROP:{
                    v.setAlpha(1f);dragging=false;Token t=(Token)event.getLocalState();int dst=append?draft.blocks.size():index;
                    if(t.source<0)add(t.type,dst);
                    else if(t.source<draft.blocks.size()){
                        WidgetDesign.Block moved=draft.blocks.remove(t.source);int pos=Math.min(dst,draft.blocks.size());
                        draft.blocks.add(pos,moved);if(pos!=t.source)changed();else drawCanvas();
                    }
                    return true;
                }
                case DragEvent.ACTION_DRAG_ENDED:v.setAlpha(1f);dragging=false;return true;
                default:return true;
            }
        });
    }
    private void changed(){dirty=true;render(true);}
    private void partsMenu(){
        String[] a=new String[WidgetDesign.TYPES.length];
        for(int i=0;i<a.length;i++)a[i]=WidgetDesign.label(WidgetDesign.TYPES[i]);
        new AlertDialog.Builder(this).setTitle("Добавить блок").setItems(a,(d,w)->add(WidgetDesign.TYPES[w],draft.blocks.size())).setNegativeButton("Отмена",null).show();
    }
    private void add(String kind,int index){
        if(draft.blocks.size()>=MAX){toast("В макете шесть блоков. Сначала убери один.");return;}
        WidgetDesign.Block b=new WidgetDesign.Block(kind,"text".equals(kind)?"Моя подпись":"","text".equals(kind)||"next".equals(kind)||"note".equals(kind));
        int pos=Math.max(0,Math.min(index,draft.blocks.size()));
        if("text".equals(kind))textField("Текст блока",b.text,240,v->{b.text=v;draft.blocks.add(pos,b);changed();});
        else {draft.blocks.add(pos,b);changed();}
    }
    private String[] preview(WidgetDesign.Block b){return CustomWidgetProvider.preview(this,b);}
    private interface Edit {void accept(String text);}
    private void textField(String title,String value,int limit,Edit done){
        boolean multi=limit>48;EditText field=new EditText(this);
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|(multi?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0));
        if(multi){field.setMinLines(2);field.setMaxLines(5);}else field.setSingleLine(true);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});field.setText(value);field.setSelection(field.length());
        LinearLayout wrap=col(this);pad(wrap,18,4);wrap.addView(field,fill());
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(wrap)
            .setPositiveButton("Применить",null).setNegativeButton("Отмена",null).create();dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String text=field.getText().toString().trim();if(text.isEmpty()){field.setError("Введи текст");return;}
            done.accept(text);dialog.dismiss();
        });
        field.requestFocus();
    }
    private void rename(){textField("Название макета",draft.name,48,v->{draft.name=v;changed();});}
    private void theme(){
        String[] names=new String[1+ThemePrefs.NAMES.length];names[0]="Как в приложении";
        System.arraycopy(ThemePrefs.NAMES,0,names,1,ThemePrefs.NAMES.length);
        new AlertDialog.Builder(this).setTitle("Палитра виджета").setSingleChoiceItems(names,draft.theme+1,(d,w)->{
            draft.theme=w-1;d.dismiss();changed();}).setNegativeButton("Назад",null).show();
    }
    private void blockMenu(int index){
        if(index<0||index>=draft.blocks.size())return;
        WidgetDesign.Block b=draft.blocks.get(index);ArrayList<String> labels=new ArrayList<>();ArrayList<Runnable> actions=new ArrayList<>();
        if("text".equals(b.type)){labels.add("Изменить свой текст");actions.add(()->textField("Текст блока",b.text,240,v->{b.text=v;changed();}));}
        labels.add(b.wide?"В половину строки":"Во всю строку");actions.add(()->{b.wide=!b.wide;changed();});
        if(index>0){labels.add("На позицию раньше");actions.add(()->{draft.blocks.remove(index);draft.blocks.add(index-1,b);changed();});}
        if(index+1<draft.blocks.size()){labels.add("На позицию позже");actions.add(()->{draft.blocks.remove(index);draft.blocks.add(index+1,b);changed();});}
        labels.add("Убрать блок");actions.add(()->new AlertDialog.Builder(this).setTitle("Убрать блок «"+WidgetDesign.label(b.type)+"»?")
            .setMessage("Записи в приложении останутся на месте.").setNegativeButton("Отмена",null)
            .setPositiveButton("Убрать",(d,w)->{draft.blocks.remove(index);changed();}).show());
        new AlertDialog.Builder(this).setTitle("Блок "+(index+1)+" · "+WidgetDesign.label(b.type)).setItems(labels.toArray(new String[0]),(d,w)->actions.get(w).run())
            .setNegativeButton("Закрыть",null).show();
    }
    /** Live sketches use the same local projections and renderer as a saved launcher canvas. */
    private final class Swatch extends View{
        final WidgetDesign design;final android.graphics.Paint pen=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        Swatch(WidgetDesign t){super(WidgetStudioActivity.this);design=t;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(android.graphics.Canvas c){
            super.onDraw(c);float w=getWidth(),h=getHeight(),r=px(10);
            pen.setColor(Ui.blend(SURFACE,BG,.48f));c.drawRoundRect(0,0,w,h,r,r,pen);
            if(design.blocks.isEmpty()){
                pen.setColor(ACCENT);pen.setStrokeWidth(Math.max(2,px(1)));float q=px(7);
                c.drawLine(w/2-q,h/2,w/2+q,h/2,pen);c.drawLine(w/2,h/2-q,w/2,h/2+q,pen);return;
            }
            c.save();int inset=px(3);c.translate(inset,inset);FreeWidgetRenderer.draw(WidgetStudioActivity.this,c,design,Math.max(1,w-2*inset),Math.max(1,h-2*inset));c.restore();
        }
    }
    private void templates(){
        String[] names=WidgetDesign.templateNames();
        ScrollView sc=new ScrollView(this);LinearLayout cards=col(this);pad(cards,12,8);sc.addView(cards);
        cards.addView(txt(this,"Выбери раскладку. На карточках показаны твои данные.",13,MUTED,false));gap(cards,10);
        final AlertDialog dlg=new AlertDialog.Builder(this).setTitle("Галерея виджетов").setView(sc).setNegativeButton("Закрыть",null).create();
        int cols=getResources().getConfiguration().screenWidthDp>=335&&getResources().getConfiguration().fontScale<1.28f?2:1;
        LinearLayout line=null;
        // Practical templates go first; the blank canvas and original four remain available.
        int[] order={6,4,5,7,1,3,2,0};
        for(int p=0;p<order.length;p++){
            final int i=order[p];if(i>=names.length)continue;
            if(p%cols==0){line=row(this);line.setGravity(Gravity.TOP);cards.addView(line,fill());}
            LinearLayout card=col(this);pad(card,9,9);act(card,SURFACE,12,false,v->{dlg.dismiss();chooseTemplate(i);});
            WidgetDesign sketch=WidgetDesign.templateForMode(i,true);sketch.theme=draft.theme;
            card.addView(new Swatch(sketch),new LinearLayout.LayoutParams(-1,px(cols==1?92:72)));gap(card,5);
            TextView label=txt(this,names[i],15,INK,true);card.addView(label);
            TextView caption=txt(this,WidgetDesign.templateDescription(i),12,MUTED,false);caption.setMinLines(2);card.addView(caption);
            card.setContentDescription(names[i]+". "+WidgetDesign.templateDescription(i)+". Применить шаблон");
            if(p%cols!=0)hgap(line,7);line.addView(card,weight());if(p%cols==cols-1)gap(cards,7);
        }
        dlg.show();Ui.animateIn(cards);
    }
    private void chooseTemplate(int i){
        final WidgetDesign t=WidgetDesign.templateForMode(i,draft.freeform);Runnable use=()->{
            draft.blocks.clear();draft.blocks.addAll(t.blocks);draft.freeform=t.freeform;draft.canvasW=t.canvasW;draft.canvasH=t.canvasH;
            draft.background=t.background;draft.backgroundAlpha=t.backgroundAlpha;draft.corner=t.corner;
            if(WidgetDesign.get(this,draft.id)==null)draft.name=t.name;
            free=null;freeSelection=t.blocks.isEmpty()?-1:0;dirty=true;render(false);
        };
        if(!dirty&&WidgetDesign.get(this,draft.id)==null||draft.blocks.isEmpty())use.run();
        else new AlertDialog.Builder(this).setTitle("Применить «"+t.name+"»?").setMessage("Это заменит слои в черновике. Сохранённый макет изменится только после сохранения.")
            .setPositiveButton("Применить",(a,b)->use.run()).setNegativeButton("Отмена",null).show();
    }
    private void newBlank(){draft=WidgetDesign.template(0);WidgetDesign.enableFreeform(draft);dirty=false;render(false);}
    private void switchGrid(){
        if(draft.blocks.size()>MAX){toast("В сетке до шести блоков. Сделай копию и убери лишние слои.");return;}
        new AlertDialog.Builder(this).setTitle("Перейти к сетке?")
            .setMessage("Блоки расположатся в строках. Произвольные размеры, поворот и положение использоваться не будут. Исходный холст можно сохранить отдельным макетом.")
            .setNegativeButton("Отмена",null).setPositiveButton("В сетку",(d,w)->{draft.freeform=false;changed();}).show();
    }
    private void library(){
        ArrayList<WidgetDesign> all=WidgetDesign.list(this);
        if(all.isEmpty()){
            new AlertDialog.Builder(this).setTitle("Мои макеты").setMessage("Пока пусто. Собери макет из блоков и сохрани его. Потом здесь можно выбрать его, сделать копию или удалить.")
                .setPositiveButton("К конструктору",null).show();return;
        }
        String[] labels=new String[all.size()];
        for(int i=0;i<all.size();i++){WidgetDesign d=all.get(i);labels[i]=d.name+"  ·  "+d.blocks.size()+"/"+(d.freeform?12:MAX);}
        new AlertDialog.Builder(this).setTitle("Мои макеты").setItems(labels,(d,w)->libraryItem(all.get(w)))
            .setNegativeButton("Закрыть",null).setNeutralButton("Новый",(d,w)->discardGate(this::newBlank)).show();
    }
    private void libraryItem(WidgetDesign saved){
        ArrayList<String> labels=new ArrayList<>();ArrayList<Runnable> ops=new ArrayList<>();
        labels.add(widgetId==NONE?"Открыть в редакторе":"Выбрать для виджета");ops.add(()->discardGate(()->{draft=duplicate(saved,true);dirty=false;render(false);}));
        labels.add("Создать копию");ops.add(()->discardGate(()->{
            draft=duplicate(saved,false);String suffix=" · копия";int n=Math.min(saved.name.length(),48-suffix.length());
            if(n>0&&n<saved.name.length()&&Character.isHighSurrogate(saved.name.charAt(n-1)))n--;draft.name=saved.name.substring(0,n)+suffix;
            WidgetDesign.save(this,draft);dirty=false;render(false);toast("Копия сохранена");}));
        labels.add("Удалить макет");ops.add(()->new AlertDialog.Builder(this).setTitle("Удалить «"+saved.name+"»?")
            .setMessage("На рабочем столе виджеты с этим макетом вернутся к стандартному расписанию.")
            .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(dialog,w)->{
                WidgetDesign.remove(this,saved.id);CustomWidgetProvider.refreshAll(this);
                if(saved.id.equals(draft.id))newBlank();toast("Макет удалён");}).show());
        new AlertDialog.Builder(this).setTitle(saved.name).setItems(labels.toArray(new String[0]),(d,w)->ops.get(w).run()).setNegativeButton("Назад",(d,w)->library()).show();
    }
    private boolean store(){
        if(draft.blocks.isEmpty()){toast("Добавь хотя бы один блок");return false;}
        WidgetDesign.save(this,draft);dirty=false;CustomWidgetProvider.refreshAll(this);return true;
    }
    private boolean ownedWidget(){
        try{
            AppWidgetManager manager=AppWidgetManager.getInstance(this);
            AppWidgetProviderInfo info=manager==null||widgetId<=0?null:manager.getAppWidgetInfo(widgetId);
            return info!=null&&new ComponentName(this,CustomWidgetProvider.class).equals(info.provider);
        }catch(SecurityException ex){return false;}
    }
    private void commitConfig(){
        if(!ownedWidget()){
            toast("Виджет не найден на рабочем столе");return;
        }
        if(!store())return;
        WidgetDesign.bind(this,widgetId,draft.id);CustomWidgetProvider.refreshAll(this);
        setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,widgetId));finish();
    }
    private void pin(){
        if(!store())return;
        if(!CustomWidgetProvider.pin(this,draft.id))new AlertDialog.Builder(this).setTitle("Добавить через рабочий стол")
            .setMessage("Макет «"+draft.name+"» сохранён. Удерживай пустое место на рабочем столе → Виджеты → Колледж+ → Мой виджет. В конструкторе выбери «Мои макеты» → «"+draft.name+"» → «Выбрать для виджета», затем «Применить».")
            .setPositiveButton("Понятно",null).show();
    }
}
