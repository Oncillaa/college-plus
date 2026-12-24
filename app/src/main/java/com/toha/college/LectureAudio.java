package com.toha.college;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Raw signed little-endian PCM. Keeping one format avoids resampling and a second copy for ASR. */
final class LectureAudio {
    static final int RATE=16000, BYTES_PER_SEC=32000, LIMIT_SEC=90*60;
    private static final long FREE_FLOOR=8L*1024*1024;
    interface Tick { void update(long seconds); }
    private LectureAudio(){}
    static AudioRecord open(File dir) throws IOException {
        if(dir.getUsableSpace()<FREE_FLOOR+BYTES_PER_SEC*5)throw new IOException("Недостаточно места для записи.");
        int n=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
        if(n<=0)throw new IOException("Микрофон не поддерживает запись 16 кГц.");
        AudioRecord r=new AudioRecord(MediaRecorder.AudioSource.MIC,RATE,AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,Math.max(8192,n*2));
        boolean ok=false;
        try{
            if(r.getState()!=AudioRecord.STATE_INITIALIZED)throw new IOException("Микрофон недоступен.");
            r.startRecording();
            if(r.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException("Не удалось включить микрофон.");
            ok=true;return r;
        }finally{if(!ok)r.release();}
    }
    static void stop(AudioRecord r){if(r!=null)try{r.stop();}catch(RuntimeException ignored){}}
    // Called after open(), on a background worker; onPause synchronously stops the same AudioRecord.
    static boolean capture(AudioRecord r, File dest, AtomicBoolean stop, Tick tick) throws Exception {
        long count=0,last=-1,limit=(long)LIMIT_SEC*BYTES_PER_SEC;
        short[] samples=new short[1600];byte[] out=new byte[samples.length*2];
        try(BufferedOutputStream stream=new BufferedOutputStream(new FileOutputStream(dest),8192)){
            while(!stop.get()&&count<limit){
                int got=r.read(samples,0,(int)Math.min(samples.length,(limit-count)/2),AudioRecord.READ_BLOCKING);
                if(got<0){if(stop.get())break;throw new IOException("Запись прервана микрофоном.");}
                if(got==0){Thread.sleep(12);continue;}
                for(int i=0;i<got;i++){out[i*2]=(byte)samples[i];out[i*2+1]=(byte)(samples[i]>>8);}
                stream.write(out,0,got*2);count+=got*2;
                long sec=count/BYTES_PER_SEC;
                if(sec!=last){last=sec;tick.update(sec);if(sec%5==0 && dest.getParentFile().getUsableSpace()<FREE_FLOOR)throw new IOException("Место заканчивается. Записанная часть сохранена.");}
            }
        }finally{stop(r);r.release();if(dest.exists()&&dest.length()<2)dest.delete();}
        return count>=limit;
    }
    static void play(File file, AtomicBoolean stop, Tick tick) throws Exception{
        int n=AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
        if(n<=0)throw new IOException("Аудиовыход недоступен.");
        AudioTrack track=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(Math.max(4096,n*2)).setTransferMode(AudioTrack.MODE_STREAM).build();
        try(BufferedInputStream in=new BufferedInputStream(new FileInputStream(file))){
            if(track.getState()!=AudioTrack.STATE_INITIALIZED)throw new IOException("Аудиовыход недоступен.");
            if(stop.get())return;track.play();byte[] b=new byte[3200];long total=0,last=-1;int got;
            while(!stop.get()&&(got=in.read(b))!=-1)for(int i=0;i<got && !stop.get();){
                int wrote=track.write(b,i,got-i,AudioTrack.WRITE_NON_BLOCKING);
                if(wrote<0)throw new IOException("Ошибка воспроизведения.");if(wrote==0){Thread.sleep(12);continue;}i+=wrote;total+=wrote;
                long s=(track.getPlaybackHeadPosition()&0xffffffffL)/RATE;if(s!=last){last=s;tick.update(s);}
            }
            long deadline=android.os.SystemClock.elapsedRealtime()+2000;
            while(!stop.get() && (track.getPlaybackHeadPosition()&0xffffffffL)<total/2 && android.os.SystemClock.elapsedRealtime()<deadline)Thread.sleep(20);
        }finally{try{track.pause();track.flush();}catch(RuntimeException ignored){} track.release();}
    }
}
