package com.toha.college;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
public class SpeechJniSmoke {
 public static void main(String[] args) throws Exception {
   if(!LocalSpeech.supported())throw new AssertionError("library not loaded");
   String model=args[0], pcm=args[1], mode=args[2], language=args.length>3?args[3]:"ru";
   long start=System.nanoTime();AtomicBoolean c=new AtomicBoolean();int[] prev={-1,0,0};
   if(mode.equals("cancel")){Thread t=new Thread(()->{try{Thread.sleep(400);}catch(Exception e){}c.set(true);});t.setDaemon(true);t.start();}
   try{
    String result=LocalSpeech.transcribe(model,pcm,language,3,c,(txt,pct)->{
      if(pct<prev[0]||pct<0||pct>100||txt.length()<prev[2]||txt.indexOf('\ufffd')!=-1)throw new AssertionError("bad callback");
      prev[0]=pct;prev[1]++;prev[2]=txt.length();
    });
    if(mode.equals("cancel")||mode.equals("bad")||prev[0]!=100||prev[1]<2)throw new AssertionError("unexpected success/callback");
    if(mode.equals("silence")!=result.isEmpty())throw new AssertionError("wrong silence result");
    System.out.println("OK "+mode+" "+prev[1]+" callbacks "+Math.round((System.nanoTime()-start)/1e6)+"ms");System.out.println(result);
   }catch(CancellationException x){if(!mode.equals("cancel")||prev[0]==100)throw x;System.out.println("OK cancellation "+Math.round((System.nanoTime()-start)/1e6)+"ms");}
   catch(java.io.IOException x){if(!mode.equals("bad"))throw x;System.out.println("OK invalid PCM: "+x.getMessage());}
 }
}
