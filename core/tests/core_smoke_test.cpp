#include "storm_neogeo_core.h"
#include "StormAudioStereoPanorama.hpp"
#include <cassert>
#include <cmath>
#include <cstdio>
#include <cstring>

int main() {
    assert(std::strcmp(storm_neogeo_version(), "1.0.1") == 0);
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

    // Dual-Stage Stereo Panorama DSP sanity
    storm::audio::StormStereoPanoramaState st{};
    int16_t samples[256];
    for (int i = 0; i < 128; ++i) {
        int16_t v = static_cast<int16_t>(std::sin(i * 0.25) * 12000.0);
        samples[i * 2] = v;
        samples[i * 2 + 1] = v;
    }
    storm::audio::storm_apply_stereo_panorama_s16(samples, 128, 6, 48000.0f, true, st);

    storm_neogeo_destroy(ctx);
    std::printf("STORM NEOGEO 1.0.1 smoke test PASS\n");
    return 0;
}
