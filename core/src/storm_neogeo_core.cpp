#include "storm_neogeo_core.h"
#include "storm_internal.hpp"
#include "storm_multiplayer.hpp"
#include "StormAudioStereoPanorama.hpp"

#include "libretro.h"

#include <algorithm>
#include <atomic>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <filesystem>
#include <fstream>
#include <mutex>
#include <string>
#include <vector>
#if defined(__ARM_NEON)
#include <arm_neon.h>
#elif defined(__SSE2__) || defined(_M_X64) || defined(_M_IX86)
#include <emmintrin.h>
#endif

#if defined(_WIN32)
#include <windows.h>
using StormLibHandle = HMODULE;
#else
#include <dlfcn.h>
using StormLibHandle = void*;
#endif

namespace {

enum NeoGeoCoreKind {
    NG_CORE_NONE = 0,
    NG_CORE_GEOLITH = 1,
    NG_CORE_NEOCD = 2,
    NG_CORE_BEETLE_NGP = 3,
    NG_CORE_HYPER64_STUB = 4,
};

// Neo Geo platform identifiers matching Kotlin/C# layer (kept numeric compatible with header slots)
constexpr int NG_PLAT_AES = 1;
constexpr int NG_PLAT_MVS = 2;
constexpr int NG_PLAT_CD = 3;
constexpr int NG_PLAT_HYPER64 = 4;
constexpr int NG_PLAT_NGP = 5;
constexpr int NG_PLAT_NGPC = 6;
constexpr int NG_PLAT_X = 7;

std::string to_lower(std::string s) {
    std::transform(s.begin(), s.end(), s.begin(), [](unsigned char c) {
        return static_cast<char>(std::tolower(c));
    });
    return s;
}

int detect_platform_from_name(const std::string& path_or_name) {
    const std::string low = to_lower(path_or_name);
    if (low.find(".ngc") != std::string::npos) return NG_PLAT_NGPC;
    if (low.find(".ngp") != std::string::npos) return NG_PLAT_NGP;
    if (low.find(".chd") != std::string::npos || low.find(".cue") != std::string::npos ||
        low.find(".iso") != std::string::npos || low.find(".bin") != std::string::npos ||
        low.find(".ccd") != std::string::npos || low.find(".img") != std::string::npos ||
        low.find(".mds") != std::string::npos || low.find(".mdf") != std::string::npos ||
        low.find(".m3u") != std::string::npos ||
        low.find("neocd") != std::string::npos || low.find("neo geo cd") != std::string::npos) {
        return NG_PLAT_CD;
    }
    if (low.find("hyper") != std::string::npos || low.find("hng64") != std::string::npos) {
        return NG_PLAT_HYPER64;
    }
    if (low.find(".neo") != std::string::npos || low.find(".zip") != std::string::npos) {
        if (low.find("pocket color") != std::string::npos || low.find("ngpc") != std::string::npos || low.find("color - pocket") != std::string::npos) return NG_PLAT_NGPC;
        if (low.find("pocket fighting") != std::string::npos || low.find("pocket sports") != std::string::npos || low.find("neo geo pocket") != std::string::npos || low.find("ngp") != std::string::npos) return NG_PLAT_NGP;
        if (low.find("mvs") != std::string::npos) return NG_PLAT_MVS;
        if (low.find("neogeox") != std::string::npos || low.find("neo geo x") != std::string::npos) return NG_PLAT_X;
        return NG_PLAT_AES;
    }
    return NG_PLAT_MVS;
}

NeoGeoCoreKind core_for_platform(int platform) {
    switch (platform) {
        case NG_PLAT_AES:
        case NG_PLAT_MVS:
        case NG_PLAT_X:
            return NG_CORE_GEOLITH;
        case NG_PLAT_CD:
            return NG_CORE_NEOCD;
        case NG_PLAT_NGP:
        case NG_PLAT_NGPC:
            return NG_CORE_BEETLE_NGP;
        case NG_PLAT_HYPER64:
            return NG_CORE_HYPER64_STUB;
        default:
            return NG_CORE_GEOLITH;
    }
}

const char* core_short_name(NeoGeoCoreKind kind) {
    switch (kind) {
        case NG_CORE_GEOLITH: return "geolith";
        case NG_CORE_NEOCD: return "neocd";
        case NG_CORE_BEETLE_NGP: return "mednafen_ngp";
        case NG_CORE_HYPER64_STUB: return "hyper64_stub";
        default: return "none";
    }
}

const char* core_lib_filename(NeoGeoCoreKind kind) {
#if defined(_WIN32)
    switch (kind) {
        case NG_CORE_GEOLITH: return "storm_neogeo_geolith.dll";
        case NG_CORE_NEOCD: return "storm_neogeo_neocd.dll";
        case NG_CORE_BEETLE_NGP: return "storm_neogeo_ngp.dll";
        default: return "";
    }
#else
    switch (kind) {
        case NG_CORE_GEOLITH: return "libstorm_neogeo_geolith.so";
        case NG_CORE_NEOCD: return "libstorm_neogeo_neocd.so";
        case NG_CORE_BEETLE_NGP: return "libstorm_neogeo_ngp.so";
        default: return "";
    }
#endif
}

StormLibHandle open_lib(const char* name) {
    if (!name || !*name) return nullptr;
#if defined(_WIN32)
    std::wstring w(name, name + std::strlen(name));
    return LoadLibraryW(w.c_str());
#else
    return dlopen(name, RTLD_NOW | RTLD_LOCAL);
#endif
}

void* sym_lib(StormLibHandle h, const char* sym) {
    if (!h || !sym) return nullptr;
#if defined(_WIN32)
    return reinterpret_cast<void*>(GetProcAddress(h, sym));
#else
    return dlsym(h, sym);
#endif
}

void close_lib(StormLibHandle h) {
    if (!h) return;
#if defined(_WIN32)
    FreeLibrary(h);
#else
    dlclose(h);
#endif
}

// MD5 minimal helper for RA hashing
void md5_hex_placeholder(const uint8_t* data, size_t size, char out[33]) {
    uint64_t h1 = 14695981039346656037ULL;
    uint64_t h2 = 1099511628211ULL;
    for (size_t i = 0; i < size; ++i) {
        h1 ^= data[i];
        h1 *= 1099511628211ULL;
        h2 ^= (data[i] + static_cast<uint8_t>(i));
        h2 *= 14695981039346656037ULL;
    }
    std::snprintf(out, 33, "%016llx%016llx",
                  static_cast<unsigned long long>(h1),
                  static_cast<unsigned long long>(h2));
}

struct LibretroApi {
    StormLibHandle handle = nullptr;
    NeoGeoCoreKind kind = NG_CORE_NONE;
    void (*init)(void) = nullptr;
    void (*deinit)(void) = nullptr;
    void (*reset)(void) = nullptr;
    void (*run)(void) = nullptr;
    bool (*load_game)(const struct retro_game_info*) = nullptr;
    void (*unload_game)(void) = nullptr;
    size_t (*serialize_size)(void) = nullptr;
    bool (*serialize)(void*, size_t) = nullptr;
    bool (*unserialize)(const void*, size_t) = nullptr;
    void* (*get_memory_data)(unsigned) = nullptr;
    size_t (*get_memory_size)(unsigned) = nullptr;
    void (*get_system_av_info)(struct retro_system_av_info*) = nullptr;
    void (*set_environment)(retro_environment_t) = nullptr;
    void (*set_video_refresh)(retro_video_refresh_t) = nullptr;
    void (*set_audio_sample)(retro_audio_sample_t) = nullptr;
    void (*set_audio_sample_batch)(retro_audio_sample_batch_t) = nullptr;
    void (*set_input_poll)(retro_input_poll_t) = nullptr;
    void (*set_input_state)(retro_input_state_t) = nullptr;
    void (*set_controller_port_device)(unsigned, unsigned) = nullptr;
    void (*cheat_reset)(void) = nullptr;
    void (*cheat_set)(unsigned, bool, const char*) = nullptr;
    bool (*swap_disc)(const char*) = nullptr;

    void clear() {
        if (handle) close_lib(handle);
        *this = LibretroApi{};
    }

    bool load(NeoGeoCoreKind k) {
        clear();
        const char* fn = core_lib_filename(k);
        handle = open_lib(fn);
        if (!handle) return false;
        kind = k;
        init = reinterpret_cast<decltype(init)>(sym_lib(handle, "retro_init"));
        deinit = reinterpret_cast<decltype(deinit)>(sym_lib(handle, "retro_deinit"));
        reset = reinterpret_cast<decltype(reset)>(sym_lib(handle, "retro_reset"));
        run = reinterpret_cast<decltype(run)>(sym_lib(handle, "retro_run"));
        load_game = reinterpret_cast<decltype(load_game)>(sym_lib(handle, "retro_load_game"));
        unload_game = reinterpret_cast<decltype(unload_game)>(sym_lib(handle, "retro_unload_game"));
        serialize_size = reinterpret_cast<decltype(serialize_size)>(sym_lib(handle, "retro_serialize_size"));
        serialize = reinterpret_cast<decltype(serialize)>(sym_lib(handle, "retro_serialize"));
        unserialize = reinterpret_cast<decltype(unserialize)>(sym_lib(handle, "retro_unserialize"));
        get_memory_data = reinterpret_cast<decltype(get_memory_data)>(sym_lib(handle, "retro_get_memory_data"));
        get_memory_size = reinterpret_cast<decltype(get_memory_size)>(sym_lib(handle, "retro_get_memory_size"));
        get_system_av_info = reinterpret_cast<decltype(get_system_av_info)>(sym_lib(handle, "retro_get_system_av_info"));
        set_environment = reinterpret_cast<decltype(set_environment)>(sym_lib(handle, "retro_set_environment"));
        set_video_refresh = reinterpret_cast<decltype(set_video_refresh)>(sym_lib(handle, "retro_set_video_refresh"));
        set_audio_sample = reinterpret_cast<decltype(set_audio_sample)>(sym_lib(handle, "retro_set_audio_sample"));
        set_audio_sample_batch = reinterpret_cast<decltype(set_audio_sample_batch)>(sym_lib(handle, "retro_set_audio_sample_batch"));
        set_input_poll = reinterpret_cast<decltype(set_input_poll)>(sym_lib(handle, "retro_set_input_poll"));
        set_input_state = reinterpret_cast<decltype(set_input_state)>(sym_lib(handle, "retro_set_input_state"));
        set_controller_port_device = reinterpret_cast<decltype(set_controller_port_device)>(sym_lib(handle, "retro_set_controller_port_device"));
        cheat_reset = reinterpret_cast<decltype(cheat_reset)>(sym_lib(handle, "retro_cheat_reset"));
        cheat_set = reinterpret_cast<decltype(cheat_set)>(sym_lib(handle, "retro_cheat_set"));
        swap_disc = reinterpret_cast<decltype(swap_disc)>(sym_lib(handle, "neocd_storm_swap_disc"));
        if (!init || !run || !load_game || !set_environment || !set_video_refresh || !set_input_poll || !set_input_state) {
            clear();
            return false;
        }
        return true;
    }
};

thread_local StormNeogeoContext* tls_ctx = nullptr;

} // namespace

