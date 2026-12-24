package com.toha.college;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;

/**
 * An editable draft of a home-screen widget. Each load/clone creates fresh blocks.
 * A saved design can feed several independent launcher instances via stable IDs.
 */
public final class WidgetDesign {
    private static final String STORE_KEY="widget_designs", PREF="college.widget.bindings.v1";
    public static final int MAX_BLOCKS=6, MAX_FREEFORM_BLOCKS=12;
    private static final String[] KNOWN={"text","date","next","today","timer","tasks","grades","note","progress","exam","focus"};
    public static final String[] TYPES=KNOWN.clone();
    private static final String[] LABELS={"Свой текст","Дата","Следующая пара","Расписание","Таймер пары","Задания","Средний балл","Конспект","Прогресс дня","Ближайший экзамен","Фокус сегодня"};
    private static final String[] NAMES={"С чистого листа","Расписание","Минимум","Дневник","До экзамена","Тихий таймер","Лента дня","Итоги учёбы"};
    private static final String[] DESCS={"Свободное место для твоей идеи","Дата и ближайшие пары","Только следующая пара",
        "Задания, оценки и ход дня","Экзамен, дела и время подготовки","Таймер пары без лишнего",
        "Расписание и завершённые пары","Оценки, конспект и практика"};
    static String templateDescription(int index){return index>=0&&index<DESCS.length?DESCS[index]:"";}

    public static final class Block {
        public String type,text;
        public boolean wide;
        /** Position/size in thousandths of the canvas; the array order is also the stacking order. */
        public int x=0,y=0,w=1000,h=180,font=16,color=0,bg=0,opacity=100,align=0,rotation=0;
        public boolean bold=false,showLabel=true;
        public Block(String type,String text,boolean wide){this.type=type;this.text=text;this.wide=wide;}
    }
    public String id,name;
    public int theme;
    public boolean freeform=false;
    public int canvasW=360,canvasH=220,background=0,backgroundAlpha=100,corner=18;
    public ArrayList<Block> blocks;

