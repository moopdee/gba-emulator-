#include <jni.h>
#include <string>
#include <vector>
#include <fstream>
#include <android/log.h>
#include <android/native_window_jni.h>
#include <dlfcn.h>

#include "libretro.h"

#define LOG_TAG "LibretroJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Globals
static ANativeWindow *native_window;
static int16_t input_state[16] = {0};

// Libretro function pointers
static void *libretro_handle;

void (*g_retro_init)(void);
void (*g_retro_deinit)(void);
unsigned (*g_retro_api_version)(void);
void (*g_retro_get_system_info)(struct retro_system_info *info);
void (*g_retro_get_system_av_info)(struct retro_system_av_info *info);
void (*g_retro_set_controller_port_device)(unsigned port, unsigned device);
void (*g_retro_reset)(void);
void (*g_retro_run)(void);
bool (*g_retro_load_game)(const struct retro_game_info *game);
void (*g_retro_unload_game)(void);
size_t (*g_retro_serialize_size)(void);
bool (*g_retro_serialize)(void *data, size_t size);
bool (*g_retro_unserialize)(const void *data, size_t size);

void (*g_retro_set_environment)(retro_environment_t cb);
void (*g_retro_set_video_refresh)(retro_video_refresh_t cb);
void (*g_retro_set_audio_sample)(retro_audio_sample_t cb);
void (*g_retro_set_audio_sample_batch)(retro_audio_sample_batch_t cb);
void (*g_retro_set_input_poll)(retro_input_poll_t cb);
void (*g_retro_set_input_state)(retro_input_state_t cb);

#define LOAD_SYM(V, S) do { \
    if (!((*(void**)&V) = dlsym(libretro_handle, S))) { \
        LOGE("Failed to load symbol: %s", S); \
        return JNI_FALSE; \
    } \
} while (0)

// Callbacks
void callback_video_refresh(const void *data, unsigned width, unsigned height, size_t pitch) {
    if (!native_window || !data) return;

    ANativeWindow_Buffer buffer;
    if (ANativeWindow_lock(native_window, &buffer, nullptr) < 0) {
        LOGE("Failed to lock native window");
        return;
    }

    const uint16_t *input_pixels = (const uint16_t *)data;
    uint16_t *output_pixels = (uint16_t *)buffer.bits;

    float x_ratio = (float)width / (float)buffer.width;
    float y_ratio = (float)height / (float)buffer.height;

    for (int y = 0; y < buffer.height; y++) {
        for (int x = 0; x < buffer.width; x++) {
            int src_x = (int)(x * x_ratio);
            int src_y = (int)(y * y_ratio);
            output_pixels[y * buffer.stride + x] = input_pixels[src_y * (pitch / 2) + src_x];
        }
    }

    ANativeWindow_unlockAndPost(native_window);
}

void callback_audio_sample(int16_t left, int16_t right) {}

size_t callback_audio_sample_batch(const int16_t *data, size_t frames) { return frames; }

void callback_input_poll() {}

int16_t callback_input_state(unsigned port, unsigned device, unsigned index, unsigned id) {
    if (port == 0 && device == RETRO_DEVICE_JOYPAD && id < 16) {
        return input_state[id];
    }
    return 0;
}