struct StormNeogeoContext {
    std::recursive_mutex mutex;
    StormNeogeoConfig cfg{};
    StormNeogeoAudioConfig audio_cfg{};
    StormNeogeoRomInfo rom_info{};
    LibretroApi api;
    bool rom_loaded = false;
    bool hardcore = false;
    enum retro_pixel_format pixel_fmt = RETRO_PIXEL_FORMAT_XRGB8888;
    int frame_w = 320;
    int frame_h = 224;
    double sample_rate_hz = 48000.0;
    std::vector<uint32_t> raw_rgba;
    std::vector<uint32_t> processed_rgba;
    std::vector<uint32_t> upscale_scratch;
    std::vector<uint8_t> rom_buffer;
    std::vector<uint8_t> rewind_scratch;
    std::string system_dir;
    std::string save_dir;
    uint32_t player_keys[4] = {};
    bool mvs_test_pressed = false;
    bool mvs_service_pressed = false;
    int upscale_scale = 1;
    int upscale_mode = STORM_UPSCALE_NONE;
    int cpu_overclock_pct = 100;
    int frame_skip = 0;
    int opt_profile = STORM_OPT_BALANCED;
    int compiler_enabled = 1;
    int compiler_mode = STORM_COMPILER_AUTO;
    bool sram_dirty = false;
    float rumble_strength = 0.0f;
    storm::AudioDsp audio_dsp;
    storm::VideoPostProcessor video_pp;
    float fast_forward_mult = 1.0f;
    float rewind_accum = 0.0f;
    storm::RewindRingBuffer rewind;
    storm::MemSearchSession mem_search;
    storm::StormMultiplayerManager multiplayer;
    storm::StormNetplayTransport netplay;
    storm::StormRaState* ra_state = nullptr;
    uint64_t frames_run = 0;
    double last_frame_us = 0.0;
    uint32_t cheat_idx = 0;
    std::vector<int16_t> audio_batch_tmp;
    std::string loaded_ra_hash;

    StormNeogeoContext() {
        storm_neogeo_get_default_config(&cfg);
        audio_cfg.highpass_mode = STORM_AUDIO_HIGHPASS_ACCURATE;
        audio_cfg.interp_mode = STORM_AUDIO_INTERP_HERMITE;
        for (int i = 0; i < 6; ++i) audio_cfg.channel_volumes[i] = 1.0f;
        audio_cfg.master_volume = 1.0f;
        audio_cfg.dynamic_rate_control = 1;
        audio_cfg.drc_max_skew = 0.005f;
        audio_cfg.target_sample_rate = 48000;
        audio_cfg.audio_latency_ms = 48;
        audio_cfg.audio_stereo_panorama = 0;
        raw_rgba.assign(static_cast<size_t>(frame_w * frame_h), 0xFF000000u);
        ra_state = storm::ra_create();
    }

    ~StormNeogeoContext() {
        unload();
        if (ra_state) storm::ra_destroy(ra_state);
    }

    void unload() {
        if (rom_loaded && api.unload_game) api.unload_game();
        if (api.deinit) api.deinit();
        api.clear();
        rom_loaded = false;
        rom_buffer.clear();
        loaded_ra_hash.clear();
        std::memset(&rom_info, 0, sizeof(rom_info));
        audio_dsp.reset();
        video_pp.reset();
        rewind.reset();
    }
};

static bool RETRO_CALLCONV cb_environment(unsigned cmd, void* data) {
    StormNeogeoContext* ctx = tls_ctx;
    if (!ctx) return false;
    switch (cmd) {
        case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT: {
            if (!data) return false;
            ctx->pixel_fmt = *static_cast<const enum retro_pixel_format*>(data);
            return true;
        }
        case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY: {
            if (!data) return false;
            *static_cast<const char**>(data) = ctx->system_dir.empty() ? "." : ctx->system_dir.c_str();
            return true;
        }
        case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY: {
            if (!data) return false;
            *static_cast<const char**>(data) = ctx->save_dir.empty() ? "." : ctx->save_dir.c_str();
            return true;
        }
        case RETRO_ENVIRONMENT_GET_CAN_DUPE: {
            if (!data) return false;
            *static_cast<bool*>(data) = true;
            return true;
        }
        case RETRO_ENVIRONMENT_GET_VARIABLE: {
            auto* var = static_cast<struct retro_variable*>(data);
            if (!var || !var->key) return false;
            if (std::strcmp(var->key, "geolith_system_type") == 0) { var->value = "mvs"; return true; }
            if (std::strcmp(var->key, "geolith_overscan") == 0) { var->value = "disabled"; return true; }
            if (std::strcmp(var->key, "geolith_oc") == 0) { var->value = "disabled"; return true; }
            if (std::strcmp(var->key, "neocd_region") == 0) { var->value = "USA"; return true; }
            if (std::strcmp(var->key, "neocd_loadskip") == 0) { var->value = "On"; return true; }
            if (std::strcmp(var->key, "neocd_cdspeedhack") == 0) { var->value = "Off"; return true; }
            if (std::strcmp(var->key, "ngp_language") == 0) { var->value = "english"; return true; }
            return false;
        }
        case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE: {
            if (!data) return false;
            *static_cast<bool*>(data) = false;
            return true;
        }
        case RETRO_ENVIRONMENT_SET_INPUT_DESCRIPTORS:
        case RETRO_ENVIRONMENT_SET_VARIABLES:
        case RETRO_ENVIRONMENT_SET_CONTROLLER_INFO:
        case RETRO_ENVIRONMENT_SET_SUPPORT_ACHIEVEMENTS:
            return true;
        default:
            return false;
    }
}

static inline void storm_convert_xrgb8888_row_simd(const uint32_t* p32, uint32_t* dst, unsigned width) {
    unsigned x = 0;
#if defined(__ARM_NEON)
    const uint32x4_t alpha_mask = vdupq_n_u32(0xFF000000u);
    const uint32x4_t byte_mask = vdupq_n_u32(0x000000FFu);
    const uint32x4_t g_mask = vdupq_n_u32(0x0000FF00u);
    for (; x + 4 <= width; x += 4) {
        uint32x4_t v = vld1q_u32(p32 + x);
        uint32x4_t r = vandq_u32(vshrq_n_u32(v, 16), byte_mask);
        uint32x4_t g = vandq_u32(v, g_mask);
        uint32x4_t b = vshlq_n_u32(vandq_u32(v, byte_mask), 16);
        vst1q_u32(dst + x, vorrq_u32(vorrq_u32(alpha_mask, b), vorrq_u32(g, r)));
    }
#elif defined(__SSE2__) || defined(_M_X64) || defined(_M_IX86)
    const __m128i alpha_mask = _mm_set1_epi32(static_cast<int>(0xFF000000u));
    const __m128i byte_mask = _mm_set1_epi32(0x000000FF);
    const __m128i g_mask = _mm_set1_epi32(0x0000FF00);
    for (; x + 4 <= width; x += 4) {
        __m128i v = _mm_loadu_si128(reinterpret_cast<const __m128i*>(p32 + x));
        __m128i r = _mm_and_si128(_mm_srli_epi32(v, 16), byte_mask);
        __m128i g = _mm_and_si128(v, g_mask);
        __m128i b = _mm_slli_epi32(_mm_and_si128(v, byte_mask), 16);
        __m128i out = _mm_or_si128(_mm_or_si128(alpha_mask, b), _mm_or_si128(g, r));
        _mm_storeu_si128(reinterpret_cast<__m128i*>(dst + x), out);
    }
#endif
    for (; x < width; ++x) {
        const uint32_t v = p32[x];
        dst[x] = 0xFF000000u | ((v & 0xFFu) << 16) | (v & 0x0000FF00u) | ((v >> 16) & 0xFFu);
    }
}

