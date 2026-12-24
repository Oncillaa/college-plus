package com.toha.college;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.net.URL;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;

/** Fixed public Qwen artifacts only. User input and homework are never used in a request.
 * All installs run on an explicit UI action and on a worker thread. */
public final class AiModels {
    private AiModels() {}
    public interface Progress { void update(long done, long total); }

    public static final class Model {
        public final String id, label, name, sha256, sourceUrl;
        public final long bytes;
        private final AtomicBoolean busy = new AtomicBoolean(false);
        private Model(String id,String label,String repo,String filename,String revision,long bytes,String hash) {
            this.id=id;this.label=label;this.bytes=bytes;this.sha256=hash;this.name=filename;
            sourceUrl="https://huggingface.co/Qwen/"+repo+"/resolve/"+revision+"/"+filename;
        }
        public boolean isQwen3(){return "qwen34".equals(id);}
    }
    private static final List<Model> MODELS = Collections.unmodifiableList(Arrays.asList(
        new Model("qwen05","Qwen2.5 0.5B","Qwen2.5-0.5B-Instruct-GGUF","qwen2.5-0.5b-instruct-q4_k_m.gguf","9217f5db79a29953eb74d5343926648285ec7e67",491400032L,"74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db"),
        new Model("qwen15","Qwen2.5 1.5B","Qwen2.5-1.5B-Instruct-GGUF","qwen2.5-1.5b-instruct-q4_k_m.gguf","91cad51170dc346986eccefdc2dd33a9da36ead9",1117320736L,"6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e"),
        // Qwen's Apache-2.0 release. Immutable LFS pointer: Qwen/Qwen3-4B-GGUF/raw/<revision>/<filename>.
        new Model("qwen34","Qwen3 4B","Qwen3-4B-GGUF","Qwen3-4B-Q4_K_M.gguf","bc640142c66e1fdd12af0bd68f40445458f3869b",2497280256L,"7485fe6f11af29433bc51cab58009521f205840f5b4ae3a32fa7f92e8534fdf5")));
    /** Rough tier by total physical memory, not a guarantee of inference speed or available headroom. */
    static Model suggested(long totalRam){return MODELS.get(totalRam>=7500000000L?2:totalRam>=5000000000L?1:0);}

    public static List<Model> options() { return MODELS; }
    public static File file(Context ctx, Model model) {
        return new File(new File(ctx.getNoBackupFilesDir(), "college-ai"),model.name);
    }
    /** Only this class installs completed, verified files in app-private storage (no backup). */
    private static File marker(File f,Model m) { return new File(f.getParentFile(),m.name+".ok-"+m.sha256); }
    public static boolean installed(Context ctx, Model m) {
        File f=file(ctx,m);
        return f.isFile() && f.length()==m.bytes && marker(f,m).isFile();
    }
    private static void check(AtomicBoolean cancel) throws InterruptedIOException {
        if (cancel.get() || Thread.currentThread().isInterrupted())
            throw new InterruptedIOException("Операция отменена");
    }
    private interface Source { InputStream open() throws IOException; }
    public static void download(Context ctx, Model m, AtomicBoolean cancel, Progress p) throws IOException {
        install(ctx, m, cancel, p, () -> openOfficial(m,cancel));
    }
    public static void importModel(Context ctx, Model m, Uri uri, AtomicBoolean cancel, Progress p) throws IOException {
        if (uri==null || !"content".equalsIgnoreCase(uri.getScheme()))
            throw new IOException("Выбери GGUF через системное окно «Файлы».");
        install(ctx,m,cancel,p,() -> {
            InputStream s=ctx.getContentResolver().openInputStream(uri);
            if (s==null) throw new IOException("Не удалось открыть выбранный файл.");
            return s;
        });
    }
    private static void install(Context ctx, Model m, AtomicBoolean cancel, Progress p, Source src) throws IOException {
        if (!m.busy.compareAndSet(false,true)) throw new IOException("Модель уже загружается.");
        try {
            check(cancel);
            if (installed(ctx,m)) { if(p!=null)p.update(m.bytes,m.bytes); return; }
            File target=file(ctx,m), dir=target.getParentFile();
            if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) throw new IOException("Не удаётся открыть хранилище приложения.");
            File part=new File(dir,m.name+".part");
            // One model-specific transfer per process. Recover abandoned partials after a process kill.
            Files.deleteIfExists(part.toPath());
            File verified=marker(target,m);
            // Drop old/orphaned artifacts and tiny proof marker before creating a new file.
            Files.deleteIfExists(verified.toPath());
            Files.deleteIfExists(target.toPath());
            if (dir.getUsableSpace() < m.bytes+32L*1024*1024)
                throw new IOException("Мало места. Для модели нужно свободно не менее "+((m.bytes+32L*1024*1024+999999)/1000000)+" МБ.");
            try {
                check(cancel);
                try(InputStream in=src.open()) {
                    receive(in,part,m.bytes,m.sha256,cancel,p);
                }
                check(cancel);
                // Both files live on the same local filesystem; never expose or run a partial.
                Files.move(part.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                // Empty file creation is atomic. Marker name includes the exact trusted SHA.
                Files.createFile(verified.toPath());
                if(p!=null)p.update(m.bytes,m.bytes);
            } finally { Files.deleteIfExists(part.toPath()); }
        } finally { m.busy.set(false); }
    }

