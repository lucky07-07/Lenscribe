// Acoustic routing only. The classifier never produces a transcript.
#include "io.h"
#include "onnxruntime_c_api.h"
#include <cmath>
#include <algorithm>
#include <memory>
#include <stdexcept>

namespace {
struct Classifier {
    const OrtApi* api=nullptr;
    OrtEnv* env=nullptr;
    OrtSessionOptions* options=nullptr;
    OrtMemoryInfo* cpu=nullptr;
    OrtSession* model=nullptr;
    ~Classifier(){
        if(model)api->ReleaseSession(model);
        if(cpu)api->ReleaseMemoryInfo(cpu);
        if(options)api->ReleaseSessionOptions(options);
        if(env)api->ReleaseEnv(env);
    }
    void check(OrtStatus* status){
        if(status){
            api->ReleaseStatus(status);
            throw std::runtime_error("Language classifier failed");
        }
    }
    void open(const std::string& path){
        api=OrtGetApiBase()->GetApi(ORT_API_VERSION);
        if(!api)throw std::runtime_error("ONNX Runtime API unavailable");
        check(api->CreateEnv(ORT_LOGGING_LEVEL_ERROR,"language",&env));
        check(api->CreateSessionOptions(&options));
        check(api->SetIntraOpNumThreads(options,2));
        check(api->SetInterOpNumThreads(options,1));
        check(api->DisableMemPattern(options));
        check(api->CreateCpuMemoryInfo(OrtArenaAllocator,OrtMemTypeDefault,&cpu));
        check(api->CreateSession(env,path.c_str(),options,&model));
    }
};
struct Run {
    Classifier* owner;
    OrtValue *input=nullptr,*output=nullptr;
    OrtTensorTypeAndShapeInfo* dims=nullptr;
    ~Run(){
        auto a=owner->api;
        if(dims)a->ReleaseTensorTypeAndShapeInfo(dims);
        if(output)a->ReleaseValue(output);
        if(input)a->ReleaseValue(input);
    }
};
}
JNI(jlong) Java_in_brecall_Engine_loadLanguage(JNIEnv* e,jclass,jbyteArray path){
    try{
        auto lid=std::make_unique<Classifier>();
        lid->open(bytes(e,path));
        return (jlong)lid.release();
    }catch(...){failure(e,"Cannot open the offline language classifier");return 0;}
}
JNI(void) Java_in_brecall_Engine_closeLanguage(JNIEnv*,jclass,jlong handle){
    delete (Classifier*)handle;
}
JNI(jfloatArray) Java_in_brecall_Engine_identify(JNIEnv* e,jclass,jlong handle,jfloatArray pcm,jint from,jint count){
    auto* c=(Classifier*)handle;
    if(!c||!pcm||count<12000||count>48000||from<0||from>e->GetArrayLength(pcm)-count)return nullptr;
    try{
        std::vector<float> samples(count);
        e->GetFloatArrayRegion(pcm,from,count,samples.data());
        float peak=.01f;
        for(float x:samples)peak=std::max(peak,std::abs(x));
        for(float& x:samples)x*=.824f/peak;
        const int64_t shape[]={1,count};
        Run run{c};
        auto a=c->api;
        c->check(a->CreateTensorWithDataAsOrtValue(c->cpu,samples.data(),count*sizeof(float),
            shape,2,ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT,&run.input));
        const OrtValue* inputs[]={run.input};
        const char* names[]={"input"};
        const char* outputs[]={"output"};
        c->check(a->Run(c->model,nullptr,names,inputs,1,outputs,1,&run.output));
        c->check(a->GetTensorTypeAndShape(run.output,&run.dims));
        size_t n=0;
        c->check(a->GetTensorShapeElementCount(run.dims,&n));
        if(n!=95)return nullptr;
        float* logits=nullptr;
        c->check(a->GetTensorMutableData(run.output,(void**)&logits));
        float largest=*std::max_element(logits,logits+n);
        double sum=0.;
        for(size_t i=0;i<n;i++)sum+=std::exp(logits[i]-largest);
        // Ordered as English (30), Hindi (4) in lang_dict_95.json.
        float scores[]={(float)(std::exp(logits[30]-largest)/sum),(float)(std::exp(logits[4]-largest)/sum)};
        auto out=e->NewFloatArray(2);
        if(out)e->SetFloatArrayRegion(out,0,2,scores);
        return out;
    }catch(...){return nullptr;} // Uncertain audio goes through the mixed recognizer.
}