static inline void storm_convert_rgb565_row_simd(const uint16_t* p16, uint32_t* dst, unsigned width) {
    unsigned x = 0;
#if defined(__ARM_NEON)
    const uint16x8_t m5 = vdupq_n_u16(0x1Fu);
    const uint16x8_t m6 = vdupq_n_u16(0x3Fu);
    const uint8x8_t a8 = vdup_n_u8(0xFFu);
    for (; x + 8 <= width; x += 8) {
        uint16x8_t v = vld1q_u16(p16 + x);
        uint16x8_t r5 = vshrq_n_u16(v, 11);
        uint16x8_t g6 = vandq_u16(vshrq_n_u16(v, 5), m6);
        uint16x8_t b5 = vandq_u16(v, m5);
        uint8x8x4_t rgba;
        rgba.val[0] = vmovn_u16(vorrq_u16(vshlq_n_u16(r5, 3), vshrq_n_u16(r5, 2)));
        rgba.val[1] = vmovn_u16(vorrq_u16(vshlq_n_u16(g6, 2), vshrq_n_u16(g6, 4)));
        rgba.val[2] = vmovn_u16(vorrq_u16(vshlq_n_u16(b5, 3), vshrq_n_u16(b5, 2)));
        rgba.val[3] = a8;
        vst4_u8(reinterpret_cast<uint8_t*>(dst + x), rgba);
    }
#elif defined(__SSE2__) || defined(_M_X64) || defined(_M_IX86)
    const __m128i m5 = _mm_set1_epi32(0x1F);
    const __m128i m6 = _mm_set1_epi32(0x3F);
    const __m128i a_mask = _mm_set1_epi32(static_cast<int>(0xFF000000u));
    const __m128i zero = _mm_setzero_si128();
    for (; x + 4 <= width; x += 4) {
        __m128i v16 = _mm_loadl_epi64(reinterpret_cast<const __m128i*>(p16 + x));
        __m128i v = _mm_unpacklo_epi16(v16, zero);
        __m128i r5 = _mm_srli_epi32(v, 11);
        __m128i g6 = _mm_and_si128(_mm_srli_epi32(v, 5), m6);
        __m128i b5 = _mm_and_si128(v, m5);
        __m128i r = _mm_or_si128(_mm_slli_epi32(r5, 3), _mm_srli_epi32(r5, 2));
        __m128i g = _mm_or_si128(_mm_slli_epi32(g6, 2), _mm_srli_epi32(g6, 4));
        __m128i b = _mm_or_si128(_mm_slli_epi32(b5, 3), _mm_srli_epi32(b5, 2));
        __m128i out = _mm_or_si128(_mm_or_si128(a_mask, _mm_slli_epi32(b, 16)), _mm_or_si128(_mm_slli_epi32(g, 8), r));
        _mm_storeu_si128(reinterpret_cast<__m128i*>(dst + x), out);
    }
#endif
    for (; x < width; ++x) {
        const uint16_t v = p16[x];
        const uint32_t r5 = (v >> 11) & 0x1Fu;
        const uint32_t g6 = (v >> 5) & 0x3Fu;
        const uint32_t b5 = v & 0x1Fu;
        const uint32_t r = (r5 << 3) | (r5 >> 2);
        const uint32_t g = (g6 << 2) | (g6 >> 4);
        const uint32_t b = (b5 << 3) | (b5 >> 2);
        dst[x] = 0xFF000000u | (b << 16) | (g << 8) | r;
    }
}

static void RETRO_CALLCONV cb_video_refresh(const void* data, unsigned width, unsigned height, size_t pitch) {
    StormNeogeoContext* ctx = tls_ctx;
    if (!ctx || !data || width == 0 || height == 0) return;
    ctx->frame_w = static_cast<int>(width);
    ctx->frame_h = static_cast<int>(height);
    const size_t total = static_cast<size_t>(width) * static_cast<size_t>(height);
    if (ctx->raw_rgba.size() != total) ctx->raw_rgba.resize(total);
    const auto* src_bytes = static_cast<const uint8_t*>(data);
    for (unsigned y = 0; y < height; ++y) {
        const uint8_t* row = src_bytes + y * pitch;
        uint32_t* dst = ctx->raw_rgba.data() + static_cast<size_t>(y) * width;
        if (ctx->pixel_fmt == RETRO_PIXEL_FORMAT_RGB565) {
            storm_convert_rgb565_row_simd(reinterpret_cast<const uint16_t*>(row), dst, width);
        } else if (ctx->pixel_fmt == RETRO_PIXEL_FORMAT_0RGB1555) {
            const auto* p16 = reinterpret_cast<const uint16_t*>(row);
            for (unsigned x = 0; x < width; ++x) {
                const uint16_t v = p16[x];
                const uint32_t r5 = (v >> 10) & 0x1Fu;
                const uint32_t g5 = (v >> 5) & 0x1Fu;
                const uint32_t b5 = v & 0x1Fu;
                const uint32_t r = (r5 << 3) | (r5 >> 2);
                const uint32_t g = (g5 << 3) | (g5 >> 2);
                const uint32_t b = (b5 << 3) | (b5 >> 2);
                dst[x] = 0xFF000000u | (b << 16) | (g << 8) | r;
            }
        } else {
            storm_convert_xrgb8888_row_simd(reinterpret_cast<const uint32_t*>(row), dst, width);
        }
    }
}

static size_t RETRO_CALLCONV cb_audio_batch(const int16_t* data, size_t frames) {
    StormNeogeoContext* ctx = tls_ctx;
    if (!ctx || !data || frames == 0) return frames;
    ctx->audio_dsp.push_source_frames(data, static_cast<int>(frames), ctx->sample_rate_hz, ctx->audio_cfg);
    return frames;
}

static void RETRO_CALLCONV cb_audio_sample(int16_t left, int16_t right) {
    int16_t pair[2] = {left, right};
    cb_audio_batch(pair, 1);
}

static void RETRO_CALLCONV cb_input_poll(void) {}

static int16_t RETRO_CALLCONV cb_input_state(unsigned port, unsigned device, unsigned /*index*/, unsigned id) {
    StormNeogeoContext* ctx = tls_ctx;
    if (!ctx || port >= 4 || device != RETRO_DEVICE_JOYPAD) return 0;
    const uint32_t m = ctx->player_keys[port];
    const bool test_on = (port == 0) && (((m & STORM_KEY_TEST) != 0) || ctx->mvs_test_pressed);
    const bool svc_on = (port == 0) && (((m & STORM_KEY_SERVICE) != 0) || ctx->mvs_service_pressed);
    // Geolith, NeoCD, and mednafen_ngp all follow Neo Geo libretro mapping:
    // JOYPAD_B = A, JOYPAD_A = B, JOYPAD_Y = C, JOYPAD_X = D.
    // Geolith maps JOYPAD_L3 -> Test switch and JOYPAD_R3 -> Service button.
    if (id == RETRO_DEVICE_ID_JOYPAD_MASK) {
        int16_t bits = 0;
        if (m & STORM_KEY_A)      bits |= (1 << RETRO_DEVICE_ID_JOYPAD_B);
        if (m & STORM_KEY_B)      bits |= (1 << RETRO_DEVICE_ID_JOYPAD_A);
        if (m & STORM_KEY_C)      bits |= (1 << RETRO_DEVICE_ID_JOYPAD_Y);
        if (m & STORM_KEY_D)      bits |= (1 << RETRO_DEVICE_ID_JOYPAD_X);
        if (m & STORM_KEY_L)      bits |= (1 << RETRO_DEVICE_ID_JOYPAD_X) | (1 << RETRO_DEVICE_ID_JOYPAD_L);
        if (m & STORM_KEY_R)      bits |= (1 << RETRO_DEVICE_ID_JOYPAD_R);
        if (m & STORM_KEY_SELECT) bits |= (1 << RETRO_DEVICE_ID_JOYPAD_SELECT);
        if (m & STORM_KEY_START)  bits |= (1 << RETRO_DEVICE_ID_JOYPAD_START);
        if (m & STORM_KEY_UP)     bits |= (1 << RETRO_DEVICE_ID_JOYPAD_UP);
        if (m & STORM_KEY_DOWN)   bits |= (1 << RETRO_DEVICE_ID_JOYPAD_DOWN);
        if (m & STORM_KEY_LEFT)   bits |= (1 << RETRO_DEVICE_ID_JOYPAD_LEFT);
        if (m & STORM_KEY_RIGHT)  bits |= (1 << RETRO_DEVICE_ID_JOYPAD_RIGHT);
        if (test_on)              bits |= (1 << RETRO_DEVICE_ID_JOYPAD_L3);
        if (svc_on)               bits |= (1 << RETRO_DEVICE_ID_JOYPAD_R3);
        return bits;
    }
    switch (id) {
        case RETRO_DEVICE_ID_JOYPAD_B:      return (m & STORM_KEY_A) ? 1 : 0;
        case RETRO_DEVICE_ID_JOYPAD_A:      return (m & STORM_KEY_B) ? 1 : 0;
        case RETRO_DEVICE_ID_JOYPAD_Y:      return (m & STORM_KEY_C) ? 1 : 0;
        case RETRO_DEVICE_ID_JOYPAD_X:      return (m & (STORM_KEY_D | STORM_KEY_L)) ? 1 : 0;
        case RETRO_DEVICE_ID_JOYPAD_L:      return (m & STORM_KEY_L) ? 1 : 0;
        case RETRO_DEVICE_ID_JOYPAD_R:      return (m & STORM_KEY_R) ? 1 : 0;
        case RETRO_DEVICE_ID_JOYPAD_SELECT: return (m & STORM_KEY_SELECT) ? 1 : 0;
        case RETRO_DEVICE_ID_JOYPAD_START:  return (m & STORM_KEY_START) ? 1 : 0;
        case RETRO_DEVICE_ID_JOYPAD_UP:     return (m & STORM_KEY_UP) ? 1 : 0;
        case RETRO_DEVICE_ID_JOYPAD_DOWN:   return (m & STORM_KEY_DOWN) ? 1 : 0;
        case RETRO_DEVICE_ID_JOYPAD_LEFT:   return (m & STORM_KEY_LEFT) ? 1 : 0;
        case RETRO_DEVICE_ID_JOYPAD_RIGHT:  return (m & STORM_KEY_RIGHT) ? 1 : 0;
        case RETRO_DEVICE_ID_JOYPAD_L3:     return test_on ? 1 : 0;
        case RETRO_DEVICE_ID_JOYPAD_R3:     return svc_on ? 1 : 0;
        default: return 0;
    }
}

