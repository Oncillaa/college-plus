package com.toha.college;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.text.TextUtils;
import java.util.Locale;

/** The studio canvas and launcher share the same type layout, crop, colors and authoring coordinates. */
public final class FreeWidgetRenderer {
    private FreeWidgetRenderer(){}
    interface Values {String[] get(WidgetDesign.Block block);}
    private static final Locale RU=new Locale("ru");
    private static final Typeface LABEL=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    private static final Typeface SANS=Typeface.create("sans-serif",Typeface.NORMAL), BOLD=Typeface.create("sans-serif",Typeface.BOLD);
    private static int clamp(int x,int a,int b){return Math.max(a,Math.min(x,b));}
    private static int fade(int color,int percent){
        return (color&0x00ffffff)|(Math.round(Color.alpha(color)*clamp(percent,0,100)/100f)<<24);
    }
    private static float size(int metric){return Math.max(1,metric);}
    /** FIT_CENTER preserves positions and typography if the host offers a different aspect ratio. */
    public static void draw(Context c,Canvas canvas,WidgetDesign design,float width,float height){
        if(c==null||canvas==null||design==null||width<=0||height<=0)return;
        draw(c,canvas,design,width,height,b->CustomWidgetProvider.canvasPreview(c,b));
    }
    static void draw(Context c,Canvas canvas,WidgetDesign d,float width,float height,Values values){
        float cw=size(d.canvasW),ch=size(d.canvasH),sc=Math.min(width/cw,height/ch);
        if(!Float.isFinite(sc)||sc<=0)return;
        int[] p=ThemePrefs.colors(d.theme>=0&&d.theme<=3?d.theme:ThemePrefs.getTheme(c));
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
        int outer=canvas.save();
        canvas.translate((width-cw*sc)/2f,(height-ch*sc)/2f);canvas.scale(sc,sc);
        float round=Math.max(0,Math.min(d.corner,Math.min(cw,ch)/2f));
        if(round>0){
            Path clip=new Path();clip.addRoundRect(0,0,cw,ch,round,round,Path.Direction.CW);canvas.clipPath(clip);
        }else canvas.clipRect(0,0,cw,ch);
        int plate=d.background==0?p[1]:d.background;
        paint.setColor(fade(plate,d.backgroundAlpha));
        canvas.drawRoundRect(0,0,cw,ch,round,round,paint);
        if(d.blocks!=null)for(int i=0;i<Math.min(12,d.blocks.size());i++){
            WidgetDesign.Block b=d.blocks.get(i);if(b==null||b.w<=0||b.h<=0||b.opacity<=0)continue;
            float x=cw*b.x/1000f,y=ch*b.y/1000f,w=cw*b.w/1000f,h=ch*b.h/1000f;
            int layer=canvas.save();canvas.rotate(b.rotation,x+w/2f,y+h/2f);canvas.translate(x,y);
            canvas.clipRect(0,0,w,h);
            if(b.bg!=0){paint.setColor(fade(b.bg,b.opacity));float r=Math.min(8,Math.min(w,h)*.18f);
                canvas.drawRoundRect(0,0,w,h,r,r,paint);}
            String[] v=values.get(b);if(v==null||v.length<3){canvas.restoreToCount(layer);continue;}
            int f=clamp(b.font,8,48),fg=b.color==0?p[4]:b.color,lc=b.color==0?p[3]:b.color,sub=b.color==0?p[5]:b.color;
            float inset=Math.min(b.bg==0?1.5f:6f,Math.min(w,h)*.075f);
            float top=inset,availW=w-2*inset,end=h-inset;
            float small=clamp((int)(f*.61f),8,15);
            Layout.Alignment align=b.align==1?Layout.Alignment.ALIGN_CENTER:b.align==2?Layout.Alignment.ALIGN_OPPOSITE:Layout.Alignment.ALIGN_NORMAL;
            if(b.showLabel&&end-top>=f*1.10f+small*1.16f+1){
                top+=write(canvas,v[0].toUpperCase(RU),inset,top,availW,end-top,small,fade(lc,b.opacity),LABEL,align,1)+1;
            }
            boolean authored="text".equals(b.type);
            int meter=-1;if(v.length>3&&"progress".equals(b.type))try{meter=Integer.parseInt(v[3]);}catch(NumberFormatException ignored){}
            boolean bar=meter>=0&&end-top>=f*1.15f+5;
            if(bar){
                float barH=Math.max(2,Math.min(4,f/7f));
                paint.setColor(fade(sub,b.opacity/2));canvas.drawRoundRect(inset,end-barH,w-inset,end,barH,barH,paint);
                paint.setColor(fade(lc,b.opacity));canvas.drawRoundRect(inset,end-barH,inset+availW*clamp(meter,0,100)/100f,end,barH,barH,paint);
                end-=barH+2;
            }
            int used=write(canvas,v[1],inset,top,availW,end-top,f,fade(fg,b.opacity),b.bold?BOLD:SANS,align,authored?32:2);
            top+=used+1;
            if(!authored&&v[2]!=null&&!v[2].isEmpty()&&end-top>=small*1.12f)
                write(canvas,v[2],inset,top,availW,end-top,small,fade(sub,b.opacity),SANS,align,2);
            canvas.restoreToCount(layer);
        }
        canvas.restoreToCount(outer);
    }
    private static int write(Canvas c,String raw,float x,float y,float width,float height,float font,
                             int color,Typeface fontFace,Layout.Alignment alignment,int maxLines){
        if(raw==null||raw.isEmpty()||width<1||height<1)return 0;
        TextPaint t=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);t.setColor(color);
        t.setTypeface(fontFace);t.setTextSize(font);
        int actualWidth=Math.max(1,(int)Math.floor(width));
        // A single, partially visible line is clipped only if the author sizes the block below one line.
        int lineHeight=Math.max(1,t.getFontMetricsInt(null));
        int lines=clamp((int)Math.floor((height+.45f)/lineHeight),1,maxLines);
        StaticLayout layout=StaticLayout.Builder.obtain(raw,0,raw.length(),t,actualWidth)
                .setTextDirection(TextDirectionHeuristics.LTR).setAlignment(alignment)
                .setIncludePad(false).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END)
                .setEllipsizedWidth(actualWidth).setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).build();
        int n=c.save();c.translate(x,y);c.clipRect(0,0,width,height);layout.draw(c);c.restoreToCount(n);
        return Math.min((int)Math.ceil(height),layout.getHeight());
    }
    /** Pure math shared by launcher allocation and hit regions; no dependency on Android view state. */
    static final class Geometry {
        static int[] raster(float cw,float ch,float density){
            cw=Math.max(1,cw);ch=Math.max(1,ch);
            double scale=Math.min(Math.max(1,density),Math.min(720/Math.max(cw,ch),Math.sqrt(156000/((double)cw*ch))));
            return new int[]{Math.max(1,(int)(cw*scale)),Math.max(1,(int)(ch*scale))};
        }
        static float[] hit(float hostW,float hostH,float cw,float ch,int x,int y,int w,int h,int rotation){
            float sc=Math.min(hostW/cw,hostH/ch),ox=(hostW-cw*sc)/2,oy=(hostH-ch*sc)/2;
            double bw=cw*sc*w/1000f,bh=ch*sc*h/1000f;
            if(bw<=0||bh<=0)return null;
            double cx=ox+cw*sc*x/1000f+bw*.5,cy=oy+ch*sc*y/1000f+bh*.5;
            double a=Math.toRadians(rotation),co=Math.abs(Math.cos(a)),si=Math.abs(Math.sin(a));
            double ew=si>co?bh:bw,eh=si>co?bw:bh;
            double factor=Math.min(bw/(co*ew+si*eh),bh/(si*ew+co*eh));
            float l=(float)Math.max(ox,cx-.5*ew*factor),r=(float)Math.min(ox+cw*sc,cx+.5*ew*factor);
            float t=(float)Math.max(oy,cy-.5*eh*factor),b=(float)Math.min(oy+ch*sc,cy+.5*eh*factor);
            return r-l<2||b-t<2?null:new float[]{l,t,r,b};
        }
    }
    /** One shared bitmap per widget, not one per launcher size. Under 0.65 MiB even before IPC. */
    static Bitmap bitmap(Context c,WidgetDesign d,Values values){
        int[] dims=Geometry.raster(d.canvasW,d.canvasH,c.getResources().getDisplayMetrics().density);
        Bitmap bitmap=Bitmap.createBitmap(dims[0],dims[1],Bitmap.Config.ARGB_8888);bitmap.setDensity(Bitmap.DENSITY_NONE);
        draw(c,new Canvas(bitmap),d,dims[0],dims[1],values);
        if(android.os.Build.VERSION.SDK_INT>=31){
            Bitmap shared=bitmap.asShared();if(shared!=bitmap)bitmap.recycle();return shared;
        }
        return bitmap;
    }
}