bool callback_environment(unsigned cmd, void *data) {
    switch (cmd) {
        case RETRO_ENVIRONMENT_GET_LOG_INTERFACE:
            break;
        case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT: {
            auto *format = (const enum retro_pixel_format *) data;
            if (*format == RETRO_PIXEL_FORMAT_RGB565) {
                LOGI("Core requested RGB565 pixel format, which is supported.");
                return true;
            }
            LOGE("Core requested an unsupported pixel format.");
            return false;
        }
        default:
            return false;
    }
    return false;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_gba2_LibretroWrapper_nativeSetButtonState(JNIEnv *env, jobject thiz, jint port, jint button, jboolean is_pressed) {
    if (port == 0 && button < 16) {
        input_state[button] = is_pressed ? 1 : 0;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_gba2_LibretroWrapper_nativeSetSurface(JNIEnv *env, jobject thiz, jobject surface) {
    if (native_window) {
        ANativeWindow_release(native_window);
    }
    native_window = ANativeWindow_fromSurface(env, surface);
    LOGI("Surface set.");
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_gba2_LibretroWrapper_nativeInit(JNIEnv *env, jobject thiz) {
    LOGI("Attempting to load core: libretro.so");
    libretro_handle = dlopen("libretro.so", RTLD_LAZY);

    if (!libretro_handle) {
        LOGE("Failed to load libretro core: %s", dlerror());
        return JNI_FALSE;
    }

    LOGI("Core loaded successfully. Loading symbols...");

    LOAD_SYM(g_retro_init, "retro_init");
    LOAD_SYM(g_retro_deinit, "retro_deinit");
    LOAD_SYM(g_retro_api_version, "retro_api_version");
    LOAD_SYM(g_retro_get_system_info, "retro_get_system_info");
    LOAD_SYM(g_retro_get_system_av_info, "retro_get_system_av_info");
    LOAD_SYM(g_retro_set_controller_port_device, "retro_set_controller_port_device");
    LOAD_SYM(g_retro_reset, "retro_reset");
    LOAD_SYM(g_retro_run, "retro_run");
    LOAD_SYM(g_retro_load_game, "retro_load_game");
    LOAD_SYM(g_retro_unload_game, "retro_unload_game");
    LOAD_SYM(g_retro_serialize_size, "retro_serialize_size");
    LOAD_SYM(g_retro_serialize, "retro_serialize");
    LOAD_SYM(g_retro_unserialize, "retro_unserialize");
    LOAD_SYM(g_retro_set_environment, "retro_set_environment");
    LOAD_SYM(g_retro_set_video_refresh, "retro_set_video_refresh");
    LOAD_SYM(g_retro_set_audio_sample, "retro_set_audio_sample");
    LOAD_SYM(g_retro_set_audio_sample_batch, "retro_set_audio_sample_batch");
    LOAD_SYM(g_retro_set_input_poll, "retro_set_input_poll");
    LOAD_SYM(g_retro_set_input_state, "retro_set_input_state");

    LOGI("All symbols loaded successfully.");

    g_retro_set_environment(callback_environment);
    g_retro_init();

    g_retro_set_video_refresh(callback_video_refresh);
    g_retro_set_audio_sample(callback_audio_sample);
    g_retro_set_audio_sample_batch(callback_audio_sample_batch);
    g_retro_set_input_poll(callback_input_poll);
    g_retro_set_input_state(callback_input_state);

    LOGI("Libretro core initialized.");
    return JNI_TRUE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_gba2_LibretroWrapper_nativeLoadRom(JNIEnv *env, jobject thiz, jstring rom_path) {
    if (!g_retro_load_game) return JNI_FALSE;
    const char *rom_path_str = env->GetStringUTFChars(rom_path, 0);
    struct retro_game_info game = { rom_path_str, nullptr, 0, nullptr };
    bool result = g_retro_load_game(&game);
    env->ReleaseStringUTFChars(rom_path, rom_path_str);
    if(result) LOGI("ROM loaded.");
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_gba2_LibretroWrapper_nativeRunFrame(JNIEnv *env, jobject thiz) {
    if (g_retro_run) g_retro_run();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_gba2_LibretroWrapper_nativeSaveState(JNIEnv *env, jobject thiz, jstring path) {
    if (!g_retro_serialize_size || !g_retro_serialize) return JNI_FALSE;
    const char *path_str = env->GetStringUTFChars(path, 0);
    size_t size = g_retro_serialize_size();
    if (size == 0) return JNI_FALSE;

    std::vector<uint8_t> buffer(size);
    if (!g_retro_serialize(buffer.data(), size)) {
        env->ReleaseStringUTFChars(path, path_str);
        return JNI_FALSE;
    }

    std::ofstream file(path_str, std::ios::binary);
    if (!file.is_open()) {
        env->ReleaseStringUTFChars(path, path_str);
        return JNI_FALSE;
    }
    file.write((char*)buffer.data(), size);
    file.close();
    env->ReleaseStringUTFChars(path, path_str);
    LOGI("Saved state to %s", path_str);
    return JNI_TRUE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_gba2_LibretroWrapper_nativeLoadState(JNIEnv *env, jobject thiz, jstring path) {
    if (!g_retro_unserialize) return JNI_FALSE;
    const char *path_str = env->GetStringUTFChars(path, 0);
    std::ifstream file(path_str, std::ios::binary | std::ios::ate);
    if (!file.is_open()) {
        env->ReleaseStringUTFChars(path, path_str);
        return JNI_FALSE;
    }

    std::streamsize size = file.tellg();
    file.seekg(0, std::ios::beg);
    std::vector<char> buffer(size);
    if (!file.read(buffer.data(), size)) {
        env->ReleaseStringUTFChars(path, path_str);
        return JNI_FALSE;
    }

    bool result = g_retro_unserialize(buffer.data(), size);
    env->ReleaseStringUTFChars(path, path_str);
    if(result) LOGI("Loaded state from %s", path_str);
    return result;
}
