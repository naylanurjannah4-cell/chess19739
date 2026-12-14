#include <jni.h>
#include <string>
#include "sf_core.h"

extern "C" {

JNIEXPORT void JNICALL
Java_com_enginechess_engine_NativeStockfish_nativeStart(JNIEnv*, jobject) {
    sf_start();
}

JNIEXPORT void JNICALL
Java_com_enginechess_engine_NativeStockfish_nativeSend(JNIEnv* env, jobject, jstring cmd) {
    const char* c = env->GetStringUTFChars(cmd, nullptr);
    sf_send(std::string(c));
    env->ReleaseStringUTFChars(cmd, c);
}

// Mengembalikan null bila tidak ada keluaran dalam timeoutMs.
JNIEXPORT jstring JNICALL
Java_com_enginechess_engine_NativeStockfish_nativeRead(JNIEnv* env, jobject, jint timeoutMs) {
    std::string line;
    if (!sf_read(line, timeoutMs)) return nullptr;
    return env->NewStringUTF(line.c_str());
}

JNIEXPORT void JNICALL
Java_com_enginechess_engine_NativeStockfish_nativeStop(JNIEnv*, jobject) {
    sf_stop();
}

} // extern "C"
