package com.toha.college;

import android.animation.Animator;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Rect;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import java.util.ArrayList;
import java.util.WeakHashMap;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small, resource-free native component kit. All dimensions below are density independent. */
public final class Ui {
    private Ui() {}
    /** The palette is loaded at each entry point. Defaults also cover process cold starts. */
    public static int BG,SURFACE,SURFACE2,ACCENT,INK,MUTED,LINE,VIOLET,ALERT,DARK,PRIMARY,PRIMARY_INK;
    static {apply(ThemePrefs.colors(0));}
    private static void apply(int[] c){
        BG=c[0];SURFACE=c[1];SURFACE2=c[2];ACCENT=c[3];INK=c[4];MUTED=c[5];
        LINE=c[6];VIOLET=c[7];ALERT=c[8];DARK=c[9];PRIMARY=ACCENT;PRIMARY_INK=DARK;
    }
    public static void load(Context c){apply(ThemePrefs.palette(c));}
    public static int blend(int from,int to,float part){
        float t=Math.max(0f,Math.min(1f,part));
        return Color.argb(mix(Color.alpha(from),Color.alpha(to),t),mix(Color.red(from),Color.red(to),t),
            mix(Color.green(from),Color.green(to),t),mix(Color.blue(from),Color.blue(to),t));
    }
    private static int mix(int a,int b,float f){return Math.round(a+(b-a)*f);}
    public static int dp(Context c,float d){return Math.round(d*c.getResources().getDisplayMetrics().density);}
    public static GradientDrawable bg(Context c,int color,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(c,radius));return g;
    }
    static Drawable tap(Context c,int fill,int radius,boolean darkInk){
        int tint=darkInk?0x3622211e:0x30ffffff;
        return new RippleDrawable(ColorStateList.valueOf(tint),bg(c,fill,radius),bg(c,Color.WHITE,radius));
    }
    private static final Typeface DISPLAY=Typeface.create("serif",Typeface.NORMAL);
    private static final Typeface BODY=Typeface.create("sans-serif",Typeface.NORMAL);
    private static final Typeface MEDIUM=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    private static final Typeface MONO=Typeface.create("monospace",Typeface.NORMAL);
    public static TextView txt(Context c,String s,float size,int color,boolean bold){
        TextView t=new TextView(c);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        boolean display=bold&&size>=25f;
        t.setTypeface(display?DISPLAY:bold?MEDIUM:BODY);
        if(display)t.setLetterSpacing(-.018f);
        t.setIncludeFontPadding(false);return t;
    }
    public static LinearLayout col(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
    public static LinearLayout row(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    public static void pad(View v,int x,int y){v.setPadding(dp(v.getContext(),x),dp(v.getContext(),y),dp(v.getContext(),x),dp(v.getContext(),y));}
    public static void gap(LinearLayout p,int height){View v=new View(p.getContext());p.addView(v,new LinearLayout.LayoutParams(1,dp(p.getContext(),height)));}
    public static void hgap(LinearLayout p,int w){p.addView(new View(p.getContext()),new LinearLayout.LayoutParams(dp(p.getContext(),w),1));}
    public static LinearLayout card(Context c,int fill){
        boolean compact=ThemePrefs.compact(c);
        LinearLayout box=col(c);GradientDrawable plate=bg(c,fill,compact?12:16);
        box.setBackground(plate);pad(box,compact?13:18,compact?10:17);return box;
    }
    public static TextView overline(Context c,String s,int color){
        TextView t=txt(c,s,11,color,false);t.setTypeface(MONO);t.setLetterSpacing(.075f);return t;
    }
    private static final PathInterpolator EASE_OUT=new PathInterpolator(.20f,.75f,.15f,1f);
    // Small, well-damped overshoot during travel only. Alpha is bounded independently.
    private static final TimeInterpolator SETTLE=t->t==1f?1f:(float)(1.-Math.exp(-7.3*t)*(Math.cos(6.7*t)+.85*Math.sin(6.7*t)));
    private static final WeakHashMap<View,Boolean> ENTERED=new WeakHashMap<>();
    public static boolean motionAllowed(Context c){return ThemePrefs.motion(c)&&ValueAnimator.areAnimatorsEnabled();}
    private static void resetEntrance(View v){v.setAlpha(1f);v.setTranslationY(0);}
    /** A single animation clocks at most four visible children. Timers, repeated calls for the same
     * view and rows beyond the first viewport never restart it; nothing is hidden pending layout. */
    public static void animateIn(View v){
        if(!motionAllowed(v.getContext())){resetEntrance(v);return;}
        if(ENTERED.put(v,Boolean.TRUE)!=null)return;
        final class Entrance extends AnimatorListenerAdapter implements ViewTreeObserver.OnPreDrawListener,View.OnAttachStateChangeListener{
            final ArrayList<View> first=new ArrayList<>(4);ValueAnimator anim;
            void cleanup(){
                if(v.getViewTreeObserver().isAlive())v.getViewTreeObserver().removeOnPreDrawListener(this);
                v.removeOnAttachStateChangeListener(this);
            }
            public boolean onPreDraw(){
                if(v.getViewTreeObserver().isAlive())v.getViewTreeObserver().removeOnPreDrawListener(this);
                if(!v.isShown()||!motionAllowed(v.getContext())){cleanup();return true;}
                int px=dp(v.getContext(),10);
                if(v instanceof ViewGroup){
                    ViewGroup g=(ViewGroup)v;Rect visible=new Rect();
                    for(int i=0;i<g.getChildCount()&&first.size()<4;i++){
                        View c=g.getChildAt(i);
                        if(c.getVisibility()==View.VISIBLE&&c.getHeight()>=px&&c.getClass()!=View.class&&c.getGlobalVisibleRect(visible))
                            first.add(c);
                    }
                }
                boolean tier=first.size()>1;
                float baseDist=tier?px*.45f:px;
                anim=ValueAnimator.ofFloat(0f,1f);
                anim.setInterpolator(null);
                anim.setDuration(tier?345:235);
                v.setAlpha(.65f);v.setTranslationY(baseDist);
                if(tier)for(View c:first){c.setAlpha(.68f);c.setTranslationY(px*.72f);}
                anim.addUpdateListener(a->{
                    float t=(float)a.getAnimatedValue();
                    float parent=Math.min(1,t*(tier?1.50f:1f));
                    v.setAlpha(.65f+.35f*EASE_OUT.getInterpolation(parent));v.setTranslationY(baseDist*(1-SETTLE.getInterpolation(parent)));
                    if(tier)for(int j=0;j<first.size();j++){
                        float local=Math.max(0,Math.min(1,(t-j*.064f)/.795f));
                        View c=first.get(j);c.setAlpha(.68f+.32f*EASE_OUT.getInterpolation(local));
                        c.setTranslationY(px*.72f*(1-SETTLE.getInterpolation(local)));
                    }
                });
                anim.addListener(this);anim.start();return true;
            }
            @Override public void onAnimationEnd(Animator a){resetEntrance(v);if(first.size()>1)for(View c:first)resetEntrance(c);cleanup();}
            public void onViewAttachedToWindow(View ignored){}
            public void onViewDetachedFromWindow(View ignored){if(anim!=null)anim.cancel();cleanup();}
        }
        Entrance e=new Entrance();v.addOnAttachStateChangeListener(e);v.getViewTreeObserver().addOnPreDrawListener(e);
        v.invalidate();
    }
    private static Animator squeeze(float factor,int duration,TimeInterpolator ease){
        ObjectAnimator a=ObjectAnimator.ofPropertyValuesHolder((Object)null,
            PropertyValuesHolder.ofFloat("scaleX",factor),PropertyValuesHolder.ofFloat("scaleY",factor));
        a.setDuration(duration);a.setInterpolator(ease);return a;
    }
    public static void act(View v,int fill,int radius,boolean darkInk,View.OnClickListener cb){
        v.setBackground(tap(v.getContext(),fill,radius,darkInk));v.setOnClickListener(cb);v.setFocusable(true);
        if(motionAllowed(v.getContext())){
            StateListAnimator press=new StateListAnimator();
            press.addState(new int[]{android.R.attr.state_pressed,android.R.attr.state_enabled},squeeze(.979f,85,EASE_OUT));
            press.addState(new int[]{},squeeze(1f,230,SETTLE));v.setStateListAnimator(press);
        }else{v.setStateListAnimator(null);v.setScaleX(1f);v.setScaleY(1f);}
    }

    /** Crisp line icons rather than launcher-dependent emoji/glyphs. */
    static final class Icon extends View {
        final String key; final int color; final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(Context c,String k,int col){super(c);key=k;color=col;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void line(Canvas c,float... xy){Path p=new Path();p.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)p.lineTo(xy[i],xy[i+1]);c.drawPath(p,paint);}
        void rect(Canvas c,float x,float y,float x2,float y2,float radius){c.drawRoundRect(new RectF(x,y,x2,y2),radius,radius,paint);}
        @Override public void onDraw(Canvas c){
            super.onDraw(c);float size=Math.min(getWidth(),getHeight());c.save();c.translate((getWidth()-size)/2,(getHeight()-size)/2);c.scale(size/24f,size/24f);
            paint.setStyle(Paint.Style.STROKE);paint.setColor(color);paint.setStrokeWidth(1.7f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
            switch(key){
            case "home":line(c,3,10,12,3,21,10);line(c,5.5f,10,5.5f,20,10,20,10,14,14,14,14,20,18.5f,20,18.5f,10);break;
            case "schedule":rect(c,3.8f,5.5f,20.2f,20.5f,3);line(c,4.2f,10.5f,19.8f,10.5f);line(c,8,3.3f,8,7.3f);line(c,16,3.3f,16,7.3f);line(c,7.5f,14.4f,11,14.4f);break;
            case "tasks":line(c,3.1f,6.7f,4.9f,8.5f,8.1f,4.5f);line(c,11,7,21,7);line(c,3.1f,15.7f,4.9f,17.5f,8.1f,13.5f);line(c,11,16,21,16);break;
            case "grades":line(c,4,4,4,20,21,20);line(c,8,16,8,12);line(c,13,16,13,7.5f);line(c,18,16,18,5);break;
            case "notes":rect(c,3.5f,4.5f,9.5f,10.5f,1.3f);rect(c,14.2f,4.5f,20.2f,10.5f,1.3f);rect(c,3.5f,14.5f,9.5f,20.5f,1.3f);rect(c,14.2f,14.5f,20.2f,20.5f,1.3f);break;
            case "arrow":line(c,5,12,19,12);line(c,13,6,19,12,13,18);break;
            case "mic":rect(c,9,3,15,14,3);c.drawArc(5.5f,6.5f,18.5f,18.5f,0,180,false,paint);line(c,12,18.5f,12,21,8.5f,21,15.5f,21);break;
            case "clock":c.drawCircle(12,12,8.5f,paint);line(c,12,6.5f,12,12,16,14);break;
            case "check":line(c,3.8f,12.5f,9.3f,17.4f,20.2f,6.6f);break;
            case "settings":line(c,3,7,9,7);line(c,15,7,21,7);c.drawCircle(12,7,2.4f,paint);line(c,3,17,5,17);line(c,11,17,21,17);c.drawCircle(8,17,2.4f,paint);break;
            case "palette":c.drawCircle(8,9.5f,4.2f,paint);c.drawCircle(15.7f,9.5f,4.2f,paint);c.drawCircle(12,16,4.2f,paint);break;
            case "search":c.drawCircle(10,10,6.2f,paint);line(c,14.4f,14.4f,20.2f,20.2f);break;
            case "focus":c.drawCircle(12,13,7.3f,paint);line(c,12,6,12,3,9,3,15,3);line(c,12,13,15.4f,10.4f);break;
            case "scan":line(c,3,9,3,4,8,4);line(c,16,4,21,4,21,9);line(c,21,15,21,20,16,20);line(c,8,20,3,20,3,15);line(c,6,12,18,12);break;
            case "exam":rect(c,3.8f,5.5f,20.2f,19,1.5f);line(c,7,9,16,9);line(c,7,12,14,12);line(c,15,15,17,17,20,13);break;
            case "spark":line(c,12,2,14.4f,9.6f,22,12,14.4f,14.4f,12,22,9.6f,14.4f,2,12,9.6f,9.6f,12,2);break;
            case "book":line(c,2,6,7,5,12,7,17,5,22,6,22,18,17,17,12,19,7,17,2,18,2,6);line(c,12,7,12,19);break;
            default:c.drawCircle(12,12,7,paint);
            }c.restore();
        }
    }
    static View icon(Context c,String key,int color){return new Icon(c,key,color);}
}
