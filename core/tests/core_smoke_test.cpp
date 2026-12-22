#include "storm_neogeo_core.h"
#include "StormAudioStereoPanorama.hpp"
#include <cassert>
#include <cmath>
#include <cstdio>
#include <cstring>

static bool test_stereo_panorama_e319() {
    static constexpr size_t kFrames = 1024;
    auto make_buf = [&](int16_t* dst, bool stereo) {
        for (size_t i = 0; i < kFrames; ++i) {
            if (!stereo) {
                const int16_t v = static_cast<int16_t>(std::sin(6.2831853 * 1000.0 * static_cast<double>(i) / 48000.0) * 11000.0);
                dst[i * 2] = v;
                dst[i * 2 + 1] = v;
            } else {
                dst[i * 2] = static_cast<int16_t>(std::sin(6.2831853 * 600.0 * static_cast<double>(i) / 48000.0) * 9800.0);
                dst[i * 2 + 1] = static_cast<int16_t>(std::sin(6.2831853 * 1400.0 * static_cast<double>(i) / 48000.0) * 9800.0);
            }
        }
    };
    auto measure_side_rms = [&](int level, bool stereo) -> double {
        int16_t orig[kFrames * 2];
        int16_t buf[kFrames * 2];
        make_buf(orig, stereo);
        std::memcpy(buf, orig, sizeof(buf));
        storm::audio::StormStereoPanoramaState st{};
        storm::audio::storm_apply_stereo_panorama_s16(buf, kFrames, level, st, 48000.0f, true);
        if (level == 0 && std::memcmp(buf, orig, sizeof(buf)) != 0) {
            return -1.0;
        }
        double acc = 0.0;
        for (size_t i = 256; i < kFrames; ++i) {
            const double d = static_cast<double>(buf[i * 2]) - static_cast<double>(buf[i * 2 + 1]);
            acc += d * d;
        }
        return std::sqrt(acc / static_cast<double>(kFrames - 256));
    };
    const double l0_mono = measure_side_rms(0, false);
    const double l0_st = measure_side_rms(0, true);
    const double m1 = measure_side_rms(1, false);
    const double m3 = measure_side_rms(3, false);
    const double m6 = measure_side_rms(6, false);
    const double m12 = measure_side_rms(12, false);
    const double s1 = measure_side_rms(1, true);
    const double s3 = measure_side_rms(3, true);
    const double s6 = measure_side_rms(6, true);
    const double s12 = measure_side_rms(12, true);
    const bool ok = (l0_mono == 0.0) && (l0_st >= 0.0) &&
                    (m1 < m3 && m3 < m6 && m6 < m12) &&
                    (s1 < s3 && s3 < s6 && s6 < s12);
    std::printf("[%s] E319-Panorama | L0=bit-exact mono(%.1f<%.1f<%.1f<%.1f) stereo(%.1f<%.1f<%.1f<%.1f)\n",
                ok ? "PASS" : "FAIL", m1, m3, m6, m12, s1, s3, s6, s12);
    return ok;
}

int main() {
    assert(std::strcmp(storm_neogeo_version(), "1.0.4") == 0);
    StormNeogeoContext* ctx = storm_neogeo_create();
    assert(ctx != nullptr);

    StormNeogeoRomInfo info{};
    const char* ngp = "MetalSlug.ngp";
    storm_neogeo_inspect_rom_buffer("NGP!", 4, ngp, &info);
    assert(std::strcmp(info.active_core, "mednafen_ngp") == 0);

    storm_neogeo_inspect_rom_buffer("NEO!", 4, "Game.neo", &info);
    assert(std::strcmp(info.active_core, "geolith") == 0);

    storm_neogeo_inspect_rom_buffer("CHD!", 4, "CrossedSwords.chd", &info);
    assert(std::strcmp(info.active_core, "neocd") == 0);

    // Hyper Neo Geo 64 must fail gracefully without crashing
    int rc_h64 = storm_neogeo_load_rom_buffer(ctx, "H64!", 4, "BurikiOne_hyper64.zip");
    assert(rc_h64 == -2);

    // E319 Dual-Tap Haas Stereo Panorama DSP (L0 bit-exact + L1 < L3 < L6 < L12)
    assert(test_stereo_panorama_e319());

    storm_neogeo_destroy(ctx);
    std::printf("STORM NEOGEO 1.0.4 smoke test PASS\n");
    return 0;
}