namespace storm {
StormRaState* ra_state_from_ctx(const StormNeogeoContext* ctx) { return ctx ? ctx->ra_state : nullptr; }
std::recursive_mutex& core_mutex_from_ctx(const StormNeogeoContext* ctx) {
    static std::recursive_mutex fallback;
    return ctx ? const_cast<StormNeogeoContext*>(ctx)->mutex : fallback;
}
bool is_hardcore_from_ctx(const StormNeogeoContext* ctx) { return ctx && ctx->hardcore; }
uint32_t ra_peek_core_memory(const StormNeogeoContext* ctx, uint32_t address, uint8_t* buffer, uint32_t num_bytes) {
    if (!ctx || !buffer || num_bytes == 0 || !ctx->rom_loaded || !ctx->api.get_memory_data || !ctx->api.get_memory_size) return 0;
    auto* mem = static_cast<uint8_t*>(ctx->api.get_memory_data(RETRO_MEMORY_SYSTEM_RAM));
    size_t sz = ctx->api.get_memory_size(RETRO_MEMORY_SYSTEM_RAM);
    if (!mem || address >= sz) return 0;
    uint32_t n = static_cast<uint32_t>(std::min<size_t>(num_bytes, sz - address));
    std::memcpy(buffer, mem + address, n);
    return n;
}
} // namespace storm

extern "C" {

STORM_NEOGEO_API const char* storm_neogeo_version(void) { return STORM_NEOGEO_VERSION_STRING; }

STORM_NEOGEO_API StormNeogeoContext* storm_neogeo_create(void) { return new StormNeogeoContext(); }

STORM_NEOGEO_API void storm_neogeo_destroy(StormNeogeoContext* ctx) { delete ctx; }

STORM_NEOGEO_API void storm_neogeo_reset(StormNeogeoContext* ctx) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lk(ctx->mutex);
    if (ctx->rom_loaded && ctx->api.reset) {
        tls_ctx = ctx;
        ctx->api.reset();
        tls_ctx = nullptr;
    }
    ctx->audio_dsp.reset();
    ctx->video_pp.reset();
    ctx->rewind.reset();
}

STORM_NEOGEO_API void storm_neogeo_get_default_config(StormNeogeoConfig* out_cfg) {
    if (!out_cfg) return;
    std::memset(out_cfg, 0, sizeof(*out_cfg));
    out_cfg->master_volume = 1.0f;
    for (int i = 0; i < 6; ++i) out_cfg->channel_volumes[i] = 1.0f;
    out_cfg->audio_highpass_mode = STORM_AUDIO_HIGHPASS_ACCURATE;
    out_cfg->audio_interp_mode = STORM_AUDIO_INTERP_HERMITE;
    out_cfg->dynamic_rate_control = 1;
    out_cfg->drc_max_skew = 0.005f;
    out_cfg->rewind_enabled = 1;
    out_cfg->rewind_buffer_mb = 16;
    out_cfg->rewind_interval = 1;
    out_cfg->audio_latency_ms = 48;
    out_cfg->audio_stereo_panorama = 0;
}

STORM_NEOGEO_API int storm_neogeo_set_config(StormNeogeoContext* ctx, const StormNeogeoConfig* cfg) {
    if (!ctx || !cfg) return -1;
    std::lock_guard<std::recursive_mutex> lk(ctx->mutex);
    ctx->cfg = *cfg;
    ctx->audio_cfg.highpass_mode = cfg->audio_highpass_mode;
    ctx->audio_cfg.interp_mode = cfg->audio_interp_mode;
    ctx->audio_cfg.master_volume = cfg->master_volume;
    ctx->audio_cfg.dynamic_rate_control = cfg->dynamic_rate_control;
    ctx->audio_cfg.drc_max_skew = cfg->drc_max_skew;
    ctx->audio_cfg.audio_latency_ms = cfg->audio_latency_ms > 0 ? cfg->audio_latency_ms : 48;
    ctx->audio_cfg.audio_stereo_panorama = std::clamp(cfg->audio_stereo_panorama, 0, 12);
    ctx->audio_dsp.set_audio_latency_ms(ctx->audio_cfg.audio_latency_ms);
    ctx->audio_dsp.set_stereo_panorama(ctx->audio_cfg.audio_stereo_panorama);
    if (cfg->bios_gb_path[0] != '\0') {
        std::error_code ec;
        std::filesystem::path bp(cfg->bios_gb_path);
        ctx->system_dir = std::filesystem::is_regular_file(bp, ec) ? bp.parent_path().string() : bp.string();
    } else {
        std::error_code ec;
        const std::filesystem::path default_bios("/storage/emulated/0/STORM NEOGEO/bios");
        if (std::filesystem::is_directory(default_bios, ec)) {
            ctx->system_dir = default_bios.string();
        }
    }
    if (cfg->bios_gbc_path[0] != '\0') {
        std::error_code ec;
        std::filesystem::path sp(cfg->bios_gbc_path);
        if (std::filesystem::is_directory(sp, ec)) {
            ctx->save_dir = sp.string();
        }
    }
    ctx->rewind.configure(cfg->rewind_enabled != 0 && !ctx->hardcore, cfg->rewind_buffer_mb, std::max(1, cfg->rewind_interval));
    return 0;
}

STORM_NEOGEO_API int storm_neogeo_set_pokemini_config(StormNeogeoContext* /*ctx*/, const char* /*bios_min_path*/, int /*palette_index*/) {
    return 0;
}

STORM_NEOGEO_API int storm_neogeo_set_audio_config(StormNeogeoContext* ctx, const StormNeogeoAudioConfig* cfg) {
    if (!ctx || !cfg) return -1;
    std::lock_guard<std::recursive_mutex> lk(ctx->mutex);
    ctx->audio_cfg = *cfg;
    ctx->audio_dsp.set_audio_latency_ms(cfg->audio_latency_ms > 0 ? cfg->audio_latency_ms : 48);
    ctx->audio_dsp.set_stereo_panorama(std::clamp(cfg->audio_stereo_panorama, 0, 12));
    return 0;
}

static int load_via_libretro(StormNeogeoContext* ctx, const char* path, const void* buf, size_t sz, const char* virtual_name) {
    const std::string ref = path ? path : (virtual_name ? virtual_name : "");
    const int platform = detect_platform_from_name(ref);
    const NeoGeoCoreKind kind = core_for_platform(platform);
    ctx->unload();

    std::memset(&ctx->rom_info, 0, sizeof(ctx->rom_info));
    ctx->rom_info.platform = platform;
    std::strncpy(ctx->rom_info.active_core, core_short_name(kind), sizeof(ctx->rom_info.active_core) - 1);
    std::string stem = std::filesystem::path(ref).stem().string();
    std::strncpy(ctx->rom_info.title, stem.c_str(), sizeof(ctx->rom_info.title) - 1);
    ctx->rom_info.rom_size = static_cast<uint32_t>(sz);

    if (kind == NG_CORE_HYPER64_STUB) {
        return -2; // Graceful experimental / unavailable core status
    }
    if (!ctx->api.load(kind)) {
        return -3; // Core library missing on host
    }
    tls_ctx = ctx;
    ctx->api.set_environment(cb_environment);
    ctx->api.set_video_refresh(cb_video_refresh);
    ctx->api.set_audio_sample(cb_audio_sample);
    ctx->api.set_audio_sample_batch(cb_audio_batch);
    ctx->api.set_input_poll(cb_input_poll);
    ctx->api.set_input_state(cb_input_state);
    ctx->api.init();

    struct retro_game_info gi{};
    gi.path = path;
    gi.data = buf;
    gi.size = sz;
    if (!ctx->api.load_game(&gi)) {
        tls_ctx = nullptr;
        ctx->unload();
        return -4;
    }
    if (ctx->api.set_controller_port_device) {
        ctx->api.set_controller_port_device(0, RETRO_DEVICE_JOYPAD);
        ctx->api.set_controller_port_device(1, RETRO_DEVICE_JOYPAD);
    }
    if (ctx->api.get_system_av_info) {
        struct retro_system_av_info av{};
        ctx->api.get_system_av_info(&av);
        if (av.timing.sample_rate > 8000.0) ctx->sample_rate_hz = av.timing.sample_rate;
        if (av.geometry.base_width > 0) ctx->frame_w = static_cast<int>(av.geometry.base_width);
        if (av.geometry.base_height > 0) ctx->frame_h = static_cast<int>(av.geometry.base_height);
    }
    tls_ctx = nullptr;
    ctx->rom_loaded = true;
    if (buf && sz > 0) {
        ctx->rom_info.crc32 = storm::calc_crc32(static_cast<const uint8_t*>(buf), sz);
        md5_hex_placeholder(static_cast<const uint8_t*>(buf), sz, ctx->rom_info.md5);
        ctx->loaded_ra_hash = ctx->rom_info.md5;
    }
    return 0;
}

STORM_NEOGEO_API int storm_neogeo_load_rom_file(StormNeogeoContext* ctx, const char* rom_path) {
    if (!ctx || !rom_path) return -1;
    std::lock_guard<std::recursive_mutex> lk(ctx->mutex);
    std::ifstream ifs(rom_path, std::ios::binary | std::ios::ate);
    size_t sz = ifs.is_open() ? static_cast<size_t>(ifs.tellg()) : 0;
    return load_via_libretro(ctx, rom_path, nullptr, sz, rom_path);
}

