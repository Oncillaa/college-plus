package com.toha.college;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;

/** CPU-only Whisper speech recognition. Call transcribe from a worker, never the main thread. */
public final class LocalSpeech {
    public interface Listener { void onText(String accumulated, int percent); }
    private static final boolean LOADED;
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    static { boolean ok = false; try { System.loadLibrary("college_speech"); ok = true; }
        catch (LinkageError | SecurityException ignored) {} LOADED = ok; }
    private LocalSpeech() {}
    public static boolean supported() { return LOADED; }

    /** Input is signed 16-bit little-endian PCM, 16000 Hz, mono (no file header). */
    public static String transcribe(String modelPath, String pcmPath, String language, int threads,
                                   AtomicBoolean cancelled, Listener listener) throws Exception {
        if (!LOADED) throw new IllegalStateException("Движок распознавания недоступен на этом устройстве.");
        if (cancelled == null) throw new IllegalArgumentException("Не задана отмена.");
        if (!"ru".equals(language) && !"en".equals(language))
            throw new IllegalArgumentException("Выбери русский или английский язык.");
        byte[] model = path(modelPath), pcm = path(pcmPath);
        if (cancelled.get()) throw new CancellationException("Остановлено.");
        if (!BUSY.compareAndSet(false,true)) throw new IllegalStateException("Распознавание уже выполняется.");
        try {
            Sink sink = new Sink(cancelled, listener);
            run(model, pcm, "ru".equals(language), Math.max(1, Math.min(6, threads)), sink);
            if (cancelled.get()) throw new CancellationException("Остановлено.");
            return sink.finish();
        } finally { BUSY.set(false); }
    }
    private static byte[] path(String s) {
        if(s==null || s.isEmpty() || s.indexOf('\0')!=-1) throw new IllegalArgumentException("Не выбран файл.");
        return s.getBytes(StandardCharsets.UTF_8);
    }
    private static native void run(byte[] modelPath, byte[] pcmPath, boolean russian, int threads,
                                   Sink sink) throws Exception;
    // JNI resolves these methods by name; keep these members if R8 is enabled in a future release.
    static final class Sink {
        final AtomicBoolean cancel; final Listener listener; final StringBuilder text = new StringBuilder();
        int last=-1; long lastSec=-1;
        Sink(AtomicBoolean c, Listener l){cancel=c;listener=l;}
        boolean stopped(){return cancel.get();}
        void segment(long centiseconds, byte[] bytes, int pct) {
            String line=new String(bytes,StandardCharsets.UTF_8).trim();
            if(line.isEmpty())return;
            long sec=Math.max(lastSec, Math.max(0,centiseconds/100));lastSec=sec;
            if(text.length()>0)text.append('\n');
            text.append(String.format(Locale.ROOT, sec>=3600 ? "[%d:%02d:%02d] " : "[%02d:%02d] ",
                sec>=3600?sec/3600:sec/60, sec>=3600?(sec/60)%60:sec%60, sec%60)).append(line);
            last=Math.max(last,Math.min(99,pct)); if(listener!=null)listener.onText(text.toString(),last);
        }
        void progress(int pct){if(pct>last){last=pct;if(listener!=null)listener.onText(text.toString(),last);}}
        String finish(){progress(100);return text.toString();}
    }
}
