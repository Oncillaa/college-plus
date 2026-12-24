package com.toha.college;
import java.util.concurrent.atomic.AtomicBoolean;
/** Host check of production prompt, real GGUF output, and strict card importer. */
public final class LocalAiQuizSmoke {
  public static void main(String[] args) throws Exception {
    AiStudyPrompts.Prompt p=AiStudyPrompts.make(AiStudyPrompts.QUIZ,
      "Вода замерзает при 0 °C. Вода кипит при 100 °C при нормальном давлении. Твёрдое состояние воды называют льдом. В газообразном состоянии воду называют паром.",3);
    String out=LocalAi.generate(args[0],p.system,p.user,420,2048,3,new AtomicBoolean(),null);
    int parsed=AiStudyPrompts.parseQuiz(out,3).size();
    System.out.println("Parsed="+parsed+"\n"+out);
    if(parsed!=3)throw new AssertionError("quiz format requires manual review");
  }
}
