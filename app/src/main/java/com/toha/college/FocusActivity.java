package com.toha.college;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static com.toha.college.Ui.*;

/** Foreground drawing only; the deadline, not a running service, is the timer. */
public final class FocusActivity extends JourneyPage {
    private static final int PERM=482;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private boolean visible=false;private int shownStatus=-1,logLimit=8;private boolean shownRest;
    private Ring ring;private TextView time;
    private final Runnable tick=new Runnable(){public void run(){
        if(!visible)return;long now=System.currentTimeMillis();FocusState.finishDue(FocusActivity.this,null,0,now);
        FocusState.S s=FocusState.get(FocusActivity.this);
        if(s.status!=shownStatus||s.pausePhase!=shownRest)draw();
        else updateClock(s,now);
        if(visible)timer.postDelayed(this,s.status==FocusState.RUNNING?Math.max(150,Math.min(1000,s.left(now)%1000+60)):1000);
    }};
    @Override public void onCreate(Bundle b){super.onCreate(b);if(b!=null)logLimit=Math.max(8,b.getInt("logLimit",8));init();draw();Ui.animateIn(body);}
    @Override protected void onResume(){super.onResume();visible=true;FocusState.finishDue(this,null,0,System.currentTimeMillis());FocusReceiver.sync(this);draw();timer.removeCallbacks(tick);timer.post(tick);}
    @Override protected void onPause(){visible=false;timer.removeCallbacks(tick);super.onPause();}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("logLimit",logLimit);}
    private void updateClock(FocusState.S s,long now){
        if(time==null||ring==null)return;long remaining=s.left(now);String t=FocusState.mmss(remaining);
        if(!t.contentEquals(time.getText()))time.setText(t);
        ring.setLevel(Math.min(1f,Math.max(0,1f-(float)remaining/s.duration())));
    }
    private void draw(){
        int keep=scroll.getScrollY();body.removeAllViews();FocusState.S s=FocusState.get(this);shownStatus=s.status;shownRest=s.pausePhase;
        heading("МОЯ УЧЁБА","Фокус","focus");text(body,"Одна задача на учебный отрезок. После него решаешь, когда начать перерыв.",14,MUTED,false);
        LinearLayout main=plate(body);
        LinearLayout phases=row(this);main.addView(phases);
        phaseButton(phases,"Учёба",!s.pausePhase,false,s);hgap(phases,7);phaseButton(phases,"Отдых",s.pausePhase,true,s);
        gap(main,8);
        FrameLayout dial=new FrameLayout(this);int px=dp(this,ThemePrefs.compact(this)?165:196);main.addView(dial,new LinearLayout.LayoutParams(-1,px));
        ring=new Ring(this);ring.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);dial.addView(ring,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout dialCenter=col(this);dialCenter.setGravity(Gravity.CENTER);dial.addView(dialCenter,new FrameLayout.LayoutParams(-1,-1));
        TextView tag=overline(this,s.status==FocusState.PAUSED?"НА ПАУЗЕ":s.pausePhase?"ОТДЫХ":"УЧЁБА",MUTED);
        dialCenter.addView(tag);gap(dialCenter,5);time=txt(this,"",getResources().getConfiguration().fontScale>1.3f?31:40,INK,true);
        time.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));time.setFontFeatureSettings("tnum");dialCenter.addView(time);updateClock(s,System.currentTimeMillis());
        gap(main,7);String sub=s.subject.trim();
        if(!sub.isEmpty()&&!s.pausePhase)text(main,sub,17,INK,true);
        if(!s.last.isEmpty())text(main,s.last,14,ACCENT,false);
        String action=s.status==FocusState.RUNNING?"Пауза":s.status==FocusState.PAUSED?"Продолжить":s.pausePhase?"Начать перерыв":"Начать учёбу";
        button(main,action,true,()->{long n=System.currentTimeMillis();if(FocusState.get(this).status==FocusState.RUNNING)FocusState.pause(this,n);else FocusState.start(this,n);draw();});
        if(s.status!=FocusState.IDLE)button(main,"Сбросить отрезок",false,()->new AlertDialog.Builder(this).setTitle("Сбросить таймер?")
            .setMessage(s.pausePhase?"Текущий перерыв начнётся заново по нажатию.":"Незаконченный учебный отрезок не попадёт в журнал.")
            .setNegativeButton("Оставить",null).setPositiveButton("Сбросить",(d,w)->{FocusState.reset(this);draw();}).show());
        if(s.status==FocusState.IDLE)button(main,"Настроить · "+s.work+" / "+s.rest+" мин",false,this::settings);
        else text(main,"Длительность и предмет можно изменить после завершения или сброса.",13,MUTED,false);
        boolean alerts=s.notify&&FocusReceiver.permitted(this);
        button(body,alerts?"Уведомление включено · выключить":"Уведомить об окончании",false,this::toggleAlerts);
        text(body,"Таймер идёт и с закрытым экраном. Android может доставить уведомление с задержкой.",13,MUTED,false);
        history();scroll.post(()->scroll.scrollTo(0,keep));
    }
    private void phaseButton(LinearLayout host,String label,boolean selected,boolean rest,FocusState.S s){
        TextView chip=txt(this,label,15,selected?DARK:INK,true);chip.setGravity(Gravity.CENTER);chip.setMinHeight(dp(this,44));pad(chip,9,7);
        act(chip,selected?ACCENT:SURFACE2,10,selected,v->{if(FocusState.get(this).status==FocusState.IDLE){FocusState.phase(this,rest);draw();}});
        chip.setSelected(selected);chip.setEnabled(s.status==FocusState.IDLE);if(!chip.isEnabled()&&!selected)chip.setAlpha(.55f);host.addView(chip,new LinearLayout.LayoutParams(0,-2,1));
    }
    private void settings(){
        FocusState.S s=FocusState.get(this);if(s.status!=FocusState.IDLE)return;
        LinearLayout f=col(this);pad(f,20,10);EditText topic=field(f,"Предмет или задача",s.subject,100,false);
        EditText work=field(f,"Учёба, минут (1–180)",""+s.work,3,false),rest=field(f,"Перерыв, минут (1–60)",""+s.rest,2,false);
        work.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);rest.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        ScrollView sc=new ScrollView(this);sc.addView(f);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Свой ритм").setView(sc).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();
        d.setOnShowListener(x->d.getButton(-1).setOnClickListener(v->{int a,b;try{a=Integer.parseInt(work.getText().toString());}catch(Exception e){a=0;}try{b=Integer.parseInt(rest.getText().toString());}catch(Exception e){b=0;}
            if(a<1||a>180){work.setError("От 1 до 180 минут");return;}if(b<1||b>60){rest.setError("От 1 до 60 минут");return;}
            FocusState.configure(this,a,b,topic.getText().toString());d.dismiss();draw();}));d.show();
    }
    private void toggleAlerts(){
        FocusReceiver.channel(this);FocusState.S s=FocusState.get(this);
        if(s.notify&&FocusReceiver.permitted(this)){FocusState.alerts(this,false);draw();return;}
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},PERM);return;
        }
        if(!FocusReceiver.permitted(this)){blocked();return;}FocusState.alerts(this,true);draw();
    }
    private void blocked(){new AlertDialog.Builder(this).setTitle("Уведомления выключены").setMessage("Таймер работает без них. Доставку сигнала можно разрешить в настройках Android.")
        .setNegativeButton("Без уведомлений",null).setPositiveButton("Настройки",(d,w)->{try{startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()));}catch(ActivityNotFoundException ignored){}}).show();}
    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] res){super.onRequestPermissionsResult(code,perms,res);
        if(code!=PERM)return;boolean ok=FocusReceiver.permitted(this);FocusState.alerts(this,ok);draw();if(!ok)blocked();}
    private void history(){
        JSONArray log=Store.items(this,FocusState.LOG);LocalDate today=LocalDate.now();int day=0,week=0,count=0;
        ArrayList<JSONObject> valid=new ArrayList<>();
        for(int i=log.length()-1;i>=0;i--){JSONObject j=log.optJSONObject(i);if(j==null)continue;try{LocalDate date=LocalDate.parse(j.getString("date"));int n=j.optInt("minutes",0);if(n<1||n>180)continue;
            valid.add(j);if(date.equals(today))day+=n;if(FocusState.withinWeek(date,today)){week+=n;count++;}}catch(Exception ignored){}}
        section("Практика");LinearLayout stats=plate(body);text(stats,day+" мин сегодня",23,INK,true);
        text(stats,"За 7 дней: "+week+" мин · отрезков: "+count,15,MUTED,false);
        section("Журнал");
        if(valid.isEmpty()){text(body,"Здесь появятся завершённые учебные отрезки. Перерывы и сброшенные таймеры не учитываются.",15,MUTED,false);return;}
        valid.sort((a,b)->b.optString("date").compareTo(a.optString("date")));
        for(int i=0;i<Math.min(logLimit,valid.size());i++){JSONObject j=valid.get(i);LinearLayout one=Ui.card(this,SURFACE);body.addView(one);
            text(one,j.optString("subject").isEmpty()?"Учебный отрезок":j.optString("subject"),17,INK,true);
            text(one,show(LocalDate.parse(j.optString("date")))+"  ·  "+j.optInt("minutes")+" мин",14,MUTED,false);gap(body,6);}
        if(logLimit<valid.size())button(body,"Показать ещё",false,()->{logLimit+=16;draw();});
    }
    final class Ring extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final RectF arc=new RectF();float value=-1;
        Ring(Context c){super(c);}void setLevel(float v){if(value!=v){value=v;invalidate();}}
        @Override public void onDraw(Canvas c){float width=Math.min(getWidth(),getHeight()),cx=getWidth()/2f,cy=getHeight()/2f;
            float radius=width*.46f;arc.set(cx-radius,cy-radius,cx+radius,cy+radius);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(dp(getContext(),5));paint.setColor(LINE);c.drawArc(arc,0,360,false,paint);
            paint.setColor(shownRest?VIOLET:ACCENT);c.drawArc(arc,-90,360*value,false,paint);
            double a=Math.toRadians(360*value-90);paint.setStyle(Paint.Style.FILL);c.drawCircle(cx+radius*(float)Math.cos(a),cy+radius*(float)Math.sin(a),dp(getContext(),4),paint);}
    }
}