    public WidgetDesign(){
        id=UUID.randomUUID().toString();name="Мой виджет";theme=-1;blocks=new ArrayList<>();
    }
    private static int typeIndex(String t){
        for(int i=0;i<KNOWN.length;i++)if(KNOWN[i].equals(t))return i;
        return -1;
    }
    public static String label(String type){int i=typeIndex(type);return i<0?"Блок":LABELS[i];}
    public static String[] templateNames(){return NAMES.clone();}
    public static WidgetDesign defaultDesign(){return template(1);}
    public static WidgetDesign template(int index){
        WidgetDesign d=new WidgetDesign();
        if(index<0||index>=NAMES.length)index=0;
        d.name=index==0?"Мой виджет":NAMES[index];
        switch(index){
            case 1:
                d.blocks.add(new Block("date","",true));d.blocks.add(new Block("next","",true));
                d.blocks.add(new Block("today","",true));break;
            case 2:
                d.blocks.add(new Block("next","",true));break;
            case 3:
                d.blocks.add(new Block("date","",true));d.blocks.add(new Block("tasks","",false));
                d.blocks.add(new Block("grades","",false));d.blocks.add(new Block("progress","",true));break;
            case 4:d.blocks.add(new Block("exam","",true));d.blocks.add(new Block("tasks","",false));d.blocks.add(new Block("focus","",false));break;
            case 5:d.blocks.add(new Block("timer","",true));break;
            case 6:d.blocks.add(new Block("date","",true));d.blocks.add(new Block("next","",true));d.blocks.add(new Block("progress","",true));break;
            case 7:d.blocks.add(new Block("grades","",true));d.blocks.add(new Block("note","",false));d.blocks.add(new Block("focus","",false));break;
        }
        return d;
    }
    /** Authored free compositions for the gallery. Old grid presets and saved layouts never migrate implicitly. */
    static WidgetDesign templateForMode(int index,boolean free){
        WidgetDesign d=template(index);if(!free)return d;enableFreeform(d);d.corner=19;
        if(index==4||index==7){
            d.canvasW=360;d.canvasH=218;
            place(d,0,55,64,890,380,25,true,true);
            place(d,1,55,526,435,390,16,false,true);
            place(d,2,525,526,420,390,18,false,true);
        }else if(index==5){
            d.canvasW=350;d.canvasH=148;place(d,0,65,112,870,780,35,true,true);d.blocks.get(0).align=1;
        }else if(index==6){
            d.canvasW=360;d.canvasH=220;place(d,0,55,58,890,145,15,false,false);
            place(d,1,55,273,890,360,25,true,true);place(d,2,55,708,890,225,17,false,true);
        }
        normalize(d);return d;
    }
    private static void place(WidgetDesign d,int i,int x,int y,int w,int h,int f,boolean bold,boolean label){
        Block b=d.blocks.get(i);b.x=x;b.y=y;b.w=w;b.h=h;b.font=f;b.bold=bold;b.showLabel=label;
    }
    private static boolean validId(String id){
        if(id==null||id.isEmpty()||id.length()>64)return false;
        for(int i=0;i<id.length();i++){
            char ch=id.charAt(i);
            if(!(ch>='a'&&ch<='z'||ch>='A'&&ch<='Z'||ch>='0'&&ch<='9'||ch=='-'||ch=='_'||ch=='.'))return false;
        }
        return true;
    }
    private static int theme(int n){return n>=0&&n<=3?n:-1;}
    /** Clip by code point, preserving emoji pairs and line breaks in authored text. */
    private static String clean(String s,int limit,boolean multiline){
        if(s==null)return "";
        StringBuilder out=new StringBuilder();int count=0;
        for(int i=0;i<s.length()&&count<limit;){
            int cp=s.codePointAt(i);i+=Character.charCount(cp);
            if(cp=='\r'){
                if(i<s.length()&&s.charAt(i)=='\n')i++;
                cp='\n';
            }
            if(cp=='\t'||cp=='\n'&&!multiline)cp=' ';
            if((cp!='\n'&&Character.isISOControl(cp))||(cp>=0xd800&&cp<=0xdfff)
                    ||(cp>=0x202a&&cp<=0x202e)||(cp>=0x2066&&cp<=0x2069))continue;
            out.appendCodePoint(cp);count++;
        }
        return out.toString().trim();
    }
    private static String title(String s){String n=clean(s,48,false);return n.isEmpty()?"Мой виджет":n;}
    private static int clamp(int n,int min,int max){return Math.max(min,Math.min(max,n));}
    private static int capacity(WidgetDesign d){return d.freeform?MAX_FREEFORM_BLOCKS:MAX_BLOCKS;}
    private static void normalizeBlock(Block b){
        b.text=clean(b.text,240,true);
        b.w=clamp(b.w,1,1000);b.h=clamp(b.h,1,1000);
        b.x=clamp(b.x,0,1000-b.w);b.y=clamp(b.y,0,1000-b.h);
        b.font=clamp(b.font,8,48);b.opacity=clamp(b.opacity,0,100);
        b.align=clamp(b.align,0,2);b.rotation=clamp(b.rotation,-180,180);
    }
    /** In-place so a drag gesture does not lose its reference to the selected block. No grid snap. */
    public static void normalize(WidgetDesign d){
        if(d==null)return;
        if(!validId(d.id))d.id=UUID.randomUUID().toString();
        d.name=title(d.name);d.theme=theme(d.theme);d.canvasW=clamp(d.canvasW,120,600);d.canvasH=clamp(d.canvasH,120,600);
        d.backgroundAlpha=clamp(d.backgroundAlpha,0,100);d.corner=clamp(d.corner,0,40);
        if(d.blocks==null){d.blocks=new ArrayList<>();return;}
        int n=0,max=capacity(d);
        for(int i=0;i<d.blocks.size()&&n<max;i++){
            Block b=d.blocks.get(i);if(b==null||typeIndex(b.type)<0)continue;
            normalizeBlock(b);d.blocks.set(n++,b);
        }
        if(n<d.blocks.size())d.blocks.subList(n,d.blocks.size()).clear();
    }
    public static Block copyBlock(Block b){
        if(b==null||typeIndex(b.type)<0)return null;
        Block k=new Block(b.type,b.text,b.wide);
        k.x=b.x;k.y=b.y;k.w=b.w;k.h=b.h;k.font=b.font;k.color=b.color;k.bg=b.bg;k.opacity=b.opacity;
        k.align=b.align;k.rotation=b.rotation;k.bold=b.bold;k.showLabel=b.showLabel;
        normalizeBlock(k);return k;
    }
    public static WidgetDesign copy(WidgetDesign src){
        WidgetDesign d=new WidgetDesign();
        if(src==null)return d;
        d.id=src.id;d.name=src.name;d.theme=src.theme;d.freeform=src.freeform;
        d.canvasW=src.canvasW;d.canvasH=src.canvasH;d.background=src.background;d.backgroundAlpha=src.backgroundAlpha;d.corner=src.corner;
        if(src.blocks!=null)for(Block b:src.blocks){
            Block k=copyBlock(b);if(k!=null)d.blocks.add(k);
            if(d.blocks.size()>=capacity(d))break;
        }
        normalize(d);return d;
    }
    /** Migrate a draft only on explicit request. Already-free designs keep exact coordinates. */
    public static void enableFreeform(WidgetDesign d){
        if(d==null)return;
        normalize(d);if(d.freeform)return;
        d.freeform=true;
        int n=d.blocks.size();if(n==0)return;
        int rows=0;
        for(int i=0;i<n;i++,rows++)if(!d.blocks.get(i).wide&&i+1<n&&!d.blocks.get(i+1).wide)i++;
        final int left=34,top=38,gapX=20,gapY=20,fullW=1000-2*left,halfW=(fullW-gapX)/2;
        int rowH=Math.min(315,(1000-2*top-(rows-1)*gapY)/rows);
        for(int i=0,row=0;i<n;i++,row++){
            Block first=d.blocks.get(i);first.x=left;first.y=top+row*(rowH+gapY);first.w=first.wide?fullW:halfW;first.h=rowH;
            if(!first.wide&&i+1<n&&!d.blocks.get(i+1).wide){
                Block second=d.blocks.get(++i);second.x=left+halfW+gapX;second.y=first.y;second.w=halfW;second.h=rowH;
            }
        }
    }
    private static String string(JSONObject o,String key){Object val=o.opt(key);return val instanceof String?(String)val:"";}
    private static boolean integer(JSONObject o,String key,int min,int max){
        Object t=o.opt(key);if(!(t instanceof Number))return false;
        double n=((Number)t).doubleValue();return n>=min&&n<=max&&n==Math.rint(n);
    }
    private static int num(JSONObject o,String key,int fallback){
        if(!integer(o,key,Integer.MIN_VALUE,Integer.MAX_VALUE))return fallback;
        return ((Number)o.opt(key)).intValue();
    }
    private static boolean bool(JSONObject o,String key,boolean fallback){Object b=o.opt(key);return b instanceof Boolean?(Boolean)b:fallback;}
    /** Strict backup boundary: accept the complete 1.5 or complete canvas schema, never an ambiguous mix. */
    public static boolean validJson(JSONObject o){
        if(o==null||!validId(string(o,"id")))return false;
        String nm=string(o,"name");if(nm.isEmpty()||nm.length()>96||!nm.equals(title(nm))||!integer(o,"theme",-1,3))return false;
        boolean extended=o.has("freeform");
        if(o.length()!=(extended?10:4))return false;
        if(extended&&(!(o.opt("freeform") instanceof Boolean)||!integer(o,"canvasW",120,600)||!integer(o,"canvasH",120,600)
                ||!integer(o,"background",Integer.MIN_VALUE,Integer.MAX_VALUE)||!integer(o,"backgroundAlpha",0,100)||!integer(o,"corner",0,40)))return false;
        JSONArray a=o.optJSONArray("blocks");if(a==null||a.length()>(extended&&bool(o,"freeform",false)?MAX_FREEFORM_BLOCKS:MAX_BLOCKS))return false;
        for(int i=0;i<a.length();i++){
            JSONObject row=a.optJSONObject(i);
            if(row==null||row.length()!=(extended?15:3)||typeIndex(string(row,"type"))<0||!(row.opt("wide") instanceof Boolean)
                    ||!(row.opt("text") instanceof String))return false;
            String text=string(row,"text");if(text.length()>480||!text.equals(clean(text,240,true)))return false;
            if(!extended)continue;
            if(!integer(row,"w",1,1000)||!integer(row,"h",1,1000)
                    ||!integer(row,"x",0,1000-num(row,"w",1000))||!integer(row,"y",0,1000-num(row,"h",1000))
                    ||!integer(row,"font",8,48)||!integer(row,"color",Integer.MIN_VALUE,Integer.MAX_VALUE)
                    ||!integer(row,"bg",Integer.MIN_VALUE,Integer.MAX_VALUE)||!integer(row,"opacity",0,100)
                    ||!integer(row,"align",0,2)||!integer(row,"rotation",-180,180)
                    ||!(row.opt("bold") instanceof Boolean)||!(row.opt("showLabel") instanceof Boolean))return false;
        }
        return true;
    }
    static WidgetDesign decode(JSONObject o){
        if(o==null)return null;
        String id=string(o,"id");if(!validId(id))return null;
        WidgetDesign d=new WidgetDesign();d.id=id;d.name=string(o,"name");d.theme=num(o,"theme",-1);
        d.freeform=bool(o,"freeform",false);
        d.canvasW=num(o,"canvasW",d.canvasW);d.canvasH=num(o,"canvasH",d.canvasH);d.background=num(o,"background",0);
        d.backgroundAlpha=num(o,"backgroundAlpha",100);d.corner=num(o,"corner",18);
        JSONArray blocks=o.optJSONArray("blocks");
        if(blocks!=null)for(int i=0;i<blocks.length()&&d.blocks.size()<capacity(d);i++){
            JSONObject row=blocks.optJSONObject(i);if(row==null)continue;
            String type=string(row,"type");if(typeIndex(type)<0)continue;
            Block b=new Block(type,string(row,"text"),bool(row,"wide",true));
            b.x=num(row,"x",b.x);b.y=num(row,"y",b.y);b.w=num(row,"w",b.w);b.h=num(row,"h",b.h);
            b.font=num(row,"font",b.font);b.color=num(row,"color",b.color);b.bg=num(row,"bg",b.bg);b.opacity=num(row,"opacity",b.opacity);
            b.align=num(row,"align",b.align);b.rotation=num(row,"rotation",b.rotation);b.bold=bool(row,"bold",false);b.showLabel=bool(row,"showLabel",true);
            d.blocks.add(b);
        }
        normalize(d);return d;
    }
    static JSONObject encode(WidgetDesign draft)throws JSONException{
        WidgetDesign d=copy(draft);JSONArray blocks=new JSONArray();
        for(Block b:d.blocks)blocks.put(new JSONObject().put("type",b.type).put("text",b.text).put("wide",b.wide)
                .put("x",b.x).put("y",b.y).put("w",b.w).put("h",b.h)
                .put("font",b.font).put("color",b.color).put("bg",b.bg).put("opacity",b.opacity)
                .put("align",b.align).put("rotation",b.rotation).put("bold",b.bold).put("showLabel",b.showLabel));
        return new JSONObject().put("id",d.id).put("name",d.name).put("theme",d.theme).put("blocks",blocks)
                .put("freeform",d.freeform).put("canvasW",d.canvasW).put("canvasH",d.canvasH).put("background",d.background)
                .put("backgroundAlpha",d.backgroundAlpha).put("corner",d.corner);
    }
    public static JSONObject toJson(WidgetDesign draft)throws JSONException{return encode(draft);}
    public static WidgetDesign fromJson(JSONObject json){return validJson(json)?decode(json):null;}
    /** Reading never writes or seeds the college data store. */
    public static synchronized ArrayList<WidgetDesign> list(Context c){
        ArrayList<WidgetDesign> out=new ArrayList<>();HashSet<String> seen=new HashSet<>();
        JSONArray data;
        try{data=Store.items(c,STORE_KEY);}catch(ClassCastException bad){return out;}
        for(int i=0;i<data.length();i++){
            WidgetDesign d=decode(data.optJSONObject(i));if(d!=null&&seen.add(d.id))out.add(d);
        }
        return out;
    }
    public static synchronized WidgetDesign get(Context c,String id){
        if(validId(id))for(WidgetDesign d:list(c))if(id.equals(d.id))return d;
        return null;
    }
    /** Update only this record; old, unedited grid designs retain their exact 1.5 payload. */
    private static void replace(Context c,String id,JSONObject replacement){
        JSONArray old=Store.items(c,STORE_KEY),updated=new JSONArray();boolean found=false;
        for(int i=0;i<old.length();i++){
            JSONObject row=old.optJSONObject(i);
            if(row!=null&&id.equals(string(row,"id"))){
                if(!found&&replacement!=null)updated.put(replacement);found=true;
            }else updated.put(old.opt(i));
        }
        if(replacement!=null&&!found)updated.put(replacement);
        if(replacement!=null||found)Store.save(c,STORE_KEY,updated);
    }
    public static synchronized void save(Context c,WidgetDesign design){
        if(design==null)throw new IllegalArgumentException("Пустой макет");
        if(!validId(design.id))design.id=UUID.randomUUID().toString();
        try{replace(c,design.id,encode(design));}
        catch(JSONException e){throw new IllegalStateException("Не удалось записать макет",e);}
    }
    private static SharedPreferences prefs(Context c){
        return c.getApplicationContext().getSharedPreferences(PREF,Context.MODE_PRIVATE);
    }
    private static String key(int widgetId){return "instance."+widgetId;}
    public static synchronized String binding(Context c,int widgetId){
        if(widgetId<=0)return "";
        try{String s=prefs(c).getString(key(widgetId),"");return validId(s)?s:"";}
        catch(ClassCastException bad){return "";}
    }
    public static synchronized void bind(Context c,int widgetId,String designId){
        if(widgetId<=0)return;
        if(!validId(designId)||get(c,designId)==null){unbind(c,widgetId);return;}
        prefs(c).edit().putString(key(widgetId),designId).apply();
    }
    public static synchronized void unbind(Context c,int widgetId){
        if(widgetId>0)prefs(c).edit().remove(key(widgetId)).apply();
    }
    public static synchronized void remove(Context c,String id){
        if(!validId(id))return;
        replace(c,id,null);
        SharedPreferences p=prefs(c);SharedPreferences.Editor editor=p.edit();boolean unbound=false;
        for(Map.Entry<String,?> entry:p.getAll().entrySet())if(id.equals(entry.getValue())){
            editor.remove(entry.getKey());unbound=true;
        }
        if(unbound)editor.apply();
    }
    public static synchronized WidgetDesign forWidget(Context c,int widgetId){
        WidgetDesign d=get(c,binding(c,widgetId));return d==null?defaultDesign():d;
    }
}
