package com.toha.college;

import android.content.Context;
import android.graphics.Bitmap;
import com.googlecode.tesseract.android.TessBaseAPI;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

/** Local, conservative reader for the college's 16-column ruled report. No cache or logging. */
public final class GradeGridReader {
    private GradeGridReader(){}
    private static final String[] SUBJECTS={"Русский язык","Литература","Иностранный язык","Математика","Информатика","История","Обществознание","География","Физика","Химия","Биология","Физкультура","ОБЗР","Введение в специальность"};
    // The college wraps these headings mid-word; ОБЗР is printed "ОБ и ЗР".
    private static final String[] STEM={"русск","литера","иностр","матема","информ","истор","обществ","геогра","физик","хими","биоло","физкул","оби","введени"};
    private static void interrupt() throws InterruptedIOException{if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();}
    private static final class Gray {
        final int w,h;final byte[] p;final int[] vertical;
        Gray(Bitmap b)throws IOException{
            w=b.getWidth();h=b.getHeight();if(w<260||h<100||w>4200||h>4200||(long)w*h>5500000)throw new IOException("Слишком маленькое или большое изображение таблицы.");
            p=new byte[w*h];vertical=new int[w];int[] row=new int[w];
            for(int y=0;y<h;y++){if((y&63)==0)interrupt();b.getPixels(row,0,w,0,y,w,1);
                for(int x=0;x<w;x++){int rgb=row[x];int l=(77*((rgb>>16)&255)+150*((rgb>>8)&255)+29*(rgb&255))>>8;
                    int alpha=rgb>>>24;l=255-(255-l)*alpha/255;p[y*w+x]=(byte)l;if(l<145)vertical[x]++;
                }
            }
        }
        int at(int x,int y){return p[y*w+x]&255;}
    }
    private static int[] lines(int[] counts,int threshold){
        int[] centers=new int[counts.length];int n=0;
        for(int i=0;i<counts.length;){if(counts[i]<threshold){i++;continue;}int j=i,maximum=0;long sum=0;
            while(j<counts.length&&counts[j]>=threshold){maximum+=counts[j];sum+=(long)j*counts[j];j++;}
            centers[n++]=(int)((sum+maximum/2)/maximum);i=j;
        }
        return Arrays.copyOf(centers,n);
    }
    /** Each physical subject must have its own divider; never infer or shift a missing column. */
    private static int[] columns(Gray g){
        int peak=0;for(int z:g.vertical)peak=Math.max(z,peak);if(peak<.20*g.h)return null;
        int[] xs=lines(g.vertical,Math.max((int)(g.h*.18),(int)(peak*.65)));if(xs.length<17||xs.length>80)return null;
        int[] best=null;double score=Double.MAX_VALUE;
        for(int i=0;i+16<xs.length;i++){
            int[] x=Arrays.copyOfRange(xs,i,i+17);double unit=(x[16]-x[2])/14.;
            if(unit<12||x[16]-x[0]<.50*g.w||(x[1]-x[0])<.4*unit||(x[1]-x[0])>1.3*unit
                    ||(x[2]-x[1])<2.1*unit||(x[2]-x[1])>5.5*unit)continue;
            double err=0,max=0;for(int j=3;j<=16;j++){double e=Math.abs((x[j]-x[j-1])/unit-1);err+=e;max=Math.max(e,max);}
            if(max<=.17&&err<score){score=err;best=x;}
        }
        return best;
    }
    private static int[] rows(Gray g,int[] x){
        int[] hits=new int[g.h];int left=x[0],right=x[16];
        for(int y=0;y<g.h;y++)for(int k=y*g.w+left;k<=y*g.w+right;k++)if((g.p[k]&255)<145)hits[y]++;
        return lines(hits,(int)((right-left)*.74));
    }
    private static boolean band(Gray g,int[] x,int y0,int y1){
        // No OCR in a page break or footer: most dividers must run from top to bottom.
        int strong=0;
        for(int col=0;col<x.length;col++){int hits=0,x0=x[col];
            for(int y=y0+1;y<y1;y++)if(Math.min(g.at(x0,y),Math.min(g.at(Math.max(0,x0-1),y),g.at(Math.min(g.w-1,x0+1),y)))<155)hits++;
            if(hits>=.70*(y1-y0-1))strong++;
        }
        return strong>=15;
    }
    private static class Box{
        int l,t,r,b;Box(int l,int t,int r,int b){this.l=l;this.t=t;this.r=r;this.b=b;}
        int w(){return r-l;}int h(){return b-t;}
    }
    // g.p is an opaque grayscale buffer. Give Tesseract an explicitly padded, bilinear-scaled cell.
    private static String read(TessBaseAPI api,Gray g,Box q,double scale,int psm)throws IOException{
        interrupt();
        int dw=Math.max(1,(int)Math.round(q.w()*scale)),dh=Math.max(1,(int)Math.round(q.h()*scale)),pad=12;
        if(dw>1000||dh>1000||q.w()<1||q.h()<1)throw new IOException("Не удалось выделить ячейку.");
        int w=dw+2*pad,h=dh+2*pad;byte[] image=new byte[w*h];Arrays.fill(image,(byte)255);
        for(int y=0;y<dh;y++){double fy=Math.max(0,Math.min(q.h()-1,(y+.5)*q.h()/dh-.5));
            int a=q.t+(int)fy,b=Math.min(q.b-1,a+1);double ty=fy-(int)fy;
            for(int x=0;x<dw;x++){double fx=Math.max(0,Math.min(q.w()-1,(x+.5)*q.w()/dw-.5));
                int l=q.l+(int)fx,r=Math.min(q.r-1,l+1);double tx=fx-(int)fx;
                double top=g.at(l,a)*(1-tx)+g.at(r,a)*tx,bot=g.at(l,b)*(1-tx)+g.at(r,b)*tx;
                image[(y+pad)*w+x+pad]=(byte)Math.round(top*(1-ty)+bot*ty);
            }
        }
        api.setPageSegMode(psm);api.setImage(image,w,h,1,w);String s=api.getUTF8Text();return s==null?"":s.trim();
    }
    private static String heading(String s){
        StringBuilder out=new StringBuilder();String a="abceopxkmtyuhr306l",b="авсеорхкмтуингзобь";
        for(char ch:s.toLowerCase(Locale.ROOT).replace('ё','е').toCharArray()){
            int k=a.indexOf(ch);if(k>=0)ch=b.charAt(k);if(ch>='а'&&ch<='я')out.append(ch);
        }
        return out.toString();
    }
    private static int distance(String a,String b){
        int[] d=new int[b.length()+1];for(int j=1;j<d.length;j++)d[j]=j;
        for(int i=1;i<=a.length();i++){int prev=d[0];d[0]=i;for(int j=1;j<d.length;j++){
            int v=d[j];d[j]=Math.min(Math.min(d[j]+1,d[j-1]+1),prev+(a.charAt(i-1)==b.charAt(j-1)?0:1));prev=v;
        }}return d[b.length()];
    }
    private static boolean headerPart(String actual,String stem){
        if(actual.startsWith(stem))return true;
        if(stem.length()<=3)return actual.startsWith("обзр");
        for(int n=Math.max(2,stem.length()-1);n<=Math.min(stem.length()+1,actual.length());n++){
            if(distance(actual.substring(0,n),stem)<=1)return true;
        }
        return false;
    }
    private static String[] tokens(String s){
        if(s==null)return new String[0];
        String n=s.toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[^\\p{L}]+"," ").trim();
        return n.isEmpty()?new String[0]:n.split(" +");
    }
    private static boolean sameName(String[] actual,String[] wanted){
        if(actual.length<wanted.length)return false;
        for(int i=0;i<wanted.length;i++)if(!wanted[i].equals(actual[i]))return false;
        return true;
    }
    /**
     * Return a personal TSV (no header / no other student's data). Unknown layouts,
     * missing or ambiguous names, or non-blank grades we cannot read, yield null.
     * Must be called off the main thread.
     */
    public static String extract(Context c,Bitmap image,String student)throws IOException{
        if(image==null||student==null||student.length()>140)return null;
        String[] want=tokens(student);if(want.length<2||want.length>4)return null;
        for(String word:want)if(word.length()<2)return null;
        Gray g=new Gray(image);int[] x=columns(g);if(x==null)return null;
        int[] yy=rows(g,x);if(yy.length<4||yy.length>150)return null;
        double step=(x[16]-x[2])/14.;int pad=Math.max(2,(int)Math.round(step*.057));double upscale=Math.min(5.,104/step);
        TessBaseAPI api=new TessBaseAPI();
        try{
            if(!api.init(ScanOcr.models(c).getAbsolutePath(),"rus+eng"))throw new IOException("Не удалось открыть языковую модель.");
            int match=-1,head=-1,seenHeaders=0;boolean[] known=new boolean[14],matchedHead=null;
            for(int i=0;i<yy.length-1;i++){
                interrupt();int top=yy[i],bot=yy[i+1];int h=bot-top;
                if(h<.44*step||h>8*step||!band(g,x,top,bot))continue;
                if(h>2.55*step){
                    head=-1;if(++seenHeaders>4)return null;int verified=0;known=new boolean[14];
                    for(int k=0;k<14;k++){
                        Box q=new Box(x[k+2]+pad,top+pad,x[k+3]-pad,bot-pad);
                        String t=read(api,g,q,upscale,TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK);
                        if(known[k]=headerPart(heading(t),STEM[k]))verified++;
                    }
                    if(verified>=12)head=i;
                    continue;
                }
                if(head<0||i==head+1)continue; // numbered header occupies the next, narrow band
                String t=read(api,g,new Box(x[1]+pad,top+pad,x[2]-pad,bot-pad),upscale,TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK);
                if(!sameName(tokens(t),want))continue;
                if(match!=-1||api.meanConfidence()<60)return null;
                int[] conf=api.wordConfidences();
                if(conf==null||conf.length<want.length)return null;
                for(int k=0;k<want.length;k++)if(conf[k]<60)return null;
                match=i;matchedHead=known.clone();
            }
            if(match<0)return null;
            StringBuilder result=new StringBuilder();
            for(int i=0;i<14;i++){
                Box cell=new Box(x[i+2]+pad,yy[match]+pad,x[i+3]-pad,yy[match+1]-pad);
                Box ink=new Box(cell.r,cell.b,cell.l,cell.t);int count=0;
                for(int y=cell.t;y<cell.b;y++)for(int k=cell.l;k<cell.r;k++)if(g.at(k,y)<155){
                    ink.l=Math.min(ink.l,k);ink.r=Math.max(ink.r,k+1);ink.t=Math.min(ink.t,y);ink.b=Math.max(ink.b,y+1);count++;
                }
                if(count==0)continue; // genuinely empty, preserving the original column index
                if(!matchedHead[i]||ink.h()<step*.10||ink.h()>step*.70||ink.w()<step*.025
                        ||ink.w()>step*.70||ink.w()>1.05*ink.h()||count<3)return null;
                String v=read(api,g,ink,48.0/ink.h(),TessBaseAPI.PageSegMode.PSM_SINGLE_CHAR);
                if(!v.matches("[1-5]")||api.meanConfidence()<72)return null;
                if(result.length()>0)result.append('\n');result.append(SUBJECTS[i]).append('\t').append(v);
            }
            return result.length()==0?null:result.toString();
        }finally{api.recycle();}
    }
}
