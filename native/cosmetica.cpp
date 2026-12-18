#include <jni.h>
#include <android/log.h>
#include <sys/mman.h>
#include <unistd.h>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <string_view>
#include <vector>

#include "zygisk.hpp"
#include <lsplant.hpp>
#include <dobby.h>
#include "xdl.h"

#define LOG_TAG "FAKE256"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

bool g_lsplant_inited = false;
void* g_art = nullptr;

uintptr_t page_size() {
    return static_cast<uintptr_t>(sysconf(_SC_PAGESIZE));
}

void make_rwx(void* p, size_t n) {
    uintptr_t ps = page_size();
    uintptr_t start = reinterpret_cast<uintptr_t>(p) & ~(ps - 1);
    uintptr_t end = (reinterpret_cast<uintptr_t>(p) + n + ps - 1) & ~(ps - 1);
    mprotect(reinterpret_cast<void*>(start), end - start, PROT_READ | PROT_WRITE | PROT_EXEC);
}

void* inline_hooker(void* target, void* hooker) {
    make_rwx(target, 64);
    void* backup = nullptr;
    if (DobbyHook(target, hooker, &backup) == 0) {
        return backup;
    }
    return nullptr;
}

bool inline_unhooker(void* func) {
    return DobbyDestroy(func) == 0;
}

bool init_lsplant(JNIEnv* env) {
    if (g_lsplant_inited) return true;
    g_art = xdl_open("libart.so", XDL_DEFAULT);
    if (!g_art) {
        LOGE("xdl_open libart.so failed");
        return false;
    }
    lsplant::InitInfo info{
        .inline_hooker = inline_hooker,
        .inline_unhooker = inline_unhooker,
        .art_symbol_resolver = [](std::string_view symbol) -> void* {
            std::string s(symbol);
            void* p = xdl_sym(g_art, s.c_str(), nullptr);
            if (!p) p = xdl_dsym(g_art, s.c_str(), nullptr);
            return p;
        },
        .art_symbol_prefix_resolver = [](std::string_view prefix) -> void* {
            std::string s(prefix);
            void* p = xdl_dsym_prefix(g_art, s.c_str(), nullptr);
            if (!p) p = xdl_dsym(g_art, s.c_str(), nullptr);
            if (!p) p = xdl_sym(g_art, s.c_str(), nullptr);
            return p;
        },
    };
    g_lsplant_inited = lsplant::Init(env, info);
    LOGI("lsplant init %s", g_lsplant_inited ? "OK" : "FAILED");
    return g_lsplant_inited;
}

jobject Hooker_doHook(JNIEnv* env, jobject thiz, jobject target, jobject callback) {
    jobject backup = lsplant::Hook(env, target, thiz, callback);
    return backup;
}

bool read_file(const char* path, std::vector<uint8_t>& out) {
    FILE* f = fopen(path, "rb");
    if (!f) return false;
    fseek(f, 0, SEEK_END);
    long sz = ftell(f);
    fseek(f, 0, SEEK_SET);
    if (sz <= 0) {
        fclose(f);
        return false;
    }
    out.resize(static_cast<size_t>(sz));
    size_t n = fread(out.data(), 1, out.size(), f);
    fclose(f);
    return n == out.size();
}

