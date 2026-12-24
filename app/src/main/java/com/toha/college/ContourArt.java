package com.toha.college;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

/**
 * An original, resolution-independent wireframe from the Contour design plate:
 * ruled field, registration marks and thirteen offset cubic traces. Decorative, not a chart.
 */
public final class ContourArt extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path stroke=new Path();
    private final int grid,mark,middle,light;
    private boolean ready,attached,played;
    private float phase;
    private ValueAnimator intro;

    public ContourArt(Context c){
        super(c);
        int[] palette=ThemePrefs.palette(c);
        grid=Ui.blend(palette[0],palette[6],.55f);
        mark=Ui.blend(palette[6],palette[5],.64f);
        middle=Ui.blend(palette[0],palette[3],.66f);
        light=Ui.blend(palette[3],palette[4],.24f);
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.STROKE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setMinimumWidth(Ui.dp(c,72));setMinimumHeight(Ui.dp(c,42));ready=true;
    }
    public static View wave(Context c){return new ContourArt(c);}

    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();attached=true;played=false;motion();}
    @Override protected void onDetachedFromWindow(){attached=false;stop();super.onDetachedFromWindow();}
    @Override protected void onVisibilityChanged(View changed,int visibility){super.onVisibilityChanged(changed,visibility);motion();}
    @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);motion();}
    private void stop(){
        if(intro!=null){intro.cancel();intro.removeAllUpdateListeners();intro=null;}
        phase=0;invalidate();
    }
    private void motion(){
        if(!ready||!attached)return;
        if(!isShown()||getWindowVisibility()!=VISIBLE||!ThemePrefs.pictures(getContext())||!Ui.motionAllowed(getContext())){
            stop();return;
        }
        // One quiet settling motion, then a static plate (no perpetual battery-consuming loop).
        if(played)return;
        played=true;intro=ValueAnimator.ofFloat(0f,1f);intro.setDuration(1450);
        intro.setInterpolator(new AccelerateDecelerateInterpolator());
        intro.addUpdateListener(a->{float u=(float)a.getAnimatedValue();phase=(float)(Math.sin(u*Math.PI*2)*(1-u));invalidate();});
        intro.start();
    }
    private void pen(int color,float width){p.setColor(color);p.setStrokeWidth(width);}
    private void cross(Canvas c,float x,float y){c.drawLine(x-2.8f,y,x+2.8f,y,p);c.drawLine(x,y-2.8f,x,y+2.8f,p);}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        int w=getWidth()-getPaddingLeft()-getPaddingRight(),h=getHeight()-getPaddingTop()-getPaddingBottom();
        if(w<=1||h<=1)return;
        float scale=Math.min(w/151f,h/111f);
        c.save();c.translate(getPaddingLeft()+(w-144*scale)/2,getPaddingTop()+(h-104*scale)/2);c.scale(scale,scale);
        pen(grid,.7f);for(int x=0;x<=144;x+=18)c.drawLine(x,0,x,102,p);for(int y=0;y<=102;y+=17)c.drawLine(0,y,144,y,p);
        pen(mark,.60f);for(int x=0;x<144;x+=6)c.drawLine(x,85,Math.min(x+2,144),85,p);
        for(int i=0;i<13;i++){
            float z=i*3.35f,dy=phase*5.7f,dx=phase*2.4f;
            float ax=50+dx,ay=67-z*.7f+dy,bx=94+dx,by=18+z*.9f+dy;
            float c2x=30,c2y=97-z*.22f+dy*.5f,c4x=77+dx,c4y=7+z*.35f+dy;
            stroke.rewind();stroke.moveTo(1,63+z*.45f);
            stroke.cubicTo(24,80+z*.4f,c2x,c2y,ax,ay);
            stroke.cubicTo(2*ax-c2x,2*ay-c2y,c4x,c4y,bx,by);
            stroke.cubicTo(2*bx-c4x,2*by-c4y,111,76+z*.5f,143,38+z*.55f);
            boolean outline=i==0||i==6||i==12;pen(outline?light:middle,outline?1.05f:.76f);c.drawPath(stroke,p);
        }
        pen(mark,.9f);cross(c,0,0);cross(c,144,0);cross(c,0,102);cross(c,144,102);c.restore();
    }
}