    /** Package-private for deterministic tests using small fixtures. */
    static void receive(InputStream in, File part, long bytes, String expectedHash, AtomicBoolean cancel, Progress p) throws IOException {
        MessageDigest sha;
        try {sha=MessageDigest.getInstance("SHA-256");} catch(NoSuchAlgorithmException e){throw new IOException(e);}
        long done=0, last=System.nanoTime(); byte[] buf=new byte[128*1024];
        if(p!=null)p.update(0,bytes);
        try(FileOutputStream dst=new FileOutputStream(part)) {
            while(true){
                check(cancel); int n=in.read(buf);
                if(n==-1) break;
                if(n==0) throw new IOException("Ошибка чтения файла модели.");
                check(cancel);
                if(n>bytes-done)throw new IOException("Размер файла не совпадает с выбранной моделью.");
                dst.write(buf,0,n); sha.update(buf,0,n); done+=n;
                long now=System.nanoTime();
                if(p!=null && done<bytes && now-last>=150000000L){p.update(done,bytes);last=now;}
            }
            if(done!=bytes)throw new EOFException("Файл неполный. Попробуй ещё раз.");
            if(!expectedHash.equals(hex(sha.digest())))throw new IOException("Контрольная сумма SHA-256 не совпадает: нужен оригинальный GGUF выбранной модели. Файл не установлен.");
            dst.getFD().sync();
        }
    }
    private static String hex(byte[] b){
        char[] result=new char[b.length*2];String digits="0123456789abcdef";
        for(int i=0;i<b.length;i++){int v=b[i]&255;result[i*2]=digits.charAt(v>>>4);result[i*2+1]=digits.charAt(v&15);}
        return new String(result);
    }
    static boolean trusted(URL u) {
        String h=u.getHost().toLowerCase(Locale.ROOT);
        return "https".equalsIgnoreCase(u.getProtocol()) && u.getUserInfo()==null &&
            (u.getPort()==-1 || u.getPort()==443) &&
            (h.equals("huggingface.co")||h.endsWith(".huggingface.co")||h.equals("hf.co")||h.endsWith(".hf.co"));
    }
    private static InputStream openOfficial(Model m, AtomicBoolean cancel) throws IOException {
        URL url=new URL(m.sourceUrl);
        for(int hop=0;hop<=6;hop++){
            check(cancel);
            if(!trusted(url))throw new IOException("Ссылка ведёт не на официальный HTTPS-сервер модели.");
            HttpsURLConnection cn=(HttpsURLConnection)url.openConnection();
            boolean returnBody=false;
            try {
                cn.setInstanceFollowRedirects(false);cn.setUseCaches(false);
                cn.setConnectTimeout(15000);cn.setReadTimeout(15000);
                cn.setRequestProperty("Accept-Encoding","identity");
                cn.setRequestMethod("GET");
                int code=cn.getResponseCode();
                if(code==301||code==302||code==303||code==307||code==308){
                    String location=cn.getHeaderField("Location");
                    if(location==null)throw new IOException("Сервер не вернул адрес файла.");
                    url=new URL(url,location); continue;
                }
                if(code!=200)throw new IOException("Сервер моделей недоступен (HTTP "+code+"). Можно импортировать GGUF из файла.");
                long len=cn.getContentLengthLong();
                if(len>=0 && len!=m.bytes)throw new IOException("Сервер вернул файл неправильного размера.");
                InputStream stream=cn.getInputStream();
                InputStream result=new FilterInputStream(stream) {
                    @Override public void close() throws IOException { try{super.close();}finally{cn.disconnect();} }
                };
                returnBody=true; return result;
            } finally {if(!returnBody)cn.disconnect();}
        }
        throw new IOException("Слишком много перенаправлений при загрузке модели.");
    }
}