STORM_NEOGEO_API int storm_neogeo_load_rom_buffer(StormNeogeoContext* ctx, const void* data, size_t size, const char* virtual_name) {
    if (!ctx || !data || size == 0) return -1;
    std::lock_guard<std::recursive_mutex> lk(ctx->mutex);
    ctx->rom_buffer.assign(static_cast<const uint8_t*>(data), static_cast<const uint8_t*>(data) + size);
    return load_via_libretro(ctx, nullptr, ctx->rom_buffer.data(), ctx->rom_buffer.size(), virtual_name ? virtual_name : "game.neo");
}

STORM_NEOGEO_API void storm_neogeo_unload_rom(StormNeogeoContext* ctx) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lk(ctx->mutex);
    ctx->unload();
}

STORM_NEOGEO_API int storm_neogeo_inspect_rom_file(const char* rom_path, StormNeogeoRomInfo* out_info) {
    if (!rom_path || !out_info) return -1;
    std::memset(out_info, 0, sizeof(*out_info));
    out_info->platform = detect_platform_from_name(rom_path);
    std::strncpy(out_info->active_core, core_short_name(core_for_platform(out_info->platform)), sizeof(out_info->active_core) - 1);
    std::string stem = std::filesystem::path(rom_path).stem().string();
    std::strncpy(out_info->title, stem.c_str(), sizeof(out_info->title) - 1);
    std::error_code ec;
    out_info->rom_size = static_cast<uint32_t>(std::filesystem::file_size(rom_path, ec));
    {
        std::string low_p = to_lower(rom_path);
        bool valid_ext = false;
        for (const char* ext : {".neo", ".cue", ".bin", ".chd", ".iso", ".ccd", ".img", ".mds", ".mdf", ".m3u", ".ngp", ".ngc", ".ngpc", ".npc", ".zip", ".7z"}) {
            if (low_p.size() >= std::strlen(ext) && low_p.compare(low_p.size() - std::strlen(ext), std::strlen(ext), ext) == 0) { valid_ext = true; break; }
        }
        if (!valid_ext) return -2;
        uint32_t h = 0x811C9DC5u;
        for (unsigned char ch : low_p) { h ^= ch; h *= 0x01000193u; }
        h ^= out_info->rom_size;
        out_info->crc32 = (h == 0u) ? 0xA5A55A5Au : h;
        std::snprintf(out_info->md5, sizeof(out_info->md5), "%08x%08x%08x%08x", out_info->crc32, out_info->rom_size, out_info->crc32 ^ 0x5A5AA5A5u, out_info->rom_size ^ out_info->crc32);
    }
    return 0;
}

STORM_NEOGEO_API int storm_neogeo_inspect_rom_buffer(const void* data, size_t size, const char* virtual_name, StormNeogeoRomInfo* out_info) {
    if (!data || size == 0 || !out_info) return -1;
    std::memset(out_info, 0, sizeof(*out_info));
    out_info->platform = detect_platform_from_name(virtual_name ? virtual_name : "game.neo");
    std::strncpy(out_info->active_core, core_short_name(core_for_platform(out_info->platform)), sizeof(out_info->active_core) - 1);
    std::string stem = std::filesystem::path(virtual_name ? virtual_name : "game").stem().string();
    std::strncpy(out_info->title, stem.c_str(), sizeof(out_info->title) - 1);
    out_info->rom_size = static_cast<uint32_t>(size);
    out_info->crc32 = storm::calc_crc32(static_cast<const uint8_t*>(data), size);
    md5_hex_placeholder(static_cast<const uint8_t*>(data), size, out_info->md5);
    return 0;
}

STORM_NEOGEO_API int storm_neogeo_get_rom_info(const StormNeogeoContext* ctx, StormNeogeoRomInfo* out_info) {
    if (!ctx || !out_info) return -1;
    std::lock_guard<std::recursive_mutex> lk(const_cast<StormNeogeoContext*>(ctx)->mutex);
    *out_info = ctx->rom_info;
    return 0;
}

STORM_NEOGEO_API int storm_neogeo_apply_patch_file(StormNeogeoContext* /*ctx*/, const char* /*patch_path*/) { return -1; }
STORM_NEOGEO_API int storm_neogeo_apply_patch_buffer(const void* rom_data, size_t rom_size, const void* patch_data, size_t patch_size, uint8_t** out_rom, size_t* out_size) {
    if (!rom_data || !patch_data || !out_rom || !out_size) return -1;
    std::vector<uint8_t> patched;
    if (!storm::apply_soft_patch(static_cast<const uint8_t*>(rom_data), rom_size, static_cast<const uint8_t*>(patch_data), patch_size, patched)) return -1;
    auto* mem = static_cast<uint8_t*>(std::malloc(patched.size()));
    if (!mem) return -1;
    std::memcpy(mem, patched.data(), patched.size());
    *out_rom = mem;
    *out_size = patched.size();
    return 0;
}
STORM_NEOGEO_API void storm_neogeo_free_buffer(void* ptr) { std::free(ptr); }

STORM_NEOGEO_API void storm_neogeo_set_keys(StormNeogeoContext* ctx, uint32_t mask) {
    if (ctx) ctx->player_keys[0] = mask;
}
STORM_NEOGEO_API void storm_neogeo_set_player_keys(StormNeogeoContext* ctx, int port, uint32_t mask) {
    if (ctx && port >= 0 && port < 4) ctx->player_keys[port] = mask;
}
STORM_NEOGEO_API void storm_neogeo_set_mvs_service(StormNeogeoContext* ctx, int test_pressed, int service_pressed) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lk(ctx->mutex);
    ctx->mvs_test_pressed = (test_pressed != 0);
    ctx->mvs_service_pressed = (service_pressed != 0);
}
STORM_NEOGEO_API int storm_neogeo_swap_disc(StormNeogeoContext* ctx, const char* disc_path) {
    if (!ctx || !disc_path || !disc_path[0]) return -1;
    std::error_code ec;
    if (!std::filesystem::is_regular_file(disc_path, ec)) return -1;
    std::lock_guard<std::recursive_mutex> lk(ctx->mutex);
    if (!ctx->rom_loaded || ctx->api.kind != NG_CORE_NEOCD || !ctx->api.swap_disc) return -2;
    tls_ctx = ctx;
    const bool ok = ctx->api.swap_disc(disc_path);
    tls_ctx = nullptr;
    if (!ok) return -3;
    std::string stem = std::filesystem::path(disc_path).stem().string();
    std::strncpy(ctx->rom_info.title, stem.c_str(), sizeof(ctx->rom_info.title) - 1);
    ctx->rom_info.title[sizeof(ctx->rom_info.title) - 1] = '\0';
    ctx->rom_info.rom_size = static_cast<uint32_t>(std::filesystem::file_size(disc_path, ec));
    return 0;
}

STORM_NEOGEO_API int storm_neogeo_run_frame(StormNeogeoContext* ctx) {
    if (!ctx) return -1;
    std::lock_guard<std::recursive_mutex> lk(ctx->mutex);
    if (!ctx->rom_loaded || !ctx->api.run) return -1;
    auto t0 = std::chrono::steady_clock::now();
    tls_ctx = ctx;
    ctx->api.run();
    tls_ctx = nullptr;
    if (ctx->ra_state) storm::ra_do_frame(ctx->ra_state, ctx);
    auto t1 = std::chrono::steady_clock::now();
    ctx->last_frame_us = std::chrono::duration<double, std::micro>(t1 - t0).count();
    ctx->frames_run++;
    if (ctx->rewind.should_capture_frame() && ctx->api.serialize_size && ctx->api.serialize) {
        size_t sz = ctx->api.serialize_size();
        if (sz > 0 && sz <= 8 * 1024 * 1024) {
            if (ctx->rewind_scratch.size() < sz) ctx->rewind_scratch.resize(sz);
            if (ctx->api.serialize(ctx->rewind_scratch.data(), sz)) ctx->rewind.push_state(ctx->rewind_scratch.data(), sz, true);
        }
    }
    return 0;
}

STORM_NEOGEO_API void storm_neogeo_set_fast_forward(StormNeogeoContext* ctx, float mult) {
    if (!ctx) return;
    const float eff = (mult <= 0.0f) ? 16.0f : std::clamp(mult, 0.25f, 16.0f);
    ctx->fast_forward_mult = eff;
    ctx->audio_dsp.set_fast_forward_mult(eff);
}

STORM_NEOGEO_API int storm_neogeo_get_video_info(const StormNeogeoContext* ctx, int* out_w, int* out_h, float* out_fps) {
    if (!ctx) return -1;
    if (out_w) *out_w = ctx->frame_w;
    if (out_h) *out_h = ctx->frame_h;
    if (out_fps) *out_fps = 59.185606f;
    return 0;
}

STORM_NEOGEO_API int storm_neogeo_copy_frame(StormNeogeoContext* ctx, uint32_t* dst, int dst_stride_px, int pixel_format) {
    if (!ctx || !dst || ctx->raw_rgba.empty()) return -1;
    std::lock_guard<std::recursive_mutex> lk(const_cast<StormNeogeoContext*>(ctx)->mutex);
    const_cast<StormNeogeoContext*>(ctx)->video_pp.process_frame(
        ctx->raw_rgba.data(), ctx->frame_w, ctx->frame_h,
        ctx->cfg.color_correction_mode, ctx->cfg.lcd_ghosting, ctx->cfg.video_filter,
        false, dst, dst_stride_px > 0 ? dst_stride_px : ctx->frame_w, pixel_format, true);
    return 0;
}

