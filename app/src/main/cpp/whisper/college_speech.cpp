// College+ lecture ASR. CPU-only whisper.cpp v1.7.6. Does not log transcripts.
#include <jni.h>
#include "whisper.h"
#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <exception>
#include <fstream>
#include <memory>
#include <stdexcept>
#include <string>
#include <thread>
#include <vector>

namespace {
constexpr int SR = 16000, WINDOW = 27 * SR;
constexpr int64_t MAX_SAMPLES = 90LL * 60 * SR;
void fail(JNIEnv* e,const char* cls,const char* msg) {
    if (e->ExceptionCheck()) return;
    jclass c=e->FindClass(cls);
    if(c){e->ThrowNew(c,msg);e->DeleteLocalRef(c);}
}
std::string path(JNIEnv* e,jbyteArray a) {
    if(!a)throw std::runtime_error("Не выбран файл.");
    jsize n=e->GetArrayLength(a);
    if(n<=0||n>16384)throw std::runtime_error("Некорректный путь к файлу.");
    std::string s(size_t(n),'\0');
    e->GetByteArrayRegion(a,0,n,reinterpret_cast<jbyte*>(&s[0]));
    if(e->ExceptionCheck()||s.find('\0')!=std::string::npos)throw std::runtime_error("Некорректный путь к файлу.");
    return s;
}
struct Bridge {
    JNIEnv* e; jobject sink; jmethodID stop,segment,progress;
    const std::thread::id owner=std::this_thread::get_id();
    std::atomic<bool> cut{false};
    int64_t total=0,base=0; int size=0,delivered=0;
    int pct(int64_t at) const {return int(std::min<int64_t>(99,100*std::clamp<int64_t>(at,0,total)/total));}
    bool stopped() {
        if(cut.load(std::memory_order_relaxed))return true;
        // Never access this thread's local references / JNIEnv from a ggml worker.
        // Pinned upstream checks abort on the owner after every encoder/decoder pass as well.
        if(std::this_thread::get_id()!=owner)return false;
        if(e->ExceptionCheck()){cut.store(true);return true;}
        jboolean val=e->CallBooleanMethod(sink,stop);
        if(e->ExceptionCheck()||val){cut.store(true);return true;}
        return false;
    }
    void report(int64_t at){
        if(!stopped()){e->CallVoidMethod(sink,progress,(jint)pct(at));if(e->ExceptionCheck())cut.store(true);}
    }
};
bool abort_cb(void* u){return static_cast<Bridge*>(u)->stopped();}
void notify_cb(whisper_context*,whisper_state* st,int,void* u){
    auto& b=*static_cast<Bridge*>(u);
    if(std::this_thread::get_id()!=b.owner || b.stopped())return;
    int end=whisper_full_n_segments_from_state(st);
    for(;b.delivered<end && !b.stopped();b.delivered++){
        int i=b.delivered;
        int64_t t0=whisper_full_get_segment_t0_from_state(st,i),t1=whisper_full_get_segment_t1_from_state(st,i);
        const char* text=whisper_full_get_segment_text_from_state(st,i);
        if(!text||!*text)continue;
        size_t length=std::strlen(text);if(length>1024*1024)continue;
        jbyteArray arr=b.e->NewByteArray((jsize)length);if(!arr){b.cut.store(true);return;}
        b.e->SetByteArrayRegion(arr,0,(jsize)length,reinterpret_cast<const jbyte*>(text));
        if(!b.e->ExceptionCheck()){
            int64_t centis=b.base/(SR/100)+std::clamp<int64_t>(t0,0,b.size/(SR/100));
            int p=b.pct(b.base+std::clamp<int64_t>(t1,0,b.size/(SR/100))*(SR/100));
            b.e->CallVoidMethod(b.sink,b.segment,(jlong)centis,arr,(jint)p);
        }
        if(b.e->ExceptionCheck())b.cut.store(true);
        b.e->DeleteLocalRef(arr);
    }
}
void progress_cb(whisper_context*,whisper_state*,int value,void* u){
    auto& b=*static_cast<Bridge*>(u);
    if(std::this_thread::get_id()==b.owner)b.report(b.base+int64_t(b.size)*std::clamp(value,0,100)/100);
}
int split_at(const std::vector<float>& audio,int n){
    // Find a low-energy 80 ms interval within the last five seconds. Resume from its midpoint:
    // windows can reread their tail from disk, but inference never duplicates or omits samples.
    constexpr int block=SR*8/100;
    double best=1e20; int cut=n;
    for(int p=n-5*SR;p+block<=n;p+=block/2){
        double energy=0;for(int j=p;j<p+block;j++)energy+=audio[j]*audio[j];
        if(energy<=best){best=energy;cut=p+block/2;}
    }
    return cut;
}
bool silent(const std::vector<float>& audio,int n){
    // Only skip near silence (-62 dB RMS in every 20 ms window), not generally quiet lectures.
    constexpr int k=SR/50;
    for(int i=0;i<n;i+=k){double energy=0;int end=std::min(n,i+k);
        for(int j=i;j<end;j++)energy+=audio[j]*audio[j];
        if(energy>(end-i)*0.0000005)return false;}
    return true;
}
void quiet_log(ggml_log_level,const char*,void*){}
void transcribe(JNIEnv* e,jbyteArray modelpath,jbyteArray pcpath,jboolean ru,jint threads,jobject sink) {
    const auto model=path(e,modelpath), pcm=path(e,pcpath);
    jclass klass=e->GetObjectClass(sink);if(!klass)return;
    auto stop=e->GetMethodID(klass,"stopped","()Z");
    if(!stop)return;
    auto piece=e->GetMethodID(klass,"segment","(J[BI)V");
    if(!piece)return;
    auto prog=e->GetMethodID(klass,"progress","(I)V");
    e->DeleteLocalRef(klass);if(!prog)return;
    Bridge b{e,sink,stop,piece,prog};
    std::ifstream in(pcm,std::ios::binary|std::ios::ate);
    if(!in)throw std::runtime_error("Не удалось открыть запись.");
    int64_t bytes=in.tellg();
    if(bytes<=0||bytes%2)throw std::runtime_error("Запись пуста или повреждена.");
    if(bytes>MAX_SAMPLES*2)throw std::runtime_error("Максимальная длительность записи: 90 минут.");
    b.total=bytes/2;b.report(0);if(b.stopped())return;
    std::unique_ptr<whisper_context,decltype(&whisper_free)> ctx(nullptr,&whisper_free);
    std::vector<unsigned char> raw(WINDOW*2);std::vector<float> audio(WINDOW);
    whisper_log_set(quiet_log,nullptr);
    auto params=whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads=std::clamp<int>(threads,1,6);params.language=ru?"ru":"en";params.translate=false;
    params.no_context=true;params.print_special=false;params.print_progress=false;
    params.print_realtime=false;params.print_timestamps=false;params.suppress_blank=true;
    params.temperature=0;params.temperature_inc=0;params.greedy.best_of=1;
    params.abort_callback=abort_cb;params.abort_callback_user_data=&b;
    params.new_segment_callback=notify_cb;params.new_segment_callback_user_data=&b;
    params.progress_callback=progress_cb;params.progress_callback_user_data=&b;
    while(b.base<b.total&&!b.stopped()){
        int n=(int)std::min<int64_t>(WINDOW,b.total-b.base);
        in.seekg(b.base*2);in.read(reinterpret_cast<char*>(raw.data()),2*n);
        if(in.gcount()!=2*n)throw std::runtime_error("Не удалось дочитать запись с телефона.");
        for(int i=0;i<n;i++){
            int s=int(raw[2*i])+256*int(raw[2*i+1]);if(s>=32768)s-=65536;audio[i]=s/32768.f;
        }
        b.size=b.base+n<b.total?split_at(audio,n):n;b.delivered=0;
        if(!silent(audio,b.size)){
            if(!ctx){
                auto cp=whisper_context_default_params();cp.use_gpu=false;cp.flash_attn=false;
                ctx.reset(whisper_init_from_file_with_params(model.c_str(),cp));
                if(!ctx)throw std::runtime_error("Не удалось открыть модель речи. Проверь файл и свободную память.");
                if(ru&&!whisper_is_multilingual(ctx.get()))throw std::runtime_error("Нужна многоязычная модель Whisper.");
            }
            if(b.stopped())return;
            // whisper.cpp requires at least 1 s of input. Short final tails are zero-padded.
            int len=std::max(b.size,SR+SR/10);if(len>b.size)std::fill(audio.begin()+b.size,audio.begin()+len,0.f);
            int ret=whisper_full(ctx.get(),params,audio.data(),len);
            if(b.stopped())return;
            if(ret!=0)throw std::runtime_error("Ошибка локального распознавания. Попробуй более лёгкую модель.");
        }
        b.base+=b.size;b.report(b.base);
    }
}
}
extern "C" JNIEXPORT void JNICALL Java_com_toha_college_LocalSpeech_run(JNIEnv* e,jclass,jbyteArray model,
        jbyteArray pcm,jboolean ru,jint threads,jobject sink) {
    try{transcribe(e,model,pcm,ru,threads,sink);}
    catch(const std::bad_alloc&){fail(e,"java/lang/IllegalStateException","Недостаточно памяти для распознавания.");}
    catch(const std::exception& ex){fail(e,"java/io/IOException",ex.what());}
    catch(...){fail(e,"java/lang/IllegalStateException","Не удалось распознать речь.");}
}
