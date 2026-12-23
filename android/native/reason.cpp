#include "io.h"
#include "llama.h"
#include "apk_gguf.h"
#include <algorithm>
#include <chrono>
#include <memory>
#include <atomic>

struct Planner {
    llama_model *model=nullptr;
    llama_context *ctx=nullptr;
    ~Planner(){ if(ctx) llama_free(ctx); if(model) llama_model_free(model); }
};

static jlong openReason(JNIEnv* e,jbyteArray path) {
    llama_log_set([](ggml_log_level, const char*, void*){}, nullptr);
    llama_backend_init();
    auto obj=std::make_unique<Planner>();
    auto m=llama_model_default_params();
    m.n_gpu_layers=0;
    m.use_mmap=true;
    obj->model=llama_model_load_from_file(bytes(e,path).c_str(),m);
    if(obj->model) {
        auto c=llama_context_default_params();
        c.n_ctx=2048;
        c.n_batch=256;
        c.n_ubatch=128;
        c.n_threads=c.n_threads_batch=3;
        obj->ctx=llama_init_from_model(obj->model,c);
    }
    if(!obj->ctx) {
        failure(e,"Could not open this model");
        return 0;
    }
    return (jlong)obj.release();
}
JNI(jlong) Java_in_brecall_Engine_loadReason(JNIEnv* e,jclass,jbyteArray path) {
    return openReason(e,path);
}
JNI(jlong) Java_in_brecall_Engine_loadReasonAsset(JNIEnv* e,jclass,jbyteArray apk,jlong offset,jlong length) {
    if(offset<=0 || offset%16384 || length<=0) {
        failure(e,"Invalid GGUF asset location");
        return 0;
    }
    recall::LoadingAsset range{size_t(offset),size_t(length)};
    return openReason(e,apk);
}
JNI(void) Java_in_brecall_Engine_freeReason(JNIEnv*,jclass,jlong handle) {
    delete (Planner*)handle;
}

JNI(jbyteArray) Java_in_brecall_Engine_run(JNIEnv* e,jclass,jlong handle,
        jbyteArray in,jbyteArray rules,jint limit,jintArray stats,jobject priority) {
    using Clock=std::chrono::steady_clock;
    auto start=Clock::now();
    auto& planner=*(Planner*)handle;
    auto ctx=planner.ctx;
    const auto *v=llama_model_get_vocab(planner.model);
    std::string q=bytes(e,in), grammar=bytes(e,rules);
    std::vector<llama_token> tokens(2048);
    int n=llama_tokenize(v,q.data(),q.size(),tokens.data(),tokens.size(),false,true);
    if(n<=0 || n+limit>2048) {
        failure(e,"Context budget exceeded");
        return nullptr;
    }
    auto *chain=llama_sampler_chain_init(llama_sampler_chain_default_params());
    std::unique_ptr<llama_sampler,decltype(&llama_sampler_free)> cleanup(chain,llama_sampler_free);
    if(!grammar.empty()){
        auto *guard=llama_sampler_init_grammar(v,grammar.c_str(),"root");
        if(!guard){ failure(e,"Invalid grammar"); return nullptr; }
        llama_sampler_chain_add(chain,guard);
    }
    llama_sampler_chain_add(chain,llama_sampler_init_greedy());
    llama_memory_clear(llama_get_memory(ctx),true);
    jmethodID threads=e->GetMethodID(e->GetObjectClass(priority),"threads","()I");
    int workers=-1;
    auto decode=[&](llama_token* ids,int count) {
        int desired=e->CallIntMethod(priority,threads);
        if(desired<=0){failure(e,"Interrupted");return false;}
        if(workers!=desired) {
            workers=desired;
            llama_set_n_threads(ctx,workers,workers);
        }
        if(llama_decode(ctx,llama_batch_get_one(ids,count))!=0) {
            failure(e,"Language decoder failed");
            return false;
        }
        return true;
    };
    for(int i=0;i<n;i+=128)
        if(!decode(tokens.data()+i,std::min(128,n-i))) return nullptr;
    auto ready=Clock::now();
    std::string out;
    int count=0;
    for(;count<limit;++count) {
        auto token=llama_sampler_sample(chain,ctx,-1);
        if(llama_vocab_is_eog(v,token)) break;
        char buf[512];
        int len=llama_token_to_piece(v,token,buf,sizeof(buf),0,false);
        if(len<0){failure(e,"Token too long");return nullptr;}
        out.append(buf,len);
        if(!decode(&token,1)) return nullptr;
    }
    auto millis=[](auto d){return int(std::chrono::duration_cast<std::chrono::milliseconds>(d).count());};
    jint metrics[]={n,count,millis(ready-start),millis(Clock::now()-ready)};
    e->SetIntArrayRegion(stats,0,4,metrics);
    return utf8(e,out);
}