/** Shared native chrome for focus sessions and the exam calendar. */
abstract class JourneyPage extends Activity{
    LinearLayout body;ScrollView scroll;
    void init(){
        Ui.load(this);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        LinearLayout shell=col(this);shell.setBackgroundColor(BG);shell.setFocusableInTouchMode(true);
        shell.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        setContentView(shell);LinearLayout nav=row(this);pad(nav,14,3);shell.addView(nav);
        TextView back=txt(this,"‹   Назад",15,ACCENT,true);back.setMinHeight(dp(this,48));back.setGravity(Gravity.CENTER);pad(back,9,3);act(back,BG,10,false,v->onBackPressed());nav.addView(back);hgap(nav,10);nav.addView(overline(this,"КОЛЛЕДЖ+  /  УЧЁБА",MUTED));
        scroll=new ScrollView(this);scroll.setFillViewport(true);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));body=col(this);pad(body,18,14);scroll.addView(body);shell.requestFocus();
    }
    void heading(String tag,String title,String kind){LinearLayout r=row(this);body.addView(r);LinearLayout words=col(this);r.addView(words,new LinearLayout.LayoutParams(0,-2,1));words.addView(overline(this,tag,ACCENT));gap(words,4);
        TextView t=txt(this,title,31,INK,true);if(Build.VERSION.SDK_INT>=28)t.setAccessibilityHeading(true);words.addView(t);
        if(ThemePrefs.pictures(this)&&getResources().getConfiguration().screenWidthDp>=330&&getResources().getConfiguration().fontScale<1.4f){hgap(r,8);CampusArt art=new CampusArt(this,kind,ACCENT,VIOLET);r.addView(art,new LinearLayout.LayoutParams(dp(this,68),dp(this,54)));}
        gap(body,9);}
    void section(String title){gap(body,13);TextView t=txt(this,title,22,INK,true);if(Build.VERSION.SDK_INT>=28)t.setAccessibilityHeading(true);body.addView(t);gap(body,7);}
    LinearLayout plate(LinearLayout p){gap(p,7);LinearLayout b=Ui.card(this,SURFACE);p.addView(b);return b;}
    TextView text(LinearLayout p,String value,int size,int color,boolean bold){TextView t=txt(this,value,size,color,bold);t.setLineSpacing(dp(this,1),1);p.addView(t);gap(p,5);return t;}
    TextView button(LinearLayout p,String title,boolean main,Runnable run){gap(p,6);TextView t=txt(this,title,15,main?DARK:INK,true);t.setMinHeight(dp(this,46));t.setGravity(Gravity.CENTER);pad(t,10,9);act(t,main?ACCENT:SURFACE2,13,main,v->run.run());p.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;}
    EditText field(LinearLayout p,String label,String initial,int max,boolean multi){text(p,label,14,MUTED,false);EditText e=new EditText(this);e.setSingleLine(!multi);
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|(multi?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0));e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});e.setTextColor(INK);e.setHintTextColor(MUTED);e.setTextSize(16);e.setBackground(bg(this,SURFACE2,11));pad(e,12,10);e.setText(initial);e.setGravity(Gravity.START|(multi?Gravity.TOP:Gravity.CENTER_VERTICAL));if(multi){e.setMinLines(2);e.setMaxLines(5);}p.addView(e);gap(p,9);return e;}
    String show(LocalDate d){return d.format(DateTimeFormatter.ofPattern("d MMMM yyyy",new Locale("ru")));}
    void message(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
}
