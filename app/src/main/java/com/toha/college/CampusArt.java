package com.toha.college;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Small, original two-ink prints for the planner. Drawn in a 112 x 84 plate. */
public final class CampusArt extends View {
    private final String kind;
    private final int ink, spot, etch;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    public CampusArt(Context context,String kind,int foreground,int secondary){
        super(context);
        this.kind=kind==null?"book":kind; ink=foreground; spot=secondary;
        // A cut through the second printing ink: fine engraving must not vanish when
        // both custom theme inks are pale (or both are dark).
        double lf=android.graphics.Color.luminance(ink),ls=android.graphics.Color.luminance(spot);
        etch=(Math.max(lf,ls)+.05)/(Math.min(lf,ls)+.05)>=3?ink:(ls>.18?0xff30312b:0xfff1e7d2);
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        // Decorative: the adjacent title describes the action, not the illustration.
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setFocusable(false);setClickable(false);
    }
    @Override protected void onMeasure(int ws,int hs){
        float d=getResources().getDisplayMetrics().density;
        setMeasuredDimension(resolveSize(Math.round(112*d)+getPaddingLeft()+getPaddingRight(),ws),
            resolveSize(Math.round(84*d)+getPaddingTop()+getPaddingBottom(),hs));
    }
    private void pen(int color,float width){
        p.setStyle(width==0?Paint.Style.FILL:Paint.Style.STROKE);
        p.setColor(color);if(width!=0)p.setStrokeWidth(width);
    }
    private void lines(Canvas c,int color,float width,float... pts){
        pen(color,width);path.reset();path.moveTo(pts[0],pts[1]);
        for(int i=2;i<pts.length;i+=2)path.lineTo(pts[i],pts[i+1]);
        if(width==0)path.close();c.drawPath(path,p);
    }
    private void seg(Canvas c,int color,float width,float x,float y,float a,float b){
        pen(color,width);c.drawLine(x,y,a,b,p);
    }
    private void disk(Canvas c,int col,float w,float x,float y,float r){pen(col,w);c.drawCircle(x,y,r,p);}
    private void box(Canvas c,int col,float w,float l,float t,float r,float b,float corner){
        pen(col,w);c.drawRoundRect(l,t,r,b,corner,corner,p);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);int w=getWidth()-getPaddingLeft()-getPaddingRight(),h=getHeight()-getPaddingTop()-getPaddingBottom();
        float s=Math.min(w/112f,h/84f);if(s<=0)return;
        c.save();c.translate(getPaddingLeft()+(w-112*s)/2,getPaddingTop()+(h-84*s)/2);c.scale(s,s);
        switch(kind){
            case "clock":clock(c);break; case "tasks":tasks(c);break; case "grades":grades(c);break;
            case "study":study(c);break; case "physics":physics(c);break; case "math":math(c);break;
            case "computer":computer(c);break;
            case "focus":focus(c);break; case "exam":exam(c);break; case "search":search(c);break;
            case "week":week(c);break; case "tools":tools(c);break; default:book(c);
        }
        c.restore();
    }
    private void book(Canvas c){ // A folded ribbon slips out of a stitched cloth binding.
        lines(c,spot,0,9,47,63,18,98,33,45,63);
        lines(c,ink,2.4f,9,47,45,63,98,33,98,44,45,75,9,59,9,47);
        seg(c,ink,1.3f,45,68,95,40);seg(c,ink,1.1f,45,71,79,52);seg(c,ink,2,45,63,45,74);
        lines(c,ink,0,24,39,30,36,64,52,64,61,60,60,56,66,56,56);
        lines(c,ink,1.5f,53,30,64,24,80,31,69,37,53,30);
        seg(c,ink,1.2f,60,30,65,27);
    }
    private void clock(Canvas c){ // Mechanical interval timer with a winding crown.
        seg(c,ink,3.8f,47,11,61,11);seg(c,ink,3.6f,54,11,54,19);
        lines(c,spot,3,77,25,82,20,86,24);disk(c,spot,4,54,49,26);
        disk(c,ink,1.3f,54,49,21.5f);
        for(int i=0;i<12;i++){
            double a=2*Math.PI*i/12;float co=(float)Math.cos(a),si=(float)Math.sin(a);
            seg(c,ink,i%3==0?2.3f:1.2f,54+co*18.5f,49+si*18.5f,
                54+co*(i%3==0?14.5f:16.5f),49+si*(i%3==0?14.5f:16.5f));
        }
        lines(c,ink,2.5f,45,43,54,49,63,36);disk(c,spot,0,54,49,2.3f);
        seg(c,spot,1.5f,12,42,23,42);seg(c,spot,1.5f,8,49,21,49);seg(c,spot,1.5f,15,56,23,56);
    }
    private void tasks(Canvas c){ // Punched checklist and a separate carpenter's pencil.
        c.save();c.rotate(-9,47,42);box(c,ink,2.4f,24,14,70,72,3);box(c,spot,0,34,10,59,19,3);
        for(int i=0;i<3;i++){float y=28+13*i;box(c,spot,1.7f,30,y,37,y+7,1);
            if(i<2)lines(c,ink,2,30,y+3,33,y+6,39,y-2);
            seg(c,ink,1.7f,44,y+2,61-i*2,y+2);seg(c,ink,1.1f,44,y+6,53+i,y+6);}
        c.restore();
        lines(c,spot,0,87,20,93,24,76,55,70,60,71,52);
        seg(c,ink,1.2f,87,25,74,50);lines(c,ink,1.6f,69,63,71,55,75,58,69,63);
    }
    private void grades(Canvas c){ // Survey plot in a wire-bound journal.
        c.save();c.rotate(-6,55,42);
        box(c,ink,2.5f,19,15,91,69,3);seg(c,ink,1.4f,30,16,30,68);
        for(int i=0;i<5;i++){int y=22+i*10;seg(c,spot,2.2f,14,y,24,y);}
        lines(c,ink,1.5f,38,27,38,58,82,58);
        box(c,spot,0,43,47,49,57,0);box(c,spot,0,55,39,61,57,0);box(c,spot,0,67,30,73,57,0);
        seg(c,ink,1.2f,44,39,73,21);lines(c,ink,1.3f,66,21,73,21,71,27);c.restore();
    }
    private void study(Canvas c){ // A spring-arm lamp angled over an open notebook.
        lines(c,ink,2.6f,25,65,37,39,56,24,65,30);
        lines(c,ink,1.4f,29,65,41,40,58,27);disk(c,spot,0,38,39,3.5f);
        lines(c,spot,0,54,28,66,18,72,23,78,40,58,34);
        seg(c,ink,1.7f,59,35,78,41);lines(c,ink,1.2f,63,43,61,49);
        seg(c,ink,1.2f,70,45,70,51);seg(c,ink,1.2f,76,46,79,51);
        box(c,spot,0,17,64,39,68,2);seg(c,ink,2,12,70,98,70);
        lines(c,ink,1.7f,44,65,57,57,72,59,84,54,96,59,77,67,63,63,44,65);
    }
    private void physics(Canvas c){ // One laboratory flask, etched glass and a liquid meniscus.
        lines(c,spot,0,37,52,48,53,59,50,73,51,81,65,79,69,33,69,31,65);
        lines(c,ink,2.3f,47,14,63,14,63,19,60,19,60,32,82,64,81,69,78,72,33,72,29,69,28,65,49,32,49,19,46,19,46,14);
        seg(c,ink,1.5f,53,22,53,34);seg(c,ink,1.2f,44,43,50,43);seg(c,ink,1.2f,41,48,45,48);
        disk(c,ink,1.2f,48,60,2.6f);disk(c,ink,1.2f,62,56,1.4f);
        disk(c,spot,1.6f,69,12,2.4f);disk(c,spot,1.2f,74,6,1.2f);
    }
    private void math(Canvas c){ // A set square with measure marks, not a generic icon.
        lines(c,ink,2.3f,14,63,70,16,88,65,14,63);
        lines(c,spot,2.3f,36,55,66,30,76,56,36,55);
        for(int i=0;i<9;i++){float x=24+i*6.4f;seg(c,ink,1.15f,x,62.6f+(x-24)*.027f,x+.2f,59-(i%2==0?1:0));}
        lines(c,spot,0,31,27,34,30,65,7,63,4);
        lines(c,ink,1.4f,31,27,27,32,34,30);
        seg(c,ink,1.3f,81,27,92,27);seg(c,ink,1.3f,86.5f,22,86.5f,32);
    }
    private void computer(Canvas c){ // A side profile of an old workshop display.
        lines(c,spot,0,21,21,68,18,80,23,34,28);
        lines(c,ink,2.3f,21,21,68,18,80,23,80,54,34,61,21,55,21,21);
        lines(c,ink,1.6f,34,28,34,61);lines(c,ink,1.4f,39,32,74,27,74,49,39,55,39,32);
        lines(c,spot,1.9f,44,38,49,41,44,45);seg(c,spot,1.8f,53,44,59,43);
        for(int i=0;i<4;i++){seg(c,ink,1.1f,24,31+i*4,30,34+i*4);}
        lines(c,ink,1.7f,43,65,80,59,92,65,52,73,43,69,43,65);
        seg(c,spot,1.4f,52,65,78,61);seg(c,spot,1.2f,57,68,79,64);
    }
    /** Opt-in reveal for feature plates. Never replay just because time or data changed. */
    public void reveal(){Ui.animateIn(this);}
    private void oval(Canvas c,int color,float width,float l,float t,float r,float b){
        pen(color,width);c.drawOval(l,t,r,b,p);
    }
    private void arc(Canvas c,int color,float width,float l,float t,float r,float b,float start,float sweep){
        pen(color,width);c.drawArc(l,t,r,b,start,sweep,false,p);
    }
    private void bez(Canvas c,int color,float width,float a,float b,float c1,float d1,float c2,float d2,float x,float y){
        pen(color,width);path.rewind();path.moveTo(a,b);path.cubicTo(c1,d1,c2,d2,x,y);c.drawPath(path,p);
    }
    private void focus(Canvas c){ // Clockmaker’s wooden metronome: face, brass pendulum, engraved tempo scale.
        lines(c,spot,0,44,12,56,10,75,18,87,68,72,76,45,46);
        lines(c,ink,2.1f,44,12,56,10,75,18,87,68,72,76,24,66,44,12);
        lines(c,ink,1.3f,56,10,72,76);seg(c,ink,1.35f,25,61,72,71);seg(c,ink,1.35f,72,71,86,64);
        lines(c,ink,1.2f,43,24,51,22,60,58,32,55,43,24);
        for(int i=0;i<7;i++){float y=28+i*3.65f;float x=43-i*.61f;seg(c,ink,.88f,x,y,x+(i%2==0?6:3.6f),y+.48f);}
        seg(c,ink,2.2f,45,60,64,18);c.save();c.rotate(25,57,34);
        box(c,ink,0,54.2f,29.3f,60.1f,39,.75f);seg(c,spot,1.2f,55.6f,31.8f,58.8f,31.8f);c.restore();
        disk(c,ink,1.1f,45,60,2.2f);
        for(int i=0;i<5;i++)seg(c,etch,.7f,75+i*1.6f,43+i*2.7f,76+i*1.6f,59+i*2.3f);
        seg(c,ink,1.35f,30,68,29,71);seg(c,ink,1.35f,69,76,70,78);
        // Faint inscribed arc completes the beat rather than decorating the whole tile.
        arc(c,spot,1.05f,14,-4,75,51,214,44);seg(c,spot,1.1f,18,10,20,13);seg(c,spot,1.1f,31,3,33,7);
    }
    private void exam(Canvas c){ // Pressed examination slips, a folded corner and a graphite pencil.
        lines(c,ink,1.15f,13,44,60,23,96,44,50,68,13,50,13,44);
        lines(c,ink,.9f,15,51,50,72,94,50);lines(c,ink,.8f,17,54,50,75,91,54);
        lines(c,spot,0,13,38,61,15,95,34,48,59);
        lines(c,ink,1.9f,13,38,61,15,85,28,95,34,48,59,13,38);
        lines(c,etch,1.1f,85,28,80,34,95,34);seg(c,etch,1.7f,28,36,49,26);seg(c,etch,.95f,31,39,62,24);
        seg(c,etch,1,39,43,62,32);seg(c,etch,1,43,45,67,33);
        for(int i=0;i<8;i++){float x=20+i*3.8f,y=40+i*2f;seg(c,etch,.65f,x,y,x+1.4f,y-.7f);}
        lines(c,ink,1.55f,65,58,89,16,92,15,95,17,93,21,70,62,63,68,65,58);
        seg(c,ink,.8f,68,58,91,19);lines(c,spot,0,63,68,65,62,67,64);seg(c,ink,1.05f,88.4f,22,92.9f,24.5f);
        seg(c,spot,1.15f,10,60,35,74);seg(c,spot,1.15f,18,68,30,75);
    }
    private void search(Canvas c){ // Index card and a brass reading glass, its lens magnifying an engraved contour.
        c.save();c.rotate(-10,52,43);
        lines(c,ink,1.15f,13,25,36,25,40,20,57,20,60,25,88,25,88,64,13,64,13,25);
        lines(c,spot,0,10,30,27,30,31,25,47,25,51,30,81,30,81,67,10,67);
        lines(c,ink,1.7f,10,30,27,30,31,25,47,25,51,30,81,30,81,67,10,67,10,30);
        seg(c,etch,1.5f,17,37,43,37);seg(c,etch,.9f,17,41,36,41);seg(c,etch,.9f,17,46,34,46);seg(c,etch,.9f,17,51,30,51);
        for(int i=0;i<6;i++)seg(c,etch,.75f,17+i*3,59,18+i*3,57);c.restore();
        disk(c,ink,0,62,39,18.3f);disk(c,spot,0,62,39,15.4f);disk(c,etch,.8f,62,39,13.4f);
        for(int i=0;i<3;i++)bez(c,etch,1.05f,51+i*1.2f,40+i*3,56+i,28+i*2,62,49+i*1.2f,71+i*.5f,33+i*3f);
        arc(c,etch,.85f,49,26,75,52,204,36);seg(c,ink,3.8f,74,53,81,60);
        lines(c,ink,1.6f,78,60,82,56,98,67,99,70,96,73,93,72,78,60);
        seg(c,spot,1.2f,83,60,95,69);
    }
    private void week(Canvas c){ // A folded concertina planner, seven columns crossing three planes.
        // Leave the left and right panels unfilled; give the central plane the second printing ink.
        lines(c,spot,0,40,21,69,29,66,68,37,59);
        lines(c,ink,1.85f,12,34,40,21,69,29,98,16,94,55,66,68,37,59,9,73,12,34);
        seg(c,ink,1.25f,40,21,37,59);seg(c,ink,1.25f,69,29,66,68);
        lines(c,ink,.9f,11.3f,43,39.3f,30,68.3f,38,97.3f,25);
        // Fold-local axes keep all printed rules and appointments in the paper’s perspective.
        drawColumns(c,ink,12,34,28,-13,2);drawColumns(c,etch,40,21,29,8,3);drawColumns(c,ink,69,29,29,-13,2);
        lines(c,ink,0,16,48,22,45,21.5f,50,15.5f,53);lines(c,etch,0,52.8f,42.4f,59.1f,44.1f,58.7f,49.5f,52.4f,47.8f);
        lines(c,spot,0,84,38,91,34.8f,90.5f,40.5f,83.5f,43.8f);
        lines(c,ink,.9f,9,76,37,62,66,71,94,58);seg(c,spot,1.1f,74,17,83,13);
    }
    private void drawColumns(Canvas c,int col,float x,float y,float vx,float vy,int n){
        for(int j=1;j<n;j++){float f=(float)j/n;seg(c,col,.74f,x+vx*f-.8f,y+vy*f+9,x+vx*f-2.7f,y+vy*f+36);}
        for(int k=0;k<n;k++){float f=(k+.5f)/n;seg(c,col,1.2f,x+vx*f-1.6f,y+vy*f+4.4f,x+vx*f+1.4f,y+vy*f+4.4f+vy/vx*3);}
    }
    private void tools(Canvas c){ // Brass rule, an adjustable drawing compass and a knurled lead screw.
        lines(c,spot,0,11,56,83,29,90,42,18,70);
        lines(c,ink,1.6f,11,56,83,29,90,42,18,70,11,56);
        for(int i=0;i<20;i++){float x=14.5f+i*3.48f,y=54.8f-i*1.31f;float k=i%5==0?6.6f:i%2==0?4.7f:3;seg(c,etch,.85f,x,y,x+k*.44f,y+k);}
        disk(c,etch,1,81,37,2);
        lines(c,ink,0,52,19,57,21,38,61,34,66,36,57);
        lines(c,ink,1.65f,56,21,60,19,76,55,74,59,69,54,56,21);
        seg(c,ink,1.2f,35,61,32,69);seg(c,ink,1.3f,74,56,78,66);
        disk(c,spot,0,56,17,6.6f);disk(c,ink,1.8f,56,17,6.5f);disk(c,ink,1,56,17,2.5f);
        box(c,ink,0,53.7f,6,58.3f,11,1.2f);seg(c,ink,1.35f,43,43,68,41);box(c,spot,0,54,38.2f,60,46,1);
        box(c,ink,1.05f,54,38.2f,60,46,1);seg(c,ink,.75f,56,39.5f,56,44.7f);seg(c,ink,.75f,58,39.5f,58,44.7f);
        arc(c,spot,1,29,54,88,76,28,78);
    }
}
