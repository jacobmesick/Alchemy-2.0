// spoutbridge - tiny JNI bridge so Java apps (Alchemy) can publish a Spout sender.
// Uses the official Spout SDK (SpoutDX, BSD licence) - https://github.com/leadedge/Spout2
#include <jni.h>
#include <string>
#include "SpoutDX.h"

extern "C" {

// long create(String senderName)
JNIEXPORT jlong JNICALL Java_org_alchemy_spout_SpoutBridge_create(JNIEnv* env, jclass, jstring jname) {
    spoutDX* s = new spoutDX();
    if (!s->OpenDirectX11()) { delete s; return 0; }
    const char* name = env->GetStringUTFChars(jname, nullptr);
    s->SetSenderName(name);
    env->ReleaseStringUTFChars(jname, name);
    return reinterpret_cast<jlong>(s);
}

// boolean send(long handle, int[] argbPixels, int width, int height)
// Java ARGB ints are stored little-endian as B,G,R,A bytes = DXGI BGRA, so no conversion.
JNIEXPORT jboolean JNICALL Java_org_alchemy_spout_SpoutBridge_send(JNIEnv* env, jclass, jlong h, jintArray pixels, jint w, jint hgt) {
    spoutDX* s = reinterpret_cast<spoutDX*>(h);
    if (!s || !pixels) return JNI_FALSE;
    if (env->GetArrayLength(pixels) < w * hgt) return JNI_FALSE;
    void* data = env->GetPrimitiveArrayCritical(pixels, nullptr);
    bool ok = s->SendImage(static_cast<const unsigned char*>(data), (unsigned)w, (unsigned)hgt);
    env->ReleasePrimitiveArrayCritical(pixels, data, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

// void rename(long handle, String newName)
JNIEXPORT void JNICALL Java_org_alchemy_spout_SpoutBridge_rename(JNIEnv* env, jclass, jlong h, jstring jname) {
    spoutDX* s = reinterpret_cast<spoutDX*>(h);
    if (!s) return;
    s->ReleaseSender();
    const char* name = env->GetStringUTFChars(jname, nullptr);
    s->SetSenderName(name);
    env->ReleaseStringUTFChars(jname, name);
}

// void release(long handle)
JNIEXPORT void JNICALL Java_org_alchemy_spout_SpoutBridge_release(JNIEnv*, jclass, jlong h) {
    spoutDX* s = reinterpret_cast<spoutDX*>(h);
    if (!s) return;
    s->ReleaseSender();
    s->CloseDirectX11();
    delete s;
}

// ---------------------------------------------------------------- receiving

// long rxCreate(String senderName)  - "" = the active sender
JNIEXPORT jlong JNICALL Java_org_alchemy_spout_SpoutBridge_rxCreate(JNIEnv* env, jclass, jstring jname) {
    spoutDX* s = new spoutDX();
    if (!s->OpenDirectX11()) { delete s; return 0; }
    const char* name = env->GetStringUTFChars(jname, nullptr);
    if (name && name[0]) s->SetReceiverName(name);
    env->ReleaseStringUTFChars(jname, name);
    return reinterpret_cast<jlong>(s);
}

// int rxReceive(long handle, int[] pixels, int width, int height)
// 0 = nothing (no sender), 1 = new frame in pixels, 2 = size changed (ask rxWidth/rxHeight, reallocate)
// Pixels come back as BGRA bytes = Java ARGB ints on little-endian.
JNIEXPORT jint JNICALL Java_org_alchemy_spout_SpoutBridge_rxReceive(JNIEnv* env, jclass, jlong h, jintArray pixels, jint w, jint hgt) {
    spoutDX* s = reinterpret_cast<spoutDX*>(h);
    if (!s || !pixels) return 0;
    if (env->GetArrayLength(pixels) < w * hgt) return 2;
    void* data = env->GetPrimitiveArrayCritical(pixels, nullptr);
    bool ok = s->ReceiveImage(static_cast<unsigned char*>(data), (unsigned)w, (unsigned)hgt, false, false);
    env->ReleasePrimitiveArrayCritical(pixels, data, 0);
    if (!ok) return 0;
    if (s->IsUpdated()) return 2;
    if (!s->IsConnected()) return 0;
    return s->IsFrameNew() ? 1 : 3;   // 3 = connected, no new frame
}

JNIEXPORT jint JNICALL Java_org_alchemy_spout_SpoutBridge_rxWidth(JNIEnv*, jclass, jlong h) {
    spoutDX* s = reinterpret_cast<spoutDX*>(h);
    return s ? (jint)s->GetSenderWidth() : 0;
}

JNIEXPORT jint JNICALL Java_org_alchemy_spout_SpoutBridge_rxHeight(JNIEnv*, jclass, jlong h) {
    spoutDX* s = reinterpret_cast<spoutDX*>(h);
    return s ? (jint)s->GetSenderHeight() : 0;
}

// String rxSenderName(long handle) - the sender actually connected
JNIEXPORT jstring JNICALL Java_org_alchemy_spout_SpoutBridge_rxSenderName(JNIEnv* env, jclass, jlong h) {
    spoutDX* s = reinterpret_cast<spoutDX*>(h);
    const char* n = s ? s->GetSenderName() : "";
    return env->NewStringUTF(n ? n : "");
}

// String[] senders(long handle) - every Spout sender running on this computer
JNIEXPORT jobjectArray JNICALL Java_org_alchemy_spout_SpoutBridge_senders(JNIEnv* env, jclass, jlong h) {
    spoutDX* s = reinterpret_cast<spoutDX*>(h);
    int n = s ? s->GetSenderCount() : 0;
    jobjectArray arr = env->NewObjectArray(n, env->FindClass("java/lang/String"), nullptr);
    char name[256];
    for (int i = 0; i < n; i++) {
        name[0] = 0;
        if (s->GetSender(i, name, 256)) env->SetObjectArrayElement(arr, i, env->NewStringUTF(name));
        else env->SetObjectArrayElement(arr, i, env->NewStringUTF(""));
    }
    return arr;
}

JNIEXPORT void JNICALL Java_org_alchemy_spout_SpoutBridge_rxRelease(JNIEnv*, jclass, jlong h) {
    spoutDX* s = reinterpret_cast<spoutDX*>(h);
    if (!s) return;
    s->ReleaseReceiver();
    s->CloseDirectX11();
    delete s;
}

} // extern "C"