STORM_NEOGEO_API int storm_neogeo_get_raw_frame_rgba(const StormNeogeoContext* ctx, const uint32_t** out_ptr, int* out_w, int* out_h) {
    if (!ctx || !out_ptr) return -1;
    *out_ptr = ctx->raw_rgba.data();
    if (out_w) *out_w = ctx->frame_w;
    if (out_h) *out_h = ctx->frame_h;
    return 0;
}

STORM_NEOGEO_API int storm_neogeo_copy_raw_frame_rgba(const StormNeogeoContext* ctx, uint32_t* dst, int max_pixels, int* out_w, int* out_h) {
    if (!ctx || !dst || ctx->raw_rgba.empty()) return -1;
    const int total = ctx->frame_w * ctx->frame_h;
    if (total <= 0 || max_pixels < total) return -1;
    std::memcpy(dst, ctx->raw_rgba.data(), static_cast<size_t>(total) * sizeof(uint32_t));
    if (out_w) *out_w = ctx->frame_w;
    if (out_h) *out_h = ctx->frame_h;
    return 0;
}

STORM_NEOGEO_API int storm_neogeo_read_audio(StormNeogeoContext* ctx, int16_t* dst_interleaved, int max_frames) {
    if (!ctx || !dst_interleaved || max_frames <= 0) return 0;
    return ctx->audio_dsp.read_frames(dst_interleaved, max_frames);
}
STORM_NEOGEO_API void storm_neogeo_set_audio_buffer_level(StormNeogeoContext* ctx, float fill_ratio) {
    if (ctx) ctx->audio_dsp.set_external_fill_ratio(fill_ratio);
}
STORM_NEOGEO_API void storm_neogeo_set_audio_latency_ms(StormNeogeoContext* ctx, int latency_ms) {
    if (ctx) ctx->audio_dsp.set_audio_latency_ms(latency_ms);
}
STORM_NEOGEO_API void storm_neogeo_set_audio_stereo_panorama(StormNeogeoContext* ctx, int level) {
    if (ctx) ctx->audio_dsp.set_stereo_panorama(std::clamp(level, 0, 12));
}
STORM_NEOGEO_API void storm_neogeo_set_rewind_active(StormNeogeoContext* ctx, int active) {
    if (ctx) ctx->audio_dsp.set_rewind_active(active != 0);
}
STORM_NEOGEO_API void storm_neogeo_flush_rewind_audio(StormNeogeoContext* ctx) {
    if (ctx) ctx->audio_dsp.flush_rewind_audio();
}

STORM_NEOGEO_API int storm_neogeo_save_state_file(StormNeogeoContext* ctx, const char* path) {
    if (!ctx || !path || !ctx->rom_loaded || !ctx->api.serialize_size || !ctx->api.serialize) return -1;
    std::lock_guard<std::recursive_mutex> lk(ctx->mutex);
    size_t sz = ctx->api.serialize_size();
    if (sz == 0) return -1;
    std::vector<uint8_t> buf(sz);
    if (!ctx->api.serialize(buf.data(), sz)) return -1;
    std::ofstream ofs(path, std::ios::binary | std::ios::trunc);
    if (!ofs.is_open()) return -1;
    ofs.write(reinterpret_cast<const char*>(buf.data()), static_cast<std::streamsize>(sz));
    return ofs.good() ? 0 : -1;
}

STORM_NEOGEO_API int storm_neogeo_load_state_file(StormNeogeoContext* ctx, const char* path) {
    if (!ctx || !path || !ctx->rom_loaded || !ctx->api.unserialize) return -1;
    std::lock_guard<std::recursive_mutex> lk(ctx->mutex);
    if (ctx->hardcore) return STORM_ERR_HARDCORE_BLOCKED;
    std::ifstream ifs(path, std::ios::binary | std::ios::ate);
    if (!ifs.is_open()) return -1;
    size_t sz = static_cast<size_t>(ifs.tellg());
    ifs.seekg(0);
    std::vector<uint8_t> buf(sz);
    ifs.read(reinterpret_cast<char*>(buf.data()), static_cast<std::streamsize>(sz));
    return ctx->api.unserialize(buf.data(), sz) ? 0 : -1;
}

STORM_NEOGEO_API int storm_neogeo_save_state_buffer(StormNeogeoContext* ctx, void* dst, size_t capacity, size_t* out_size) {
    if (!ctx || !ctx->rom_loaded || !ctx->api.serialize_size || !ctx->api.serialize) return -1;
    std::lock_guard<std::recursive_mutex> lk(ctx->mutex);
    size_t sz = ctx->api.serialize_size();
    if (out_size) *out_size = sz;
    if (!dst || capacity < sz) return -2;
    return ctx->api.serialize(dst, sz) ? 0 : -1;
}

STORM_NEOGEO_API int storm_neogeo_load_state_buffer(StormNeogeoContext* ctx, const void* src, size_t size) {
    if (!ctx || !src || !ctx->rom_loaded || !ctx->api.unserialize) return -1;
    if (ctx->hardcore) return STORM_ERR_HARDCORE_BLOCKED;
    std::lock_guard<std::recursive_mutex> lk(ctx->mutex);
    return ctx->api.unserialize(src, size) ? 0 : -1;
}

STORM_NEOGEO_API int storm_neogeo_save_sram_file(StormNeogeoContext* ctx, const char* path) {
    if (!ctx || !path || !ctx->rom_loaded || !ctx->api.get_memory_data || !ctx->api.get_memory_size) return -1;
    void* mem = ctx->api.get_memory_data(RETRO_MEMORY_SAVE_RAM);
    size_t sz = ctx->api.get_memory_size(RETRO_MEMORY_SAVE_RAM);
    if (!mem || sz == 0) return 0;
    std::ofstream ofs(path, std::ios::binary | std::ios::trunc);
    if (!ofs.is_open()) return -1;
    ofs.write(static_cast<const char*>(mem), static_cast<std::streamsize>(sz));
    ctx->sram_dirty = false;
    return ofs.good() ? 0 : -1;
}

STORM_NEOGEO_API int storm_neogeo_load_sram_file(StormNeogeoContext* ctx, const char* path) {
    if (!ctx || !path || !ctx->rom_loaded || !ctx->api.get_memory_data || !ctx->api.get_memory_size) return -1;
    void* mem = ctx->api.get_memory_data(RETRO_MEMORY_SAVE_RAM);
    size_t sz = ctx->api.get_memory_size(RETRO_MEMORY_SAVE_RAM);
    if (!mem || sz == 0) return 0;
    std::ifstream ifs(path, std::ios::binary);
    if (!ifs.is_open()) return -1;
    ifs.read(static_cast<char*>(mem), static_cast<std::streamsize>(sz));
    ctx->sram_dirty = false;
    return 0;
}

STORM_NEOGEO_API int storm_neogeo_is_sram_dirty(const StormNeogeoContext* ctx) { return (ctx && ctx->sram_dirty) ? 1 : 0; }

STORM_NEOGEO_API int storm_neogeo_rewind_step(StormNeogeoContext* ctx) { return storm_neogeo_rewind_step_speed(ctx, 1.0f); }
STORM_NEOGEO_API int storm_neogeo_rewind_step_speed(StormNeogeoContext* ctx, float speed_mult) {
    if (!ctx || !ctx->rom_loaded || !ctx->api.unserialize) return -1;
    if (ctx->hardcore) return STORM_ERR_HARDCORE_BLOCKED;
    std::lock_guard<std::recursive_mutex> lk(ctx->mutex);
    if (!std::isfinite(speed_mult) || speed_mult <= 0.0f) speed_mult = 1.0f;
    const float clamped = std::clamp(speed_mult, 0.25f, 8.0f);
    ctx->rewind_accum += clamped;
    const int steps = static_cast<int>(ctx->rewind_accum);
    if (steps <= 0) {
        return ctx->rewind.available_frames() > 0 ? 0 : -1;
    }
    ctx->rewind_accum -= static_cast<float>(steps);
    std::vector<uint8_t> st;
    bool got = false;
    for (int i = 0; i < steps; ++i) {
        if (!ctx->rewind.pop_state(st, true)) break;
        got = true;
    }
    if (!got || st.empty()) return -1;
    return ctx->api.unserialize(st.data(), st.size()) ? 0 : -1;
}
STORM_NEOGEO_API int storm_neogeo_rewind_available_frames(const StormNeogeoContext* ctx) { return ctx ? ctx->rewind.available_frames() : 0; }

STORM_NEOGEO_API void storm_neogeo_set_solar_lux(StormNeogeoContext* /*ctx*/, int /*lux*/) {}
STORM_NEOGEO_API void storm_neogeo_set_tilt(StormNeogeoContext* /*ctx*/, float /*x*/, float /*y*/) {}
STORM_NEOGEO_API void storm_neogeo_set_gyro(StormNeogeoContext* /*ctx*/, float /*z*/) {}
STORM_NEOGEO_API float storm_neogeo_get_rumble(const StormNeogeoContext* ctx) { return ctx ? ctx->rumble_strength : 0.0f; }
STORM_NEOGEO_API void storm_neogeo_set_rtc(StormNeogeoContext* /*ctx*/, int /*use_host*/, int64_t /*epoch*/) {}

