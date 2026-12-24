package com.toha.college;

import android.app.*;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.Editable;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.json.*;
import java.util.*;
import java.text.SimpleDateFormat;

/** Personal gradebook. No network, school accounts or implicit weighting. */
public final class Grades {
    private static final String KEY = "grades";
    private final MainActivity a;
    private LinearLayout list;
    private String filter = null;
    private Grades(MainActivity a) { this.a = a; }
    public static void render(MainActivity a, LinearLayout body) { new Grades(a).show(body); }

    private void show(LinearLayout body) {
        StudyUi.heading(a, body, "Успеваемость", "Личный журнал · от 1 до 5");
        body.addView(StudyUi.action(a, "+  Записать оценку", true, v -> editor(null)));
        Button forecast=StudyUi.action(a,"Калькулятор за семестр",false,v->calculator());
        LinearLayout.LayoutParams fcp=new LinearLayout.LayoutParams(-1,-2);fcp.topMargin=StudyUi.dp(a,8);
        body.addView(forecast,fcp);
        Button reports=StudyUi.action(a,"Ведомости · месяц и семестр",false,v->a.gradeReports());
        LinearLayout.LayoutParams rcp=new LinearLayout.LayoutParams(-1,-2);rcp.topMargin=StudyUi.dp(a,8);body.addView(reports,rcp);
        list = StudyUi.column(a);
        body.addView(list);
        redraw();
    }
    private void redraw() {
        list.removeAllViews();
        ArrayList<JSONObject> all = StudyUi.rows(a, KEY);
        LinkedHashMap<String,int[]> sums = new LinkedHashMap<>();
        int count=0,total=0;
        for (JSONObject j: all) {
            int g=j.optInt("grade");
            if(g<1 || g>5) continue;
            String subject=j.optString("subject").trim();
            int[] k=sums.get(subject);
            if(k==null) { k=new int[2]; sums.put(subject,k); }
            k[0]+=g; k[1]++; total+=g; count++;
        }
        if(ThemePrefs.motion(a))Ui.animateIn(list);
        if(filter!=null && !sums.containsKey(filter)) filter=null;
        if(sums.isEmpty()) {
            StudyUi.illustratedEmpty(a,list,"grades","Первая отметка","Добавь оценку по предмету. Здесь появятся средний балл и история.");
            return;
        }
        LinearLayout summary=StudyUi.card(a,list),top=StudyUi.row(a);
        summary.addView(top);LinearLayout figure=StudyUi.column(a);StudyUi.weight(top,figure);
        StudyUi.eyebrow(a,figure,"СРЕДНИЙ БАЛЛ");
        figure.addView(StudyUi.figure(a,avg(total,count),38,Ui.ACCENT));
        figure.addView(StudyUi.label(a,"Оценок: "+count+"   /   Предметов: "+sums.size(),14,Ui.MUTED,false));
        StudyUi.art(a,top,"grades",80,68);
        ArrayList<String> names=new ArrayList<>(sums.keySet());
        java.util.Collections.sort(names, java.text.Collator.getInstance(new Locale("ru")));
        StudyUi.section(a,list,"По предметам");
        LinearLayout groups=StudyUi.card(a,list);
        for(String name:names) {
            int[] x=sums.get(name);
            LinearLayout row=StudyUi.row(a);
            groups.addView(row);row.setMinimumHeight(StudyUi.dp(a,48));
            LinearLayout subjectText=StudyUi.column(a);StudyUi.weight(row,subjectText);subjectText.addView(StudyUi.label(a,name,16,Ui.INK,true));subjectText.addView(StudyUi.label(a,"Оценок: "+x[1],12,Ui.MUTED,false));
            row.addView(StudyUi.label(a,avg(x[0],x[1])+"  ›",18,Ui.ACCENT,true));
            Ui.act(row,Ui.SURFACE,9,false,v->subjectGoal(name,x[0],x[1]));row.setContentDescription(name+", "+avg(x[0],x[1])+". Сколько пятёрок до цели?");
            android.widget.ProgressBar bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
            bar.setMax(500); bar.setProgress(Math.round(x[0]*100f/x[1]));
            bar.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
            bar.setProgressBackgroundTintList(ColorStateList.valueOf(Ui.LINE));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,StudyUi.dp(a,6));
            lp.topMargin=StudyUi.dp(a,5); lp.bottomMargin=StudyUi.dp(a,9);
            groups.addView(bar,lp);
        }
        StudyUi.section(a,list,"История оценок");
        list.addView(StudyUi.action(a,filter==null?"Фильтр: все предметы ▾":"Фильтр: "+filter+" ▾",false,v->{
            ArrayList<String> opts=new ArrayList<>(); opts.add("Все предметы"); opts.addAll(names);
            new AlertDialog.Builder(a,StudyUi.dialogTheme()).setTitle("Предмет")
                .setItems(opts.toArray(new String[0]),(d,n)->{filter=n==0?null:names.get(n-1); redraw();}).show();
        }));
        java.util.Collections.sort(all,(l,r)->r.optString("date").compareTo(l.optString("date")));
        for(JSONObject j:all) {
            String subject=j.optString("subject");
            int grade=j.optInt("grade");
            if(grade<1||grade>5||(filter!=null&&!filter.equals(subject))) continue;
            LinearLayout c=StudyUi.card(a,list), row=StudyUi.row(a);
            c.addView(row);
            TextView mark=StudyUi.figure(a,""+grade,25,grade>=4?Ui.ACCENT:Ui.ALERT);
            mark.setGravity(Gravity.CENTER);
            mark.setBackground(StudyUi.bg(a,Ui.SURFACE2,12,Ui.LINE));
            row.addView(mark,new LinearLayout.LayoutParams(StudyUi.dp(a,46),StudyUi.dp(a,46)));
            LinearLayout copy=StudyUi.column(a);
            copy.setPadding(StudyUi.dp(a,12),0,0,0); StudyUi.weight(row,copy);
            copy.addView(StudyUi.label(a,subject,17,Ui.INK,true));
            copy.addView(StudyUi.label(a,StudyUi.displayDate(j.optString("date")),13,Ui.MUTED,false));
            if(!j.optString("note").isEmpty()) c.addView(StudyUi.label(a,j.optString("note"),15,Ui.INK,false));
            Ui.act(c,Ui.SURFACE,16,false,v->editor(j));
            c.setContentDescription(subject+", оценка "+grade+", "+StudyUi.displayDate(j.optString("date"))+". Изменить");
            c.setFocusable(true);
        }
    }
    /** Number of extra fives to reach an exact (not rounded) target mean. */
    static int fives(int sum,int count,int targetTenths){int missing=targetTenths*count-10*sum,step=50-targetTenths;if(missing<=0)return 0;if(step<=0)return -1;return (missing+step-1)/step;}
    private void subjectGoal(String subject,int sum,int count){
        LinearLayout form=StudyUi.form(a);StudyUi.eyebrow(a,form,"ЦЕЛЬ ПО ПРЕДМЕТУ");form.addView(StudyUi.figure(a,avg(sum,count),36,Ui.ACCENT));
        form.addView(StudyUi.label(a,"Средний балл сейчас · оценок: "+count,14,Ui.MUTED,false));Ui.gap(form,12);
        for(int t:new int[]{40,45}){int need=fives(sum,count,t);String target=t==40?"4,0":"4,5";TextView text=StudyUi.label(a,"Средний "+target+": "+(need==0?"уже достигнут":"пятёрок подряд — "+need),16,Ui.INK,true);form.addView(text);Ui.gap(form,5);}
        Ui.gap(form,4);form.addView(StudyUi.label(a,"Расчёт без округления: все оценки равновесны. Для другого сценария открой калькулятор.",13,Ui.MUTED,false));
        ScrollView scroll=new ScrollView(a);scroll.addView(form);new AlertDialog.Builder(a,StudyUi.dialogTheme()).setTitle(subject).setView(scroll).setPositiveButton("Калькулятор",(d,w)->{filter=subject;calculator();}).setNegativeButton("Закрыть",null).show();
    }
    private static String periodLabel(java.time.LocalDate[] limits) {
        if(limits==null)return "Все даты";
        DateTimeFormatter f=DateTimeFormatter.ofPattern("dd.MM.yyyy",Locale.ROOT);
        return f.format(limits[0])+" – "+f.format(limits[1]);
    }
    private void calculator() {
        LinearLayout form=StudyUi.form(a);
        form.addView(StudyUi.label(a,"Прикинь, какие оценки нужны до конца семестра. Журнал не изменится.",14,Ui.MUTED,false));
        ArrayList<JSONObject> source=StudyUi.rows(a,KEY);
        TreeSet<String> grouped=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for(JSONObject j:source){String n=j.optString("subject").trim();int g=j.optInt("grade");if(!n.isEmpty()&&g>=1&&g<=5)grouped.add(n);}
        ArrayList<String> names=new ArrayList<>();names.add("Ввести вручную");names.addAll(grouped);
        final int[] pick={names.size()>1?1:0};
        if(filter!=null)for(int j=1;j<names.size();j++)if(filter.equalsIgnoreCase(names.get(j))){pick[0]=j;break;}
        final int[] period={0};
        final LocalDate today=LocalDate.now();
        final LocalDate[][] ranges={SemesterCalc.range(today,false),SemesterCalc.range(today,true),null};
        final String[] periods={"Этот семестр: "+periodLabel(ranges[0]),"Прошлый: "+periodLabel(ranges[1]),"Все даты"};
        StudyUi.fieldTitle(a,form,"Источник оценок");
        Button subject=StudyUi.action(a,names.get(pick[0])+" ▾",false,null);
        form.addView(subject);
        Button dates=StudyUi.action(a,periodLabel(ranges[period[0]])+" ▾",false,null);form.addView(dates);
        EditText marks=StudyUi.field(a,form,"Оценки для расчёта","Например: 4 5 3 4","",15000,true);
        marks.setMinLines(1);marks.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        EditText remain=StudyUi.field(a,form,"Сколько оценок ещё получишь?","От 0 до 100","3",3,false);
        remain.setInputType(InputType.TYPE_CLASS_NUMBER);
        StudyUi.fieldTitle(a,form,"Какой итог хочешь получить?");
        LinearLayout choice=StudyUi.row(a);form.addView(choice);
        final int[] goal={4};Button[] goals=new Button[5];
        LinearLayout card=StudyUi.card(a,form);
        StudyUi.eyebrow(a,card,"ПРОГНОЗ");
        TextView result=StudyUi.label(a,"",20,Ui.ACCENT,true);
        card.addView(result);TextView detail=StudyUi.label(a,"",15,Ui.INK,false);card.addView(detail);
        result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        TextView policy=StudyUi.label(a,"Это прогноз, не официальная оценка. Все оценки равновесны. Округление до целой: от 0,5 вверх. Если у колледжа другие правила или даты семестра, результат может отличаться.",13,Ui.MUTED,false);
        policy.setPadding(0,StudyUi.dp(a,12),0,0);form.addView(policy);
        Runnable compute=()->{
            try {
                String r=remain.getText().toString().trim();
                if(!r.matches("[0-9]{1,3}")||Integer.parseInt(r)>100)throw new IllegalArgumentException("Укажи от 0 до 100 оставшихся оценок.");
                SemesterCalc.Result f=SemesterCalc.forecast(SemesterCalc.marks(marks.getText().toString()),Integer.parseInt(r),goal[0]);
                StringBuilder details=new StringBuilder();
                if(f.count>0)details.append("Сейчас: ").append(avg(f.total,f.count)).append(" · Оценок: ").append(f.count).append(".");
                else details.append("Пока без исходных оценок.");
                if(f.count+f.remain==0){result.setText("Нет данных для прогноза");details.append("\nДобавь хотя бы одну оценку или укажи, сколько ещё предстоит.");}
                else if(f.remain==0){result.setText("Итог по модели: "+f.lowMark);details.append(f.possible?"\nЦель достигнута.":"\nДо выбранной цели не хватает баллов.");}
                else if(!f.possible){result.setText("Цель пока недостижима");details.append("\nДаже если все оставшиеся оценки будут 5, итог по модели: ").append(f.highMark).append(".");}
                else {
                    int floor=f.requiredSum/f.remain, higher=f.requiredSum%f.remain;
                    result.setText(f.requiredSum==f.remain?"Цель уже обеспечена":"Цель достижима");
                    details.append("\nДля итога не ниже ").append(f.goal).append(" сумма следующих ").append(f.remain).append(" оценок нужна не меньше ").append(f.requiredSum).append(".");
                    if(f.requiredSum>f.remain){
                        details.append("\nОдин вариант: ");
                        if(higher==0)details.append(f.remain).append(" × ").append(floor);
                        else details.append(f.remain-higher).append(" × ").append(floor).append(" и ").append(higher).append(" × ").append(floor+1);
                        details.append(".");
                    }
                }
                if(f.remain>0)details.append("\nВозможный итог с учётом будущих оценок: ").append(f.lowMark==f.highMark?Integer.toString(f.lowMark):f.lowMark+"–"+f.highMark).append(".");
                detail.setText(details.toString());
            }catch(IllegalArgumentException ex){result.setText("Проверь ввод");detail.setText(ex.getMessage());}
        };
        for(int i=1;i<=5;i++){
            final int n=i;goals[i-1]=StudyUi.action(a,Integer.toString(i),goal[0]==i,v->{goal[0]=n;
                for(int k=1;k<=5;k++){StudyUi.buttonStyle(a,goals[k-1],k==n);goals[k-1].setSelected(k==n);}
                compute.run();});goals[i-1].setMinWidth(0);goals[i-1].setMinimumWidth(0);goals[i-1].setSelected(i==goal[0]);
            goals[i-1].setContentDescription("Целевая оценка "+i);StudyUi.weight(choice,goals[i-1]);
        }
        TextWatcher watcher=new TextWatcher(){public void beforeTextChanged(CharSequence s,int p,int c,int a){} public void onTextChanged(CharSequence s,int p,int b,int c){compute.run();} public void afterTextChanged(Editable e){}};
        marks.addTextChangedListener(watcher);remain.addTextChangedListener(watcher);
        Runnable load=()->{
            subject.setText(names.get(pick[0])+" ▾");dates.setText(periodLabel(ranges[period[0]])+" ▾");dates.setVisibility(pick[0]==0?View.GONE:View.VISIBLE);
            StringBuilder v=new StringBuilder();
            if(pick[0]>0)for(JSONObject j:source){
                int g=j.optInt("grade");
                if(g>=1&&g<=5&&names.get(pick[0]).equalsIgnoreCase(j.optString("subject").trim())&&SemesterCalc.within(j.optString("date"),ranges[period[0]])){
                    if(v.length()>0)v.append(" ");v.append(g);
                }
            }
            marks.setText(v.toString());compute.run();
        };
        subject.setOnClickListener(v->new AlertDialog.Builder(a,StudyUi.dialogTheme()).setTitle("Оценки из журнала").setItems(names.toArray(new String[0]),(d,n)->{pick[0]=n;load.run();}).show());
        dates.setOnClickListener(v->new AlertDialog.Builder(a,StudyUi.dialogTheme()).setTitle("Период журнала").setItems(periods,(d,n)->{period[0]=n;load.run();}).show());
        load.run();
        ScrollView scroll=new ScrollView(a);scroll.addView(form);
        AlertDialog dlg=new AlertDialog.Builder(a,StudyUi.dialogTheme()).setTitle("Калькулятор за семестр").setView(scroll).setPositiveButton("Готово",null).create();
        dlg.show();dlg.getButton(-1).setTextColor(Ui.ACCENT);
    }
    private static String avg(int sum,int count) {return String.format(new Locale("ru"),"%.2f",sum/(double)count);}
    private void editor(JSONObject old) {
        LinearLayout form=StudyUi.form(a);
        EditText subject=StudyUi.field(a,form,"Предмет","Например, математика",old==null?"":old.optString("subject"),80,false);
        StudyUi.fieldTitle(a,form,"Оценка");
        LinearLayout choice=StudyUi.row(a); form.addView(choice);
        final int[] selected={old==null?5:old.optInt("grade",5)};
        final Button[] marks=new Button[5];
        Runnable reflect=()->{for(int i=1;i<=5;i++) StudyUi.buttonStyle(a,marks[i-1],selected[0]==i);};
        for(int i=1;i<=5;i++) {
            final int n=i;
            marks[i-1]=StudyUi.action(a,""+i,false,v->{selected[0]=n;reflect.run();});
            marks[i-1].setMinWidth(0);marks[i-1].setMinimumWidth(0);
            marks[i-1].setContentDescription("Оценка "+i);
            StudyUi.weight(choice,marks[i-1]);
        }
        reflect.run();
        StudyUi.fieldTitle(a,form,"Дата");
        Calendar date=StudyUi.parseDate(old==null?"":old.optString("date"));
        Button pick=StudyUi.action(a,StudyUi.displayDate(StudyUi.iso(date)),false,null); form.addView(pick);
        pick.setOnClickListener(v->{DatePickerDialog d=new DatePickerDialog(a,StudyUi.dialogTheme(),(p,y,m,day)->{
            date.set(y,m,day);pick.setText(StudyUi.displayDate(StudyUi.iso(date)));
        },date.get(Calendar.YEAR),date.get(Calendar.MONTH),date.get(Calendar.DAY_OF_MONTH));d.show();});
        EditText note=StudyUi.field(a,form,"За что оценка","Например, контрольная",old==null?"":old.optString("note"),500,true);
        AlertDialog dlg=StudyUi.editor(a,old==null?"Новая оценка":"Изменить оценку",form,old!=null);
        dlg.getButton(-1).setOnClickListener(v->{
            String name=subject.getText().toString().trim();
            if(name.isEmpty()){subject.setError("Введи название предмета");subject.requestFocus();return;}
            try{
                JSONObject item=old==null?new JSONObject():new JSONObject(old.toString());
                item.put("id",old==null?UUID.randomUUID().toString():old.optString("id"));
                item.put("subject",name).put("grade",selected[0]).put("note",note.getText().toString().trim()).put("date",StudyUi.iso(date));
                StudyUi.put(a,KEY,item);dlg.dismiss();redraw();
            } catch(JSONException e){Toast.makeText(a,"Не удалось сохранить оценку",Toast.LENGTH_SHORT).show();}
        });
        if(old!=null)dlg.getButton(-3).setOnClickListener(v->StudyUi.confirmDelete(a,"Удалить эту оценку?",()->{
            StudyUi.remove(a,KEY,old.optString("id"));dlg.dismiss();redraw();
        }));
    }
}

