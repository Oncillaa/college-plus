package com.toha.college;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.ImageDecoder;
import android.os.Build;
import android.media.ExifInterface;
import com.googlecode.tesseract.android.TessBaseAPI;
import java.io.*;

/** The only OCR inputs are a locally staged selected image and bundled language weights. */
final class ScanOcr {
    static final long IMAGE_LIMIT=40L*1024*1024;
    static File models(Context c)throws IOException{
        File base=new File(c.getFilesDir(),"ocr-4.1.0");File d=new File(base,"tessdata");
        synchronized(ScanOcr.class){
            if(!d.isDirectory()&&!d.mkdirs())throw new IOException();
            for(String l:new String[]{"rus","eng"}){
                String file=l+".traineddata";File dest=new File(d,file);
                long expected=l.equals("rus")?3861738L:4113088L;
                if(dest.isFile()&&dest.length()==expected)continue;
                File tmp=File.createTempFile("model",".tmp",d);
                try{try(InputStream in=c.getAssets().open("ocr/"+file);OutputStream out=new FileOutputStream(tmp)){copy(in,out,15L*1024*1024);}if(tmp.length()!=expected||!tmp.renameTo(dest))throw new IOException("model copy");}
                finally{if(tmp.exists())tmp.delete();}
            }
        }
        return base;
    }
    static void copy(InputStream in,OutputStream out,long limit)throws IOException{
        long n=0;byte[] b=new byte[32768];int k;
        while((k=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();n+=k;if(n>limit)throw new IOException("large");out.write(b,0,k);}
        if(n==0)throw new IOException("empty");
    }
    private static long imagePixels(){return Runtime.getRuntime().maxMemory()<180L*1024*1024?3_200_000L:5_000_000L;}
    private static double reduction(int w,int h){
        return Math.max(1.0,Math.max(Math.max(w,h)/3200.0,Math.sqrt((double)w*h/imagePixels())));
    }
    static Bitmap load(File f,int turns)throws IOException {
        OcrPage.check(); int rotation=((turns%4)+4)%4;
        // ImageDecoder decodes to the requested dimensions directly AND applies all EXIF
        // orientations (including mirrored selfies). Don't apply EXIF again afterward.
        Bitmap raw;Matrix m=new Matrix();
        if(Build.VERSION.SDK_INT>=28){
            try{
                raw=ImageDecoder.decodeBitmap(ImageDecoder.createSource(f),(d,info,src)->{
                    int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                    if(w<1||h<1||w>100000||h>100000)throw new IllegalArgumentException("dimensions");
                    double down=reduction(w,h);
                    d.setTargetSize(Math.max(1,(int)Math.round(w/down)),Math.max(1,(int)Math.round(h/down)));
                    d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
            }catch(IllegalArgumentException e){throw new IOException("image",e);}
        }else{
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),opts);
            int w=opts.outWidth,h=opts.outHeight;
            if(w<=0||h<=0||w>100000||h>100000)throw new IOException("image");
            double down=reduction(w,h);int sample=1;while(sample*2<=down)sample*=2;
            // Do not halve resolution unnecessarily on a 12MP phone photo; JPEG subsampling
            // and density rescaling retain the requested final letter size.
            opts.inJustDecodeBounds=false;opts.inSampleSize=sample;opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
            opts.inDensity=10000;opts.inTargetDensity=(int)Math.round(10000.0*sample/down);opts.inScaled=opts.inDensity!=opts.inTargetDensity;
            raw=BitmapFactory.decodeFile(f.getPath(),opts);if(raw==null)throw new IOException("image");
            int orient=1;try{orient=new ExifInterface(f.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);}catch(IOException ignored){}
            switch(orient){case 2:m.setScale(-1,1);break;case 3:m.setRotate(180);break;case 4:m.setScale(1,-1);break;
                case 5:m.setRotate(90);m.postScale(-1,1);break;case 6:m.setRotate(90);break;case 7:m.setRotate(-90);m.postScale(-1,1);break;case 8:m.setRotate(-90);break;default:break;}
        }
        m.postRotate(90f*rotation);if(m.isIdentity())return raw;
        try{Bitmap fixed=Bitmap.createBitmap(raw,0,0,raw.getWidth(),raw.getHeight(),m,true);if(fixed!=raw)raw.recycle();return fixed;}
        catch(RuntimeException|OutOfMemoryError e){raw.recycle();throw e;}
    }

    /** Confidence is Tesseract's word estimate, not the percentage of characters that are right. */
    public static final class Result {
        public final String text,strategy,warning;
        public final int confidence;
        Result(String t,int c,String s,String w){text=t;confidence=c;strategy=s;warning=w;}
    }
    private static OcrPage plane(Bitmap image,int mode)throws IOException{
        if(image==null||image.isRecycled())throw new IOException("Изображение недоступно. Открой фото снова.");
        Bitmap src=image,temp=null;int w=src.getWidth(),h=src.getHeight();
        try{
            double down=reduction(w,h);
            if(down>1.015){temp=Bitmap.createScaledBitmap(src,Math.max(1,(int)Math.round(w/down)),Math.max(1,(int)Math.round(h/down)),true);src=temp;}
            if(Build.VERSION.SDK_INT>=26&&src.getConfig()==Bitmap.Config.HARDWARE){
                Bitmap cpu=src.copy(Bitmap.Config.ARGB_8888,false);
                if(cpu==null)throw new IOException("Не удалось прочитать пиксели изображения.");
                if(temp!=null&&temp!=image)temp.recycle();temp=cpu;src=cpu;
            }
            w=src.getWidth();h=src.getHeight();byte[] g=new byte[w*h];int band=Math.min(24,h);int[] colors=new int[w*band];
            for(int y=0;y<h;y+=band){
                OcrPage.check();int rows=Math.min(band,h-y);src.getPixels(colors,0,w,0,y,w,rows);
                for(int i=0,k=y*w;i<rows*w;i++,k++){
                    int p=colors[i],alpha=p>>>24,val=(77*((p>>>16)&255)+150*((p>>>8)&255)+29*(p&255)+128)>>8;
                    g[k]=(byte)(alpha==255?val:(val*alpha+(255-alpha)*255+127)/255);
                }
            }
            return new OcrPage(w,h,g).uplift(mode);
        }finally{if(temp!=null&&temp!=image&&!temp.isRecycled())temp.recycle();}
    }

    private static final int AUTO=TessBaseAPI.PageSegMode.PSM_AUTO,BLOCK=TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK,
        SPARSE=TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT,LINE=TessBaseAPI.PageSegMode.PSM_SINGLE_LINE;
    private static final class Candidate{
        final String text,desc;final int confidence,words,meaningful,lines;final double quality;
        Candidate(String s,String label,int conf,int[] word){
            text=s;desc=label;confidence=s.isEmpty()?0:Math.max(0,Math.min(100,conf));int valid=0,spaces=0,punct=0;
            for(int i=0;i<s.length();i++){char ch=s.charAt(i);if(Character.isLetterOrDigit(ch))valid++;else if(Character.isWhitespace(ch))spaces++;else punct++;}
            meaningful=valid;int nonBlank=0;boolean inLine=false;
            for(int i=0;i<s.length();i++){char ch=s.charAt(i);if(ch=='\n'){inLine=false;}else if(!Character.isWhitespace(ch)&&!inLine){inLine=true;nonBlank++;}}
            lines=nonBlank;int count=0,weak=0;if(word!=null)for(int v:word)if(v>=0){count++;if(v<40)weak++;}
            words=count;double weakFraction=count==0?0:weak/(double)count;
            quality=s.isEmpty()?-1000:confidence+Math.min(16,3.8*Math.log1p(valid))+Math.min(5,Math.log1p(spaces))-
                9*weakFraction-14*Math.max(0,punct/(double)Math.max(1,valid+punct)-.27)-(valid<2?20:0);
        }
        boolean usable(int mode,int bands){
            boolean partial=mode==0&&bands>=5&&lines*2+1<bands;
            return !partial&&confidence>=83&&meaningful>=(mode==3?2:mode==2?7:16);
        }
    }
    private static Candidate pass(TessBaseAPI api,OcrPage pg,int seg,String label)throws IOException{
        OcrPage.check();api.clear();api.setPageSegMode(seg);api.setImage(pg.a,pg.w,pg.h,1,pg.w);
        String s=api.getUTF8Text();OcrPage.check();s=s==null?"":s.trim();
        if(s.length()>230000)throw new IOException("Слишком много текста. Выбери одну страницу или фрагмент.");
        return new Candidate(s,label,s.isEmpty()?0:api.meanConfidence(),s.isEmpty()?null:api.wordConfidences());
    }
    private static Candidate better(Candidate current,Candidate other){
        if(other.text.isEmpty())return current;if(current.text.isEmpty())return other;
        // A confident page number should not displace a readable paragraph.
        if(current.meaningful>=16&&other.meaningful*4L<current.meaningful&&current.confidence>=50)return current;
        if(other.meaningful>=16&&current.meaningful*4L<other.meaningful&&other.confidence>=50)return other;
        return other.quality>current.quality+1?other:current;
    }
    static String recognize(Context c,Bitmap image)throws IOException{return recognizeDetailed(c,image,0).text;}

    /** 0: automatic page; 1: a paragraph; 2: separated labels/notation; 3: one cropped line. */
    public static Result recognizeDetailed(Context c,Bitmap image,int mode)throws IOException{
        if(mode<0||mode>3)mode=0;
        OcrPage.check();File base=models(c);final Thread owner=Thread.currentThread();final TessBaseAPI[] live={null};
        TessBaseAPI api=null;
        try{
            OcrPage original=plane(image,mode);
            OcrPage enhanced=original.enhance();double tilt=enhanced.skew();
            OcrPage page=enhanced.deskew(tilt);boolean corrected=page!=enhanced;
            if(!corrected)tilt=0;enhanced=null;
            if(mode==3)page=page.border(12);
            api=new TessBaseAPI(progress->{TessBaseAPI active=live[0];if(owner.isInterrupted()&&active!=null)active.stop();});
            live[0]=api;OcrPage.check();
            if(!api.init(base.getAbsolutePath(),"rus+eng",TessBaseAPI.OEM_LSTM_ONLY))throw new IOException("Не удалось открыть языки распознавания.");
            api.setVariable("user_defined_dpi","300");
            boolean wide=page.w/(double)page.h>4.5;
            int first=mode==1?BLOCK:mode==2?SPARSE:mode==3?LINE:AUTO;
            String name=first==BLOCK?"Абзац":first==SPARSE?"Подписи":first==LINE?"Строка":"Страница";
            int bands=mode==0?page.likelyLines():0;
            Candidate best=pass(api,page,first,name+" · выровненный свет");
            if(!best.usable(mode,bands)){
                // Keep native retries bounded. Original tonal information is useful for diagrams,
                // antialiased screenshots and fine fractions lost by a binary interpretation.
                int alt=mode!=0?first:wide?LINE:best.meaningful>=25?BLOCK:SPARSE;
                OcrPage untouched=original.deskew(tilt);if(mode==3||alt==LINE)untouched=untouched.border(12);
                best=better(best,pass(api,untouched,alt,"Исходные полутона"));
                if(!best.usable(mode,bands)&&(best.confidence<68||best.meaningful<4||mode==0&&best.lines*2+1<bands)){
                    int last=mode!=0?first:wide?LINE:alt==SPARSE?BLOCK:SPARSE;
                    best=better(best,pass(api,page.binary(),last,"Локальный чёрно-белый фильтр"));
                }
            }
            String warning=best.text.isEmpty()?"Текст не найден. Выбери один фрагмент, проверь поворот и освещение.":
                best.confidence<65?"Низкая уверенность: сверь строки с фото перед сохранением.":"";
            if(mode==2&&!best.text.isEmpty())warning+=(warning.isEmpty()?"":" ")+"Формулы, индексы и знаки нужно сверить вручную.";
            return new Result(best.text,best.confidence,best.desc+(corrected?" · исправлен наклон":""),warning);
        }catch(OutOfMemoryError e){throw new IOException("Недостаточно памяти. Выбери меньший фрагмент страницы.",e);}
        catch(LinkageError e){throw new IOException("Локальный модуль распознавания не загрузился.",e);}
        finally{live[0]=null;if(api!=null)api.recycle();}
    }
}
