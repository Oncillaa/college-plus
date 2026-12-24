package com.toha.college;

import java.net.URL;
import java.util.List;

public final class AiModelCatalogTest {
    private static void must(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        List<AiModels.Model> a=AiModels.options();must(a.size()==3);
        must(a.get(0).id.equals("qwen05") && a.get(0).name.equals("qwen2.5-0.5b-instruct-q4_k_m.gguf"));
        must(a.get(1).id.equals("qwen15") && a.get(1).name.equals("qwen2.5-1.5b-instruct-q4_k_m.gguf"));
        AiModels.Model m=a.get(2);
        must(m.isQwen3() && m.bytes==2497280256L && m.sha256.equals("7485fe6f11af29433bc51cab58009521f205840f5b4ae3a32fa7f92e8534fdf5"));
        must(m.sourceUrl.equals("https://huggingface.co/Qwen/Qwen3-4B-GGUF/resolve/bc640142c66e1fdd12af0bd68f40445458f3869b/Qwen3-4B-Q4_K_M.gguf"));
        must(AiModels.suggested(8100000000L)==m && AiModels.suggested(6000000000L)==a.get(1) && AiModels.suggested(3999999999L)==a.get(0));
        for(AiModels.Model model:a)must(AiModels.trusted(new URL(model.sourceUrl)));
        System.out.println("Catalog: filenames/IDs retained; 4B pinned size, hash, URL, device tiers and official HTTPS verified");
    }
}
