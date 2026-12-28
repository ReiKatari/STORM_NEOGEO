#ifdef ANDROID

#include <jni.h>
#include <android/native_window_jni.h>
#include "storm_neogeo_core.h"
#include "storm_postprocess.hpp"
#include "storm_adpf.hpp"
#include "storm_cpu_policy.hpp"
#include <algorithm>
#include <atomic>
#include <chrono>
#include <cstdio>
#include <cstring>
#include <string>
#include <vector>

namespace storm { std::string vk_last_driver_info(); }

namespace storm {
bool android_audio_start(StormNeogeoContext* ctx);
void android_audio_stop();
void android_audio_pause(bool paused);
void android_audio_set_latency_ms(int latency_ms);
void android_audio_poll_pending_buffer();

bool gles_init(const std::string& shader_source);
void gles_resize(int w, int h);
void gles_set_rotation(int deg);
void gles_render(const uint32_t* rgba, int w, int h, int vp_x, int vp_y, int vp_w, int vp_h,
                 int display_mode, float ghosting, float cc_strength, bool is_grayscale, bool integer_scaling);
void gles_destroy();
std::string gles_get_version_string();
void gles_set_cache_dir(const std::string& cache_dir);

bool librashader_is_available();
std::string librashader_status();
void librashader_set_preset(const std::string& path);

bool vk_probe_info(std::string& out_device_name,
                   std::string& out_device_api_ver,
                   std::string& out_instance_api_ver,
                   const std::string& custom_driver_path = "",
                   const std::string& native_lib_dir = "",
                   const std::string& tmp_dir = "");
bool vk_probe_support(std::string& device_name);
bool vk_init(ANativeWindow* window,
             const std::string& custom_driver_path,
             const std::string& native_lib_dir,
             const std::string& tmp_dir);
void vk_resize(int w, int h);
bool vk_render(const uint32_t* rgba, int w, int h, int vp_x, int vp_y, int vp_w, int vp_h,
               int display_mode, int rotation_deg,
               float ghosting = 0.0f, float cc_strength = 0.0f,
               bool is_grayscale = false, bool integer_scaling = false);
void vk_destroy();
std::string vk_device_name();
void vk_set_cache_dir(const std::string& cache_dir);
}

static std::atomic<bool> g_pin_big_cores{true};
static std::atomic<bool> g_adpf_enabled{true};
static std::atomic<uint32_t> g_thread_policy_gen{1};

static jstring safe_new_string_utf(JNIEnv* env, const char* src) {
    if (!src) return env->NewStringUTF("");
    std::string clean;
    const unsigned char* s = reinterpret_cast<const unsigned char*>(src);
    clean.reserve(std::strlen(src));
    while (*s) {
        unsigned char c = *s;
        if (c < 0x80u) {
            clean.push_back(static_cast<char>(c));
            ++s;
        } else if ((c & 0xE0u) == 0xC0u) {
            if (c >= 0xC2u && c <= 0xDFu && (s[1] & 0xC0u) == 0x80u) {
                clean.push_back(static_cast<char>(s[0]));
                clean.push_back(static_cast<char>(s[1]));
                s += 2;
            } else {
                clean.push_back('?');
                ++s;
            }
        } else if ((c & 0xF0u) == 0xE0u) {
            bool ok = (s[1] & 0xC0u) == 0x80u && (s[2] & 0xC0u) == 0x80u;
            if (ok && c == 0xE0u && s[1] < 0xA0u) ok = false;
            if (ok && c == 0xEDu && s[1] > 0x9Fu) ok = false;
            if (ok) {
                clean.push_back(static_cast<char>(s[0]));
                clean.push_back(static_cast<char>(s[1]));
                clean.push_back(static_cast<char>(s[2]));
                s += 3;
            } else {
                clean.push_back('?');
                ++s;
            }
        } else if ((c & 0xF8u) == 0xF0u) {
            bool ok = (c <= 0xF4u) &&
                      (s[1] & 0xC0u) == 0x80u &&
                      (s[2] & 0xC0u) == 0x80u &&
                      (s[3] & 0xC0u) == 0x80u;
            if (ok && c == 0xF0u && s[1] < 0x90u) ok = false;
            if (ok && c == 0xF4u && s[1] > 0x8Fu) ok = false;
            if (ok) {
                clean.push_back(static_cast<char>(s[0]));
                clean.push_back(static_cast<char>(s[1]));
                clean.push_back(static_cast<char>(s[2]));
                clean.push_back(static_cast<char>(s[3]));
                s += 4;
            } else {
                clean.push_back('?');
                ++s;
            }
        } else {
            clean.push_back('?');
            ++s;
        }
    }
    return env->NewStringUTF(clean.c_str());
}

static std::string sanitize_field(const char* src) {
    if (!src) return {};
    std::string out(src);
    for (char& c : out) {
        if (c == '\t' || c == '\n' || c == '\r') c = ' ';
    }
    return out;
}

static jstring format_rom_info(JNIEnv* env, const StormNeogeoRomInfo& info) {
    char buf[512];
    std::string title = sanitize_field(info.title);
    std::string code = sanitize_field(info.game_code);
    std::string maker = sanitize_field(info.maker);
    std::string region = sanitize_field(info.region);
    std::string md5 = sanitize_field(info.md5);
    std::string core = sanitize_field(info.active_core);
    std::snprintf(
        buf, sizeof(buf),
        "%d\t%s\t%s\t%s\t%s\t%u\t%s\t%u\t%u\t%s",
        info.platform,
        title.c_str(),
        code.c_str(),
        maker.c_str(),
        region.c_str(),
        info.crc32,
        md5.c_str(),
        info.rom_size,
        info.hw_flags,
        core.c_str()
    );
    return safe_new_string_utf(env, buf);
}