bool setup(JNIEnv* env, int kind) {
    if (!env) return false;
    if (!init_lsplant(env)) return false;

    std::vector<uint8_t> dex;
    const char* dexPath = nullptr;
    const char* candidates[] = {
        "/system/etc/cosmetica/hook.dex",
        "/data/local/tmp/cosmetica/hook.dex",
        "/data/system/cosmetica/hook.dex",
    };
    for (const char* p : candidates) {
        if (read_file(p, dex)) {
            dexPath = p;
            break;
        }
    }
    if (!dexPath) {
        LOGE("dex not found in any candidate path");
        return false;
    }
    LOGI("dex loaded from %s (%zu bytes)", dexPath, dex.size());

    jclass clCls = env->FindClass("java/lang/ClassLoader");
    if (!clCls) {
        LOGE("FindClass ClassLoader failed");
        return false;
    }
    jmethodID sysM = env->GetStaticMethodID(clCls, "getSystemClassLoader", "()Ljava/lang/ClassLoader;");
    jobject parent = env->CallStaticObjectMethod(clCls, sysM);

    void* buf = malloc(dex.size());
    if (!buf) return false;
    memcpy(buf, dex.data(), dex.size());
    jobject bb = env->NewDirectByteBuffer(buf, static_cast<jlong>(dex.size()));
    jclass idl = env->FindClass("dalvik/system/InMemoryDexClassLoader");
    if (!idl) {
        LOGE("FindClass InMemoryDexClassLoader failed");
        return false;
    }
    jmethodID ctor = env->GetMethodID(idl, "<init>", "(Ljava/nio/ByteBuffer;Ljava/lang/ClassLoader;)V");
    jobject loader = env->NewObject(idl, ctor, bb, parent);
    if (!loader) {
        LOGE("InMemoryDexClassLoader creation failed");
        return false;
    }

    jmethodID loadClass = env->GetMethodID(clCls, "loadClass", "(Ljava/lang/String;)Ljava/lang/Class;");
    auto load = [&](const char* name) -> jclass {
        jstring js = env->NewStringUTF(name);
        jclass c = static_cast<jclass>(env->CallObjectMethod(loader, loadClass, js));
        env->DeleteLocalRef(js);
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            return nullptr;
        }
        return c;
    };

    jclass hookerCls = load("it.fake256.cosm.Hooker");
    if (!hookerCls) {
        LOGE("load Hooker failed");
        return false;
    }
    JNINativeMethod nm = {
        const_cast<char*>("doHook"),
        const_cast<char*>("(Ljava/lang/reflect/Method;Ljava/lang/reflect/Method;)Ljava/lang/reflect/Method;"),
        reinterpret_cast<void*>(Hooker_doHook)
    };
    if (env->RegisterNatives(hookerCls, &nm, 1) != 0) {
        LOGE("RegisterNatives doHook failed");
        return false;
    }
    jclass instCls = load("it.fake256.cosm.Installer");
    if (!instCls) {
        LOGE("load Installer failed");
        return false;
    }
    jmethodID earlyM = env->GetStaticMethodID(instCls, "early", "()V");
    env->CallStaticVoidMethod(instCls, earlyM);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        LOGE("Installer.early threw");
        return false;
    }
    LOGI("setup done kind=%d", kind);
    return true;
}

class Cosmetica : public zygisk::ModuleBase {
public:
    void onLoad(zygisk::Api* api, JNIEnv* env) override {
        api_ = api;
        env_ = env;
    }

    void preAppSpecialize(zygisk::AppSpecializeArgs* args) override {
        kind_ = 0;
        if (!args || !args->nice_name || !env_) return;
        const char* n = env_->GetStringUTFChars(args->nice_name, nullptr);
        if (!n) return;
        std::string name(n);
        env_->ReleaseStringUTFChars(args->nice_name, n);
        if (name == "com.android.settings") {
            kind_ = 1;
        } else if (name.rfind("com.miui.securitycenter", 0) == 0) {
            kind_ = 2;
        } else if (name.rfind("com.miui.cleaner", 0) == 0) {
            kind_ = 3;
        }
        if (kind_) LOGI("preAppSpecialize %s kind=%d", name.c_str(), kind_);
    }

    void postAppSpecialize(const zygisk::AppSpecializeArgs* args) override {
        if (!kind_ || !env_) return;
        setup(env_, kind_);
    }

private:
    zygisk::Api* api_ = nullptr;
    JNIEnv* env_ = nullptr;
    int kind_ = 0;
};

}  // namespace

REGISTER_ZYGISK_MODULE(Cosmetica)
