package com.toha.college;

import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;

/** Optional real JNI smoke for the exact official 4B GGUF. No downloading and no logging of internal drafts. */
public final class LocalAiQwen3Smoke {
    public static void main(String[] args)throws Exception{
        if(args.length!=1)throw new IllegalArgumentException("Pass the local, verified Qwen3 4B GGUF filename");
        File f=new File(args[0]);AiModels.Model model=AiModels.options().get(2);
        if(!f.isFile()||f.length()!=model.bytes)throw new IllegalArgumentException("Wrong file size");
        if(!LocalAi.supported())throw new IllegalStateException("Compile/load matching libcollege_ai first");
        AiStudyPrompts.Prompt p=AiStudyPrompts.make("homework","За билет заплатили 28 рублей и ещё 14 рублей. Сколько рублей истрачено всего?");
        String raw=LocalAi.generate(f.getAbsolutePath(),p.system,AiStudyPrompts.forDirectAnswer(p.user,true),704,2560,4,new AtomicBoolean(),null);
        String answer=AiStudyPrompts.finalText(raw);
        if(answer.isEmpty()||answer.contains("<think")||answer.contains("</think")||!answer.contains("42"))
            throw new AssertionError("Expected a visible answer containing the correct total; no draft logged.");
        System.out.println("Qwen3 native inference: nonempty final answer, correct simple sum, no thinking tags.");
    }
}