extern "C" {

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeVersion(JNIEnv* env, jclass) {
    return env->NewStringUTF(storm_neogeo_version());
}

JNIEXPORT jlong JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeCreate(JNIEnv*, jclass) {
    return reinterpret_cast<jlong>(storm_neogeo_create());
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeDestroy(JNIEnv*, jclass, jlong handle) {
    storm::android_audio_stop();
    storm_neogeo_destroy(reinterpret_cast<StormNeogeoContext*>(handle));
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeReset(JNIEnv*, jclass, jlong handle) {
    storm_neogeo_reset(reinterpret_cast<StormNeogeoContext*>(handle));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeLoadRomFile(JNIEnv* env, jclass, jlong handle, jstring path) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx || !path) return -1;
    const char* cpath = env->GetStringUTFChars(path, nullptr);
    if (!cpath) return -1;
    int rc = storm_neogeo_load_rom_file(ctx, cpath);
    env->ReleaseStringUTFChars(path, cpath);
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeLoadRomBuffer(JNIEnv* env, jclass, jlong handle, jbyteArray data, jstring virtualName) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx || !data) return -1;
    jsize len = env->GetArrayLength(data);
    if (len <= 0) return -1;
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (!bytes) return -1;
    const char* vname = virtualName ? env->GetStringUTFChars(virtualName, nullptr) : nullptr;
    int rc = storm_neogeo_load_rom_buffer(ctx, bytes, static_cast<size_t>(len), vname ? vname : "");
    if (virtualName && vname) env->ReleaseStringUTFChars(virtualName, vname);
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    return rc;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeUnloadRom(JNIEnv*, jclass, jlong handle) {
    storm::android_audio_stop();
    storm_neogeo_unload_rom(reinterpret_cast<StormNeogeoContext*>(handle));
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeInspectRomFile(JNIEnv* env, jclass, jstring path) {
    if (!path) return nullptr;
    const char* cpath = env->GetStringUTFChars(path, nullptr);
    if (!cpath) return nullptr;
    StormNeogeoRomInfo info{};
    int rc = storm_neogeo_inspect_rom_file(cpath, &info);
    env->ReleaseStringUTFChars(path, cpath);
    if (rc != 0) return nullptr;
    return format_rom_info(env, info);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeInspectRomBuffer(JNIEnv* env, jclass, jbyteArray data, jstring virtualName) {
    if (!data) return nullptr;
    jsize len = env->GetArrayLength(data);
    if (len <= 0) return nullptr;
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (!bytes) return nullptr;
    const char* vname = virtualName ? env->GetStringUTFChars(virtualName, nullptr) : nullptr;
    StormNeogeoRomInfo info{};
    int rc = storm_neogeo_inspect_rom_buffer(bytes, static_cast<size_t>(len), vname ? vname : "", &info);
    if (virtualName && vname) env->ReleaseStringUTFChars(virtualName, vname);
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    if (rc != 0) return nullptr;
    return format_rom_info(env, info);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeGetRomInfo(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx) return nullptr;
    StormNeogeoRomInfo info{};
    if (storm_neogeo_get_rom_info(ctx, &info) != 0) return nullptr;
    return format_rom_info(env, info);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeApplyPatchFile(JNIEnv* env, jclass, jlong handle, jstring patchPath) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx || !patchPath) return -1;
    const char* cpath = env->GetStringUTFChars(patchPath, nullptr);
    if (!cpath) return -1;
    int rc = storm_neogeo_apply_patch_file(ctx, cpath);
    env->ReleaseStringUTFChars(patchPath, cpath);
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetConfig(
    JNIEnv* env, jclass, jlong handle,
    jint preferredCoreGb, jint preferredCoreGbc, jint preferredCoreGba,
    jint gbModel, jboolean sgbBorders, jint colorCorrectionMode,
    jint dmgPaletteIndex, jintArray customDmgPalette, jint lcdGhosting, jint videoFilter,
    jint audioHighpassMode, jint audioInterpMode, jfloatArray channelVolumes, jfloat masterVolume,
    jint runAheadFrames, jboolean rewindEnabled, jint rewindBufferMb, jint rewindInterval,
    jstring biosGbPath, jstring biosGbcPath, jstring biosGbaPath, jstring biosSgbPath,
    jboolean skipBiosIntro, jboolean dynamicRateControl, jfloat drcMaxSkew
) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx) return -1;

    StormNeogeoConfig cfg{};
    storm_neogeo_get_default_config(&cfg);
    cfg.preferred_core_gb = preferredCoreGb;
    cfg.preferred_core_gbc = preferredCoreGbc;
    cfg.preferred_core_gba = preferredCoreGba;
    cfg.gb_model = gbModel;
    cfg.sgb_borders = sgbBorders ? 1 : 0;
    cfg.color_correction_mode = colorCorrectionMode;
    cfg.dmg_palette_index = dmgPaletteIndex;

    if (customDmgPalette && env->GetArrayLength(customDmgPalette) >= 4) {
        jint* pal = env->GetIntArrayElements(customDmgPalette, nullptr);
        if (pal) {
            for (int i = 0; i < 4; ++i) cfg.custom_dmg_palette[i] = static_cast<uint32_t>(pal[i]) & 0x00FFFFFFu;
            env->ReleaseIntArrayElements(customDmgPalette, pal, JNI_ABORT);
        }
    }

    cfg.lcd_ghosting = lcdGhosting;
    cfg.video_filter = videoFilter;
    cfg.audio_highpass_mode = audioHighpassMode;
    cfg.audio_interp_mode = audioInterpMode;

    if (channelVolumes && env->GetArrayLength(channelVolumes) >= 6) {
        jfloat* vols = env->GetFloatArrayElements(channelVolumes, nullptr);
        if (vols) {
            for (int i = 0; i < 6; ++i) cfg.channel_volumes[i] = vols[i];
            env->ReleaseFloatArrayElements(channelVolumes, vols, JNI_ABORT);
        }
    }

    cfg.master_volume = masterVolume;
    cfg.run_ahead_frames = runAheadFrames;
    cfg.rewind_enabled = rewindEnabled ? 1 : 0;
    cfg.rewind_buffer_mb = rewindBufferMb;
    cfg.rewind_interval = rewindInterval;

    auto copyPath = [&](jstring src, char* dst, size_t cap) {
        if (!src) { dst[0] = '\0'; return; }
        const char* c = env->GetStringUTFChars(src, nullptr);
        std::snprintf(dst, cap, "%s", c ? c : "");
        if (c) env->ReleaseStringUTFChars(src, c);
    };
    copyPath(biosGbPath, cfg.bios_gb_path, sizeof(cfg.bios_gb_path));
    copyPath(biosGbcPath, cfg.bios_gbc_path, sizeof(cfg.bios_gbc_path));
    copyPath(biosGbaPath, cfg.bios_gba_path, sizeof(cfg.bios_gba_path));
    copyPath(biosSgbPath, cfg.bios_sgb_path, sizeof(cfg.bios_sgb_path));

    cfg.skip_bios_intro = skipBiosIntro ? 1 : 0;
    cfg.dynamic_rate_control = dynamicRateControl ? 1 : 0;
    cfg.drc_max_skew = drcMaxSkew;

    return storm_neogeo_set_config(ctx, &cfg);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetPokemonMiniConfig(
    JNIEnv* env, jclass, jlong handle, jstring biosMinPath, jint paletteIndex
) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx) return -1;
    const char* cbios = biosMinPath ? env->GetStringUTFChars(biosMinPath, nullptr) : nullptr;
    int rc = storm_neogeo_set_pokemini_config(ctx, cbios ? cbios : "", paletteIndex);
    if (biosMinPath && cbios) env->ReleaseStringUTFChars(biosMinPath, cbios);
    return rc;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetKeys(JNIEnv*, jclass, jlong handle, jint mask) {
    storm_neogeo_set_keys(reinterpret_cast<StormNeogeoContext*>(handle), static_cast<uint32_t>(mask));
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetPlayerKeys(JNIEnv*, jclass, jlong handle, jint port, jint mask) {
    storm_neogeo_set_player_keys(reinterpret_cast<StormNeogeoContext*>(handle), static_cast<int>(port), static_cast<uint32_t>(mask));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeRunFrame(JNIEnv*, jclass, jlong handle) {
    storm::android_audio_poll_pending_buffer();
    static thread_local uint32_t tl_policy_gen = 0;
    static thread_local storm::AdpfHintSession tl_adpf;
    const uint32_t gen = g_thread_policy_gen.load(std::memory_order_relaxed);
    if (tl_policy_gen != gen) {
        tl_policy_gen = gen;
        storm::pin_current_thread_to_big_cores(g_pin_big_cores.load(std::memory_order_relaxed));
        if (g_adpf_enabled.load(std::memory_order_relaxed)) {
            tl_adpf.begin_session(0, 16666667LL);
        } else {
            tl_adpf.close_session();
        }
    }

    const bool do_adpf = g_adpf_enabled.load(std::memory_order_relaxed);
    const auto t0 = do_adpf ? std::chrono::steady_clock::now() : std::chrono::steady_clock::time_point{};
    int rc = storm_neogeo_run_frame(reinterpret_cast<StormNeogeoContext*>(handle));
    if (rc == 0) {
        storm::pp_bump_frame_seq();
        if (do_adpf) {
            const auto dt = std::chrono::duration_cast<std::chrono::nanoseconds>(
                std::chrono::steady_clock::now() - t0).count();
            tl_adpf.report_actual_duration(dt);
        }
    }
    return rc;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetFastForward(JNIEnv*, jclass, jlong handle, jfloat mult) {
    storm_neogeo_set_fast_forward(reinterpret_cast<StormNeogeoContext*>(handle), mult);
}

JNIEXPORT jfloat JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeGetVideoInfo(JNIEnv* env, jclass, jlong handle, jintArray outWH) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    int w = 0, h = 0;
    float fps = 59.7275f;
    if (storm_neogeo_get_video_info(ctx, &w, &h, &fps) != 0) return -1.0f;
    if (outWH && env->GetArrayLength(outWH) >= 2) {
        jint buf[2] = {w, h};
        env->SetIntArrayRegion(outWH, 0, 2, buf);
    }
    return fps;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeCopyFrame(JNIEnv* env, jclass, jlong handle, jintArray dstPixels, jint dstStridePx, jint pixelFormat) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx || !dstPixels) return -1;
    jint* ptr = env->GetIntArrayElements(dstPixels, nullptr);
    if (!ptr) return -1;
    int rc = storm_neogeo_copy_frame(ctx, reinterpret_cast<uint32_t*>(ptr), dstStridePx, pixelFormat);
    env->ReleaseIntArrayElements(dstPixels, ptr, 0);
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeRewindStep(JNIEnv*, jclass, jlong handle) {
    int rc = storm_neogeo_rewind_step(reinterpret_cast<StormNeogeoContext*>(handle));
    if (rc == 0) storm::pp_bump_frame_seq();
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeRewindStepSpeed(JNIEnv*, jclass, jlong handle, jfloat speedMult) {
    int rc = storm_neogeo_rewind_step_speed(reinterpret_cast<StormNeogeoContext*>(handle), static_cast<float>(speedMult));
    if (rc == 0) storm::pp_bump_frame_seq();
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeRewindAvailableFrames(JNIEnv*, jclass, jlong handle) {
    return storm_neogeo_rewind_available_frames(reinterpret_cast<StormNeogeoContext*>(handle));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSaveStateFile(JNIEnv* env, jclass, jlong handle, jstring path) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx || !path) return -1;
    const char* cpath = env->GetStringUTFChars(path, nullptr);
    if (!cpath) return -1;
    int rc = storm_neogeo_save_state_file(ctx, cpath);
    env->ReleaseStringUTFChars(path, cpath);
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeLoadStateFile(JNIEnv* env, jclass, jlong handle, jstring path) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx || !path) return -1;
    const char* cpath = env->GetStringUTFChars(path, nullptr);
    if (!cpath) return -1;
    int rc = storm_neogeo_load_state_file(ctx, cpath);
    env->ReleaseStringUTFChars(path, cpath);
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSaveSramFile(JNIEnv* env, jclass, jlong handle, jstring path) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx || !path) return -1;
    const char* cpath = env->GetStringUTFChars(path, nullptr);
    if (!cpath) return -1;
    int rc = storm_neogeo_save_sram_file(ctx, cpath);
    env->ReleaseStringUTFChars(path, cpath);
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeLoadSramFile(JNIEnv* env, jclass, jlong handle, jstring path) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx || !path) return -1;
    const char* cpath = env->GetStringUTFChars(path, nullptr);
    if (!cpath) return -1;
    int rc = storm_neogeo_load_sram_file(ctx, cpath);
    env->ReleaseStringUTFChars(path, cpath);
    return rc;
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeIsSramDirty(JNIEnv*, jclass, jlong handle) {
    return storm_neogeo_is_sram_dirty(reinterpret_cast<StormNeogeoContext*>(handle)) != 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetSolarLux(JNIEnv*, jclass, jlong handle, jint lux) {
    storm_neogeo_set_solar_lux(reinterpret_cast<StormNeogeoContext*>(handle), lux);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetTilt(JNIEnv*, jclass, jlong handle, jfloat x, jfloat y) {
    storm_neogeo_set_tilt(reinterpret_cast<StormNeogeoContext*>(handle), x, y);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetGyro(JNIEnv*, jclass, jlong handle, jfloat z) {
    storm_neogeo_set_gyro(reinterpret_cast<StormNeogeoContext*>(handle), z);
}

JNIEXPORT jfloat JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeGetRumble(JNIEnv*, jclass, jlong handle) {
    return storm_neogeo_get_rumble(reinterpret_cast<StormNeogeoContext*>(handle));
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetRtc(JNIEnv*, jclass, jlong handle, jboolean useHost, jlong epoch) {
    storm_neogeo_set_rtc(reinterpret_cast<StormNeogeoContext*>(handle), useHost ? 1 : 0, static_cast<int64_t>(epoch));
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeCheatsClear(JNIEnv*, jclass, jlong handle) {
    storm_neogeo_cheats_clear(reinterpret_cast<StormNeogeoContext*>(handle));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeCheatAdd(JNIEnv* env, jclass, jlong handle, jstring name, jstring code, jboolean enabled) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx || !code) return -1;
    const char* cname = name ? env->GetStringUTFChars(name, nullptr) : nullptr;
    const char* ccode = env->GetStringUTFChars(code, nullptr);
    if (!ccode) {
        if (name && cname) env->ReleaseStringUTFChars(name, cname);
        return -1;
    }
    int rc = storm_neogeo_cheat_add(ctx, cname ? cname : "Cheat", ccode, enabled ? 1 : 0);
    if (name && cname) env->ReleaseStringUTFChars(name, cname);
    env->ReleaseStringUTFChars(code, ccode);
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeReadMemory(JNIEnv* env, jclass, jlong handle, jint region, jint addr, jbyteArray dst) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx || !dst) return 0;
    jsize len = env->GetArrayLength(dst);
    if (len <= 0) return 0;
    jbyte* buf = env->GetByteArrayElements(dst, nullptr);
    if (!buf) return 0;
    size_t got = storm_neogeo_read_memory(ctx, region, static_cast<uint32_t>(addr),
                                        reinterpret_cast<uint8_t*>(buf), static_cast<size_t>(len));
    env->ReleaseByteArrayElements(dst, buf, 0);
    return static_cast<jint>(got);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeComputeRaHash(JNIEnv* env, jclass, jstring path, jint platform) {
    if (!path) return nullptr;
    const char* cpath = env->GetStringUTFChars(path, nullptr);
    if (!cpath) return nullptr;
    char hash[33] = {};
    int rc = storm_neogeo_compute_ra_hash(cpath, platform, hash);
    env->ReleaseStringUTFChars(path, cpath);
    return (rc == 0) ? safe_new_string_utf(env, hash) : nullptr;
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeComputeRaHashBuffer(JNIEnv* env, jclass, jbyteArray data, jint platform) {
    if (!data) return nullptr;
    jsize len = env->GetArrayLength(data);
    if (len <= 0) return nullptr;
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (!bytes) return nullptr;
    char hash[33] = {};
    int rc = storm_neogeo_compute_ra_hash_buffer(bytes, static_cast<size_t>(len), platform, hash);
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    return (rc == 0) ? safe_new_string_utf(env, hash) : nullptr;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeGetDmgPaletteCount(JNIEnv*, jclass) {
    return storm_neogeo_get_dmg_palette_count();
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeGetDmgPaletteName(JNIEnv* env, jclass, jint index) {
    const char* name = storm_neogeo_get_dmg_palette_name(index);
    return name ? safe_new_string_utf(env, name) : nullptr;
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeAudioStart(JNIEnv*, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx) return JNI_FALSE;
    return storm::android_audio_start(ctx) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeAudioStop(JNIEnv*, jclass) {
    storm::android_audio_stop();
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeAudioPause(JNIEnv*, jclass, jboolean paused) {
    storm::android_audio_pause(paused == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetAudioLatencyMs(JNIEnv*, jclass, jlong handle, jint latencyMs) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    storm::android_audio_set_latency_ms(static_cast<int>(latencyMs));
    if (ctx) {
        storm_neogeo_set_audio_latency_ms(ctx, static_cast<int>(latencyMs));
    }
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetAudioStereoPanorama(JNIEnv*, jclass, jlong handle, jint level) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (ctx) {
        storm_neogeo_set_audio_stereo_panorama(ctx, static_cast<int>(level));
    }
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetRewindActive(JNIEnv*, jclass, jlong handle, jboolean active) {
    storm_neogeo_set_rewind_active(reinterpret_cast<StormNeogeoContext*>(handle), active == JNI_TRUE ? 1 : 0);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeFlushRewindAudio(JNIEnv*, jclass, jlong handle) {
    storm_neogeo_flush_rewind_audio(reinterpret_cast<StormNeogeoContext*>(handle));
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeGlesInit(JNIEnv* env, jclass, jstring shaderSource) {
    std::string src;
    if (shaderSource) {
        const char* c = env->GetStringUTFChars(shaderSource, nullptr);
        if (c) {
            src = c;
            env->ReleaseStringUTFChars(shaderSource, c);
        }
    }
    return storm::gles_init(src) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeGlesResize(JNIEnv*, jclass, jint width, jint height) {
    storm::gles_resize(width, height);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeGlesRender(
    JNIEnv*, jclass, jlong handle,
    jint vpX, jint vpY, jint vpW, jint vpH,
    jint displayMode, jfloat ghosting, jfloat ccStrength,
    jboolean isGrayscale, jboolean integerScaling
) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx) {
        storm::gles_render(nullptr, 0, 0, vpX, vpY, vpW, vpH, displayMode, ghosting, ccStrength, isGrayscale == JNI_TRUE, integerScaling == JNI_TRUE);
        return;
    }
    const bool bypass_cpu_upscale = (storm::pp_get_fsr_mode() != 0) || storm::pp_get_frame_gen() ||
                                    (displayMode == STORM_VIDEO_FILTER_FSR1) || (displayMode == STORM_VIDEO_FILTER_FSR3);
    if (!bypass_cpu_upscale) {
        int uw = 0, uh = 0;
        if (storm_neogeo_get_upscaled_size(ctx, &uw, &uh) == 0 && uw > 0 && uh > 0) {
            int raw_w = 0, raw_h = 0;
            storm_neogeo_get_video_info(ctx, &raw_w, &raw_h, nullptr);
            if (uw > raw_w || uh > raw_h) {
                static thread_local std::vector<uint32_t> up_buf;
                up_buf.resize(static_cast<size_t>(uw) * static_cast<size_t>(uh));
                int out_w = uw, out_h = uh;
                if (storm_neogeo_copy_upscaled_frame(ctx, up_buf.data(), uw, STORM_PIXEL_FORMAT_RGBA8888, &out_w, &out_h) == 0) {
                    storm::gles_render(up_buf.data(), out_w, out_h, vpX, vpY, vpW, vpH,
                                       displayMode, ghosting, ccStrength, isGrayscale == JNI_TRUE, integerScaling == JNI_TRUE);
                    return;
                }
            }
        }
    }
    int w = 0, h = 0;
    int rw = 0, rh = 0;
    storm_neogeo_get_video_info(ctx, &rw, &rh, nullptr);
    const size_t need_px = std::max<size_t>(
        640u * 480u,
        (rw > 0 && rh > 0) ? (static_cast<size_t>(rw) * static_cast<size_t>(rh)) : 0u
    );
    static thread_local std::vector<uint32_t> raw_buf;
    if (raw_buf.size() < need_px) raw_buf.resize(need_px);
    if (storm_neogeo_copy_raw_frame_rgba(ctx, raw_buf.data(), static_cast<int>(raw_buf.size()), &w, &h) != 0) {
        storm::gles_render(nullptr, 0, 0, vpX, vpY, vpW, vpH, displayMode, ghosting, ccStrength, isGrayscale == JNI_TRUE, integerScaling == JNI_TRUE);
        return;
    }
    storm::gles_render(raw_buf.data(), w, h, vpX, vpY, vpW, vpH, displayMode, ghosting, ccStrength, isGrayscale == JNI_TRUE, integerScaling == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeGlesSetRotation(JNIEnv*, jclass, jint rotDeg) {
    storm::gles_set_rotation(rotDeg);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeGlesDestroy(JNIEnv*, jclass) {
    storm::gles_destroy();
}

// --- 1.1.0 Upscaling, Performance, RAM Cheat Finder, RetroArch librashader, Vulkan ---

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetUpscale(JNIEnv*, jclass, jlong handle, jint scale, jint mode) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (ctx) storm_neogeo_set_upscale(ctx, scale, mode);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetPerformance(JNIEnv*, jclass, jlong handle, jint cpuOverclockPct, jint frameSkip) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (ctx) storm_neogeo_set_performance(ctx, cpuOverclockPct, frameSkip);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeWriteMemory(JNIEnv*, jclass, jlong handle, jint region, jint addr, jint value, jint sizeBytes) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx) return -1;
    uint8_t bytes[4] = {
        static_cast<uint8_t>(value & 0xFF),
        static_cast<uint8_t>((value >> 8) & 0xFF),
        static_cast<uint8_t>((value >> 16) & 0xFF),
        static_cast<uint8_t>((value >> 24) & 0xFF),
    };
    size_t n = (sizeBytes == 2 || sizeBytes == 4) ? static_cast<size_t>(sizeBytes) : 1;
    return storm_neogeo_write_memory(ctx, region, static_cast<uint32_t>(addr), bytes, n);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeMemSearchReset(JNIEnv*, jclass, jlong handle, jint region, jint valueSize) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx) return -1;
    return storm_neogeo_mem_search_reset(ctx, region, valueSize);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeMemSearchFilter(JNIEnv*, jclass, jlong handle, jint cmpOp, jint targetValue) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx) return -1;
    return storm_neogeo_mem_search_filter(ctx, cmpOp, static_cast<uint32_t>(targetValue));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeMemSearchGetResults(JNIEnv* env, jclass, jlong handle, jintArray outAddrs, jintArray outVals) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx || !outAddrs || !outVals) return 0;
    jsize maxN = std::min(env->GetArrayLength(outAddrs), env->GetArrayLength(outVals));
    if (maxN <= 0) return 0;
    std::vector<uint32_t> addrs(static_cast<size_t>(maxN));
    std::vector<uint32_t> vals(static_cast<size_t>(maxN));
    int got = storm_neogeo_mem_search_get_results(ctx, addrs.data(), vals.data(), static_cast<int>(maxN));
    if (got > 0) {
        env->SetIntArrayRegion(outAddrs, 0, got, reinterpret_cast<const jint*>(addrs.data()));
        env->SetIntArrayRegion(outVals, 0, got, reinterpret_cast<const jint*>(vals.data()));
    }
    return got;
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeIsLibrashaderAvailable(JNIEnv*, jclass) {
    return storm::librashader_is_available() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeGetLibrashaderStatus(JNIEnv* env, jclass) {
    return safe_new_string_utf(env, storm::librashader_status().c_str());
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetRetroArchShader(JNIEnv* env, jclass, jstring presetPath) {
    std::string p;
    if (presetPath) {
        const char* c = env->GetStringUTFChars(presetPath, nullptr);
        if (c) {
            p = c;
            env->ReleaseStringUTFChars(presetPath, c);
        }
    }
    storm::librashader_set_preset(p);
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeIsVulkanSupported(JNIEnv*, jclass) {
    std::string dev;
    return storm::vk_probe_support(dev) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeGetVulkanDeviceName(JNIEnv* env, jclass) {
    std::string dev;
    storm::vk_probe_support(dev);
    return safe_new_string_utf(env, dev.c_str());
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeGetVulkanInfo(JNIEnv* env, jclass) {
    std::string dev, dev_ver, inst_ver;
    if (!storm::vk_probe_info(dev, dev_ver, inst_ver)) {
        return safe_new_string_utf(env, "|||");
    }
    std::string out = dev + "|" + dev_ver + "|" + inst_ver + "|" + storm::vk_last_driver_info();
    return safe_new_string_utf(env, out.c_str());
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeGetVulkanInfoWithDriver(
    JNIEnv* env, jclass, jstring customDriverPath, jstring nativeLibDir, jstring tmpDir
) {
    auto to_str = [&](jstring s) -> std::string {
        if (!s) return {};
        const char* c = env->GetStringUTFChars(s, nullptr);
        if (!c) return {};
        std::string out(c);
        env->ReleaseStringUTFChars(s, c);
        return out;
    };
    std::string dev, dev_ver, inst_ver;
    if (!storm::vk_probe_info(dev, dev_ver, inst_ver, to_str(customDriverPath), to_str(nativeLibDir), to_str(tmpDir))) {
        return safe_new_string_utf(env, "|||");
    }
    std::string out = dev + "|" + dev_ver + "|" + inst_ver + "|" + storm::vk_last_driver_info();
    return safe_new_string_utf(env, out.c_str());
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeGetGlesVersion(JNIEnv* env, jclass) {
    return safe_new_string_utf(env, storm::gles_get_version_string().c_str());
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetPostProcess(
    JNIEnv*, jclass, jint fsrMode, jfloat rcasSharpness, jint fsrQuality, jboolean frameGenEnabled
) {
    auto& st = storm::post_process_state();
    st.fsr_mode.store(std::clamp(static_cast<int>(fsrMode), 0, 2), std::memory_order_relaxed);
    st.rcas_sharpness.store(std::clamp(static_cast<float>(rcasSharpness), 0.0f, 1.0f), std::memory_order_relaxed);
    st.fsr_quality.store(std::clamp(static_cast<int>(fsrQuality), 0, 3), std::memory_order_relaxed);
    st.frame_gen_enabled.store(frameGenEnabled == JNI_TRUE, std::memory_order_relaxed);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetFrameGenAlpha(JNIEnv*, jclass, jfloat alpha) {
    auto& st = storm::post_process_state();
    st.frame_gen_alpha.store(std::clamp(static_cast<float>(alpha), 0.0f, 1.0f), std::memory_order_relaxed);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetDepth3d(JNIEnv*, jclass, jint mode, jfloat strength) {
    auto& st = storm::post_process_state();
    st.depth_3d_mode.store(std::clamp(static_cast<int>(mode), 0, 3), std::memory_order_relaxed);
    st.depth_3d_strength.store(std::clamp(static_cast<float>(strength), 0.0f, 1.0f), std::memory_order_relaxed);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetDepth3dTilt(JNIEnv*, jclass, jfloat tiltX, jfloat tiltY) {
    auto& st = storm::post_process_state();
    st.depth_tilt_x.store(std::clamp(static_cast<float>(tiltX), -1.0f, 1.0f), std::memory_order_relaxed);
    st.depth_tilt_y.store(std::clamp(static_cast<float>(tiltY), -1.0f, 1.0f), std::memory_order_relaxed);
}

static std::string jstring_to_std(JNIEnv* env, jstring s) {
    if (!s) return {};
    const char* c = env->GetStringUTFChars(s, nullptr);
    if (!c) return {};
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetCacheDir(JNIEnv* env, jclass, jstring cacheDir) {
    std::string dir = jstring_to_std(env, cacheDir);
    storm::vk_set_cache_dir(dir);
    storm::gles_set_cache_dir(dir);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetEmulationThreadTuning(JNIEnv*, jclass, jboolean pinBigCores, jboolean adpfEnabled) {
    g_pin_big_cores.store(pinBigCores == JNI_TRUE, std::memory_order_relaxed);
    g_adpf_enabled.store(adpfEnabled == JNI_TRUE, std::memory_order_relaxed);
    g_thread_policy_gen.fetch_add(1, std::memory_order_relaxed);
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeVkInit(
    JNIEnv* env, jclass, jobject surface,
    jstring customDriverPath, jstring nativeLibDir, jstring tmpDir
) {
    if (!surface) return JNI_FALSE;
    ANativeWindow* win = ANativeWindow_fromSurface(env, surface);
    if (!win) return JNI_FALSE;
    std::string drv = jstring_to_std(env, customDriverPath);
    std::string natDir = jstring_to_std(env, nativeLibDir);
    std::string tDir = jstring_to_std(env, tmpDir);
    if (!tDir.empty()) {
        storm::vk_set_cache_dir(tDir);
        storm::gles_set_cache_dir(tDir);
    }
    bool ok = storm::vk_init(win, drv, natDir, tDir);
    ANativeWindow_release(win);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeVkResize(JNIEnv*, jclass, jint width, jint height) {
    storm::vk_resize(width, height);
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeVkRender(
    JNIEnv*, jclass, jlong handle,
    jint vpX, jint vpY, jint vpW, jint vpH,
    jint displayMode, jint rotDeg,
    jfloat ghosting, jfloat ccStrength,
    jboolean isGrayscale, jboolean integerScaling
) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx) return JNI_FALSE;
    const bool g_gray = (isGrayscale == JNI_TRUE);
    const bool g_int = (integerScaling == JNI_TRUE);
    const bool bypass_cpu_upscale = (storm::pp_get_fsr_mode() != 0) || storm::pp_get_frame_gen() ||
                                    (displayMode == STORM_VIDEO_FILTER_FSR1) || (displayMode == STORM_VIDEO_FILTER_FSR3);
    if (!bypass_cpu_upscale) {
        int uw = 0, uh = 0;
        if (storm_neogeo_get_upscaled_size(ctx, &uw, &uh) == 0 && uw > 0 && uh > 0) {
            int raw_w = 0, raw_h = 0;
            storm_neogeo_get_video_info(ctx, &raw_w, &raw_h, nullptr);
            if (uw > raw_w || uh > raw_h) {
                static thread_local std::vector<uint32_t> vk_buf;
                vk_buf.resize(static_cast<size_t>(uw) * static_cast<size_t>(uh));
                int out_w = uw, out_h = uh;
                if (storm_neogeo_copy_upscaled_frame(ctx, vk_buf.data(), uw, STORM_PIXEL_FORMAT_RGBA8888, &out_w, &out_h) == 0) {
                    return storm::vk_render(vk_buf.data(), out_w, out_h, vpX, vpY, vpW, vpH,
                                            displayMode, rotDeg, ghosting, ccStrength, g_gray, g_int)
                        ? JNI_TRUE : JNI_FALSE;
                }
            }
        }
    }
    int w = 0, h = 0;
    int rw = 0, rh = 0;
    storm_neogeo_get_video_info(ctx, &rw, &rh, nullptr);
    const size_t need_px = std::max<size_t>(
        640u * 480u,
        (rw > 0 && rh > 0) ? (static_cast<size_t>(rw) * static_cast<size_t>(rh)) : 0u
    );
    static thread_local std::vector<uint32_t> vk_raw_buf;
    if (vk_raw_buf.size() < need_px) vk_raw_buf.resize(need_px);
    if (storm_neogeo_copy_raw_frame_rgba(ctx, vk_raw_buf.data(), static_cast<int>(vk_raw_buf.size()), &w, &h) == 0) {
        return storm::vk_render(vk_raw_buf.data(), w, h, vpX, vpY, vpW, vpH,
                                displayMode, rotDeg, ghosting, ccStrength, g_gray, g_int)
            ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeVkDestroy(JNIEnv*, jclass) {
    storm::vk_destroy();
}

// --- 1.2.0 Device Optimization, Multiplayer / Link Cable / Wireless / JoyBus / GB Printer ---

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetOptimizationProfile(JNIEnv*, jclass, jlong handle, jint profile) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (ctx) storm_neogeo_set_optimization_profile(ctx, profile);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeSetCompilerConfig(JNIEnv*, jclass, jlong handle, jboolean enabled, jint mode) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (ctx) storm_neogeo_set_compiler_config(ctx, enabled == JNI_TRUE ? 1 : 0, mode);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeGetCompilerStats(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    StormNeogeoCompilerStats st{};
    storm_neogeo_get_compiler_stats(ctx, &st);
    char buf[512];
    std::snprintf(buf, sizeof(buf), "%d|%d|%d|%d|%llu|%llu|%llu|%llu|%.2f|%s|%s|%s",
                  st.enabled, st.mode, st.idle_opt_active, st.simd_enabled,
                  static_cast<unsigned long long>(st.fastmem_hits),
                  static_cast<unsigned long long>(st.fastmem_misses),
                  static_cast<unsigned long long>(st.simd_frames_processed),
                  static_cast<unsigned long long>(st.zero_copy_frames),
                  st.avg_frame_time_us,
                  sanitize_field(st.simd_backend).c_str(),
                  sanitize_field(st.core_name).c_str(),
                  sanitize_field(st.compiler_name).c_str());
    return safe_new_string_utf(env, buf);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeLinkStart(
    JNIEnv* env, jclass, jlong handle, jint mode, jstring hostIp, jint port, jint clockPort, jstring roomName
) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx) return -1;
    std::string ip, rname;
    if (hostIp) {
        const char* c = env->GetStringUTFChars(hostIp, nullptr);
        if (c) { ip = c; env->ReleaseStringUTFChars(hostIp, c); }
    }
    if (roomName) {
        const char* c = env->GetStringUTFChars(roomName, nullptr);
        if (c) { rname = c; env->ReleaseStringUTFChars(roomName, c); }
    }
    return storm_neogeo_link_start(ctx, mode, ip.c_str(), port, clockPort, rname.c_str());
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeLinkStop(JNIEnv*, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (ctx) storm_neogeo_link_stop(ctx);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeLinkGetStatus(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx) return safe_new_string_utf(env, "0\t0\t0\t1\t0\t0\t\t\tDisconnected");
    StormNeogeoLinkStatus st{};
    storm_neogeo_link_get_status(ctx, &st);
    char buf[512];
    std::snprintf(buf, sizeof(buf), "%d\t%d\t%d\t%d\t%d\t%d\t%s\t%s\t%s",
                  st.mode, st.connected, st.player_id, st.player_count, st.ping_ms, st.port,
                  sanitize_field(st.room_name).c_str(),
                  sanitize_field(st.peer_info).c_str(),
                  sanitize_field(st.status_text).c_str());
    return safe_new_string_utf(env, buf);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeLanDiscover(JNIEnv* env, jclass, jint timeoutMs) {
    StormNeogeoLanRoom rooms[16]{};
    int count = storm_neogeo_lan_discover(rooms, 16, timeoutMs);
    std::string out;
    for (int i = 0; i < count; ++i) {
        char line[384];
        std::snprintf(line, sizeof(line), "%s\t%d\t%d\t%d\t%d\t%d\t%s\t%s\n",
                      sanitize_field(rooms[i].host_ip).c_str(),
                      rooms[i].port,
                      rooms[i].mode,
                      rooms[i].platform,
                      rooms[i].player_count,
                      rooms[i].max_players,
                      sanitize_field(rooms[i].room_name).c_str(),
                      sanitize_field(rooms[i].game_title).c_str());
        out += line;
    }
    return safe_new_string_utf(env, out.c_str());
}

JNIEXPORT jintArray JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativePollPrinterImage(JNIEnv* env, jclass, jlong handle, jintArray outWH) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx) return nullptr;
    int w = 0, h = 0;
    if (storm_neogeo_printer_poll_image(ctx, nullptr, 0, &w, &h) != 1 || w <= 0 || h <= 0) {
        return nullptr;
    }
    int total = w * h;
    std::vector<uint32_t> rgba(static_cast<size_t>(total));
    if (storm_neogeo_printer_poll_image(ctx, rgba.data(), total, &w, &h) != 1) {
        return nullptr;
    }
    if (outWH && env->GetArrayLength(outWH) >= 2) {
        jint wh[2] = {w, h};
        env->SetIntArrayRegion(outWH, 0, 2, wh);
    }
    jintArray arr = env->NewIntArray(total);
    if (!arr) return nullptr;
    env->SetIntArrayRegion(arr, 0, total, reinterpret_cast<const jint*>(rgba.data()));
    return arr;
}

// --- RetroAchievements Hardcore Gatekeeper & Live rcheevos 12.5.0 Runtime ---

namespace {

static std::string jstr_to_utf8(JNIEnv* env, jstring s) {
    if (!s) return {};
    const char* c = env->GetStringUTFChars(s, nullptr);
    if (!c) return {};
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

static jobjectArray make_req_pair(JNIEnv* env, int rc, const char* url, const char* post) {
    if (rc != 0) return nullptr;
    if (env->ExceptionCheck()) env->ExceptionClear();
    jclass strCls = env->FindClass("java/lang/String");
    if (!strCls || env->ExceptionCheck()) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
    jobjectArray arr = env->NewObjectArray(2, strCls, nullptr);
    if (!arr || env->ExceptionCheck()) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(strCls);
        return nullptr;
    }
    jstring jurl = env->NewStringUTF(url ? url : "");
    jstring jpost = env->NewStringUTF(post ? post : "");
    env->SetObjectArrayElement(arr, 0, jurl);
    env->SetObjectArrayElement(arr, 1, jpost);
    env->DeleteLocalRef(jurl);
    env->DeleteLocalRef(jpost);
    return arr;
}

static jstring poll_event_str(JNIEnv* env, jlong handle) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    StormNeogeoRaEvent ev{};
    if (storm_neogeo_ra_poll_event(ctx, &ev) != 1) return nullptr;
    std::string fmt = sanitize_field(ev.formatted);
    for (char& c : fmt) {
        if (c == '|') c = '/';
    }
    char buf[256];
    std::snprintf(buf, sizeof(buf), "%d|%u|%d|%d|%s",
                  ev.type, ev.id, ev.value, ev.target, fmt.c_str());
    return safe_new_string_utf(env, buf);
}

static jstring get_rp_str(JNIEnv* env, jlong handle) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    char buf[256] = {};
    int rc = storm_neogeo_ra_get_rich_presence(ctx, buf, sizeof(buf));
    return safe_new_string_utf(env, rc < 0 ? "" : buf);
}

static jlongArray get_measured_arr(JNIEnv* env, jlong handle, jint id) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    uint32_t val = 0, target = 0;
    if (storm_neogeo_ra_get_achievement_measured(ctx, static_cast<uint32_t>(id), &val, &target) != 0 || target == 0) {
        return nullptr;
    }
    jlongArray arr = env->NewLongArray(2);
    if (!arr) return nullptr;
    jlong vals[2] = { static_cast<jlong>(val), static_cast<jlong>(target) };
    env->SetLongArrayRegion(arr, 0, 2, vals);
    return arr;
}

static jbyteArray serialize_prog_arr(JNIEnv* env, jlong handle) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    int sz = storm_neogeo_ra_serialize_progress(ctx, nullptr, 0);
    if (sz <= 0) return nullptr;
    std::vector<uint8_t> buf(static_cast<size_t>(sz));
    int wrote = storm_neogeo_ra_serialize_progress(ctx, buf.data(), sz);
    if (wrote <= 0) return nullptr;
    jbyteArray arr = env->NewByteArray(wrote);
    if (!arr) return nullptr;
    env->SetByteArrayRegion(arr, 0, wrote, reinterpret_cast<const jbyte*>(buf.data()));
    return arr;
}

static jint deserialize_prog_arr(JNIEnv* env, jlong handle, jbyteArray data) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (!ctx || !data) return -1;
    jsize len = env->GetArrayLength(data);
    if (len <= 0) return -1;
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (!bytes) return -1;
    int rc = storm_neogeo_ra_deserialize_progress(ctx, reinterpret_cast<const uint8_t*>(bytes), static_cast<int>(len));
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    return rc;
}

} // namespace

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_setHardcoreMode(JNIEnv*, jclass, jlong handle, jboolean enabled) {
    return storm_neogeo_set_hardcore_mode(reinterpret_cast<StormNeogeoContext*>(handle), enabled == JNI_TRUE ? 1 : 0);
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_neogeo_NativeCore_isHardcoreMode(JNIEnv*, jclass, jlong handle) {
    return storm_neogeo_get_hardcore_mode(reinterpret_cast<StormNeogeoContext*>(handle)) != 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_raGetLoadedRomHash(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    char hash[33] = {};
    if (storm_neogeo_get_loaded_ra_hash(ctx, hash) != 0) return nullptr;
    return env->NewStringUTF(hash);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_raReset(JNIEnv*, jclass, jlong handle) {
    storm_neogeo_ra_reset(reinterpret_cast<StormNeogeoContext*>(handle));
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_raClearAll(JNIEnv*, jclass, jlong handle) {
    storm_neogeo_ra_clear_all(reinterpret_cast<StormNeogeoContext*>(handle));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_raActivateAchievement(JNIEnv* env, jclass, jlong handle, jint id, jstring memaddr) {
    std::string m = jstr_to_utf8(env, memaddr);
    return storm_neogeo_ra_activate_achievement(reinterpret_cast<StormNeogeoContext*>(handle), static_cast<uint32_t>(id), m.c_str());
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_raDeactivateAchievement(JNIEnv*, jclass, jlong handle, jint id) {
    storm_neogeo_ra_deactivate_achievement(reinterpret_cast<StormNeogeoContext*>(handle), static_cast<uint32_t>(id));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_raActivateLeaderboard(JNIEnv* env, jclass, jlong handle, jint id, jstring memaddr, jstring format) {
    std::string m = jstr_to_utf8(env, memaddr);
    std::string f = jstr_to_utf8(env, format);
    return storm_neogeo_ra_activate_leaderboard(reinterpret_cast<StormNeogeoContext*>(handle), static_cast<uint32_t>(id), m.c_str(), f.c_str());
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_raDeactivateLeaderboard(JNIEnv*, jclass, jlong handle, jint id) {
    storm_neogeo_ra_deactivate_leaderboard(reinterpret_cast<StormNeogeoContext*>(handle), static_cast<uint32_t>(id));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_raActivateRichPresence(JNIEnv* env, jclass, jlong handle, jstring script) {
    std::string s = jstr_to_utf8(env, script);
    return storm_neogeo_ra_activate_rich_presence(reinterpret_cast<StormNeogeoContext*>(handle), s.c_str());
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_raPollEvent(JNIEnv* env, jclass, jlong handle) {
    return poll_event_str(env, handle);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_raGetRichPresence(JNIEnv* env, jclass, jlong handle) {
    return get_rp_str(env, handle);
}

JNIEXPORT jlongArray JNICALL
Java_ru_stormgames_neogeo_NativeCore_raGetAchievementMeasured(JNIEnv* env, jclass, jlong handle, jint id) {
    return get_measured_arr(env, handle, id);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_raGetAchievementState(JNIEnv*, jclass, jlong handle, jint id) {
    return storm_neogeo_ra_get_achievement_state(reinterpret_cast<StormNeogeoContext*>(handle), static_cast<uint32_t>(id));
}

JNIEXPORT jbyteArray JNICALL
Java_ru_stormgames_neogeo_NativeCore_raSerializeProgress(JNIEnv* env, jclass, jlong handle) {
    return serialize_prog_arr(env, handle);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_raDeserializeProgress(JNIEnv* env, jclass, jlong handle, jbyteArray data) {
    return deserialize_prog_arr(env, handle, data);
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_neogeo_NativeCore_raBuildLoginRequest(JNIEnv* env, jclass, jstring username, jstring password, jstring apiToken) {
    std::string u = jstr_to_utf8(env, username);
    std::string p = jstr_to_utf8(env, password);
    std::string t = jstr_to_utf8(env, apiToken);
    char url[512] = {}, post[1024] = {};
    int rc = storm_neogeo_ra_build_login_request(u.c_str(), p.c_str(), t.c_str(), url, sizeof(url), post, sizeof(post));
    return make_req_pair(env, rc, url, post);
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_neogeo_NativeCore_raBuildStartSessionRequest(JNIEnv* env, jclass, jstring username, jstring apiToken, jint gameId, jstring gameHash, jboolean hardcore) {
    std::string u = jstr_to_utf8(env, username);
    std::string t = jstr_to_utf8(env, apiToken);
    std::string h = jstr_to_utf8(env, gameHash);
    char url[512] = {}, post[1024] = {};
    int rc = storm_neogeo_ra_build_start_session_request(u.c_str(), t.c_str(), static_cast<uint32_t>(gameId), h.c_str(),
                                                       hardcore == JNI_TRUE ? 1 : 0, url, sizeof(url), post, sizeof(post));
    return make_req_pair(env, rc, url, post);
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_neogeo_NativeCore_raBuildAwardRequest(JNIEnv* env, jclass, jstring username, jstring apiToken, jint achievementId, jboolean hardcore, jstring gameHash) {
    std::string u = jstr_to_utf8(env, username);
    std::string t = jstr_to_utf8(env, apiToken);
    std::string h = jstr_to_utf8(env, gameHash);
    char url[512] = {}, post[1024] = {};
    int rc = storm_neogeo_ra_build_award_request(u.c_str(), t.c_str(), static_cast<uint32_t>(achievementId),
                                               hardcore == JNI_TRUE ? 1 : 0, h.c_str(), url, sizeof(url), post, sizeof(post));
    return make_req_pair(env, rc, url, post);
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_neogeo_NativeCore_raBuildLboardRequest(JNIEnv* env, jclass, jstring username, jstring apiToken, jint lboardId, jint score, jstring gameHash) {
    std::string u = jstr_to_utf8(env, username);
    std::string t = jstr_to_utf8(env, apiToken);
    std::string h = jstr_to_utf8(env, gameHash);
    char url[512] = {}, post[1024] = {};
    int rc = storm_neogeo_ra_build_lboard_request(u.c_str(), t.c_str(), static_cast<uint32_t>(lboardId),
                                                static_cast<int32_t>(score), h.c_str(), url, sizeof(url), post, sizeof(post));
    return make_req_pair(env, rc, url, post);
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_neogeo_NativeCore_raBuildPingRequest(JNIEnv* env, jclass, jstring username, jstring apiToken, jint gameId, jstring richPresence, jstring gameHash, jboolean hardcore) {
    std::string u = jstr_to_utf8(env, username);
    std::string t = jstr_to_utf8(env, apiToken);
    std::string rp = jstr_to_utf8(env, richPresence);
    std::string h = jstr_to_utf8(env, gameHash);
    char url[512] = {}, post[2048] = {};
    int rc = storm_neogeo_ra_build_ping_request(u.c_str(), t.c_str(), static_cast<uint32_t>(gameId),
                                              rp.c_str(), h.c_str(), hardcore == JNI_TRUE ? 1 : 0,
                                              url, sizeof(url), post, sizeof(post));
    return make_req_pair(env, rc, url, post);
}


static std::string b2_netplay_jstr(JNIEnv* env, jstring s) {
    if (!s) return "";
    const char* c = env->GetStringUTFChars(s, nullptr);
    if (!c) return "";
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeNetplayStartLocal(JNIEnv* env, jclass, jlong handle, jstring gameTitle) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    std::string gt = b2_netplay_jstr(env, gameTitle);
    return static_cast<jint>(storm_neogeo_netplay_start_local(ctx, gt.c_str()));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeNetplayStartLanHost(JNIEnv* env, jclass, jlong handle, jstring gameTitle, jstring roomName, jint tcpPort) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    std::string gt = b2_netplay_jstr(env, gameTitle);
    std::string rn = b2_netplay_jstr(env, roomName);
    return static_cast<jint>(storm_neogeo_netplay_start_lan_host(ctx, gt.c_str(), rn.c_str(), static_cast<uint16_t>(tcpPort)));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeNetplayStartLanClient(JNIEnv* env, jclass, jlong handle, jstring hostIp, jint tcpPort) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    std::string ip = b2_netplay_jstr(env, hostIp);
    return static_cast<jint>(storm_neogeo_netplay_start_lan_client(ctx, ip.c_str(), static_cast<uint16_t>(tcpPort)));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeNetplayStartInternet(JNIEnv* env, jclass, jlong handle, jint mode, jstring roomCode, jint playerSlot, jstring gameTitle) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    std::string rc = b2_netplay_jstr(env, roomCode);
    std::string gt = b2_netplay_jstr(env, gameTitle);
    return static_cast<jint>(storm_neogeo_netplay_start_internet(ctx, static_cast<int>(mode), rc.c_str(),
                                                            static_cast<int>(playerSlot), gt.c_str(), nullptr, nullptr));
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeNetplayDiscoverLan(JNIEnv* env, jclass, jint timeoutMs) {
    StormNetplayLanRoom rooms[16]{};
    int n = storm_neogeo_netplay_discover_lan(rooms, 16, static_cast<int>(timeoutMs));
    if (env->ExceptionCheck()) env->ExceptionClear();
    jclass strCls = env->FindClass("java/lang/String");
    if (!strCls || env->ExceptionCheck()) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
    jobjectArray arr = env->NewObjectArray(n > 0 ? n : 0, strCls, nullptr);
    if (!arr || env->ExceptionCheck()) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(strCls);
        return nullptr;
    }
    for (int i = 0; i < n; ++i) {
        char line[512]{};
        std::snprintf(line, sizeof(line), "%s|%u|%s|%s|%s|%d",
                      rooms[i].host_ip, static_cast<unsigned>(rooms[i].port),
                      rooms[i].room_name, rooms[i].emulator, rooms[i].game_title, rooms[i].player_count);
        jstring s = safe_new_string_utf(env, line);
        env->SetObjectArrayElement(arr, i, s);
        if (s) env->DeleteLocalRef(s);
    }
    env->DeleteLocalRef(strCls);
    return arr;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeNetplayPushRelayPacket(JNIEnv* env, jclass, jlong handle, jint frame, jint channel,
                               jint playerSlot, jint flags, jbyteArray payload) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    jbyte* ptr = nullptr;
    jsize len = 0;
    if (payload) {
        len = env->GetArrayLength(payload);
        if (len > 0) ptr = env->GetByteArrayElements(payload, nullptr);
    }
    int rc = storm_neogeo_netplay_push_relay_packet(ctx, static_cast<uint32_t>(frame), static_cast<uint16_t>(channel),
                                             static_cast<uint8_t>(playerSlot), static_cast<uint8_t>(flags),
                                             reinterpret_cast<const uint8_t*>(ptr),
                                             static_cast<uint16_t>(len > 0 ? len : 0));
    if (ptr) env->ReleaseByteArrayElements(payload, ptr, JNI_ABORT);
    return static_cast<jint>(rc);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeNetplayGetStatus(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    StormNetplayStatus st{};
    if (storm_neogeo_netplay_get_status(ctx, &st) != 0) return safe_new_string_utf(env, "");
    char buf[384]{};
    std::snprintf(buf, sizeof(buf), "%d|%d|%d|%d|%d|%d|%llu|%llu|%s|%s",
                  st.mode, st.active, st.connected, st.player_slot, st.player_count, st.ping_ms,
                  static_cast<unsigned long long>(st.tx_packets),
                  static_cast<unsigned long long>(st.rx_packets),
                  st.room_code, st.status_text);
    return safe_new_string_utf(env, buf);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeNetplayStop(JNIEnv*, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    storm_neogeo_netplay_stop(ctx);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeNetplaySetRelayInfo(JNIEnv*, jclass, jlong handle, jint playerCount, jint pingMs) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    return static_cast<jint>(storm_neogeo_netplay_set_relay_info(ctx, static_cast<int>(playerCount), static_cast<int>(pingMs)));
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_neogeo_NativeCore_nativeNetplayPopOutboundPackets(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormNeogeoContext*>(handle);
    if (env->ExceptionCheck()) env->ExceptionClear();
    jclass strCls = env->FindClass("java/lang/String");
    if (!strCls || env->ExceptionCheck()) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
    if (!ctx) {
        jobjectArray empty = env->NewObjectArray(0, strCls, nullptr);
        env->DeleteLocalRef(strCls);
        return empty;
    }
    std::vector<std::string> items;
    items.reserve(16);
    uint8_t buf[256]{};
    for (int i = 0; i < 16; ++i) {
        uint32_t frame = 0;
        uint16_t channel = 0;
        uint8_t slot = 0;
        uint8_t flags = 0;
        int len = storm_neogeo_netplay_pop_outbound_packet(ctx, &frame, &channel, &slot, &flags, buf, sizeof(buf));
        if (len <= 0) break;
        static constexpr char kHex[] = "0123456789abcdef";
        std::string hex;
        hex.reserve(static_cast<size_t>(len) * 2);
        for (int b = 0; b < len; ++b) {
            hex.push_back(kHex[(buf[b] >> 4) & 0xF]);
            hex.push_back(kHex[buf[b] & 0xF]);
        }
        char hdr[96]{};
        std::snprintf(hdr, sizeof(hdr), "%u|%u|%u|%u|",
                      static_cast<unsigned>(frame), static_cast<unsigned>(channel),
                      static_cast<unsigned>(slot), static_cast<unsigned>(flags));
        items.push_back(std::string(hdr) + hex);
    }
    jobjectArray arr = env->NewObjectArray(static_cast<jsize>(items.size()), strCls, nullptr);
    if (!arr || env->ExceptionCheck()) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(strCls);
        return nullptr;
    }
    for (size_t i = 0; i < items.size(); ++i) {
        jstring s = safe_new_string_utf(env, items[i].c_str());
        env->SetObjectArrayElement(arr, static_cast<jsize>(i), s);
        if (s) env->DeleteLocalRef(s);
    }
    env->DeleteLocalRef(strCls);
    return arr;
}

} // extern "C"

#endif // ANDROID