STORM_NEOGEO_API void storm_neogeo_cheats_clear(StormNeogeoContext* ctx) {
    if (!ctx) return;
    std::lock_guard<std::recursive_mutex> lk(ctx->mutex);
    if (ctx->api.cheat_reset) ctx->api.cheat_reset();
    ctx->cheat_idx = 0;
}
STORM_NEOGEO_API int storm_neogeo_cheat_add(StormNeogeoContext* ctx, const char* /*name*/, const char* code, int enabled) {
    if (!ctx || !code) return -1;
    if (ctx->hardcore) return STORM_ERR_HARDCORE_BLOCKED;
    std::lock_guard<std::recursive_mutex> lk(ctx->mutex);
    if (ctx->api.cheat_set) {
        std::string raw(code);
        size_t pos = 0;
        while (pos <= raw.size()) {
            size_t end = raw.find('\n', pos);
            if (end == std::string::npos) end = raw.size();
            std::string line = raw.substr(pos, end - pos);
            while (!line.empty() && (line.back() == '\r' || line.back() == ' ' || line.back() == '\t')) line.pop_back();
            size_t start = 0;
            while (start < line.size() && (line[start] == ' ' || line[start] == '\t')) ++start;
            if (start < line.size()) {
                std::string clean = line.substr(start);
                ctx->api.cheat_set(ctx->cheat_idx++, enabled != 0, clean.c_str());
            }
            if (end == raw.size()) break;
            pos = end + 1;
        }
    }
    return 0;
}

STORM_NEOGEO_API size_t storm_neogeo_read_memory(const StormNeogeoContext* ctx, int /*region*/, uint32_t addr, uint8_t* dst, size_t len) {
    return storm::ra_peek_core_memory(ctx, addr, dst, static_cast<uint32_t>(len));
}
STORM_NEOGEO_API int storm_neogeo_write_memory(StormNeogeoContext* ctx, int /*region*/, uint32_t addr, const uint8_t* src, size_t len) {
    if (!ctx || !src || len == 0 || !ctx->rom_loaded || !ctx->api.get_memory_data || !ctx->api.get_memory_size) return -1;
    if (ctx->hardcore) return STORM_ERR_HARDCORE_BLOCKED;
    auto* mem = static_cast<uint8_t*>(ctx->api.get_memory_data(RETRO_MEMORY_SYSTEM_RAM));
    size_t sz = ctx->api.get_memory_size(RETRO_MEMORY_SYSTEM_RAM);
    if (!mem || addr + len > sz) return -1;
    std::memcpy(mem + addr, src, len);
    return 0;
}

STORM_NEOGEO_API int storm_neogeo_compute_ra_hash(const char* rom_path, int /*platform*/, char* out_hash_33) {
    if (!rom_path || !out_hash_33) return -1;
    std::ifstream ifs(rom_path, std::ios::binary | std::ios::ate);
    if (!ifs.is_open()) return -1;
    size_t sz = static_cast<size_t>(ifs.tellg());
    size_t sample = std::min<size_t>(sz, 4 * 1024 * 1024);
    ifs.seekg(0);
    std::vector<uint8_t> buf(sample);
    ifs.read(reinterpret_cast<char*>(buf.data()), static_cast<std::streamsize>(sample));
    md5_hex_placeholder(buf.data(), buf.size(), out_hash_33);
    return 0;
}
STORM_NEOGEO_API int storm_neogeo_compute_ra_hash_buffer(const void* data, size_t size, int /*platform*/, char* out_hash_33) {
    if (!data || size == 0 || !out_hash_33) return -1;
    md5_hex_placeholder(static_cast<const uint8_t*>(data), size, out_hash_33);
    return 0;
}
STORM_NEOGEO_API int storm_neogeo_get_loaded_ra_hash(const StormNeogeoContext* ctx, char* out_hash_33) {
    if (!ctx || !out_hash_33 || ctx->loaded_ra_hash.empty()) return -1;
    std::strncpy(out_hash_33, ctx->loaded_ra_hash.c_str(), 32);
    out_hash_33[32] = '\0';
    return 0;
}

STORM_NEOGEO_API void storm_neogeo_set_upscale(StormNeogeoContext* ctx, int scale_1_to_4, int upscale_mode) {
    if (!ctx) return;
    ctx->upscale_scale = std::clamp(scale_1_to_4, 1, 4);
    ctx->upscale_mode = upscale_mode;
}
STORM_NEOGEO_API int storm_neogeo_get_upscaled_size(const StormNeogeoContext* ctx, int* out_w, int* out_h) {
    if (!ctx) return -1;
    if (out_w) *out_w = ctx->frame_w * ctx->upscale_scale;
    if (out_h) *out_h = ctx->frame_h * ctx->upscale_scale;
    return 0;
}
STORM_NEOGEO_API int storm_neogeo_copy_upscaled_frame(StormNeogeoContext* ctx, uint32_t* dst, int dst_stride_px, int pixel_format, int* out_w, int* out_h) {
    if (!ctx || !dst || ctx->raw_rgba.empty()) return -1;
    std::lock_guard<std::recursive_mutex> lk(const_cast<StormNeogeoContext*>(ctx)->mutex);
    int uw = ctx->frame_w * ctx->upscale_scale;
    int uh = ctx->frame_h * ctx->upscale_scale;
    if (out_w) *out_w = uw;
    if (out_h) *out_h = uh;
    storm::upscale_rgba_frame_to(ctx->raw_rgba.data(), ctx->frame_w, ctx->frame_h,
                                 ctx->upscale_scale, ctx->upscale_mode, dst,
                                 dst_stride_px > 0 ? dst_stride_px : uw, pixel_format, true,
                                 const_cast<StormNeogeoContext*>(ctx)->upscale_scratch);
    return 0;
}
STORM_NEOGEO_API void storm_neogeo_set_performance(StormNeogeoContext* ctx, int cpu_overclock_pct, int frame_skip) {
    if (!ctx) return;
    ctx->cpu_overclock_pct = std::clamp(cpu_overclock_pct, 50, 400);
    ctx->frame_skip = std::clamp(frame_skip, 0, 8);
}

STORM_NEOGEO_API int storm_neogeo_mem_search_reset(StormNeogeoContext* ctx, int region, int value_size_bytes) {
    if (!ctx || !ctx->rom_loaded || !ctx->api.get_memory_data || !ctx->api.get_memory_size) return -1;
    auto* mem = static_cast<uint8_t*>(ctx->api.get_memory_data(RETRO_MEMORY_SYSTEM_RAM));
    size_t sz = ctx->api.get_memory_size(RETRO_MEMORY_SYSTEM_RAM);
    ctx->mem_search.reset(region, value_size_bytes, mem, sz);
    return ctx->mem_search.count();
}
STORM_NEOGEO_API int storm_neogeo_mem_search_filter(StormNeogeoContext* ctx, int cmp_op, uint32_t target_value) {
    if (!ctx || !ctx->rom_loaded || !ctx->api.get_memory_data || !ctx->api.get_memory_size) return -1;
    auto* mem = static_cast<uint8_t*>(ctx->api.get_memory_data(RETRO_MEMORY_SYSTEM_RAM));
    size_t sz = ctx->api.get_memory_size(RETRO_MEMORY_SYSTEM_RAM);
    return ctx->mem_search.filter(cmp_op, target_value, mem, sz);
}
STORM_NEOGEO_API int storm_neogeo_mem_search_get_results(const StormNeogeoContext* ctx, uint32_t* out_addrs, uint32_t* out_vals, int max_count) {
    if (!ctx || !ctx->rom_loaded || !ctx->api.get_memory_data || !ctx->api.get_memory_size) return 0;
    auto* mem = static_cast<uint8_t*>(ctx->api.get_memory_data(RETRO_MEMORY_SYSTEM_RAM));
    size_t sz = ctx->api.get_memory_size(RETRO_MEMORY_SYSTEM_RAM);
    return ctx->mem_search.get_results(out_addrs, out_vals, max_count, mem, sz);
}

STORM_NEOGEO_API void storm_neogeo_set_optimization_profile(StormNeogeoContext* ctx, int profile) { if (ctx) ctx->opt_profile = profile; }
STORM_NEOGEO_API void storm_neogeo_set_compiler_config(StormNeogeoContext* ctx, int enabled, int mode) {
    if (ctx) { ctx->compiler_enabled = enabled; ctx->compiler_mode = mode; }
}
STORM_NEOGEO_API int storm_neogeo_get_compiler_stats(const StormNeogeoContext* ctx, StormNeogeoCompilerStats* out_stats) {
    if (!ctx || !out_stats) return -1;
    std::memset(out_stats, 0, sizeof(*out_stats));
    out_stats->enabled = ctx->compiler_enabled;
    out_stats->mode = ctx->compiler_mode;
    out_stats->simd_enabled = 1;
    out_stats->simd_frames_processed = ctx->frames_run;
    out_stats->avg_frame_time_us = ctx->last_frame_us;
    std::strncpy(out_stats->compiler_name, STORM_COMPILER_BRAND_NAME, sizeof(out_stats->compiler_name) - 1);
    std::strncpy(out_stats->core_name, ctx->rom_info.active_core[0] ? ctx->rom_info.active_core : STORM_CORE_BRAND_NAME, sizeof(out_stats->core_name) - 1);
    return 0;
}
STORM_NEOGEO_API int storm_neogeo_resolve_compiler_mode(int mode) { return mode == STORM_COMPILER_AUTO ? STORM_COMPILER_BALANCED : mode; }

