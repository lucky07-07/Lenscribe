#include "io.h"
#ifndef ROUTED_ASR
#include "whisper.h"
#endif
#include <algorithm>
#include <cmath>

#ifndef ROUTED_ASR
JNI(jlong) Java_in_brecall_Engine_loadSpeech(JNIEnv* e,jclass,jbyteArray path) {
    whisper_log_set([](ggml_log_level, const char*, void*){}, nullptr);
    auto p=whisper_context_default_params();
    p.use_gpu=false;
    auto *ctx=whisper_init_from_file_with_params(bytes(e,path).c_str(),p);
    if(!ctx) failure(e,"Whisper could not open this model");
    return (jlong)ctx;
}
JNI(void) Java_in_brecall_Engine_freeSpeech(JNIEnv*,jclass,jlong ctx) {
    if(ctx) whisper_free((whisper_context*)ctx);
}
JNI(jbyteArray) Java_in_brecall_Engine_decode(JNIEnv* e,jclass,jlong handle,jfloatArray audio,
        jint mode,jint threads,jboolean refine,jfloatArray quality) {
    auto ctx=(whisper_context*)handle;
    int n=e->GetArrayLength(audio);
    std::vector<float> data(n+3200,0);
    e->GetFloatArrayRegion(audio,0,n,data.data());
    auto p=whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    p.print_realtime=p.print_progress=p.print_timestamps=p.print_special=false;
    p.n_threads=threads;
    p.language=mode==1?"en":mode==2?"hi":"auto";
    p.translate=false;
    p.no_context=true;
    p.single_segment=true;
    p.no_timestamps=true;
    p.suppress_blank=true;
    p.suppress_nst=true;
    p.temperature_inc=0;
    p.greedy.best_of=1;
    p.max_tokens=std::min(110,12+n/1200);
    p.audio_ctx=refine?0:std::min(1500,((n/320+127)/64)*64);
    if(whisper_full(ctx,p,data.data(),data.size())!=0) {
        failure(e,"ASR decoder failed");
        return nullptr;
    }
    std::string out;
    float sum=0, silence=1;
    int count=0;
    for(int i=0;i<whisper_full_n_segments(ctx);++i) {
        silence=whisper_full_get_segment_no_speech_prob(ctx,i);
        out+=whisper_full_get_segment_text(ctx,i);
        for(int j=0;j<whisper_full_n_tokens(ctx,i);++j) {
            if(whisper_full_get_token_id(ctx,i,j)>=whisper_token_eot(ctx)) continue;
            sum+=whisper_full_get_token_p(ctx,i,j);
            ++count;
        }
    }
    float q[]={count?sum/count:0.f,silence,(float)whisper_full_lang_id(ctx)};
    e->SetFloatArrayRegion(quality,0,3,q);
    return utf8(e,out);
}

#endif
#include "c-api.h"
using Extractor=const SherpaOnnxSpeakerEmbeddingExtractor;
JNI(jlong) Java_in_brecall_Engine_loadVoice(JNIEnv* e,jclass,jbyteArray path) {
    auto file=bytes(e,path);
    SherpaOnnxSpeakerEmbeddingExtractorConfig cfg{file.c_str(),2,0,"cpu"};
    auto model=SherpaOnnxCreateSpeakerEmbeddingExtractor(&cfg);
    if(!model) failure(e,"Speaker model could not load");
    return (jlong)model;
}
JNI(void) Java_in_brecall_Engine_freeVoice(JNIEnv*,jclass,jlong model) {
    if(model) SherpaOnnxDestroySpeakerEmbeddingExtractor((Extractor*)model);
}
JNI(jfloatArray) Java_in_brecall_Engine_embed(JNIEnv* e,jclass,jlong model,jfloatArray audio,jint offset,jint n) {
    auto x=(Extractor*)model;
    auto stream=SherpaOnnxSpeakerEmbeddingExtractorCreateStream(x);
    if(!stream) return nullptr;
    std::vector<float> data(n);
    e->GetFloatArrayRegion(audio,offset,n,data.data());
    SherpaOnnxOnlineStreamAcceptWaveform(stream,16000,data.data(),n);
    SherpaOnnxOnlineStreamInputFinished(stream);
    jfloatArray result=nullptr;
    if(SherpaOnnxSpeakerEmbeddingExtractorIsReady(x,stream)) {
        auto vec=SherpaOnnxSpeakerEmbeddingExtractorComputeEmbedding(x,stream);
        if(vec){
            int dim=SherpaOnnxSpeakerEmbeddingExtractorDim(x);
            result=e->NewFloatArray(dim);
            e->SetFloatArrayRegion(result,0,dim,vec);
            SherpaOnnxSpeakerEmbeddingExtractorDestroyEmbedding(vec);
        }
    }
    SherpaOnnxDestroyOnlineStream(stream);
    return result;
}

