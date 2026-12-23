#pragma once
#include <jni.h>
#include <string>
#include <vector>
static std::string bytes(JNIEnv* e, jbyteArray data) {
    std::string s(e->GetArrayLength(data), '\0');
    e->GetByteArrayRegion(data,0,s.size(),(jbyte*)s.data());
    return s;
}
static jbyteArray utf8(JNIEnv* e, const std::string& s) {
    auto a=e->NewByteArray(s.size());
    e->SetByteArrayRegion(a,0,s.size(),(const jbyte*)s.data());
    return a;
}
static void failure(JNIEnv* e, const char* message) {
    e->ThrowNew(e->FindClass("java/lang/IllegalStateException"),message);
}
#define JNI(name) extern "C" JNIEXPORT name JNICALL
