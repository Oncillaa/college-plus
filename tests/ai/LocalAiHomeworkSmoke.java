package com.toha.college;
import java.util.concurrent.atomic.AtomicBoolean;
/** Real-model homework sanity check; more demanding tasks still require student review. */
public final class LocalAiHomeworkSmoke {
 public static void main(String[] args) throws Exception {
   AiStudyPrompts.Prompt p=AiStudyPrompts.make(AiStudyPrompts.HOMEWORK,"Реши уравнение: x + 3 = 7. Сделай проверку подстановкой.");
   String out=LocalAi.generate(args[0],p.system,p.user,240,2048,3,new AtomicBoolean(),null);
   System.out.println(out);
   if(!out.contains("4")||!out.matches("(?s).*[А-Яа-яЁё].*")) throw new AssertionError("homework output missing expected 4/Russian");
 }
}