struct Streaming {
    const SherpaOnnxOnlineRecognizer *recognizer=nullptr;
    const SherpaOnnxOnlineStream *stream=nullptr;
    ~Streaming(){
        if(stream) SherpaOnnxDestroyOnlineStream(stream);
        if(recognizer) SherpaOnnxDestroyOnlineRecognizer(recognizer);
    }
};
// The Hindi-led profile shares the transducer's input and disposal paths.
static jlong openHindi(JNIEnv* e,const std::string& model,const std::string& vocab) {
    SherpaOnnxOnlineRecognizerConfig cfg{};
    cfg.feat_config.sample_rate=16000;
    cfg.feat_config.feature_dim=80;
    cfg.model_config.zipformer2_ctc.model=model.c_str();
    cfg.model_config.tokens=vocab.c_str();
    cfg.model_config.provider="cpu";
    cfg.model_config.num_threads=3;
    cfg.decoding_method="greedy_search";
    auto *s=new Streaming();
    s->recognizer=SherpaOnnxCreateOnlineRecognizer(&cfg);
    if(!s->recognizer){delete s; failure(e,"Zipformer CTC unavailable");return 0;}
    return (jlong)s;
}
JNI(jlong) Java_in_brecall_Engine_openZip(JNIEnv* e,jclass,jbyteArray dir) {
    const auto base=bytes(e,dir)+"/";
    return openHindi(e,base+"phase3.onnx",base+"phase3.txt");
}
JNI(jlong) Java_in_brecall_Engine_openHindiFiles(JNIEnv* e,jclass,jbyteArray model,jbyteArray vocab){
    return openHindi(e,bytes(e,model),bytes(e,vocab));
}
static jlong openNemo(JNIEnv* e, const std::string& encoder, const std::string& decoder,
                      const std::string& joiner, const std::string& tokens, jint workers) {
    SherpaOnnxOnlineRecognizerConfig cfg{};
    cfg.feat_config.sample_rate=16000;
    cfg.feat_config.feature_dim=80;
    cfg.model_config.transducer.encoder=encoder.c_str();
    cfg.model_config.transducer.decoder=decoder.c_str();
    cfg.model_config.transducer.joiner=joiner.c_str();
    cfg.model_config.tokens=tokens.c_str();
    cfg.model_config.provider="cpu";
    cfg.model_config.num_threads=workers;
    cfg.decoding_method="greedy_search";
    auto *s=new Streaming();
    s->recognizer=SherpaOnnxCreateOnlineRecognizer(&cfg);
    if(!s->recognizer){delete s; failure(e,"Streaming recognizer unavailable");return 0;}
    return (jlong)s;
}
JNI(jlong) Java_in_brecall_Engine_openStreaming(JNIEnv* e,jclass,jbyteArray path,jint workers) {
    auto base=bytes(e,path)+"/";
    return openNemo(e,base+"encoder.int8.onnx",base+"decoder.int8.onnx",
                    base+"joiner.int8.onnx",base+"tokens.txt",workers);
}
JNI(jlong) Java_in_brecall_Engine_openStreamingFiles(JNIEnv* e,jclass,jbyteArray enc,
        jbyteArray dec,jbyteArray join,jbyteArray tok,jint workers) {
    return openNemo(e,bytes(e,enc),bytes(e,dec),bytes(e,join),bytes(e,tok),workers);
}
JNI(jbyteArray) Java_in_brecall_Engine_acceptStreaming(JNIEnv* e,jclass,jlong handle,jfloatArray audio,jint mode,jboolean finish) {
    auto s=(Streaming*)handle;
    if(!s->stream) {
        s->stream=SherpaOnnxCreateOnlineStream(s->recognizer);
        if(!s->stream){failure(e,"Stream creation failed");return nullptr;}
        if(mode)SherpaOnnxOnlineStreamSetOption(s->stream,"language",mode==1?"en":"hi");
    }
    int n=e->GetArrayLength(audio);
    std::vector<float> data(n+(finish?14800:0),0);
    if(n>0)e->GetFloatArrayRegion(audio,0,n,data.data());
    SherpaOnnxOnlineStreamAcceptWaveform(s->stream,16000,data.data(),data.size());
    if(finish)SherpaOnnxOnlineStreamInputFinished(s->stream);
    while(SherpaOnnxIsOnlineStreamReady(s->recognizer,s->stream))
        SherpaOnnxDecodeOnlineStream(s->recognizer,s->stream);
    auto result=SherpaOnnxGetOnlineStreamResult(s->recognizer,s->stream);
    std::string text;
    if(result) {
        if(result->text)text=result->text;
        SherpaOnnxDestroyOnlineRecognizerResult(result);
    }
    if(finish){SherpaOnnxDestroyOnlineStream(s->stream);s->stream=nullptr;}
    return utf8(e,text);
}
JNI(void) Java_in_brecall_Engine_closeStreaming(JNIEnv*,jclass,jlong handle){
    delete (Streaming*)handle;
}

