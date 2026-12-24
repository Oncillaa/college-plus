package com.toha.college;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.*;
/** Run on a JVM using the host JNI build or on Android in an instrumentation harness. */
public final class LocalAiSmoke {
  static void check(boolean b,String why){ if(!b)throw new AssertionError(why); }
  public static void main(String[] args) throws Exception {
    check(LocalAi.supported(),"JNI unavailable");
    String path=args[0];
    String emoji="Р🙂";
    byte[] b=emoji.getBytes(StandardCharsets.UTF_8);
    for(int i=0;i<=b.length;i++){
      byte[] p=java.util.Arrays.copyOf(b,i);
      int expected=i<2?0:i<6?2:6;
      check(LocalAi.Sink.completePrefix(p)==expected,"broken UTF-8 prefix "+i);
    }
    AtomicInteger count=new AtomicInteger();
    AtomicReference<String> previous=new AtomicReference<>("");
    String prompt = "Конспект: Вода при нормальном атмосферном давлении замерзает при 0 °C и кипит при 100 °C. При замерзании вода превращается в лёд. Кратко перечисли обе температуры по-русски.";
    long start=System.nanoTime();
    String s=LocalAi.generate(path,"Отвечай кратко по-русски. Используй только сведения из текста.",prompt,110,1024,3,new AtomicBoolean(),part->{
      check(part.startsWith(previous.get()),"non-monotonic stream");
      check(!part.contains("�"),"broken UTF-8");
      previous.set(part); count.incrementAndGet();
    });
    check(!s.isEmpty()&&count.get()>0&&s.equals(previous.get()),"stream disagreement");
    check(s.contains("100")&&s.contains("0")&&s.matches("(?s).*[А-Яа-яЁё].*"),"missing temperatures/Russian in: "+s);
    System.out.printf("PASS summary (%.2fs; %d callbacks): %s%n",(System.nanoTime()-start)/1e9,count.get(),s);
    if(args.length>1&&args[1].equals("short")) return;
    AtomicBoolean cancel = new AtomicBoolean();
    try { LocalAi.generate(path,"Пиши на русском.","Напиши список из ста городов.",120,1024,2,cancel,part->cancel.set(true)); throw new AssertionError("cancel omitted"); }
    catch(CancellationException ok) { System.out.println("PASS in-stream cancellation"); }
    try { LocalAi.generate(path,"Пиши на русском.","математика ".repeat(2000),120,512,2,new AtomicBoolean(),null); throw new AssertionError("no context overflow"); }
    catch(IllegalStateException ok) { check(ok.getMessage().contains("части"),"unexpected overflow: "+ok); System.out.println("PASS token limit"); }
    // Inputs with ChatML boundaries are escaped before reaching the official chat template.
    try { LocalAi.generate("/missing.gguf","","проверка",10,512,1,new AtomicBoolean(),null); throw new AssertionError("missing model accepted"); }
    catch(IllegalStateException ok) { System.out.println("PASS missing model"); }
  }
}
