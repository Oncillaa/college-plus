package com.toha.college;

import android.app.*;
import android.content.*;
import android.text.*;
import android.view.Gravity;
import android.widget.*;
import org.json.*;
import java.util.*;

/** Private study notes with live full-text search, optional user-initiated sharing. */
public final class Notes {
    private static final String KEY="notes";
    private final MainActivity a;
    private LinearLayout list;
    private EditText search;
    private Notes(MainActivity activity) {a=activity;}
    public static void render(MainActivity a, LinearLayout body) {new Notes(a).show(body);}
    private static final String[] SORT={"Сначала новые","Сначала старые","По названию"};
    private static final java.util.regex.Pattern TAG=java.util.regex.Pattern.compile("(?:^|\\s)(#[\\p{L}\\p{N}_-]{1,48})");
    private int sort(){return Math.max(0,Math.min(2,a.getSharedPreferences("college.notes.view",0).getInt("sort",0)));}
    static void create(MainActivity a){new Notes(a).editor(null);}
    static void open(MainActivity a,String id){if(id!=null)for(JSONObject j:StudyUi.rows(a,KEY))if(id.equals(j.optString("id"))){new Notes(a).view(j);return;}Toast.makeText(a,"Конспект не найден",Toast.LENGTH_SHORT).show();}
    private void finishChange(boolean clear){if(list==null||search==null){a.refresh();return;}if(clear&&search.length()>0)search.setText("");else redraw();}
    static String normalized(String text){return text.toLowerCase(new Locale("ru")).replace('ё','е').trim();}
    static int compare(JSONObject l,JSONObject r,int order,java.text.Collator collator){
        boolean lp=l.optBoolean("pinned"),rp=r.optBoolean("pinned");if(lp!=rp)return lp?-1:1;
        if(order==2){int c=collator.compare(l.optString("title"),r.optString("title"));if(c!=0)return c;}
        int c=l.optString("date").compareTo(r.optString("date"));return order==1?c:-c;
    }
    private void show(LinearLayout body) {
        StudyUi.heading(a,body,"Конспекты","Записи с пар, формулы и планы");
        LinearLayout tools=StudyUi.row(a);body.addView(tools);
        StudyUi.weight(tools,StudyUi.action(a,"+  Написать",true,v->editor(null)));
        Ui.hgap(tools,8);
        StudyUi.weight(tools,StudyUi.action(a,"Со снимка",false,v->a.scan()));
        search=StudyUi.field(a,body,"Поиск в конспектах","Название, фраза или #тег","",150,false);
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        list=StudyUi.column(a);body.addView(list);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){redraw();}
            public void afterTextChanged(Editable e){}
        });
        redraw();
    }
    private void redraw() {
        list.removeAllViews();
        String query=normalized(search.getText().toString());String[] tokens=query.isEmpty()?new String[0]:query.split("\\s+");
        ArrayList<JSONObject> all=StudyUi.rows(a,KEY);
        int sort=sort();java.text.Collator collator=java.text.Collator.getInstance(new Locale("ru"));Collections.sort(all,(l,r)->compare(l,r,sort,collator));
        ArrayList<JSONObject> filtered=new ArrayList<>();
        for(JSONObject j:all) {
            String hay=query.isEmpty()?"":normalized(j.optString("title")+" "+j.optString("text"));
            boolean ok=true;
            if(!query.isEmpty())for(String term:tokens)if(!hay.contains(term)){ok=false;break;}
            if(ok)filtered.add(j);
        }
        if(all.isEmpty()) {
            StudyUi.illustratedEmpty(a,list,"book","Чистый лист","Начни с мысли с последней пары. Добавь #тег, чтобы быстро вернуться к теме.");return;
        }
        LinearLayout bar=StudyUi.row(a);Ui.gap(list,6);list.addView(bar);
        StudyUi.weight(bar,StudyUi.label(a,query.isEmpty()?"Записей: "+filtered.size():"Найдено: "+filtered.size(),14,Ui.MUTED,true));
        TextView sortButton=StudyUi.label(a,SORT[sort]+"  ▾",13,Ui.ACCENT,true);sortButton.setMinHeight(StudyUi.dp(a,48));sortButton.setGravity(Gravity.CENTER);Ui.pad(sortButton,7,2);bar.addView(sortButton);
        Ui.act(sortButton,Ui.BG,10,false,v->new AlertDialog.Builder(a,StudyUi.dialogTheme()).setTitle("Порядок записей").setSingleChoiceItems(SORT,sort,(dlg,i)->{a.getSharedPreferences("college.notes.view",0).edit().putInt("sort",i).apply();dlg.dismiss();redraw();}).setNegativeButton("Назад",null).show());
        if(query.isEmpty()){LinkedHashMap<String,String> tags=new LinkedHashMap<>();
            for(JSONObject j:filtered){String q=j.optString("text"),src=j.optString("title")+" "+q.substring(0,Math.min(1800,q.length()));java.util.regex.Matcher m=TAG.matcher(src);while(m.find()&&tags.size()<5){String t=m.group(1);tags.put(normalized(t),t);}if(tags.size()>=5)break;}
            if(!tags.isEmpty()){HorizontalScrollView strip=new HorizontalScrollView(a);strip.setHorizontalScrollBarEnabled(false);LinearLayout pills=StudyUi.row(a);strip.addView(pills);list.addView(strip);
                for(String t:tags.values()){TextView chip=StudyUi.label(a,t,13,Ui.ACCENT,true);chip.setGravity(Gravity.CENTER);chip.setMinHeight(StudyUi.dp(a,42));Ui.pad(chip,9,3);pills.addView(chip);Ui.hgap(pills,5);Ui.act(chip,Ui.SURFACE2,10,false,v->{search.setText(t);search.setSelection(search.length());});}}
        }
        if(filtered.isEmpty()) {
            StudyUi.empty(a,list,"Ничего не нашлось","Попробуй другое слово или очисти поиск.");
            list.addView(StudyUi.action(a,"Очистить поиск",false,v->search.setText("")));return;
        }
        boolean wasPinned=false,first=true;
        for(JSONObject j:filtered) {
            boolean pinned=j.optBoolean("pinned");if((first&&pinned)||(!first&&pinned!=wasPinned))StudyUi.section(a,list,pinned?"Закреплённые":"Остальные записи");first=false;wasPinned=pinned;
            LinearLayout c=StudyUi.card(a,list);
            LinearLayout row=StudyUi.row(a);c.addView(row);
            LinearLayout stamp=StudyUi.column(a);stamp.setGravity(Gravity.CENTER);
            stamp.setBackground(StudyUi.bg(a,Ui.SURFACE2,10,0));
            String date=j.optString("date");Calendar parsed=StudyUi.parseDate(date);
            String day=date.length()!=10?"·":Integer.toString(parsed.get(Calendar.DAY_OF_MONTH));
            String month=date.length()!=10?"":new java.text.SimpleDateFormat("MMM",new Locale("ru")).format(parsed.getTime()).replace(".","").toUpperCase(new Locale("ru"));
            stamp.addView(StudyUi.figure(a,day,21,Ui.ACCENT));stamp.addView(StudyUi.label(a,month,10,Ui.MUTED,true));
            row.addView(stamp,new LinearLayout.LayoutParams(StudyUi.dp(a,47),StudyUi.dp(a,55)));
            LinearLayout copy=StudyUi.column(a);copy.setPadding(StudyUi.dp(a,12),0,0,0);StudyUi.weight(row,copy);
            TextView title=StudyUi.label(a,j.optString("title"),18,Ui.INK,true);
            title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);copy.addView(title);
            if(!j.optString("text").isEmpty()){
                TextView preview=StudyUi.label(a,j.optString("text"),14,Ui.MUTED,false);
                preview.setMaxLines(ThemePrefs.compact(a)?1:2);preview.setEllipsize(TextUtils.TruncateAt.END);copy.addView(preview);
            }
            c.setContentDescription((pinned?"Закреплён. ":"")+"Открыть конспект: "+j.optString("title"));
            Ui.act(c,Ui.SURFACE,16,false,v->view(j));
        }
    }
    private void pin(JSONObject j){for(JSONObject fresh:StudyUi.rows(a,KEY))if(j.optString("id").equals(fresh.optString("id"))){try{boolean next=!fresh.optBoolean("pinned");fresh.put("pinned",next);StudyUi.put(a,KEY,fresh);finishChange(false);Toast.makeText(a,next?"Конспект закреплён":"Конспект откреплён",Toast.LENGTH_SHORT).show();}catch(JSONException e){Toast.makeText(a,"Не удалось изменить запись",Toast.LENGTH_SHORT).show();}return;}}
    private void view(JSONObject j){
        LinearLayout form=StudyUi.form(a);
        StudyUi.eyebrow(a,form,StudyUi.displayDate(j.optString("date")).toUpperCase(new Locale("ru")));
        TextView t=StudyUi.label(a,j.optString("text").isEmpty()?"Без текста":j.optString("text"),17,Ui.INK,false);
        t.setTextIsSelectable(true);t.setPadding(0,StudyUi.dp(a,10),0,0); form.addView(t);
        Ui.gap(form,10);Button pin=StudyUi.action(a,j.optBoolean("pinned")?"Открепить конспект":"Закрепить наверху",false,null);form.addView(pin);
        ScrollView scroll=new ScrollView(a);scroll.addView(form);
        AlertDialog dlg=new AlertDialog.Builder(a,StudyUi.dialogTheme()).setTitle(j.optString("title")).setView(scroll)
          .setPositiveButton("Изменить",(d,w)->editor(j)).setNegativeButton("Закрыть",null)
          .setNeutralButton("Поделиться",(d,w)->{
              Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain");
              send.putExtra(Intent.EXTRA_SUBJECT,j.optString("title"));
              send.putExtra(Intent.EXTRA_TEXT,j.optString("title")+(j.optString("text").isEmpty()?"":"\n\n"+j.optString("text")));
              try{a.startActivity(Intent.createChooser(send,"Поделиться конспектом"));}catch(ActivityNotFoundException e){Toast.makeText(a,"Нет приложения для отправки",Toast.LENGTH_SHORT).show();}
          }).show();
        dlg.getButton(-1).setTextColor(Ui.ACCENT);pin.setOnClickListener(v->{dlg.dismiss();pin(j);});
    }
    private void editor(JSONObject old){
        LinearLayout form=StudyUi.form(a);
        EditText title=StudyUi.field(a,form,"Название","Например, первая лекция по физике",old==null?"":old.optString("title"),120,false);
        EditText note=StudyUi.field(a,form,"Текст","Основные мысли, формулы, вопросы…",old==null?"":old.optString("text"),50000,true);
        note.setMinLines(5);note.setMaxLines(10);CheckBox pinned=new CheckBox(a);pinned.setText("Закрепить наверху");pinned.setTextColor(Ui.INK);pinned.setChecked(old!=null&&old.optBoolean("pinned"));pinned.setMinHeight(StudyUi.dp(a,48));form.addView(pinned);
        AlertDialog dlg=StudyUi.editor(a,old==null?"Новый конспект":"Изменить конспект",form,old!=null);
        dlg.getButton(-1).setOnClickListener(v->{
            String name=title.getText().toString().trim();
            if(name.isEmpty()){title.setError("Нужно название конспекта");title.requestFocus();return;}
            try{
                JSONObject item=old==null?new JSONObject():new JSONObject(old.toString());
                item.put("id",old==null?UUID.randomUUID().toString():old.optString("id"));
                item.put("title",name).put("text",note.getText().toString().trim()).put("date",StudyUi.iso(Calendar.getInstance()));
                if(pinned.isChecked()||item.has("pinned"))item.put("pinned",pinned.isChecked());StudyUi.put(a,KEY,item);dlg.dismiss();finishChange(true);
            }catch(JSONException e){Toast.makeText(a,"Не удалось сохранить конспект",Toast.LENGTH_SHORT).show();}
        });
        if(old!=null)dlg.getButton(-3).setOnClickListener(v->StudyUi.confirmDelete(a,"Удалить этот конспект?",()->{
            StudyUi.remove(a,KEY,old.optString("id"));dlg.dismiss();finishChange(false);
        }));
    }
}
