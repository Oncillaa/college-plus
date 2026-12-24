package com.toha.college;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.*;
import java.lang.ref.WeakReference;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static com.toha.college.Ui.*;

/** A separate archive for the owner's monthly statements. Source sheets are never persisted here. */
public final class GradeReportsActivity extends Activity {
    private static final int ARCHIVE=0,DETAIL=1,EDIT=2,SOURCE=3, PICK=705;
    private static final int MAX_ROWS=GradeReports.MAX_ROWS, MAX_RAW=200000;
    private static final Locale RU=new Locale("ru","RU");
    private static final String[] MARKS={"Выбрать","1","2","3","4","5","зачёт","незачёт"};
    private static final DateTimeFormatter MONTH=DateTimeFormatter.ofPattern("LLLL yyyy",RU);
    private static final class State {
        int page=ARCHIVE,scroll=0; String id="",raw="",status="",student=""; boolean dirty=false,named=false,groupPaste=false;
        GradeReports.Report draft; Job job;
    }
    // Raw imports use RAM only, including across orientation changes. Never put them into a Bundle.
    private static final class Job {
        volatile boolean cancelled,done; volatile Thread worker; boolean named; String result="",error="";
        volatile WeakReference<GradeReportsActivity> owner=new WeakReference<>(null);
        void run(Context app,Uri uri,String student){
            worker=new Thread(()->{
                try {String s=named?GradeReportImport.readForStudent(app,uri,student):GradeReportImport.read(app,uri);if(s==null||s.trim().isEmpty())throw new IllegalArgumentException("Не найден читаемый текст.");
                    if(s.length()>MAX_RAW)throw new IllegalArgumentException("Слишком много текста. Выбери только свою часть.");
                    if(!cancelled)result=s;
                }catch(Exception e){String msg=e.getMessage();if(!cancelled)error=msg==null||msg.trim().isEmpty()?"Не удалось прочитать файл.":msg;}
                done=true;
                new Handler(Looper.getMainLooper()).post(()->{GradeReportsActivity a=owner.get();if(a!=null&&!cancelled&&!a.isDestroyed())a.finishImport(this);});
            },"college-personal-report");worker.start();
        }
    }
    private State s; private LinearLayout shell,body; private ScrollView scroll;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);Ui.load(this);GradeReports.seedIfAbsent(this);
        Object retained=getLastNonConfigurationInstance();
        if(retained instanceof State)s=(State)retained;else{s=new State();if(b!=null&&!b.getString("report","").isEmpty()){s.id=b.getString("report");s.page=DETAIL;}}
        Window w=getWindow();w.setStatusBarColor(android.graphics.Color.TRANSPARENT);w.setNavigationBarColor(BG);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        shell=col(this);shell.setBackgroundColor(BG);
        shell.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        setContentView(shell);draw();if(s.job!=null){s.job.owner=new WeakReference<>(this);if(s.job.done)finishImport(s.job);}
    }
    @Override public Object onRetainNonConfigurationInstance(){if(scroll!=null)s.scroll=scroll.getScrollY();return s;}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);if(!s.id.isEmpty())b.putString("report",s.id);}
    @Override protected void onDestroy(){if(!isChangingConfigurations()&&s!=null){cancelImport();s.raw="";s.draft=null;}super.onDestroy();}
    private void cancelImport(){if(s.job!=null){s.job.cancelled=true;if(s.job.worker!=null)s.job.worker.interrupt();s.job.owner.clear();s.job.result="";s.job=null;}}
    private void go(int page){s.scroll=0;s.page=page;draw();}
    @Override public void onBackPressed(){
        if(s.page==SOURCE){if(s.job!=null||!s.raw.isEmpty())confirm("Закрыть черновик текста?","Вставленный или распознанный текст не сохранится.","Закрыть",()->{cancelImport();s.raw="";s.status="";go(EDIT);});else go(EDIT);return;}
        if(s.page==EDIT){if(s.dirty)confirm("Выйти без сохранения?","Изменения в этой ведомости не попадут в архив.","Выйти",()->discard());else discard();return;}
        if(s.page==DETAIL){s.id="";go(ARCHIVE);return;}super.onBackPressed();
    }
    private void discard(){s.draft=null;s.dirty=false;s.raw="";s.status="";go(s.id.isEmpty()?ARCHIVE:DETAIL);}
    private void confirm(String title,String message,String action,Runnable run){new AlertDialog.Builder(this,StudyUi.dialogTheme()).setTitle(title).setMessage(message).setNegativeButton("Отмена",null).setPositiveButton(action,(d,w)->run.run()).show();}
    private void notice(String t){Toast.makeText(this,t,Toast.LENGTH_LONG).show();}
    private static String monthLabel(String iso){try{String t=MONTH.format(YearMonth.parse(iso));return t.substring(0,1).toUpperCase(RU)+t.substring(1);}catch(Exception e){return iso;}}
    private static String subjectKey(String sub){return sub.trim().toLowerCase(RU).replace('ё','е').replaceAll("\\s+"," ");}
    private static int mark(String grade){try{return Integer.parseInt(grade);}catch(Exception ignored){return 0;}}
    private static boolean semester(GradeReports.Report r){return "semester".equals(r.kind);}
    private static String kindLabel(GradeReports.Report r){return semester(r)?"Итог за семестр":"За месяц";}
    private static GradeReports.Report previous(List<GradeReports.Report> all,GradeReports.Report current){GradeReports.Report prev=null;for(GradeReports.Report r:all)if(!r.id.equals(current.id)&&semester(r)==semester(current)&&r.month.compareTo(current.month)<0&&(prev==null||prev.month.compareTo(r.month)<0))prev=r;return prev;}
    private static GradeReports.Report copy(GradeReports.Report r){GradeReports.Report d=new GradeReports.Report();d.id=r.id;d.kind=r.kind;d.month=r.month;d.title=r.title;for(GradeReports.Row row:r.rows)d.rows.add(new GradeReports.Row(row.subject,row.grade));return d;}
    private void text(LinearLayout p,String val,int size,int color,boolean bold){TextView t=txt(this,val,size,color,bold);t.setLineSpacing(dp(this,2),1);p.addView(t);}
    private void kicker(LinearLayout p,String v){p.addView(overline(this,v,MUTED));gap(p,7);}
    private TextView button(String val,boolean fill,Runnable cb){
        TextView t=txt(this,val,15,fill?DARK:INK,true);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(this,48));pad(t,10,7);
        act(t,fill?ACCENT:SURFACE2,13,fill,v->cb.run());return t;
    }
    private void full(LinearLayout p,String name,boolean fill,Runnable cb){p.addView(button(name,fill,cb),new LinearLayout.LayoutParams(-1,-2));}
    private void pair(LinearLayout p,String a,Runnable ra,String b,Runnable rb){LinearLayout r=row(this);p.addView(r);r.addView(button(a,false,ra),new LinearLayout.LayoutParams(0,-2,1));hgap(r,7);r.addView(button(b,false,rb),new LinearLayout.LayoutParams(0,-2,1));}
    private LinearLayout plate(){gap(body,8);LinearLayout p=card(this,SURFACE);body.addView(p);return p;}
    private void heading(String a,String b){kicker(body,a);text(body,b,30,INK,true);gap(body,15);}
    private void draw(){
        if(s.page==SOURCE)getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        shell.removeAllViews();LinearLayout bar=row(this);pad(bar,16,6);shell.addView(bar);
        bar.addView(button("‹   Назад",false,this::onBackPressed));hgap(bar,12);bar.addView(overline(this,"КОЛЛЕДЖ+  /  ЖУРНАЛ",MUTED));
        scroll=new ScrollView(this);scroll.setFillViewport(true);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body=col(this);body.setFocusableInTouchMode(true);body.setSaveFromParentEnabled(false);pad(body,18,18);scroll.addView(body);
        if(s.page==DETAIL){GradeReports.Report r=GradeReports.get(this,s.id);if(r==null){s.page=ARCHIVE;s.id="";archive();}else detail(r);}
        else if(s.page==EDIT&&s.draft!=null)edit();else if(s.page==SOURCE&&s.draft!=null)source();else {s.page=ARCHIVE;archive();}
        gap(body,20);Ui.animateIn(body);int y=s.scroll;if(y>0)scroll.post(()->scroll.scrollTo(0,y));
    }
    private void archive(){
        heading("МОЯ УЧЁБА  /  АРХИВ","Ведомости");text(body,"Два среза: за месяц и за семестр. Они не смешиваются с оценками за отдельные работы.",15,MUTED,false);gap(body,12);
        full(body,"+   Новая ведомость",true,()->{s.id="";s.draft=new GradeReports.Report();s.draft.month=YearMonth.now().toString();s.draft.title="";s.dirty=false;go(EDIT);});
        ArrayList<GradeReports.Report> all=GradeReports.list(this);Collections.sort(all,(a,b)->b.month.compareTo(a.month));
        if(all.isEmpty()){StudyUi.illustratedEmpty(this,body,"grades","Первый месяц","Добавь свои отметки вручную или перенеси их из файла ведомости.");return;}
        String year="";for(GradeReports.Report r:all){
            String yy=r.month.length()>=4?r.month.substring(0,4):"";if(!yy.equals(year)){gap(body,18);kicker(body,yy);year=yy;}
            LinearLayout p=plate(),line=row(this);p.addView(line);LinearLayout copy=col(this);StudyUi.weight(line,copy);
            kicker(copy,kindLabel(r).toUpperCase(RU));text(copy,monthLabel(r.month),20,INK,true);if(!r.title.isEmpty()){gap(copy,4);text(copy,r.title,14,MUTED,false);}
            text(line,GradeReports.average(r),24,ACCENT,true);gap(p,7);text(p,"Предметов: "+r.rows.size()+"   ·   средний по числовым оценкам",12,MUTED,false);
            act(p,SURFACE,16,false,v->{s.id=r.id;go(DETAIL);});p.setContentDescription(kindLabel(r)+", "+monthLabel(r.month)+", "+r.title+". Открыть ведомость");
        }
    }
    private void detail(GradeReports.Report report){
        heading(kindLabel(report).toUpperCase(RU)+"  /  "+report.rows.size()+" ПРЕДМ.",monthLabel(report.month));
        if(!report.title.isEmpty()){text(body,report.title,19,INK,true);gap(body,8);}
        LinearLayout p=plate(),line=row(this);p.addView(line);LinearLayout stats=col(this);StudyUi.weight(line,stats);
        kicker(stats,"СРЕДНИЙ БАЛЛ");text(stats,GradeReports.average(report),36,ACCENT,true);StudyUi.art(this,line,"grades",84,60);
        gap(p,8);text(p,"Только числовые оценки. Зачёты в средний балл не входят.",13,MUTED,false);
        ArrayList<GradeReports.Report> history=GradeReports.list(this);GradeReports.Report prev=previous(history,report);
        showChartLink(report,history);
        HashMap<String,String> before=new HashMap<>();if(prev!=null)for(GradeReports.Row r:prev.rows)before.put(subjectKey(r.subject),r.grade);
        gap(body,16);text(body,"По предметам",21,INK,true);gap(body,5);
        text(body,prev==null?(semester(report)?"Пока нет более раннего итога за семестр.":"Пока нет более ранней ведомости за месяц."):"Сравнение: "+kindLabel(prev)+" · "+monthLabel(prev.month),14,MUTED,false);
        for(GradeReports.Row r:report.rows){
            LinearLayout block=plate(),rr=row(this);block.addView(rr);LinearLayout left=col(this);StudyUi.weight(rr,left);text(left,r.subject,17,INK,true);
            String old=before.get(subjectKey(r.subject));if(prev!=null){
                int delta=mark(r.grade)-mark(old);String trend=old==null?"Не было в предыдущей":r.grade.equals(old)?"Без изменений":mark(r.grade)>0&&mark(old)>0?(delta>0?"+":"")+delta+"  ·  было "+old:"Было: "+old;
                gap(left,3);text(left,trend,13,old==null||r.grade.equals(old)?MUTED:ACCENT,false);
            }
            hgap(rr,6);TextView value=txt(this,r.grade,18,ACCENT,true);value.setGravity(Gravity.CENTER);value.setBackground(bg(this,SURFACE2,9));pad(value,10,7);rr.addView(value);
        }
        gap(body,12);full(body,"Изменить ведомость",false,()->{s.draft=copy(report);s.dirty=false;go(EDIT);});
        gap(body,7);full(body,"Удалить ведомость",false,()->confirm("Удалить ведомость?","Из архива исчезнет «"+kindLabel(report)+" · "+monthLabel(report.month)+"»"+". Текущие оценки не изменятся.","Удалить",()->{GradeReports.remove(this,report.id);s.id="";go(ARCHIVE);}));
    }
    private static double numericMean(GradeReports.Report r){int n=0,sum=0;for(GradeReports.Row x:r.rows){int m=mark(x.grade);if(m>=1&&m<=5){n++;sum+=m;}}return n==0?Double.NaN:(double)sum/n;}
    /** Order only same-kind snapshots; opening an old month must not include later results. */
    static ArrayList<GradeReports.Report> chartSeries(GradeReports.Report current,List<GradeReports.Report> all){
        ArrayList<GradeReports.Report> series=new ArrayList<>();for(GradeReports.Report r:all)if(semester(r)==semester(current)&&r.month.compareTo(current.month)<=0&&!Double.isNaN(numericMean(r)))series.add(r);
        Collections.sort(series,(a,b)->a.month.compareTo(b.month));while(series.size()>8)series.remove(0);return series;
    }
    private void showChartLink(GradeReports.Report current,List<GradeReports.Report> all){
        if(Double.isNaN(numericMean(current)))return;ArrayList<GradeReports.Report> series=chartSeries(current,all);
        gap(body,7);full(body,series.size()>1?"Динамика среднего балла  ›":"Распределение оценок  ›",false,()->{
            LinearLayout panel=StudyUi.form(this);StudyUi.eyebrow(this,panel,kindLabel(current).toUpperCase(RU));gap(panel,8);String description;
            if(series.size()>1){double[] values=new double[series.size()];String[] labels=new String[series.size()];StringBuilder details=new StringBuilder();for(int i=0;i<series.size();i++){GradeReports.Report v=series.get(i);values[i]=numericMean(v);labels[i]=v.month.substring(5)+"/"+v.month.substring(2,4);if(i>0)details.append(" · ");details.append(labels[i]).append(": ").append(GradeReports.average(v));}
                description=details.toString();TrendPlot chart=new TrendPlot(this,values,labels,false);chart.setContentDescription("Средние баллы: "+description);panel.addView(chart,new LinearLayout.LayoutParams(-1,dp(this,164)));gap(panel,7);text(panel,description,13,MUTED,false);
            }else{double[] counts=new double[5];String[] names={"1","2","3","4","5"};for(GradeReports.Row r:current.rows){int m=mark(r.grade);if(m>=1&&m<=5)counts[m-1]++;}StringBuilder desc=new StringBuilder();for(int i=0;i<5;i++){if(i>0)desc.append(" · ");desc.append(names[i]).append(": ").append((int)counts[i]);}
                TrendPlot chart=new TrendPlot(this,counts,names,true);chart.setContentDescription("Количество по каждой оценке: "+desc);panel.addView(chart,new LinearLayout.LayoutParams(-1,dp(this,164)));gap(panel,7);text(panel,"По горизонтали оценки, над столбцами число предметов. Динамика появится после следующей ведомости этого типа.",13,MUTED,false);}
            ScrollView scroll=new ScrollView(this);scroll.addView(panel);new AlertDialog.Builder(this,StudyUi.dialogTheme()).setTitle(series.size()>1?"Динамика среднего балла":"Распределение за период").setView(scroll).setPositiveButton("Закрыть",null).show();
        });
    }
    static final class TrendPlot extends View{
        final double[] values;final String[] names;final boolean bars;final android.graphics.Paint ink=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        TrendPlot(Context c,double[] values,String[] names,boolean bars){super(c);this.values=values;this.names=names;this.bars=bars;ink.setStrokeCap(android.graphics.Paint.Cap.ROUND);setBackground(Ui.bg(c,SURFACE,12));}
        @Override public void onDraw(android.graphics.Canvas c){super.onDraw(c);Context ctx=getContext();int w=getWidth(),h=getHeight();float l=dp(ctx,25),r=w-dp(ctx,20),t=dp(ctx,18),b=h-dp(ctx,26);
            double max=5,min=1;if(bars){max=1;min=0;for(double v:values)max=Math.max(max,v);}ink.setTextSize(dp(ctx,11));ink.setTextAlign(android.graphics.Paint.Align.CENTER);
            for(int i=0;i<3;i++){float y=t+(b-t)*i/2;ink.setColor(LINE);ink.setStrokeWidth(dp(ctx,1));c.drawLine(l,y,r,y,ink);if(!bars){ink.setColor(MUTED);c.drawText(""+(5-i*2),dp(ctx,10),y+dp(ctx,3),ink);}}
            float prevX=0,prevY=0;double den=Math.max(1,max-min);for(int i=0;i<values.length;i++){float x=bars?(float)(l+(i+.5)*(r-l)/values.length):l+i*(r-l)/Math.max(1,values.length-1);float y=(float)(b-(values[i]-min)/den*(b-t));
                if(bars){float half=Math.min(dp(ctx,15),(r-l)/values.length*.31f);ink.setColor(i>=3?ACCENT:VIOLET);if(values[i]>0)c.drawRoundRect(x-half,y,x+half,b,dp(ctx,3),dp(ctx,3),ink);ink.setColor(INK);c.drawText(""+(int)values[i],x,y-dp(ctx,3),ink);}
                else{ink.setColor(ACCENT);ink.setStrokeWidth(dp(ctx,2));if(i>0)c.drawLine(prevX,prevY,x,y,ink);c.drawCircle(x,y,dp(ctx,3),ink);prevX=x;prevY=y;}
                if(bars||i==0||i==values.length-1){ink.setColor(MUTED);c.drawText(names[i],x,b+dp(ctx,15),ink);}
            }
        }
    }
    private interface Change { void text(String t); }
    private EditText field(LinearLayout parent,String name,String value,String hint,int max,boolean multi,Change change){
        if(!name.isEmpty()){text(parent,name,13,MUTED,true);gap(parent,4);}
        EditText e=new EditText(this);e.setInputType(InputType.TYPE_CLASS_TEXT|(multi?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0)|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setSingleLine(!multi);e.setSaveEnabled(false);e.setTextSize(16);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setHint(hint);
        e.setBackground(bg(this,SURFACE2,9));pad(e,11,9);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});e.setText(value);
        if(multi){e.setMinLines(5);e.setMaxLines(15);e.setGravity(Gravity.TOP|Gravity.START);}
        if(!name.isEmpty())e.setContentDescription(name);else e.setContentDescription(hint);
        e.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence t,int a,int c,int f){}public void onTextChanged(CharSequence t,int a,int b,int c){change.text(t.toString());}public void afterTextChanged(Editable d){}});
        parent.addView(e);return e;
    }
    private void edited(){s.dirty=true;}
    private void rerender(){s.scroll=scroll.getScrollY();draw();}
    private void edit(){
        final GradeReports.Report d=s.draft;
        heading("ЛИЧНАЯ ВЕДОМОСТЬ  /  ЧЕРНОВИК",s.id.isEmpty()?"Новая ведомость":"Правка ведомости");
        text(body,"Период",13,MUTED,true);gap(body,4);
        LinearLayout types=row(this);body.addView(types);
        TextView m=button("За месяц",!semester(d),()->{if(semester(d)){d.kind="month";edited();rerender();}}),
           sem=button("За семестр",semester(d),()->{if(!semester(d)){d.kind="semester";edited();rerender();}});
        m.setSelected(!semester(d));sem.setSelected(semester(d));StudyUi.weight(types,m);hgap(types,6);StudyUi.weight(types,sem);gap(body,10);
        field(body,semester(d)?"Месяц окончания семестра":"Месяц",""+d.month,"ГГГГ-ММ",7,false,v->{d.month=v;edited();});gap(body,10);
        field(body,"Название · необязательно",d.title,"Например, первая аттестация",GradeReports.MAX_TITLE,false,v->{d.title=v;edited();});
        gap(body,16);text(body,"Перенести свои оценки",20,INK,true);gap(body,5);
        text(body,"Можно открыть файл, вставить текст или взять список предметов без оценок.",14,MUTED,false);gap(body,8);
        pair(body,"Из файла",()->askSource(true),"Вставить текст",()->askSource(false));gap(body,6);full(body,"Шаблон предметов",false,this::template);
        gap(body,16);text(body,"Проверка строк  ·  "+d.rows.size(),21,INK,true);
        if(d.rows.isEmpty()){gap(body,7);text(body,"Пока нет строк. Добавь предмет и выбери свою итоговую оценку.",14,MUTED,false);}
        for(int i=0;i<d.rows.size();i++){final int ix=i;GradeReports.Row item=d.rows.get(i);LinearLayout p=plate();kicker(p,String.format(RU,"ПРЕДМЕТ  /  %02d",i+1));
            field(p,"",item.subject,"Название предмета",GradeReports.MAX_SUBJECT,false,v->{item.subject=v;edited();});gap(p,5);LinearLayout r=row(this);p.addView(r);
            TextView select=button(item.grade.isEmpty()?"Выбрать оценку":item.grade,false,()->{
                String[] arr=Arrays.copyOfRange(MARKS,1,MARKS.length);
                new AlertDialog.Builder(this,StudyUi.dialogTheme()).setTitle("Оценка по предмету").setItems(arr,(dialog,w)->{item.grade=arr[w];edited();rerender();}).show();});
            select.setContentDescription("Выбрать оценку: "+item.subject+", "+item.grade);StudyUi.weight(r,select);hgap(r,8);r.addView(button("Убрать",false,()->{d.rows.remove(ix);edited();rerender();}));
        }
        gap(body,9);full(body,"+   Добавить предмет",false,()->{if(d.rows.size()>=MAX_ROWS){notice("Не более "+MAX_ROWS+" предметов");return;}d.rows.add(new GradeReports.Row("",""));edited();rerender();});
        gap(body,17);text(body,"Сохранится только список ниже названия месяца: предмет и твоя оценка. Исходный файл в архив не попадёт.",13,MUTED,false);
        gap(body,8);full(body,"Проверить и сохранить",true,this::save);
    }
    private void template(){
        ArrayList<GradeReports.Report> all=GradeReports.list(this);GradeReports.Report prev=previous(all,s.draft);
        ArrayList<String> items=new ArrayList<>();String what;
        if(prev!=null){for(GradeReports.Row r:prev.rows)items.add(r.subject);what="Предметы за "+monthLabel(prev.month);}
        else {Collections.addAll(items,"Математика","Русский язык","Информатика","Физика","История");what="Базовый список предметов";}
        boolean[] checked=new boolean[items.size()];Arrays.fill(checked,true);
        new AlertDialog.Builder(this,StudyUi.dialogTheme()).setTitle(what).setMultiChoiceItems(items.toArray(new String[0]),checked,(d,n,on)->checked[n]=on).setNegativeButton("Назад",null)
           .setPositiveButton("Добавить без оценок",(dlg,w)->{HashSet<String> seen=new HashSet<>();for(GradeReports.Row r:s.draft.rows)seen.add(subjectKey(r.subject));
               int n=0;for(int i=0;i<items.size()&&s.draft.rows.size()<MAX_ROWS;i++)if(checked[i]&&seen.add(subjectKey(items.get(i)))){s.draft.rows.add(new GradeReports.Row(items.get(i),""));n++;}
               if(n>0){edited();rerender();}else notice("Новых предметов нет.");}).show();
    }
    private void askSource(boolean file){
        LinearLayout panel=StudyUi.form(this);
        text(panel,"Для общей таблицы укажи фамилию и имя точно как в списке. В предпросмотр попадут только оценки из однозначно найденной строки.",15,INK,false);gap(panel,8);
        EditText name=field(panel,"Фамилия и имя",s.student,"Например, Пример Студент",100,false,v->s.student=v);
        gap(panel,10);text(panel,"Если остались только твои предметы и оценки, выбери «Личный фрагмент».",13,MUTED,false);
        ScrollView viewport=new ScrollView(this);viewport.addView(panel);
        AlertDialog dlg=new AlertDialog.Builder(this,StudyUi.dialogTheme()).setTitle(file?"Как выглядит файл?":"Что вставляешь?").setView(viewport)
            .setPositiveButton("Найти по имени",null).setNeutralButton("Личный фрагмент",(di,w)->chooseSource(false,file)).setNegativeButton("Назад",null).create();dlg.show();
        dlg.getButton(-1).setOnClickListener(v->{String val=name.getText().toString().trim();if(val.split("\\s+").length<2){name.setError("Нужны фамилия и имя");return;}s.student=val;dlg.dismiss();chooseSource(true,file);});
    }
    private void chooseSource(boolean byName,boolean file){s.named=byName;s.groupPaste=byName&&!file;s.raw="";s.status="";go(SOURCE);if(file)pick();}
    private void pick(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","application/pdf","text/plain","text/csv","text/tab-separated-values","application/csv","application/vnd.ms-excel","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet","application/octet-stream"});
        try{startActivityForResult(i,PICK);}catch(RuntimeException e){notice("Не удалось открыть список файлов. Вставь текст вручную.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(request!=PICK||s.page!=SOURCE||s.draft==null||result!=RESULT_OK||data==null||data.getData()==null)return;
        cancelImport();s.job=new Job();s.job.named=s.named;s.job.owner=new WeakReference<>(this);s.status="";s.raw="";draw();s.job.run(getApplicationContext(),data.getData(),s.student);
    }
    private void finishImport(Job job){
        if(s.job!=job||s.page!=SOURCE||!job.done)return;s.job=null;
        if(!job.error.isEmpty()){s.status="Не удалось перенести текст. "+job.error;s.raw="";}else{s.raw=job.result;s.status=job.named?"Подобрана строка по имени «"+s.student+"». Проверь каждую оценку по оригиналу.":"Текст личного фрагмента извлечён. Проверь распознавание и убери лишние строки.";}
        job.result="";job.owner.clear();draw();
    }
    private void source(){
        heading("ИМПОРТ  /  1 ИЗ 2","Своя часть ведомости");
        text(body,s.groupPaste?"Вставь таблицу с заголовками, как при копировании из Excel. Найду только строку «"+s.student+"». Исходная таблица не сохранится.":s.named?"Сверь найденную строку со своим экземпляром ведомости. Ничего ещё не сохранено.":"Оставь только свои предметы и оценки. Удали ФИО и чужие колонки. Ничего ещё не сохранено.",16,INK,false);gap(body,8);
        if(s.job!=null){LinearLayout p=plate();ProgressBar spin=new ProgressBar(this);p.addView(spin,new LinearLayout.LayoutParams(dp(this,34),dp(this,34)));gap(p,5);text(p,"Читаем файл на устройстве…",16,MUTED,false);gap(body,8);full(body,"Отменить чтение",false,()->{cancelImport();s.status="Чтение отменено.";draw();});return;}
        if(s.groupPaste){
            LinearLayout p=plate();text(p,"Из Excel или таблицы",18,INK,true);gap(p,5);
            text(p,"Скопируй область с номерами, ФИО и названиями предметов. Прочитаю буфер только по нажатию. Чужие строки не покажу и не сохраню.",14,MUTED,false);
            gap(body,9);full(body,"Вставить и найти свою строку",true,()->{
                try{
                    android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                    android.content.ClipData clip=clipboard==null?null:clipboard.getPrimaryClip();
                    CharSequence input=clip==null||clip.getItemCount()!=1?null:clip.getItemAt(0).getText();
                    if(input==null||input.length()>240000){notice("Скопируй текст одной таблицы с названиями столбцов.");return;}
                    String safe=GradeReportParser.selectStudentRow(input.toString(),s.student);
                    if(safe==null||safe.isEmpty()){notice("Совпадение не найдено или неоднозначно. Проверь заголовки и написание имени; либо введи свои оценки вручную.");return;}
                    s.raw=safe;s.groupPaste=false;s.status="Найдена строка «"+s.student+"». Здесь только твои предметы и оценки.";draw();
                }catch(RuntimeException problem){notice("Буфер обмена недоступен. Можно открыть файл или ввести свои оценки вручную.");}
            });gap(body,6);full(body,"Ввести свои оценки вручную",false,()->go(EDIT));return;
        }
        if(!s.status.isEmpty()){text(body,s.status,14,ACCENT,true);gap(body,7);}
        text(body,"Строка для разбора: предмет, затем оценка. Например: «Физика; 4». Для общей таблицы оставь у каждого предмета только одну оценку.",14,MUTED,false);gap(body,8);
        EditText entry=field(body,"Текст до разбора",s.raw,"Математика; 5\nИстория; зачёт",MAX_RAW,true,v->s.raw=v);entry.setMinLines(7);
        gap(body,8);full(body,"Разобрать мои строки",true,()->{
            ArrayList<GradeReports.Row> parsed;try{parsed=GradeReportParser.parse(s.raw);}catch(RuntimeException e){notice("Не удалось разобрать строки. Попробуй формат «предмет; оценка».");return;}
            if(parsed==null||parsed.isEmpty()){notice("Нет однозначных строк. Укажи предмет и одну оценку в каждой строке или введи вручную.");return;}
            HashMap<String,GradeReports.Row> existing=new HashMap<>();
            for(GradeReports.Row r:s.draft.rows)existing.put(subjectKey(r.subject),r);
            int added=0,changed=0,same=0;for(GradeReports.Row r:parsed){
                GradeReports.Row old=existing.get(subjectKey(r.subject));if(old==null)added++;else if(old.grade.equals(r.grade))same++;else changed++;
            }
            if(added+s.draft.rows.size()>MAX_ROWS){notice("Максимум "+MAX_ROWS+" предметов в ведомости.");return;}
            confirm("Перенести в черновик?","Новых предметов: "+added+". Оценок изменится: "+changed+". Совпали: "+same+".\n\nУ совпавших предметов останется одна оценка. Отсутствующие в импорте предметы останутся как есть. Архив пока не изменится.","Перенести",()->{
                for(GradeReports.Row r:parsed){GradeReports.Row old=existing.get(subjectKey(r.subject));if(old!=null)old.grade=r.grade;else s.draft.rows.add(new GradeReports.Row(r.subject,r.grade));}
                s.raw="";s.status="";edited();go(EDIT);notice("Проверь предметы и оценки перед сохранением.");
            });
        });gap(body,7);full(body,"Ввести вручную",false,()->{if(s.raw.isEmpty())go(EDIT);else confirm("Закрыть текст?","После перехода текст будет очищен.","Перейти",()->{s.raw="";s.status="";go(EDIT);});});
        gap(body,8);text(body,"Поддерживаются фото, PDF, XLSX, CSV и TXT. Файл не копируется в архив.",13,MUTED,false);
    }
    private void save(){
        GradeReports.Report d=s.draft;d.month=d.month.trim();d.title=d.title.replace('\u00a0',' ').replace('\u202f',' ').trim().replaceAll(" {2,}"," ");
        if(!GradeReports.validMonth(d.month)){notice("Укажи месяц в формате ГГГГ-ММ, например 2026-12.");return;}
        for(GradeReports.Report r:GradeReports.list(this))if(!r.id.equals(d.id)&&semester(r)==semester(d)&&r.month.equals(d.month)){
            notice("«"+kindLabel(d)+" · "+monthLabel(d.month)+"» уже есть. Измени месяц или открой существующую ведомость в архиве.");return;
        }
        if(d.rows.isEmpty()){notice("Добавь хотя бы один предмет.");return;}
        HashSet<String> subjects=new HashSet<>();for(int i=0;i<d.rows.size();i++){
            GradeReports.Row r=d.rows.get(i);String x=r.subject.trim(),g=GradeReports.normalizeGrade(r.grade);
            if(x.isEmpty()||x.length()>GradeReports.MAX_SUBJECT||g.isEmpty()){notice("Строка "+(i+1)+": проверь предмет и оценку.");return;}
            if(!subjects.add(subjectKey(x))){notice("Повтор предмета в строке "+(i+1)+": "+x+". Оставь одну итоговую оценку.");return;}
            r.subject=x;r.grade=g;
        }
        confirm("Сохранить свои оценки?",kindLabel(d)+": "+monthLabel(d.month)+"\nПредметов: "+d.rows.size()+"\n\nПроверь, что в списке только твои итоговые оценки. Обычный журнал не изменится.","Сохранить",()->{
            try{GradeReports.save(this,d);GradeReports.Report check=GradeReports.get(this,d.id);if(check==null||!check.month.equals(d.month)||!check.title.equals(d.title)||check.rows.size()!=d.rows.size()){notice("Не удалось сохранить ведомость. Черновик оставлен.");return;}}
            catch(RuntimeException e){notice("Не удалось сохранить ведомость. Проверь строки.");return;}
            s.id=d.id;s.draft=null;s.dirty=false;s.raw="";s.status="";go(DETAIL);
        });
    }
}
