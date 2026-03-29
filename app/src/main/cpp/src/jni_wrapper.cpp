#include <jni.h>
#include <android/log.h>
#include <memory>
#include "audio_capturer.h"

#define LOG_TAG "JNI_AudioCapturer"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Global audio capturer instance (simple singleton - in production use better design)
static std::unique_ptr<AudioCapturer> g_capturer;
static JavaVM* g_jvm = nullptr;

// Helper to attach thread to JVM
thread_local JNIEnv* g_thread_env = nullptr;

JNIEnv* get_jni_env() {
    if (g_thread_env != nullptr) {
        return g_thread_env;
    }
    if (g_jvm == nullptr) {
        return nullptr;
    }
    int status = g_jvm->GetEnv((void**)&g_thread_env, JNI_VERSION_1_6);
    if (status == JNI_EDETACHED) {
        if (g_jvm->AttachCurrentThread(&g_thread_env, nullptr) != 0) {
            return nullptr;
        }
    }
    return g_thread_env;
}

// JNI_OnLoad: called when native library is loaded
extern "C" jint JNI_OnLoad(JavaVM* vm, void* reserved) {
    g_jvm = vm;
    LOGI("JNI_OnLoad called, JVM attached");
    return JNI_VERSION_1_6;
}

// JNI_OnUnload: called when native library is unloaded
extern "C" void JNI_OnUnload(JavaVM* vm, void* reserved) {
    g_capturer.reset();
    g_jvm = nullptr;
    LOGI("JNI_OnUnload called");
}

// Native function: initialize audio capturer
extern "C" JNIEXPORT jboolean JNICALL
Java_com_voiprecorderroot_nativebridge_NativeAudioCapturer_nativeInitialize(
        JNIEnv* env, jobject thiz, jstring session_id) {
    
    LOGI("nativeInitialize called");
    
    const char* cpp_session_id = env->GetStringUTFChars(session_id, nullptr);
    if (cpp_session_id == nullptr) {
        LOGE("Failed to get session ID string");
        return JNI_FALSE;
    }

    try {
        if (!g_capturer) {
            g_capturer = std::make_unique<AudioCapturer>();
        }

        bool result = g_capturer->initialize(cpp_session_id);
        env->ReleaseStringUTFChars(session_id, cpp_session_id);
        
        LOGI("nativeInitialize result: %d", result ? 1 : 0);
        return result ? JNI_TRUE : JNI_FALSE;

    } catch (const std::exception& e) {
        LOGE("Exception in nativeInitialize: %s", e.what());
        env->ReleaseStringUTFChars(session_id, cpp_session_id);
        return JNI_FALSE;
    }
}

// Native function: start audio capture
extern "C" JNIEXPORT jboolean JNICALL
Java_com_voiprecorderroot_nativebridge_NativeAudioCapturer_nativeStart(
        JNIEnv* env, jobject thiz) {
    
    LOGI("nativeStart called");
    
    try {
        if (!g_capturer) {
            LOGE("Capturer not initialized");
            return JNI_FALSE;
        }

        bool result = g_capturer->start();
        LOGI("nativeStart result: %d", result ? 1 : 0);
        return result ? JNI_TRUE : JNI_FALSE;

    } catch (const std::exception& e) {
        LOGE("Exception in nativeStart: %s", e.what());
        return JNI_FALSE;
    }
}

// Native function: read audio frame
extern "C" JNIEXPORT jint JNICALL
Java_com_voiprecorderroot_nativebridge_NativeAudioCapturer_nativeReadFrame(
        JNIEnv* env, jobject thiz, jbyteArray buffer) {
    
    if (buffer == nullptr) {
        LOGE("Buffer is null");
        return -1;
    }

    try {
        if (!g_capturer) {
            LOGE("Capturer not initialized");
            return -1;
        }

        jbyte* native_buffer = env->GetByteArrayElements(buffer, nullptr);
        if (native_buffer == nullptr) {
            LOGE("Failed to get byte array elements");
            return -1;
        }

        jsize buffer_size = env->GetArrayLength(buffer);
        int bytes_read = g_capturer->read_frame(
            reinterpret_cast<uint8_t*>(native_buffer),
            static_cast<int>(buffer_size)
        );

        env->ReleaseByteArrayElements(buffer, native_buffer, 0);
        return bytes_read;

    } catch (const std::exception& e) {
        LOGE("Exception in nativeReadFrame: %s", e.what());
        return -1;
    }
}

// Native function: stop audio capture
extern "C" JNIEXPORT void JNICALL
Java_com_voiprecorderroot_nativebridge_NativeAudioCapturer_nativeStop(
        JNIEnv* env, jobject thiz) {
    
    LOGI("nativeStop called");
    
    try {
        if (g_capturer) {
            g_capturer->stop();
        }
    } catch (const std::exception& e) {
        LOGE("Exception in nativeStop: %s", e.what());
    }
}

// Native function: get backend name
extern "C" JNIEXPORT jstring JNICALL
Java_com_voiprecorderroot_nativebridge_NativeAudioCapturer_nativeGetBackendName(
        JNIEnv* env, jobject thiz) {
    
    try {
        if (!g_capturer) {
            return env->NewStringUTF("native-not-initialized");
        }

        const char* name = g_capturer->get_backend_name();
        return env->NewStringUTF(name);

    } catch (const std::exception& e) {
        LOGE("Exception in nativeGetBackendName: %s", e.what());
        return env->NewStringUTF("native-error");
    }
}

// Native function: get error message
extern "C" JNIEXPORT jstring JNICALL
Java_com_voiprecorderroot_nativebridge_NativeAudioCapturer_nativeGetErrorMessage(
        JNIEnv* env, jobject thiz) {
    
    try {
        if (!g_capturer) {
            return env->NewStringUTF("Capturer not initialized");
        }

        const char* message = g_capturer->get_error_message();
        return env->NewStringUTF(message);

    } catch (const std::exception& e) {
        LOGE("Exception in nativeGetErrorMessage: %s", e.what());
        return env->NewStringUTF("JNI error");
    }
}

// Native function: check if running
extern "C" JNIEXPORT jboolean JNICALL
Java_com_voiprecorderroot_nativebridge_NativeAudioCapturer_nativeIsRunning(
        JNIEnv* env, jobject thiz) {
    
    try {
        if (!g_capturer) {
            return JNI_FALSE;
        }

        return g_capturer->is_running() ? JNI_TRUE : JNI_FALSE;

    } catch (const std::exception& e) {
        LOGE("Exception in nativeIsRunning: %s", e.what());
        return JNI_FALSE;
    }
}

// Native function: cleanup and release resources
extern "C" JNIEXPORT void JNICALL
Java_com_voiprecorderroot_nativebridge_NativeAudioCapturer_nativeCleanup(
        JNIEnv* env, jobject thiz) {
    
    LOGI("nativeCleanup called");
    
    try {
        if (g_capturer) {
            g_capturer->stop();
            g_capturer.reset();
        }
    } catch (const std::exception& e) {
        LOGE("Exception in nativeCleanup: %s", e.what());
    }
}
