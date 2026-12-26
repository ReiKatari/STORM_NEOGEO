cmake_minimum_required(VERSION 3.22)
project(storm_neogeo_core LANGUAGES C CXX)

# Portable sccache auto-detection for fast incremental rebuilds
if(NOT CMAKE_C_COMPILER_LAUNCHER)
    find_program(STORM_SCCACHE_EXE sccache)
    if(STORM_SCCACHE_EXE)
        set(CMAKE_C_COMPILER_LAUNCHER "${STORM_SCCACHE_EXE}")
        set(CMAKE_CXX_COMPILER_LAUNCHER "${STORM_SCCACHE_EXE}")
    endif()
endif()


set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

if(MSVC)
    add_compile_options(/MP2 /Gy /wd4244 /wd4267 /wd4146 /wd4996 /wd4018 /wd4305 /wd4805 $<$<NOT:$<CONFIG:Debug>>:/O2> $<$<NOT:$<CONFIG:Debug>>:/Oi> $<$<NOT:$<CONFIG:Debug>>:/Ot>)
    add_link_options($<$<NOT:$<CONFIG:Debug>>:/OPT:REF> $<$<NOT:$<CONFIG:Debug>>:/OPT:ICF>)
    add_compile_definitions(_CRT_SECURE_NO_WARNINGS NOMINMAX WIN32_LEAN_AND_MEAN)
endif()