// One detector per engine, used only by the active capture or recovery worker.
struct SpeechGate {
    const SherpaOnnxVoiceActivityDetector *model;
    float block[512];
    int used=0;
    bool active=false;
};
JNI(jlong) Java_in_brecall_Engine_openGate(JNIEnv *e,jclass,jbyteArray path) {
    auto file=bytes(e,path);
    SherpaOnnxVadModelConfig cfg{};
    cfg.silero_vad={file.c_str(),.36f,.12f,.064f,512,12.f};
    cfg.num_threads=1;
    cfg.provider="cpu";
    cfg.sample_rate=16000;
    auto *vad=SherpaOnnxCreateVoiceActivityDetector(&cfg,20);
    if(!vad){failure(e,"Cannot initialize local speech detector");return 0;}
    return (jlong)new SpeechGate{vad};
}
JNI(jboolean) Java_in_brecall_Engine_detect(JNIEnv *e,jclass,jlong ptr,jshortArray frame){
    auto *g=(SpeechGate*)ptr;
    if(!g)return false;
    if(!frame){
        SherpaOnnxVoiceActivityDetectorReset(g->model);
        g->used=0;g->active=false;return false;
    }
    if(e->GetArrayLength(frame)!=320){failure(e,"Invalid detector frame");return false;}
    jshort block[320];
    e->GetShortArrayRegion(frame,0,320,block);
    for(auto sample:block){
        g->block[g->used++]=sample/32768.f;
        if(g->used==512){
            SherpaOnnxVoiceActivityDetectorAcceptWaveform(g->model,g->block,512);
            g->used=0;
            g->active=SherpaOnnxVoiceActivityDetectorDetected(g->model)!=0;
            while(!SherpaOnnxVoiceActivityDetectorEmpty(g->model))
                SherpaOnnxVoiceActivityDetectorPop(g->model);
        }
    }
    return g->active;
}
JNI(void) Java_in_brecall_Engine_closeGate(JNIEnv*,jclass,jlong ptr){
    auto *g=(SpeechGate*)ptr;
    if(g){SherpaOnnxDestroyVoiceActivityDetector(g->model);delete g;}
}
