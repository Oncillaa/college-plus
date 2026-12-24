package com.toha.college;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Locale;
import static com.toha.college.Ui.*;

/** A direct-manipulation editor. One logical unit is 1/1000 of an artboard axis. */
final class WidgetCanvasEditor extends LinearLayout {
    private final Activity a;
    private final WidgetDesign doc;
    private final Runnable dirty;
    private final Board board;
    private final TextView coords;
    private TextView previewToggle,undoQuick,redoQuick;
    private TextView indexValue,weightValue,angleValue,alphaValue;
    private final TextView[] metricValues=new TextView[4];
    private final LinearLayout inspector;
    private int selected,step=1;
    private android.animation.ValueAnimator selectMotion;private float frameGlow;
    private boolean snap=false, cleanPreview=false;
    private final ArrayDeque<Frame> undo=new ArrayDeque<>(),redo=new ArrayDeque<>();
    private static final class Frame {
        final WidgetDesign data;final int index;
        Frame(WidgetDesign d,int i){data=WidgetDesign.copy(d);index=i;}
    }
    WidgetCanvasEditor(Activity a,WidgetDesign doc,int selection,Runnable dirty){
        super(a);this.a=a;this.doc=doc;this.dirty=dirty;selected=selection;
        setOrientation(VERTICAL);
        LinearLayout caption=row(a);TextView context=txt(a,"Холст",16,INK,true);
        context.setMinHeight(dp(a,40));context.setGravity(Gravity.CENTER_VERTICAL);context.setContentDescription("Инструменты свободного холста");
        act(context,BG,2,false,v->toolsMenu());caption.addView(context,new LayoutParams(0,-2,1));
        coords=txt(a,"",12,MUTED,false);coords.setTypeface(Typeface.MONOSPACE);coords.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
        coords.setMinHeight(dp(a,40));coords.setPadding(dp(a,5),0,0,0);
        act(coords,BG,2,false,v->document());caption.addView(coords);addView(caption);
        board=new Board();addView(board,new LayoutParams(-1,-2));
        LinearLayout quick=strip(this);undoQuick=chip(quick,"↶",()->undo(false),false);
        undoQuick.setMinWidth(px(42));undoQuick.setContentDescription("Отменить последнее изменение");
        redoQuick=chip(quick,"↷",()->undo(true),false);redoQuick.setMinWidth(px(42));redoQuick.setContentDescription("Повторить изменение");
        previewToggle=chip(quick,"Просмотр",this::togglePreview,false);
        chip(quick,"Слои",this::layers,false);chip(quick,"Холст",this::document,false);
        gap(this,12);inspector=col(a);inspector.setBackground(bg(a,SURFACE,15));pad(inspector,12,11);
        addView(inspector,new LayoutParams(-1,-2));select(selected);
    }
    void addLayer(){parts();}
    void toolsMenu(){
        String[] list={"Выбрать слой","Свойства холста",cleanPreview?"Вернуться к монтажу":"Просмотр без разметки","Вставить слой из буфера","Отменить действие","Повторить действие"};
        new AlertDialog.Builder(a).setTitle("Холст").setItems(list,(dlg,n)->{
            switch(n){case 0:layers();break;case 1:document();break;case 2:togglePreview();break;
                case 3:pasteLayer();break;case 4:undo(false);break;default:undo(true);}
        }).setNegativeButton("Назад",null).show();
    }
    private void togglePreview(){cleanPreview=!cleanPreview;boardMode();}
    private void boardMode(){board.invalidate();inspector.setVisibility(cleanPreview?GONE:VISIBLE);info();}
    private void pulse(){
        if(selectMotion!=null)selectMotion.cancel();frameGlow=0;
        if(!isAttachedToWindow()||!Ui.motionAllowed(a))return;
        selectMotion=android.animation.ValueAnimator.ofFloat(1f,0f);selectMotion.setDuration(190);
        selectMotion.setInterpolator(new android.view.animation.DecelerateInterpolator());
        selectMotion.addUpdateListener(anim->{frameGlow=(float)anim.getAnimatedValue();board.invalidate();});
        selectMotion.start();
    }
    @Override protected void onDetachedFromWindow(){if(selectMotion!=null){selectMotion.cancel();selectMotion=null;}frameGlow=0;super.onDetachedFromWindow();}
    int selection(){return selected;}
    void refreshClock(){board.invalidate();}
    private int px(float dp){return Ui.dp(a,dp);}
    private static int clamp(int x,int lo,int hi){return Math.max(lo,Math.min(x,hi));}
    private static float clampf(float x,float lo,float hi){return Math.max(lo,Math.min(x,hi));}
    private WidgetDesign.Block sel(){return selected>=0&&selected<doc.blocks.size()?doc.blocks.get(selected):null;}
    private String name(WidgetDesign.Block b){return WidgetDesign.label(b.type);}
    private String percent(int units){return (units/10)+","+(Math.abs(units)%10)+"%";}
    private void rule(LinearLayout parent){View v=new View(a);v.setBackgroundColor(LINE);parent.addView(v,new LayoutParams(-1,px(1)));}
    private TextView mono(String s,float size,int color){
        TextView t=txt(a,s,size,color,false);t.setTypeface(Typeface.MONOSPACE);return t;
    }
    private void hint(String s){Toast.makeText(a,s,Toast.LENGTH_SHORT).show();}
    private LinearLayout strip(LinearLayout parent){
        gap(parent,5);HorizontalScrollView scroll=new HorizontalScrollView(a);scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout r=row(a);scroll.addView(r);parent.addView(scroll,new LayoutParams(-1,-2));return r;
    }
    private TextView chip(LinearLayout r,String text,Runnable op,boolean primary){
        TextView v=txt(a,text,14,primary?PRIMARY_INK:INK,true);v.setGravity(Gravity.CENTER);v.setMinHeight(px(43));pad(v,11,6);
        act(v,primary?PRIMARY:SURFACE2,10,primary,x->op.run());r.addView(v);hgap(r,5);return v;
    }
    private void checkpoint(){undo.addLast(new Frame(doc,selected));if(undo.size()>35)undo.removeFirst();redo.clear();}
    private void undo(boolean forward){
        ArrayDeque<Frame> from=forward?redo:undo,to=forward?undo:redo;
        if(from.isEmpty()){hint(forward?"Нечего повторить":"Пока нечего отменить");return;}
        to.addLast(new Frame(doc,selected));Frame f=from.removeLast();WidgetDesign old=f.data;
        doc.name=old.name;doc.theme=old.theme;doc.freeform=true;doc.canvasW=old.canvasW;doc.canvasH=old.canvasH;
        doc.background=old.background;doc.backgroundAlpha=old.backgroundAlpha;doc.corner=old.corner;
        doc.blocks.clear();doc.blocks.addAll(old.blocks);board.requestLayout();select(f.index);dirty.run();
    }
    private void apply(boolean controls){
        WidgetDesign.normalize(doc);dirty.run();board.invalidate();if(mini!=null)mini.invalidate();if(controls)inspector();info();
    }
    private void select(int i){
        int old=selected;selected=doc.blocks.isEmpty()?-1:clamp(i,-1,doc.blocks.size()-1);
        board.invalidate();inspector();info();if(old!=selected&&selected>=0)pulse();
    }
    private static void setIfChanged(TextView t,String text){if(t!=null&&!android.text.TextUtils.equals(t.getText(),text))t.setText(text);}
    private void info(){
        WidgetDesign.Block b=sel();setIfChanged(coords,doc.canvasW+" × "+doc.canvasH);
        setIfChanged(previewToggle,cleanPreview?"Править":"Просмотр");
        if(undoQuick!=null){undoQuick.setEnabled(!undo.isEmpty());undoQuick.setAlpha(undo.isEmpty()?.42f:1f);}
        if(redoQuick!=null){redoQuick.setEnabled(!redo.isEmpty());redoQuick.setAlpha(redo.isEmpty()?.42f:1f);}
        coords.setContentDescription("Размер холста "+doc.canvasW+" на "+doc.canvasH+". Свойства");
        if(cleanPreview){board.setContentDescription("Предпросмотр виджета без разметки");return;}
        if(b==null){board.setContentDescription("Холст. Слой не выбран.");return;}
        if(indexValue!=null)setIfChanged(indexValue,(selected+1)+" из "+doc.blocks.size());
        int[] values={b.x,b.y,b.w,b.h};for(int i=0;i<4;i++)setIfChanged(metricValues[i],percent(values[i]));
        setIfChanged(weightValue,(b.bold?"Жирный":"Обычный")+" / "+b.font);
        setIfChanged(angleValue,"ПОВОРОТ  "+b.rotation+"°");setIfChanged(alphaValue,"ВИДИМОСТЬ  "+b.opacity+"%");
        board.setContentDescription("Холст. Слой "+(selected+1)+": "+name(b)+". X "+percent(b.x)+", Y "+percent(b.y)+". Управление под холстом.");
    }
    private void inspector(){
        inspector.removeAllViews();inspector.setVisibility(cleanPreview?GONE:VISIBLE);
        indexValue=weightValue=angleValue=alphaValue=null;for(int i=0;i<4;i++)metricValues[i]=null;
        WidgetDesign.Block b=sel();if(b==null){
            inspector.addView(overline(a,"СЛОЙ НЕ ВЫБРАН",MUTED));gap(inspector,5);
            inspector.addView(txt(a,doc.blocks.isEmpty()?"Добавь первый слой.":"Коснись слоя на холсте.",18,INK,true));gap(inspector,5);
            LinearLayout actions=strip(inspector);chip(actions,"Слои",this::layers,false);chip(actions,"Холст",this::toolsMenu,false);return;
        }
        LinearLayout cap=row(a);TextView label=overline(a,"НАСТРОЙКА СЛОЯ",MUTED);label.setTextSize(10);
        cap.addView(label,new LayoutParams(0,-2,1));indexValue=mono("",12,ACCENT);cap.addView(indexValue);inspector.addView(cap);gap(inspector,2);
        LinearLayout nameRow=row(a);act(nameRow,SURFACE,8,false,v->layers());nameRow.setMinimumHeight(px(43));
        nameRow.addView(txt(a,name(b),23,INK,true),new LayoutParams(0,-2,1));nameRow.addView(mono("⌄",15,MUTED));
        nameRow.setContentDescription("Выбранный слой: "+name(b)+". Открыть список слоёв");inspector.addView(nameRow);rule(inspector);gap(inspector,10);
        LinearLayout metrics=row(a);String[] shortNames={"X","Y","ШИР.","ВЫС."},longNames={"X","Y","Ширина","Высота"};
        for(int i=0;i<4;i++){final int ix=i;
            LinearLayout tile=col(a);GradientDrawable plate=bg(a,SURFACE2,8);plate.setStroke(px(1),Ui.blend(SURFACE2,LINE,.55f));
            tile.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(Ui.blend(SURFACE,ACCENT,.18f)),plate,null));
            tile.setFocusable(true);tile.setMinimumHeight(px(48));tile.setGravity(Gravity.CENTER_VERTICAL);pad(tile,6,4);
            tile.setOnClickListener(v->metric(b,ix));tile.setContentDescription("Изменить "+longNames[i]);
            tile.addView(mono(shortNames[i],10,MUTED));gap(tile,3);metricValues[i]=mono("",15,INK);metricValues[i].setSingleLine(true);
            tile.addView(metricValues[i]);if(i>0)hgap(metrics,5);metrics.addView(tile,new LayoutParams(0,-2,1));
        }
        inspector.addView(metrics);gap(inspector,10);
        LinearLayout strip=row(a);LinearLayout font=col(a);font.setMinimumHeight(px(50));font.setGravity(Gravity.CENTER_VERTICAL);
        act(font,SURFACE,8,false,v->style(b));font.addView(mono("НАЧЕРТАНИЕ",10,MUTED));gap(font,4);weightValue=mono("",14,INK);font.addView(weightValue);
        font.setContentDescription("Изменить шрифт и оформление");strip.addView(font,new LayoutParams(0,-2,1));
        LinearLayout palette=col(a);palette.addView(mono("ЦВЕТ",10,MUTED));LinearLayout dots=row(a);palette.addView(dots);strip.addView(palette);
        int[] ink=ThemePrefs.colors(doc.theme<0?ThemePrefs.getTheme(a):doc.theme);
        int[] vals={0,ink[3],ink[7],ink[5]};
        String[] desc={"По теме","Акцент","Второй акцент","Приглушённый"};
        for(int i=0;i<vals.length;i++){final int val=vals[i];final int paint=val==0?ink[4]:val;
            View dot=new View(a){final Paint pp=new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas c){super.onDraw(c);float cx=getWidth()/2f,cy=getHeight()/2f,rr=Math.min(px(7),getWidth()*.31f);
                    pp.setStyle(Paint.Style.FILL);pp.setColor(paint);c.drawCircle(cx,cy,rr,pp);
                    if(b.color==val){pp.setStyle(Paint.Style.STROKE);pp.setStrokeWidth(px(1));pp.setColor(ACCENT);c.drawCircle(cx,cy,rr+px(2),pp);}
                }};
            dot.setContentDescription("Цвет текста: "+desc[i]);dot.setFocusable(true);dot.setOnClickListener(v->{if(b.color!=val){checkpoint();b.color=val;apply(true);}});
            dots.addView(dot,new LayoutParams(px(32),px(38)));
        }
        inspector.addView(strip);rule(inspector);
        LinearLayout effects=row(a);angleValue=mono("",10,MUTED);alphaValue=mono("",10,MUTED);
        for(TextView t:new TextView[]{angleValue,alphaValue}){t.setMinHeight(px(41));t.setGravity(Gravity.CENTER_VERTICAL);act(t,SURFACE,7,false,v->style(b));effects.addView(t,new LayoutParams(0,-2,1));}
        alphaValue.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);inspector.addView(effects);
        LinearLayout actions=strip(inspector);
        if("text".equals(b.type))chip(actions,"Изменить текст",()->textEditor(b),true);
        chip(actions,"Оформление",()->style(b),false);chip(actions,"Действия слоя",()->layerActions(b),false);
        info();
    }
    private void layerActions(WidgetDesign.Block b){
        String[] options={"Точные координаты","Тонкий сдвиг: стрелки","Начертание и цвет","Порядок слоёв","Дублировать","Скопировать в буфер","Убрать слой"};
        new AlertDialog.Builder(a).setTitle(name(b)).setItems(options,(d,n)->{
            switch(n){case 0:geometry(b);break;case 1:nudges();break;case 2:style(b);break;case 3:order();break;
                case 4:copy(b);break;case 5:copyLayer(b);break;default:drop(b);}
        }).setNegativeButton("Назад",null).show();
    }
    private void metric(WidgetDesign.Block b,int pos){
        String[] labels={"X","Y","Ширина","Высота"};int[] values={b.x,b.y,b.w,b.h};
        LinearLayout wrap=col(a);pad(wrap,16,6);wrap.addView(txt(a,"Доля холста в процентах. Точность 0,1%.",13,MUTED,false));
        EditText e=new EditText(a);e.setSingleLine(true);e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setText(String.format(Locale.US,"%.1f",values[pos]/10f));e.setSelectAllOnFocus(true);e.setContentDescription(labels[pos]+", проценты");wrap.addView(e);
        AlertDialog dlg=new AlertDialog.Builder(a).setTitle(labels[pos]+" · %").setView(wrap).setNegativeButton("Назад",null).setPositiveButton("Применить",null).create();
        dlg.show();dlg.getButton(-1).setOnClickListener(v->{
            int lo=pos<2?0:1,hi=pos==0?1000-b.w:pos==1?1000-b.h:pos==2?1000-b.x:1000-b.y;
            String value=e.getText().toString().trim().replace(',','.');
            try{if(!value.matches("[0-9]{1,3}([.][0-9])?"))throw new NumberFormatException();
                int n=(int)Math.round(10*Double.parseDouble(value));if(n<lo||n>hi)throw new NumberFormatException();
                checkpoint();if(pos==0)b.x=n;else if(pos==1)b.y=n;else if(pos==2)b.w=n;else b.h=n;apply(false);dlg.dismiss();
            }catch(NumberFormatException ex){e.setError("От "+percent(lo)+" до "+percent(hi));}
        });
    }
    private void nudges(){
        LinearLayout panel=col(a);pad(panel,12,5);LinearLayout stepLine=strip(panel);
        final TextView stepper=chip(stepLine,"Шаг "+percent(step),()->{},false);stepper.setOnClickListener(v->{int[] ns={1,5,10,25};String[] opts={"0,1%","0,5%","1%","2,5%"};
            new AlertDialog.Builder(a).setTitle("Шаг стрелок").setItems(opts,(d,n)->{step=ns[n];stepper.setText("Шаг "+percent(step));}).show();});
        LinearLayout arrows=strip(panel);String[] symbols={"←","↑","↓","→"},names={"Влево","Вверх","Вниз","Вправо"};
        for(int i=0;i<4;i++){final int k=i;TextView v=chip(arrows,symbols[i],()->nudge(k),false);v.setMinWidth(px(43));v.setContentDescription(names[i]);}
        previewDialog("Тонкий сдвиг",panel);
    }
    private void nudge(int direction){
        WidgetDesign.Block b=sel();if(b==null)return;int nx=clamp(b.x+(direction==0?-step:direction==3?step:0),0,1000-b.w);
        int ny=clamp(b.y+(direction==1?-step:direction==2?step:0),0,1000-b.h);
        if(nx!=b.x||ny!=b.y){checkpoint();b.x=nx;b.y=ny;apply(false);}
    }
    private void parts(){
        if(doc.blocks.size()>=12){hint("На свободном холсте до 12 слоёв");return;}
        String[] names=new String[WidgetDesign.TYPES.length];for(int i=0;i<names.length;i++)names[i]=WidgetDesign.label(WidgetDesign.TYPES[i]);
        new AlertDialog.Builder(a).setTitle("Новый слой").setItems(names,(d,i)->{
            String t=WidgetDesign.TYPES[i];WidgetDesign.Block b=new WidgetDesign.Block(t,"text".equals(t)?"Моя надпись":"",true);
            b.x=50+doc.blocks.size()%5*40;b.y=60+doc.blocks.size()%5*75;b.w=620;b.h=300;b.font="text".equals(t)?22:18;b.showLabel=!"text".equals(t);
            checkpoint();doc.blocks.add(b);cleanPreview=false;select(doc.blocks.size()-1);apply(true);if("text".equals(t))textEditor(b);
        }).setNegativeButton("Назад",null).show();
    }
    private void layers(){
        int n=doc.blocks.size();if(n==0){parts();return;}String[] labels=new String[n];
        for(int i=0;i<n;i++){int j=n-1-i;WidgetDesign.Block b=doc.blocks.get(j);String t="text".equals(b.type)?b.text.replace('\n',' ').trim():name(b);
            labels[i]=(j+1)+". "+(t.isEmpty()?name(b):t)+(j==selected?"   ✓":"");}
        new AlertDialog.Builder(a).setTitle("Слои · верхний сначала").setItems(labels,(d,i)->{cleanPreview=false;select(n-1-i);})
            .setNegativeButton("Назад",null).show();
    }
    private void order(){
        WidgetDesign.Block b=sel();if(b==null)return;String[] opts={"На передний план","На один вперёд","На один назад","На задний план"};
        new AlertDialog.Builder(a).setTitle("Порядок слоя").setItems(opts,(d,i)->{
            int to=i==0?doc.blocks.size()-1:i==1?Math.min(doc.blocks.size()-1,selected+1):i==2?Math.max(0,selected-1):0;
            if(to!=selected){checkpoint();doc.blocks.remove(selected);doc.blocks.add(to,b);select(to);apply(false);}
        }).setNegativeButton("Назад",null).show();
    }
    private void drop(WidgetDesign.Block b){
        new AlertDialog.Builder(a).setTitle("Убрать слой «"+name(b)+"»?").setMessage("Это не удалит данные из приложения.")
            .setNegativeButton("Отмена",null).setPositiveButton("Убрать",(d,w)->{checkpoint();doc.blocks.remove(b);select(Math.min(selected,doc.blocks.size()-1));apply(false);}).show();
    }
    private void copy(WidgetDesign.Block b){
        if(doc.blocks.size()>=12){hint("На холсте уже 12 слоёв");return;}
        checkpoint();WidgetDesign.Block n=WidgetDesign.copyBlock(b);n.x=clamp(n.x+25,0,1000-n.w);n.y=clamp(n.y+25,0,1000-n.h);
        doc.blocks.add(n);select(doc.blocks.size()-1);apply(false);
    }
    private static final String CLIP_TAG="COLLEGE+ LAYER 1\n";
    private void copyLayer(WidgetDesign.Block b){
        WidgetDesign transfer=WidgetDesign.template(0);transfer.freeform=true;transfer.blocks.add(WidgetDesign.copyBlock(b));
        try{
            ClipboardManager cm=(ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);
            if(cm==null){hint("Буфер обмена недоступен");return;}
            cm.setPrimaryClip(ClipData.newPlainText("Колледж+ · слой",CLIP_TAG+WidgetDesign.encode(transfer)));hint("Слой скопирован");
        }catch(org.json.JSONException|SecurityException ex){hint("Не удалось скопировать слой");}
    }
    private void pasteLayer(){
        if(doc.blocks.size()>=12){hint("На холсте уже 12 слоёв");return;}
        try{
            ClipboardManager cm=(ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip=cm==null?null:cm.getPrimaryClip();
            CharSequence value=clip==null||clip.getItemCount()==0?null:clip.getItemAt(0).getText();
            if(value==null||value.length()>6000||!value.toString().startsWith(CLIP_TAG)){hint("Сначала выбери слой и нажми «В буфер»");return;}
            org.json.JSONObject object=new org.json.JSONObject(value.toString().substring(CLIP_TAG.length()));
            if(!WidgetDesign.validJson(object)){hint("В буфере нет корректного слоя");return;}
            WidgetDesign temp=WidgetDesign.decode(object);
            if(temp==null||temp.blocks.size()!=1){hint("В буфере нет слоя");return;}
            copy(temp.blocks.get(0));
        }catch(org.json.JSONException|SecurityException ex){hint("Буфер недоступен или слой повреждён");}
    }
    private void textEditor(WidgetDesign.Block b){
        EditText text=new EditText(a);text.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        text.setMinLines(2);text.setMaxLines(5);text.setFilters(new InputFilter[]{new InputFilter.LengthFilter(240)});text.setText(b.text);text.setSelection(text.length());
        LinearLayout wrap=col(a);pad(wrap,16,2);wrap.addView(text);
        AlertDialog d=new AlertDialog.Builder(a).setTitle("Текст слоя").setView(wrap).setNegativeButton("Назад",null).setPositiveButton("Применить",null).create();
        d.show();d.getButton(-1).setOnClickListener(v->{String s=text.getText().toString().trim();if(s.isEmpty()){text.setError("Нужен текст");return;}checkpoint();b.text=s;apply(false);d.dismiss();});
    }
    private final class Mini extends View {
        Mini(){super(a);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        protected void onDraw(Canvas c){super.onDraw(c);int w=getWidth(),h=getHeight();float scale=Math.min((float)w/doc.canvasW,(float)h/doc.canvasH);
            float dw=scale*doc.canvasW,dh=scale*doc.canvasH;c.save();c.translate((w-dw)/2f,(h-dh)/2f);FreeWidgetRenderer.draw(a,c,doc,dw,dh);c.restore();}
    }
    private Mini mini;
    private interface SetInt {void set(int n);}
    private static String hex(int color){return String.format(Locale.ROOT,"#%06X",color&0xffffff);}
    private void slider(LinearLayout p,String title,int value,int min,int max,String suffix,SetInt edit){
        LinearLayout l=col(a);gap(p,7);TextView tag=txt(a,title+" · "+value+suffix,14,INK,true);l.addView(tag);
        SeekBar s=new SeekBar(a);s.setMax(max-min);s.setProgress(clamp(value,min,max)-min);s.setMinimumHeight(px(37));s.setContentDescription(title);
        s.setProgressTintList(ColorStateList.valueOf(ACCENT));s.setThumbTintList(ColorStateList.valueOf(ACCENT));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            boolean touch=false;
            public void onStartTrackingTouch(SeekBar s){touch=true;checkpoint();}
            public void onProgressChanged(SeekBar s,int progress,boolean user){if(user){if(!touch)checkpoint();int n=min+progress;edit.set(n);tag.setText(title+" · "+n+suffix);apply(false);}}
            public void onStopTrackingTouch(SeekBar s){touch=false;}
        });
        l.addView(s,new LayoutParams(-1,-2));p.addView(l,new LayoutParams(-1,-2));
    }
    private void previewDialog(String title,LinearLayout options){
        LinearLayout box=col(a);pad(box,12,4);Mini demo=new Mini();mini=demo;box.addView(demo,new LayoutParams(-1,px(88)));
        ScrollView sc=new ScrollView(a);sc.addView(options);box.addView(sc,new LayoutParams(-1,-2));
        AlertDialog dlg=new AlertDialog.Builder(a).setTitle(title).setView(box).setPositiveButton("Готово",null).create();
        dlg.setOnDismissListener(d->{if(mini==demo)mini=null;inspector();info();});dlg.show();
    }
    private void style(WidgetDesign.Block b){
        LinearLayout p=col(a);
        slider(p,"Размер текста",b.font,8,48,"",n->b.font=n);slider(p,"Поворот",b.rotation,-180,180,"°",n->b.rotation=n);
        slider(p,"Непрозрачность слоя",b.opacity,0,100,"%",n->b.opacity=n);
        LinearLayout colors=strip(p);chip(colors,"Цвет текста",()->color("Цвет текста",b.color,"По теме",n->{b.color=n;apply(false);}),false);
        chip(colors,"Подложка",()->color("Подложка слоя",b.bg,"Без подложки",n->{b.bg=n;apply(false);}),false);
        LinearLayout flags=strip(p);TextView bold=chip(flags,b.bold?"Жирный ✓":"Жирный",()->{},false);bold.setOnClickListener(v->{checkpoint();b.bold=!b.bold;bold.setText(b.bold?"Жирный ✓":"Жирный");apply(false);});
        TextView label=chip(flags,b.showLabel?"Подпись ✓":"Подпись",()->{},false);label.setOnClickListener(v->{checkpoint();b.showLabel=!b.showLabel;label.setText(b.showLabel?"Подпись ✓":"Подпись");apply(false);});
        LinearLayout alg=strip(p);String[] align={"Слева","По центру","Справа"};TextView[] controls=new TextView[3];
        for(int i=0;i<3;i++){final int k=i;controls[i]=chip(alg,align[i]+(b.align==i?" ✓":""),()->{
            checkpoint();b.align=k;for(int j=0;j<3;j++)controls[j].setText(align[j]+(j==k?" ✓":""));apply(false);
        },false);}
        previewDialog(name(b)+" · оформление",p);
    }
    private void color(String title,int current,String zeroLabel,SetInt update){
        String[] names={zeroLabel,"Бумага","Графит","Абрикос","Фисташка","Сирень","Вишня","Свой цвет · HEX"};
        int[] values={0,0xfff8f2e7,0xff232424,0xffffba85,0xffc7d7a0,0xffb4c5ff,0xfff3acc4};
        new AlertDialog.Builder(a).setTitle(title).setItems(names,(d,w)->{
            if(w<values.length){checkpoint();update.set(values[w]);return;}
            EditText field=new EditText(a);field.setSingleLine(true);field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});field.setText(current==0?hex(ACCENT):hex(current));field.setSelectAllOnFocus(true);
            LinearLayout wrap=col(a);pad(wrap,16,2);wrap.addView(field);
            AlertDialog hex=new AlertDialog.Builder(a).setTitle("HEX-цвет").setView(wrap).setNegativeButton("Отмена",null).setPositiveButton("Применить",null).create();
            hex.show();hex.getButton(-1).setOnClickListener(v->{String s=field.getText().toString().trim();if(!s.startsWith("#"))s="#"+s;
                if(!s.matches("#[0-9A-Fa-f]{6}")){field.setError("Например: #87CEEB");return;}checkpoint();update.set(Color.parseColor(s));hex.dismiss();});
        }).setNegativeButton("Назад",null).show();
    }
    private void document(){
        LinearLayout p=col(a);TextView size=txt(a,"Размер · "+doc.canvasW+" × "+doc.canvasH,15,INK,true);p.addView(size);
        LinearLayout ratios=strip(p);int[][] presets={{320,160},{300,200},{240,240},{200,300}};
        for(int i=0;i<4;i++){final int[] axis=presets[i];chip(ratios,new String[]{"2:1","3:2","1:1","2:3"}[i],()->{
            checkpoint();doc.canvasW=axis[0];doc.canvasH=axis[1];size.setText("Размер · "+doc.canvasW+" × "+doc.canvasH);board.requestLayout();apply(false);
        },false);}
        chip(ratios,"Свой размер",()->numberDialog("Размер холста","Логические единицы, от 120 до 600 по каждой оси.",new String[]{"Ширина","Высота"},
            new int[]{doc.canvasW,doc.canvasH},new int[]{120,120},new int[]{600,600},n->{checkpoint();doc.canvasW=n[0];doc.canvasH=n[1];size.setText("Размер · "+doc.canvasW+" × "+doc.canvasH);board.requestLayout();apply(false);return null;}),false);
        slider(p,"Непрозрачность фона",doc.backgroundAlpha,0,100,"%",n->doc.backgroundAlpha=n);
        slider(p,"Скругление",doc.corner,0,40,"",n->doc.corner=n);
        LinearLayout row=strip(p);chip(row,"Цвет фона",()->color("Фон холста",doc.background,"По теме",n->{doc.background=n;apply(false);}),false);
        TextView grid=chip(row,snap?"Сетка 5% ✓":"Сетка 5%",()->{},false);grid.setOnClickListener(v->{snap=!snap;grid.setText(snap?"Сетка 5% ✓":"Сетка 5%");board.invalidate();});
        gap(p,8);p.addView(txt(a,"Без сетки слои двигаются свободно. Стрелки и ввод координат не зависят от привязки.",12,MUTED,false));previewDialog("Свойства холста",p);
    }
    private interface Check {String submit(int[] n);}
    private void numberDialog(String title,String explain,String[] keys,int[] values,int[] min,int[] max,Check done){
        LinearLayout p=col(a);pad(p,15,4);p.addView(txt(a,explain,13,MUTED,false));gap(p,7);EditText[] fields=new EditText[keys.length];
        for(int i=0;i<keys.length;i++){LinearLayout row=row(a);row.addView(txt(a,keys[i],14,INK,false),new LayoutParams(0,-2,1));
            EditText e=new EditText(a);fields[i]=e;e.setSingleLine(true);e.setInputType(InputType.TYPE_CLASS_NUMBER|(min[i]<0?InputType.TYPE_NUMBER_FLAG_SIGNED:0));
            e.setContentDescription(keys[i]);e.setSelectAllOnFocus(true);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(5)});e.setText(""+values[i]);
            row.addView(e,new LayoutParams(px(106),-2));p.addView(row);}
        ScrollView sc=new ScrollView(a);sc.addView(p);
        AlertDialog d=new AlertDialog.Builder(a).setTitle(title).setView(sc).setNegativeButton("Отмена",null).setPositiveButton("Применить",null).create();
        d.show();d.getButton(-1).setOnClickListener(v->{int[] n=new int[keys.length];for(int i=0;i<n.length;i++){try{n[i]=Integer.parseInt(fields[i].getText().toString());
            if(n[i]<min[i]||n[i]>max[i])throw new NumberFormatException();}catch(NumberFormatException ex){fields[i].setError("От "+min[i]+" до "+max[i]);fields[i].requestFocus();return;}}
            String error=done.submit(n);if(error!=null){fields[0].setError(error);return;}d.dismiss();});
    }
    private void geometry(WidgetDesign.Block b){
        numberDialog("Точные координаты","1000 единиц = вся ширина или высота. 1 единица = 0,1%. X и Y отсчитываются от левого верхнего угла.",
            new String[]{"X","Y","Ширина","Высота","Поворот (°)"},new int[]{b.x,b.y,b.w,b.h,b.rotation},new int[]{0,0,1,1,-180},new int[]{999,999,1000,1000,180},n->{
                if(n[0]+n[2]>1000||n[1]+n[3]>1000)return "Рамка должна помещаться внутри холста";
                checkpoint();b.x=n[0];b.y=n[1];b.w=n[2];b.h=n[3];b.rotation=n[4];apply(false);return null;
            });
    }
    /** Screen-pixel deltas are converted to thousandths; transforms never round to grid unless requested. */
    static final class Gesture {
        private static int limit(int x,int max){return Math.max(0,Math.min(x,max));}
        static int quant(float raw,boolean snap){return snap?50*Math.round(raw/50f):Math.round(raw);}
        static void move(WidgetDesign.Block b,int ox,int oy,float dx,float dy,float width,float height,boolean snap){
            b.x=limit(quant(ox+1000*dx/width,snap),1000-b.w);b.y=limit(quant(oy+1000*dy/height,snap),1000-b.h);
        }
        static void resize(WidgetDesign.Block b,int ox,int oy,int ow,int oh,int degrees,float dx,float dy,float width,float height,boolean snap){
            resizeCorner(b,ox,oy,ow,oh,degrees,dx,dy,width,height,snap,2);
        }
        // Corner order: upper-left, upper-right, lower-right, lower-left.
        static void resizeCorner(WidgetDesign.Block b,int ox,int oy,int ow,int oh,int degrees,float dx,float dy,float width,float height,boolean snap,int corner){
            int sx=corner==0||corner==3?-1:1,sy=corner<2?-1:1;
            double angle=Math.toRadians(degrees),co=Math.cos(angle),si=Math.sin(angle);
            float localX=(float)(dx*co+dy*si)*sx,localY=(float)(-dx*si+dy*co)*sy;
            int nw=Math.max(1,limit(quant(ow+1000*localX/width,snap),1000)),nh=Math.max(1,limit(quant(oh+1000*localY/height,snap),1000));
            float sw=(nw-ow)*width/1000f*sx,sh=(nh-oh)*height/1000f*sy;
            float cx=(ox+.5f*ow)*width/1000f+(float)(sw*co-sh*si)/2f;
            float cy=(oy+.5f*oh)*height/1000f+(float)(sw*si+sh*co)/2f;
            b.w=nw;b.h=nh;b.x=limit(Math.round(cx*1000/width-nw/2f),1000-nw);b.y=limit(Math.round(cy*1000/height-nh/2f),1000-nh);
        }
        static int rotation(int initial,float delta,boolean snap){int deg=Math.round(initial+delta);if(snap)deg=15*Math.round(deg/15f);
            while(deg>180)deg-=360;while(deg< -180)deg+=360;return deg;}
    }
    private final class Board extends View {
        final RectF art=new RectF();final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);final float[] handles=new float[4],corners=new float[8];
        int mode,corner=2,ox,oy,ow,oh,oro;float pressX,pressY,angleAtPress;boolean moved;
        Board(){super(a);setFocusable(true);setClickable(true);setContentDescription("Свободный холст. Выбирать слои и менять координаты можно кнопками под холстом.");}
        @Override protected void onMeasure(int ws,int hs){
            int width=MeasureSpec.getSize(ws);if(width<=0)width=px(320);
            float natural=(width-px(34))*(float)doc.canvasH/Math.max(1,doc.canvasW)+px(47);
            int height=clamp(Math.round(natural),px(145),px(345));setMeasuredDimension(resolveSize(width,ws),resolveSize(height,hs));
        }
        void rect(){
            float left=px(20),top=px(25),w=Math.max(1,getWidth()-left-px(12)),h=Math.max(1,getHeight()-top-px(20));
            float sc=Math.min(w/doc.canvasW,h/doc.canvasH),dw=sc*doc.canvasW,dh=sc*doc.canvasH;
            float x=left+(w-dw)/2f,y=top+(h-dh)/2f;art.set(x,y,x+dw,y+dh);
        }
        float x(int n){return art.left+n*art.width()/1000f;}
        float y(int n){return art.top+n*art.height()/1000f;}
        RectF frame(WidgetDesign.Block b){return new RectF(x(b.x),y(b.y),x(b.x+b.w),y(b.y+b.h));}
        void paint(int color,float stroke){pen.setColor(color);pen.setStyle(stroke==0?Paint.Style.FILL:Paint.Style.STROKE);pen.setStrokeWidth(stroke);}
        void pts(RectF r,float angle){
            double rad=Math.toRadians(angle),co=Math.cos(rad),si=Math.sin(rad);
            float cx=r.centerX(),cy=r.centerY(),dx=r.width()/2,dy=r.height()/2;
            for(int i=0;i<4;i++){float sx=(i==0||i==3?-dx:dx),sy=(i<2?-dy:dy);
                corners[i*2]=cx+(float)(sx*co-sy*si);corners[i*2+1]=cy+(float)(sx*si+sy*co);}
            handles[0]=corners[4];handles[1]=corners[5];
            double off=dy+px(13);handles[2]=cx+(float)(off*si);handles[3]=cy-(float)(off*co);
        }
        private void rulers(Canvas c){
            paint(Ui.blend(SURFACE,MUTED,.29f),Math.max(1f,px(.6f)));
            for(int n=0;n<=1000;n+=50){float gx=x(n);c.drawLine(gx,art.top-px(4),gx,art.top-px(n%250==0?10:6),pen);}
            for(int n=0;n<=1000;n+=100){float gy=y(n);c.drawLine(art.left-px(4),gy,art.left-px(n%500==0?10:6),gy,pen);}
        }
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);rect();float t=px(15);
            paint(Ui.blend(SURFACE2,BG,.3f),0);c.drawRoundRect(1,1,getWidth()-1,getHeight()-1,t,t,pen);
            paint(Ui.blend(SURFACE,LINE,.62f),Math.max(1,px(.7f)));c.drawRoundRect(1,1,getWidth()-1,getHeight()-1,t,t,pen);
            if(!cleanPreview&&snap)rulers(c);
            c.save();android.graphics.Path paper=new android.graphics.Path();
            float rad=Math.max(0,doc.corner*art.width()/Math.max(1,doc.canvasW));
            paper.addRoundRect(art,rad,rad,android.graphics.Path.Direction.CW);c.clipPath(paper);
            paint(Ui.blend(BG,Color.BLACK,.13f),0);c.drawRect(art,pen);
            if(cleanPreview&&doc.backgroundAlpha<100){
                int cell=px(9);paint(Ui.blend(BG,MUTED,.16f),0);
                for(int j=0;j*cell<art.height();j++)for(int i=j%2;i*cell<art.width();i+=2)
                    c.drawRect(art.left+i*cell,art.top+j*cell,art.left+(i+1)*cell,art.top+(j+1)*cell,pen);
            }
            c.save();c.translate(art.left,art.top);FreeWidgetRenderer.draw(a,c,doc,art.width(),art.height());c.restore();
            if(!cleanPreview&&snap){
                float spacing=art.width()*.05f;
                paint((MUTED&0x00ffffff)|(snap?0x45000000:0x23000000),Math.max(1f,px(.5f)));
                for(float xx=art.left+spacing;xx<art.right-.5f;xx+=spacing)c.drawLine(xx,art.top,xx,art.bottom,pen);
                float rise=snap?art.height()*.05f:spacing;
                for(float yy=art.top+rise;yy<art.bottom-.5f;yy+=rise)c.drawLine(art.left,yy,art.right,yy,pen);
            }
            c.restore();paint(Ui.blend(SURFACE,LINE,.75f),Math.max(1,px(.7f)));c.drawRoundRect(art,rad,rad,pen);
            if(cleanPreview)return;
            WidgetDesign.Block b=sel();if(b!=null){
                RectF r=frame(b);c.save();c.rotate(b.rotation,r.centerX(),r.centerY());
                if(frameGlow>0){paint((ACCENT&0x00ffffff)|(Math.round(52*frameGlow)<<24),px(3+3*frameGlow));c.drawRoundRect(r,px(2),px(2),pen);}
                paint(ACCENT,Math.max(1,px(1.35f)));c.drawRoundRect(r,px(2),px(2),pen);
                c.drawLine(r.centerX(),r.top,r.centerX(),r.top-px(13),pen);c.restore();
                pts(r,b.rotation);float q=px(3.2f);
                for(int i=0;i<4;i++){float xx=corners[2*i],yy=corners[2*i+1];
                    paint(SURFACE,0);c.drawRoundRect(xx-q,yy-q,xx+q,yy+q,px(1),px(1),pen);
                    paint(ACCENT,Math.max(1,px(1.15f)));c.drawRoundRect(xx-q,yy-q,xx+q,yy+q,px(1),px(1),pen);}
                paint(SURFACE,0);c.drawCircle(handles[2],handles[3],q,pen);paint(ACCENT,Math.max(1,px(1)));c.drawCircle(handles[2],handles[3],q,pen);
            }
        }
        private int hit(float x,float y){
            for(int i=doc.blocks.size()-1;i>=0;i--){WidgetDesign.Block b=doc.blocks.get(i);RectF r=frame(b);
                double a=Math.toRadians(-b.rotation);float dx=x-r.centerX(),dy=y-r.centerY();
                float lx=(float)(dx*Math.cos(a)-dy*Math.sin(a)),ly=(float)(dx*Math.sin(a)+dy*Math.cos(a));
                if(Math.abs(lx)<=Math.max(r.width()/2,px(3))&&Math.abs(ly)<=Math.max(r.height()/2,px(3)))return i;
            }return -1;
        }
        int quant(float raw){return snap?50*Math.round(raw/50f):Math.round(raw);}
        private float angle(float x,float y,RectF r){return (float)Math.toDegrees(Math.atan2(y-r.centerY(),x-r.centerX()));}
        void release(){getParent().requestDisallowInterceptTouchEvent(false);mode=0;moved=false;}
        @Override public boolean performClick(){super.performClick();return true;}
        @Override public boolean onTouchEvent(MotionEvent e){
            if(cleanPreview)return false;rect();float tx=e.getX(),ty=e.getY();WidgetDesign.Block b=sel();
            switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                mode=0;moved=false;pressX=tx;pressY=ty;
                if(b!=null){RectF r=frame(b);pts(r,b.rotation);float handle=px(12);
                    float best=(float)Math.hypot(tx-handles[2],ty-handles[3]);if(best<=handle)mode=3;else best=handle;
                    for(int i=0;i<4;i++){float dist=(float)Math.hypot(tx-corners[i*2],ty-corners[i*2+1]);
                        if(dist<=best){mode=2;corner=i;best=dist;}}}
                if(mode==0){int h=hit(tx,ty);select(h);if(h<0)return false;mode=1;b=sel();}
                ox=b.x;oy=b.y;ow=b.w;oh=b.h;oro=b.rotation;angleAtPress=angle(tx,ty,frame(b));
                getParent().requestDisallowInterceptTouchEvent(true);return true;
            case MotionEvent.ACTION_MOVE:
                if(mode==0||b==null)return false;
                float dx=tx-pressX,dy=ty-pressY;if(!moved&&Math.abs(dx)+Math.abs(dy)<.7f)return true;
                if(!moved){checkpoint();moved=true;}
                if(mode==1)Gesture.move(b,ox,oy,dx,dy,art.width(),art.height(),snap);
                else if(mode==2)Gesture.resizeCorner(b,ox,oy,ow,oh,oro,dx,dy,art.width(),art.height(),snap,corner);
                else b.rotation=Gesture.rotation(oro,angle(tx,ty,frame(b))-angleAtPress,snap);
                dirty.run();info();invalidate();return true;
            case MotionEvent.ACTION_UP:
                if(mode==0)return false;if(!moved)performClick();release();return true;
            case MotionEvent.ACTION_CANCEL:release();return true;
            default:return mode!=0;
            }
        }
    }
}
