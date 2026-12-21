# STORM NEOGEO 1.0.0

Multi-system SNK Neo Geo emulator for Android and Windows by STORM TEAM.

## Supported Platforms (`neogeo_family`)

- SNK Neo Geo MVS (SGW ID `272`) - Geolith (`libretro/geolith-libretro`)
- SNK Neo Geo AES (SGW family `272`) - Geolith
- SNK Neo Geo X (SGW family `272`) - Geolith
- SNK Neo Geo CD (SGW ID `273`) - NeoCD (`libretro/neocd_libretro`)
- SNK Neo Geo Pocket (SGW ID `274`) - Beetle NeoPop (`libretro/beetle-ngp-libretro`)
- SNK Neo Geo Pocket Color (SGW ID `275`) - Beetle NeoPop
- SNK Hyper Neo Geo 64 (SGW ID `270`) - modular experimental core slot (graceful unavailable message)

## Highlights

- Authentic Dual-Stage Stereo Panorama DSP (`140 Hz` mono-bass anchor, all-pass decorrelator, soft-knee limiter).
- Authentic TV Calibration cards (UEIT-0167, TIT-0249, PM5544, EBU, FuBK, SMPTE, RCA Indian Head, White Snow) with live app background mode.
- 5 authentic 3D console skins and 5 unique bezels per platform (Android and Windows).
- RetroAchievements (`rcheevos`), rewind, cheats, shaders (`librashader`), and netplay support.
- Full 12-language localization and independent `STORM_NEOGEO` updates.

## Build Requirements

- Android: JDK 21, NDK r26+, CMake 3.22+, `assembleRelease` (`arm64-v8a`, `armeabi-v7a`).
- Windows: .NET 10 SDK, MSVC x64, `windows/Build_Installer.ps1`.
- User-supplied BIOS files where required: `neogeo.zip` (AES/MVS), `neocd_z.rom` / `neocdz.zip` (Neo Geo CD).