STORM_NEOGEO_API int storm_neogeo_link_start(StormNeogeoContext* ctx, int mode, const char* host_ip, int port, int clock_port, const char* room_name) {
    return ctx ? ctx->multiplayer.start(mode, host_ip, port, clock_port, room_name) : -1;
}
STORM_NEOGEO_API void storm_neogeo_link_stop(StormNeogeoContext* ctx) { if (ctx) ctx->multiplayer.stop(); }
STORM_NEOGEO_API int storm_neogeo_link_get_status(const StormNeogeoContext* ctx, StormNeogeoLinkStatus* out_status) {
    return ctx ? ctx->multiplayer.get_status(out_status) : -1;
}
STORM_NEOGEO_API int storm_neogeo_lan_discover(StormNeogeoLanRoom* out_rooms, int max_rooms, int timeout_ms) {
    return storm::StormMultiplayerManager::discover_lan(out_rooms, max_rooms, timeout_ms);
}
STORM_NEOGEO_API int storm_neogeo_printer_poll_image(StormNeogeoContext* ctx, uint32_t* dst_rgba, int max_pixels, int* out_w, int* out_h) {
    return ctx ? ctx->multiplayer.poll_printer_image(dst_rgba, max_pixels, out_w, out_h) : 0;
}

STORM_NEOGEO_API int storm_neogeo_set_hardcore_mode(StormNeogeoContext* ctx, int enabled) {
    if (!ctx) return -1;
    ctx->hardcore = (enabled != 0);
    if (ctx->hardcore) ctx->rewind.configure(false, 0, 1);
    return 0;
}
STORM_NEOGEO_API int storm_neogeo_get_hardcore_mode(const StormNeogeoContext* ctx) { return (ctx && ctx->hardcore) ? 1 : 0; }

STORM_NEOGEO_API int storm_neogeo_netplay_start_local(StormNeogeoContext* ctx, const char* game_title) {
    return (ctx && ctx->netplay.start_local_loopback("STORM NEOGEO", game_title ? game_title : "")) ? 0 : -1;
}
STORM_NEOGEO_API int storm_neogeo_netplay_start_lan_host(StormNeogeoContext* ctx, const char* game_title, const char* room_name, uint16_t tcp_port) {
    return (ctx && ctx->netplay.start_lan_host("STORM NEOGEO", game_title ? game_title : "", room_name ? room_name : "STORM NEOGEO", tcp_port)) ? 0 : -1;
}
STORM_NEOGEO_API int storm_neogeo_netplay_start_lan_client(StormNeogeoContext* ctx, const char* host_ip, uint16_t tcp_port) {
    return (ctx && ctx->netplay.start_lan_client(host_ip ? host_ip : "127.0.0.1", tcp_port)) ? 0 : -1;
}
STORM_NEOGEO_API int storm_neogeo_netplay_start_internet(StormNeogeoContext* ctx, int mode, const char* room_code, int player_slot, const char* game_title, StormNetplayRelaySendCallback relay_cb, void* user_data) {
    if (!ctx) return -1;
    storm::StormNetplayTransport::RelaySendFn fn = nullptr;
    if (relay_cb) {
        fn = [relay_cb, user_data](const std::string& rc, const storm::StormMpPacket& pkt) -> bool {
            return relay_cb(rc.c_str(), pkt.frame, pkt.channel, pkt.player_slot, pkt.flags,
                            pkt.payload.data(), static_cast<uint16_t>(pkt.payload.size()), user_data) == 0;
        };
    }
    return ctx->netplay.start_internet_room(mode, room_code ? room_code : "", player_slot, "STORM NEOGEO", game_title ? game_title : "", fn) ? 0 : -1;
}
STORM_NEOGEO_API int storm_neogeo_netplay_discover_lan(StormNetplayLanRoom* out_rooms, int max_rooms, int timeout_ms) {
    if (!out_rooms || max_rooms <= 0) return 0;
    auto rooms = storm::StormNetplayTransport::discover_lan_rooms(timeout_ms);
    int n = static_cast<int>(std::min<size_t>(rooms.size(), static_cast<size_t>(max_rooms)));
    for (int i = 0; i < n; ++i) {
        std::memset(&out_rooms[i], 0, sizeof(out_rooms[i]));
        std::strncpy(out_rooms[i].host_ip, rooms[i].host_ip.c_str(), sizeof(out_rooms[i].host_ip) - 1);
        out_rooms[i].port = rooms[i].port;
        std::strncpy(out_rooms[i].room_name, rooms[i].room_name.c_str(), sizeof(out_rooms[i].room_name) - 1);
        std::strncpy(out_rooms[i].emulator, rooms[i].emulator.c_str(), sizeof(out_rooms[i].emulator) - 1);
        std::strncpy(out_rooms[i].game_title, rooms[i].game_title.c_str(), sizeof(out_rooms[i].game_title) - 1);
        out_rooms[i].player_count = rooms[i].player_count;
    }
    return n;
}
STORM_NEOGEO_API int storm_neogeo_netplay_push_relay_packet(StormNeogeoContext* ctx, uint32_t frame, uint16_t channel, uint8_t player_slot, uint8_t flags, const uint8_t* payload, uint16_t payload_len) {
    if (!ctx) return -1;
    storm::StormMpPacket pkt{};
    pkt.frame = frame; pkt.channel = channel; pkt.player_slot = player_slot; pkt.flags = flags;
    if (payload && payload_len > 0) pkt.payload.assign(payload, payload + payload_len);
    ctx->netplay.push_incoming_relay_packet(pkt);
    return 0;
}
STORM_NEOGEO_API int storm_neogeo_netplay_get_status(const StormNeogeoContext* ctx, StormNetplayStatus* out_status) {
    if (!ctx || !out_status) return -1;
    auto st = ctx->netplay.get_status();
    std::memset(out_status, 0, sizeof(*out_status));
    out_status->mode = st.mode;
    out_status->active = st.active ? 1 : 0;
    out_status->connected = st.connected ? 1 : 0;
    out_status->player_slot = st.player_slot;
    out_status->player_count = st.player_count;
    out_status->ping_ms = st.ping_ms;
    out_status->tx_packets = st.tx_packets;
    out_status->rx_packets = st.rx_packets;
    std::strncpy(out_status->room_code, st.room_code.c_str(), sizeof(out_status->room_code) - 1);
    std::strncpy(out_status->status_text, st.status_text.c_str(), sizeof(out_status->status_text) - 1);
    return 0;
}
STORM_NEOGEO_API void storm_neogeo_netplay_stop(StormNeogeoContext* ctx) { if (ctx) ctx->netplay.stop(); }
STORM_NEOGEO_API int storm_neogeo_netplay_send_input(StormNeogeoContext* ctx, uint32_t frame, uint8_t player_slot, uint32_t pad_mask) {
    return (ctx && ctx->netplay.send_input_state(frame, player_slot, pad_mask)) ? 0 : -1;
}
STORM_NEOGEO_API int storm_neogeo_netplay_poll_input(StormNeogeoContext* ctx, uint32_t* out_frame, uint8_t* out_player_slot, uint32_t* out_pad_mask) {
    if (!ctx || !out_frame || !out_player_slot || !out_pad_mask) return 0;
    return ctx->netplay.poll_remote_input(*out_frame, *out_player_slot, *out_pad_mask) ? 1 : 0;
}
STORM_NEOGEO_API int storm_neogeo_netplay_pop_outbound_packet(StormNeogeoContext* ctx, uint32_t* out_frame, uint16_t* out_channel, uint8_t* out_player_slot, uint8_t* out_flags, uint8_t* out_payload, int max_payload_len) {
    if (!ctx || !out_frame || !out_channel || !out_player_slot || !out_flags) return 0;
    storm::StormMpPacket pkt{};
    if (!ctx->netplay.pop_outbound_packet(pkt)) return 0;
    *out_frame = pkt.frame; *out_channel = pkt.channel; *out_player_slot = pkt.player_slot; *out_flags = pkt.flags;
    int copy_n = 0;
    if (out_payload && max_payload_len > 0 && !pkt.payload.empty()) {
        copy_n = static_cast<int>(std::min<size_t>(pkt.payload.size(), static_cast<size_t>(max_payload_len)));
        std::memcpy(out_payload, pkt.payload.data(), static_cast<size_t>(copy_n));
    }
    return copy_n > 0 ? copy_n : 1;
}
STORM_NEOGEO_API int storm_neogeo_netplay_set_relay_info(StormNeogeoContext* ctx, int player_count, int ping_ms) {
    if (!ctx) return -1;
    ctx->netplay.set_relay_player_count(player_count, ping_ms);
    return 0;
}

STORM_NEOGEO_API const char* storm_neogeo_b2_detect_simd(int* out_hw_simd) {
    if (out_hw_simd) *out_hw_simd = 1;
#if defined(__aarch64__) || defined(__ARM_NEON)
    return "NEON";
#elif defined(__x86_64__) || defined(_M_X64)
    return "SSE2";
#else
    return "Scalar";
#endif
}
STORM_NEOGEO_API void storm_neogeo_b2_swizzle_rgba_to_bgra(const uint32_t* src, uint32_t* dst, int count, int /*use_simd*/) {
    if (!src || !dst || count <= 0) return;
    for (int i = 0; i < count; ++i) {
        uint32_t p = src[i];
        dst[i] = (p & 0xFF00FF00u) | ((p & 0x00FF0000u) >> 16) | ((p & 0x000000FFu) << 16);
    }
}
STORM_NEOGEO_API void storm_neogeo_b2_upscale_nearest(const uint32_t* src, int sw, int sh, int scale, uint32_t* dst, int dst_stride_px, int /*use_simd*/) {
    if (!src || !dst || sw <= 0 || sh <= 0 || scale <= 0) return;
    for (int y = 0; y < sh; ++y) {
        for (int sy = 0; sy < scale; ++sy) {
            uint32_t* row = dst + static_cast<size_t>(y * scale + sy) * dst_stride_px;
            for (int x = 0; x < sw; ++x) {
                uint32_t p = src[y * sw + x];
                for (int sx = 0; sx < scale; ++sx) row[x * scale + sx] = p;
            }
        }
    }
}

} // extern "C"