final class StudyUi {
    static int dialogTheme(){return Color.luminance(Ui.BG)>.42f?AlertDialog.THEME_DEVICE_DEFAULT_LIGHT:AlertDialog.THEME_DEVICE_DEFAULT_DARK;}
    static TextView figure(Context c,String str,int sp,int color){TextView v=label(c,str,sp,color,true);v.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));v.setIncludeFontPadding(false);return v;}
    static void art(Context c,LinearLayout row,String kind,int width,int height){if(!ThemePrefs.pictures(c))return;CampusArt art=new CampusArt(c,kind,Ui.ACCENT,Ui.VIOLET);art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(art,new LinearLayout.LayoutParams(dp(c,width),dp(c,height)));}
    static void illustratedEmpty(Context c,LinearLayout l,String kind,String title,String desc){LinearLayout box=card(c,l),content=row(c);box.addView(content);LinearLayout copy=column(c);weight(content,copy);TextView h=label(c,title,22,Ui.INK,true);h.setPadding(0,dp(c,5),0,dp(c,3));copy.addView(h);copy.addView(label(c,desc,14,Ui.MUTED,false));art(c,content,kind,72,76);}
    static int dp(Context c,int v){return Math.round(c.getResources().getDisplayMetrics().density*v);}
    static GradientDrawable bg(Context c,int color,int r,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,r));if(stroke!=0)d.setStroke(dp(c,1),stroke);return d;
    }
    static LinearLayout column(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(1);return l;}
    static LinearLayout row(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    static void weight(LinearLayout parent,View child){parent.addView(child,new LinearLayout.LayoutParams(0,-2,1));}
    static TextView label(Context c,String str,int sp,int color,boolean bold){
        TextView t=new TextView(c);t.setText(str);t.setTextSize(sp);t.setTextColor(color);t.setTypeface(Typeface.create("sans-serif"+(bold?"-medium":""),Typeface.NORMAL));t.setIncludeFontPadding(true);return t;
    }
    static void eyebrow(Context c,LinearLayout l,String s){TextView t=label(c,s,11,Ui.MUTED,true);t.setLetterSpacing(.10f);l.addView(t);}
    static void heading(Context c,LinearLayout l,String s,String sub){
        TextView title=Ui.txt(c,s,29,Ui.INK,true);l.addView(title);
        TextView subtitle=label(c,sub,14,Ui.MUTED,false);subtitle.setPadding(0,0,0,dp(c,12));l.addView(subtitle);
    }
    static void section(Context c,LinearLayout l,String s){TextView t=label(c,s,20,Ui.INK,true);t.setPadding(0,dp(c,18),0,dp(c,4));l.addView(t);}
    static LinearLayout card(Context c,LinearLayout l){
        LinearLayout box=column(c);int p=dp(c,15),v=dp(c,ThemePrefs.compact(c)?10:16);box.setPadding(p,v,p,v);
        box.setBackground(bg(c,Ui.SURFACE,16,Ui.LINE));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(c,ThemePrefs.compact(c)?6:10);l.addView(box,lp);return box;
    }
    static void empty(Context c,LinearLayout l,String title,String desc){LinearLayout box=card(c,l);box.addView(label(c,title,17,Ui.INK,true));box.addView(label(c,desc,15,Ui.MUTED,false));}
    static void buttonStyle(Context c,Button b,boolean filled){
        b.setBackgroundTintList(null);b.setBackground(Ui.tap(c,filled?Ui.ACCENT:Ui.SURFACE2,12,filled));b.setTextColor(filled?Ui.DARK:Ui.INK);
        b.setTypeface(Typeface.create("sans-serif-medium",0));b.setAllCaps(false);b.setTextSize(15);b.setMinHeight(dp(c,48));b.setMinimumHeight(dp(c,48));b.setPadding(dp(c,8),dp(c,5),dp(c,8),dp(c,5));b.setStateListAnimator(null);
    }
    static Button action(Context c,String s,boolean filled,View.OnClickListener listener){
        Button b=new Button(c);b.setText(s);buttonStyle(c,b,filled);if(listener!=null)b.setOnClickListener(listener);return b;
    }
    static LinearLayout form(Context c){LinearLayout l=column(c);l.setBackgroundColor(Ui.BG);int h=dp(c,20);l.setPadding(h,dp(c,6),h,dp(c,6));l.setFocusableInTouchMode(true);return l;}
    static void fieldTitle(Context c,LinearLayout l,String s){TextView t=label(c,s,13,Ui.MUTED,true);t.setPadding(0,dp(c,11),0,dp(c,3));l.addView(t);}
    static EditText field(Context c,LinearLayout l,String title,String hint,String value,int max,boolean multi){
        fieldTitle(c,l,title);EditText e=new EditText(c);e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|(multi?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0));e.setSingleLine(!multi);
        if(multi){e.setMinLines(2);e.setMaxLines(5);e.setGravity(Gravity.TOP|Gravity.START);}
        e.setTextSize(16);e.setTextColor(Ui.INK);e.setHintTextColor(Ui.MUTED);e.setBackground(bg(c,Ui.SURFACE2,10,Ui.LINE));int p=dp(c,10);e.setPadding(p,p,p,p);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});e.setHint(hint);e.setText(value);e.setContentDescription(title);l.addView(e);return e;
    }
    static AlertDialog editor(Activity a,String title,LinearLayout content,boolean deleting){
        ScrollView s=new ScrollView(a);s.addView(content);AlertDialog.Builder builder=new AlertDialog.Builder(a,StudyUi.dialogTheme())
            .setTitle(title).setView(s).setPositiveButton("Сохранить",null).setNegativeButton("Отмена",null);
        if(deleting)builder.setNeutralButton("Удалить",null);
        AlertDialog d=builder.create();d.show();d.getButton(-1).setTextColor(Ui.ACCENT);d.getButton(-2).setTextColor(Ui.MUTED);if(deleting)d.getButton(-3).setTextColor(Ui.ALERT);return d;
    }
    static void confirmDelete(Activity a,String title,Runnable go){
        new AlertDialog.Builder(a,StudyUi.dialogTheme()).setTitle(title).setMessage("Это действие нельзя отменить.")
            .setPositiveButton("Удалить",(dialog,which)->go.run()).setNegativeButton("Оставить",null).show();
    }
    static ArrayList<JSONObject> rows(Context c,String key){ArrayList<JSONObject> l=new ArrayList<>();JSONArray ar=Store.items(c,key);for(int i=0;i<ar.length();i++){JSONObject j=ar.optJSONObject(i);if(j!=null)l.add(j);}return l;}
    static void put(Context c,String key,JSONObject j){
        JSONArray out=new JSONArray();out.put(j);String id=j.optString("id");
        for(JSONObject x:rows(c,key))if(!id.equals(x.optString("id")))out.put(x);Store.save(c,key,out);
    }
    static void remove(Context c,String key,String id){JSONArray out=new JSONArray();for(JSONObject x:rows(c,key))if(!id.equals(x.optString("id")))out.put(x);Store.save(c,key,out);}
    static Calendar parseDate(String iso){Calendar c=Calendar.getInstance();try{SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.US);f.setLenient(false);c.setTime(f.parse(iso));}catch(Exception ignored){}return c;}
    static String iso(Calendar c){return new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(c.getTime());}
    static String displayDate(String iso){if(iso==null||iso.length()!=10)return "Без даты";return new SimpleDateFormat("d MMMM yyyy",new Locale("ru")).format(parseDate(iso).getTime());}
    private StudyUi(){}
}