# ------------------------------------------------------------------------------
# 1. Geolith libretro core (AES / MVS / Neo Geo X - BSD-3-Clause)
# ------------------------------------------------------------------------------
set(GEOLITH_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith")
set(GEOLITH_SRC
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/libretro/libretro.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/compat/compat_posix_string.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/compat/compat_strl.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/compat/fopen_utf8.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/encodings/encoding_utf.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/file/file_path.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/file/file_path_io.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/streams/file_stream.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/streams/file_stream_transforms.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/string/stdstring.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/time/rtime.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/vfs/vfs_implementation.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/formats/libchdr/libchdr_bitstream.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/formats/libchdr/libchdr_cdrom.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/formats/libchdr/libchdr_chd.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/formats/libchdr/libchdr_flac.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/formats/libchdr/libchdr_flac_codec.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/formats/libchdr/libchdr_huffman.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/formats/libchdr/libchdr_lzma.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/formats/libchdr/libchdr_zlib.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/libretro-common/formats/libchdr/libchdr_zstd.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/lzma/src/Alloc.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/lzma/src/CpuArch.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/lzma/src/LzFind.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/lzma/src/LzmaDec.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/lzma/src/LzmaEnc.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/miniz/miniz.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/speex/resample.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/zstd/lib/common/entropy_common.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/zstd/lib/common/error_private.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/zstd/lib/common/fse_decompress.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/zstd/lib/common/zstd_common.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/zstd/lib/common/xxhash.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/zstd/lib/decompress/huf_decompress.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/zstd/lib/decompress/zstd_ddict.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/zstd/lib/decompress/zstd_decompress.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/deps/zstd/lib/decompress/zstd_decompress_block.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/geo.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/geo_cd.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/geo_chd.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/geo_cue.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/geo_disc.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/geo_lc8951.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/geo_lspc.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/geo_m68k.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/geo_memcard.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/geo_mixer.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/geo_neo.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/geo_rtc.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/geo_serial.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/geo_vfs.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/geo_ymfm.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/geo_z80.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/m68k/m68kcpu.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/m68k/m68kops.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/ymfm/ymfm_adpcm.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/ymfm/ymfm_opn.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/ymfm/ymfm_ssg.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/geolith/src/z80/z80.c"
)
add_library(storm_neogeo_geolith SHARED ${GEOLITH_SRC})
target_include_directories(storm_neogeo_geolith PRIVATE
    "${GEOLITH_DIR}/deps"
    "${GEOLITH_DIR}/deps/libretro-common/include"
    "${GEOLITH_DIR}/deps/miniz"
    "${GEOLITH_DIR}/deps/lzma/include"
    "${GEOLITH_DIR}/deps/zstd/lib"
    "${GEOLITH_DIR}/src"
    "${GEOLITH_DIR}/libretro"
)
target_compile_definitions(storm_neogeo_geolith PRIVATE
    HAVE_7ZIP HAVE_DR_FLAC HAVE_FLAC HAVE_ZSTD ZSTD_DISABLE_ASM HAVE_CHDR
    __LIBRETRO__ Z7_ST
)
if(ANDROID)
    target_compile_definitions(storm_neogeo_geolith PRIVATE HAVE_ZLIB)
    target_link_libraries(storm_neogeo_geolith PRIVATE z m log)
elseif(WIN32)
    target_include_directories(storm_neogeo_geolith BEFORE PRIVATE "${GEOLITH_DIR}/deps/libz")
    target_sources(storm_neogeo_geolith PRIVATE
        "${GEOLITH_DIR}/deps/libz/adler32.c"
        "${GEOLITH_DIR}/deps/libz/crc32.c"
        "${GEOLITH_DIR}/deps/libz/inffast.c"
        "${GEOLITH_DIR}/deps/libz/inflate.c"
        "${GEOLITH_DIR}/deps/libz/inftrees.c"
        "${GEOLITH_DIR}/deps/libz/zutil.c"
    )
    target_compile_definitions(storm_neogeo_geolith PRIVATE
        HAVE_ZLIB _WIN32 INLINE=inline
        __ORDER_LITTLE_ENDIAN__=1234 __ORDER_BIG_ENDIAN__=4321 __BYTE_ORDER__=1234
    )
else()
    target_link_libraries(storm_neogeo_geolith PRIVATE m)
endif()
if(NOT MSVC)
    target_compile_options(storm_neogeo_geolith PRIVATE -O3 -fno-math-errno -fno-trapping-math -fomit-frame-pointer -Wno-unused-function -Wno-sign-compare -Wno-missing-field-initializers)
endif()

# ------------------------------------------------------------------------------
# 2. NeoCD libretro core (SNK Neo Geo CD - LGPL-3.0)
# ------------------------------------------------------------------------------
set(NEOCD_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd")
set(NEOCD_SRC
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/archive.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/archivezip.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/audio.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/bios.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/cdrom.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/cdromcontroller.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/cdromtoc.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/chdfile.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/datapacker.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/file.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/flacfile.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/hlebios.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/input.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/lc8951.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/libretro_backupram.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/libretro_bios.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/libretro_common.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/libretro_input.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/libretro_log.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/libretro_memmap.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/libretro_variables.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/libretro.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/m68kintf.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/memory_backupram.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/memory_cdintf.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/memory_input.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/memory_mapped.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/memory_paletteram.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/memory_switches.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/memory_video.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/memory_z80comm.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/memory.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/mp3file.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/neogeocd.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/oggfile.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/path.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/timer.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/timergroup.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/video.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/wavfile.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/z80intf.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/3rdparty/ym/ym2610.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/3rdparty/z80/z80.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/3rdparty/z80/z80daisy.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/3rdparty/musashi/m68kcpu.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/src/3rdparty/musashi/m68kops.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/compat/compat_posix_string.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/compat/compat_strcasestr.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/compat/compat_strl.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/compat/fopen_utf8.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/encodings/encoding_crc32.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/encodings/encoding_deflate.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/encodings/encoding_utf.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/features/features_cpu.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/file/archive_file.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/file/archive_file_zlib.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/file/file_path_io.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/file/file_path.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/file/retro_dirent.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/lists/dir_list.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/lists/file_list.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/lists/string_list.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/memmap/memalign.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/streams/file_stream.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/string/stdstring.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/time/rtime.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/vfs/vfs_implementation.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/formats/chd/rchd.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/encodings/encoding_huffman.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/encodings/encoding_rzstd.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/formats/flac/rflac.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/formats/mp3/rmp3.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/formats/7z/r7z_lzma.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/formats/wav/rwav.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/neocd/deps/libretro-common/formats/vorbis/rvorbis.c"
)
add_library(storm_neogeo_neocd SHARED ${NEOCD_SRC})
target_include_directories(storm_neogeo_neocd PRIVATE
    "${NEOCD_DIR}/src"
    "${NEOCD_DIR}/deps/libretro-common/include"
    "${NEOCD_DIR}/deps/libretro-common/include/compat"
)
target_compile_definitions(storm_neogeo_neocd PRIVATE
    HAVE_COMPRESSION ARCHIVE_USE_BUILTIN_DEFLATE
    HAVE_RCHD_DEFLATE HAVE_RCHD_LZMA HAVE_RCHD_FLAC HAVE_RCHD_ZSTD
    USE_LIBRETRO_VFS NEED_RWAV NEED_RVORBIS __LIBRETRO__
)
if(ANDROID)
    target_link_libraries(storm_neogeo_neocd PRIVATE z m log)
elseif(UNIX)
    target_link_libraries(storm_neogeo_neocd PRIVATE m)
endif()
if(NOT MSVC)
    target_compile_options(storm_neogeo_neocd PRIVATE -O3 -fno-math-errno -fno-trapping-math -fomit-frame-pointer -Wno-unused-function -Wno-sign-compare -Wno-missing-field-initializers)
endif()

# ------------------------------------------------------------------------------
# 3. Beetle NeoPop libretro core (NGP / NGPC - GPL-2.0)
# ------------------------------------------------------------------------------
set(NGP_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp")
set(NGP_SRC
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/sound.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/T6W28_Apu.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/biosHLE.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/bios.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/flash.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/dma.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/gfx.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/interrupt.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/mem.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/rom.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/system.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/TLCS-900h/TLCS900h_interpret.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/TLCS-900h/TLCS900h_interpret_dst.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/TLCS-900h/TLCS900h_interpret_reg.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/TLCS-900h/TLCS900h_interpret_single.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/TLCS-900h/TLCS900h_interpret_src.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/TLCS-900h/TLCS900h_registers.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/hw_cpu/z80-fuse/z80_ops.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/hw_cpu/z80-fuse/z80.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/rtc.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/ngp/Z80_interface.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/sound/Blip_Buffer.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/mempatcher.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/sound/Stereo_Buffer.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/state.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/libretro.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/libretro-common/streams/file_stream.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/libretro-common/compat/fopen_utf8.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/libretro-common/compat/compat_strl.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/libretro-common/compat/compat_snprintf.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/libretro-common/encodings/encoding_utf.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/libretro-common/vfs/vfs_implementation.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/libretro-common/file/file_path.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/libretro-common/time/rtime.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/libretro-common/string/stdstring.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/libretro-common/compat/compat_posix_string.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/mednafen_ngp/mednafen/settings.c"
)
add_library(storm_neogeo_ngp SHARED ${NGP_SRC})
target_include_directories(storm_neogeo_ngp PRIVATE
    "${NGP_DIR}"
    "${NGP_DIR}/mednafen"
    "${NGP_DIR}/mednafen/include"
    "${NGP_DIR}/mednafen/hw_cpu"
    "${NGP_DIR}/libretro-common/include"
)
target_compile_definitions(storm_neogeo_ngp PRIVATE
    WANT_16BPP NEED_BLIP FRONTEND_SUPPORTS_RGB565
    MEDNAFEN_VERSION_NUMERIC=931 STDC_HEADERS __STDC_LIMIT_MACROS
    __LIBRETRO__ LSB_FIRST
)
if(MSVC)
    target_compile_definitions(storm_neogeo_ngp PRIVATE INLINE=_inline)
else()
    target_compile_definitions(storm_neogeo_ngp PRIVATE INLINE=inline)
    target_compile_options(storm_neogeo_ngp PRIVATE -O3 -fno-math-errno -fno-trapping-math -fomit-frame-pointer -Wno-unused-function -Wno-sign-compare -Wno-missing-field-initializers)
    target_link_libraries(storm_neogeo_ngp PRIVATE m)
endif()
if(ANDROID)
    target_link_libraries(storm_neogeo_ngp PRIVATE log)
endif()

# ------------------------------------------------------------------------------
# 4. rcheevos 12.5.0 static library (RetroAchievements - NGP=14, Arcade=27)
# ------------------------------------------------------------------------------
set(RCHEEVOS_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/rcheevos")
file(GLOB_RECURSE RCHEEVOS_SRC
    "${RCHEEVOS_DIR}/src/api/*.c"
    "${RCHEEVOS_DIR}/src/hash/*.c"
    "${RCHEEVOS_DIR}/src/runtime/*.c"
    "${RCHEEVOS_DIR}/src/util/*.c"
)
add_library(storm_rcheevos STATIC ${RCHEEVOS_SRC})
target_include_directories(storm_rcheevos
    PUBLIC "${RCHEEVOS_DIR}/include"
    PRIVATE "${RCHEEVOS_DIR}/src"
)
target_compile_definitions(storm_rcheevos PRIVATE RC_HASH_NO_DISC RC_HASH_NO_ENCRYPTED RC_DISABLE_LUA)
if(MSVC)
    target_compile_options(storm_rcheevos PRIVATE /wd4244 /wd4267 /wd4996 $<$<NOT:$<CONFIG:Debug>>:/O2> $<$<NOT:$<CONFIG:Debug>>:/Oi> $<$<NOT:$<CONFIG:Debug>>:/Ot>)
else()
    target_compile_options(storm_rcheevos PRIVATE $<$<NOT:$<CONFIG:Debug>>:-O3> $<$<NOT:$<CONFIG:Debug>>:-fno-math-errno> $<$<NOT:$<CONFIG:Debug>>:-fno-trapping-math> $<$<NOT:$<CONFIG:Debug>>:-fomit-frame-pointer>)
endif()

# ------------------------------------------------------------------------------
# 5. STORM NEOGEO unified host core library
# ------------------------------------------------------------------------------
set(STORM_CORE_SRC
    "${CMAKE_CURRENT_SOURCE_DIR}/src/storm_neogeo_core.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/storm_audio_dsp.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/storm_color_lut.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/storm_palettes.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/storm_rewind.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/storm_patcher.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/storm_cheats.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/storm_mem_search.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/storm_compiler.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/storm_upscaler.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/storm_multiplayer.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/storm_netplay_transport.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/storm_ra_runtime.cpp"
)

if(ANDROID)
    list(APPEND STORM_CORE_SRC
        "${CMAKE_CURRENT_SOURCE_DIR}/jni/storm_neogeo_jni.cpp"
        "${CMAKE_CURRENT_SOURCE_DIR}/jni/storm_oboe_audio.cpp"
        "${CMAKE_CURRENT_SOURCE_DIR}/jni/storm_gles3_renderer.cpp"
        "${CMAKE_CURRENT_SOURCE_DIR}/jni/storm_vulkan_renderer.cpp"
        "${CMAKE_CURRENT_SOURCE_DIR}/jni/storm_librashader.cpp"
        "${CMAKE_CURRENT_SOURCE_DIR}/jni/storm_adpf.cpp"
        "${CMAKE_CURRENT_SOURCE_DIR}/jni/storm_cpu_policy.cpp"
    )
    set(OBOE_BUILD_ONLY_SAMPLES OFF CACHE BOOL "" FORCE)
    option(STORM_ENABLE_ADRENOTOOLS "Enable libadrenotools custom Vulkan driver loader on arm64-v8a" ON)
    add_subdirectory(third_party/oboe EXCLUDE_FROM_ALL)
    if(CMAKE_ANDROID_ARCH_ABI STREQUAL "arm64-v8a" AND STORM_ENABLE_ADRENOTOOLS)
        add_subdirectory(third_party/libadrenotools EXCLUDE_FROM_ALL)
    endif()
endif()

add_library(storm_neogeo_core SHARED ${STORM_CORE_SRC})
target_include_directories(storm_neogeo_core
    PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}/include"
    PRIVATE
        "${CMAKE_CURRENT_SOURCE_DIR}/src"
        "${CMAKE_CURRENT_SOURCE_DIR}/jni"
        "${GEOLITH_DIR}/deps/libretro-common/include"
        "${CMAKE_CURRENT_SOURCE_DIR}/third_party/librashader"
)
target_compile_definitions(storm_neogeo_core PRIVATE STORM_NEOGEO_EXPORTS)
target_link_libraries(storm_neogeo_core PRIVATE storm_rcheevos)

if(ANDROID)
    target_compile_options(storm_neogeo_core PRIVATE $<$<NOT:$<CONFIG:Debug>>:-O3> $<$<NOT:$<CONFIG:Debug>>:-fomit-frame-pointer> $<$<NOT:$<CONFIG:Debug>>:-ffunction-sections> $<$<NOT:$<CONFIG:Debug>>:-fdata-sections>)
    target_link_options(storm_neogeo_core PRIVATE "-Wl,-z,max-page-size=16384" $<$<NOT:$<CONFIG:Debug>>:-Wl,--gc-sections>)
    target_link_libraries(storm_neogeo_core PRIVATE
        oboe android log EGL GLESv3 vulkan dl z
    )
    if(CMAKE_ANDROID_ARCH_ABI STREQUAL "arm64-v8a" AND STORM_ENABLE_ADRENOTOOLS)
        target_link_libraries(storm_neogeo_core PRIVATE adrenotools)
        target_compile_definitions(storm_neogeo_core PRIVATE STORM_HAS_ADRENOTOOLS=1 STORM_ENABLE_ADRENOTOOLS=1)
    endif()
elseif(WIN32)
    target_link_libraries(storm_neogeo_core PRIVATE ws2_32)
else()
    target_link_libraries(storm_neogeo_core PRIVATE dl pthread)
endif()

option(STORM_NEOGEO_BUILD_TESTS "Build native smoke test executable" OFF)
if(STORM_NEOGEO_BUILD_TESTS)
    add_executable(storm_neogeo_smoke_test "${CMAKE_CURRENT_SOURCE_DIR}/tests/core_smoke_test.cpp")
    target_include_directories(storm_neogeo_smoke_test PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}/include")
    target_link_libraries(storm_neogeo_smoke_test PRIVATE storm_neogeo_core)
endif()
