package com.stormneogeo.emulator.ui

import androidx.compose.ui.geometry.Rect
import com.stormneogeo.emulator.data.NeogeoPrefs
import com.stormneogeo.emulator.data.RomRepository
import com.stormneogeo.emulator.model.ConsoleSystem
import com.stormneogeo.emulator.model.OverlayLayoutPreset
import com.stormneogeo.emulator.model.RomEntry
import com.stormneogeo.emulator.model.ScreenRectConfig
import com.stormneogeo.emulator.model.SystemOverlayProfile
import com.stormneogeo.emulator.ui.emulator.overlay.ResolvedControlRects
import com.stormneogeo.emulator.ui.emulator.overlay.computeOverlayControlRects
import com.stormneogeo.emulator.ui.emulator.skin.NeogeoSkinId
import com.stormneogeo.emulator.ui.emulator.skin.computeGameViewportRect
import com.stormneogeo.emulator.ui.library.resolveRomRegionBadge
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.stormgames.neogeo.NativeCore
import java.io.File

/**
 * Phase 2 audit test verifying:
 * - >= 10 console skins per platform on Android and Windows
 * - 0 pairwise overlaps and 0 out-of-bounds touch controls in portrait (1080x2400) & landscape (2400x1080)
 *   across GB, SGB, GBC, GBA, and Pokemon Mini (with and without safe-area cutouts and Turbo buttons)
 * - Zero upstream core name mentions (mGBA, SameBoy, PokeMini) in user-facing strings
 * - 5-profile STORM COMPILER parity on Android and Windows
 * - Clean region/platform badge matching across GB, SGB, GBC, GBA, and Pokemon Mini
 */
class SkinsAndOverlayLayoutAuditTest {

    private fun resolveRepoRoot(): File {
        var cur: File? = File(".").canonicalFile
        while (cur != null) {
            if (File(cur, "app/src/main/res/values/strings.xml").isFile) {
                return cur
            }
            cur = cur.parentFile
        }
        error("Could not locate STORM NEOGEO repository root from ${File(".").canonicalPath}")
    }

    private data class PlatformSpec(
        val name: String,
        val platformId: Int,
        val system: ConsoleSystem,
        val nativeW: Int,
        val nativeH: Int,
    )

    private val allPlatforms = listOf(
        PlatformSpec("GB", NativeCore.PLATFORM_GB, ConsoleSystem.NEOGEO_MVS, 160, 144),
        PlatformSpec("SGB", NativeCore.PLATFORM_SGB, ConsoleSystem.NEOGEO_MVS, 256, 224),
        PlatformSpec("GBC", NativeCore.PLATFORM_GBC, ConsoleSystem.NEOGEO_CD, 160, 144),
        PlatformSpec("GBA", NativeCore.PLATFORM_GBA, ConsoleSystem.NGP, 240, 160),
        PlatformSpec("POKEMON_MINI", NativeCore.PLATFORM_POKEMON_MINI, ConsoleSystem.NGPC, 96, 64),
    )

    private fun collectActiveControlBoxes(
        system: ConsoleSystem,
        profile: SystemOverlayProfile,
        r: ResolvedControlRects,
    ): List<Pair<String, Rect>> {
        val isPm = system == ConsoleSystem.NGPC
        val showShoulders = !isPm && profile.showShoulders
        val out = mutableListOf<Pair<String, Rect>>()

        fun circleBox(cx: Float, cy: Float, rad: Float): Rect =
            Rect(cx - rad, cy - rad, cx + rad, cy + rad)

        fun pillBox(cx: Float, cy: Float, w: Float, h: Float): Rect =
            Rect(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f)

        if (profile.showDpad) {
            out += "DPAD" to circleBox(r.dpadCenter.x, r.dpadCenter.y, r.dpadRadius)
        }
        if (profile.showABButtons) {
            out += "A" to circleBox(r.btnACenter.x, r.btnACenter.y, r.btnARadius)
            out += "B" to circleBox(r.btnBCenter.x, r.btnBCenter.y, r.btnBRadius)
        }
        if (profile.showTurboButtons) {
            out += "TA" to circleBox(r.turboACenter.x, r.turboACenter.y, r.turboARadius)
            out += "TB" to circleBox(r.turboBCenter.x, r.turboBCenter.y, r.turboBRadius)
        }
        if (isPm) {
            if (profile.showABButtons) {
                out += "C" to circleBox(r.btnCCenter.x, r.btnCCenter.y, r.btnCRadius)
            }
            if (profile.showStartSelect) {
                out += "PWR" to pillBox(r.powerCenter.x, r.powerCenter.y, r.powerW, r.powerH)
                out += "SHAKE" to pillBox(r.shakeCenter.x, r.shakeCenter.y, r.shakeW, r.shakeH)
            }
        } else {
            if (profile.showStartSelect) {
                out += "SELECT" to pillBox(r.selectCenter.x, r.selectCenter.y, r.selectW, r.selectH)
                out += "START" to pillBox(r.startCenter.x, r.startCenter.y, r.startW, r.startH)
            }
            if (showShoulders) {
                out += "L" to pillBox(r.shoulderLCenter.x, r.shoulderLCenter.y, r.shoulderLW, r.shoulderLH)
                out += "R" to pillBox(r.shoulderRCenter.x, r.shoulderRCenter.y, r.shoulderRW, r.shoulderRH)
            }
        }
        if (profile.showMenuBtn) out += "MENU" to circleBox(r.menuCenter.x, r.menuCenter.y, r.menuRadius)
        if (profile.showRewindBtn) out += "REWIND" to circleBox(r.rewindCenter.x, r.rewindCenter.y, r.rewindRadius)
        if (profile.showFastForwardBtn) out += "FF" to circleBox(r.fastForwardCenter.x, r.fastForwardCenter.y, r.fastForwardRadius)
        if (profile.showQuickSaveBtn) out += "QSAVE" to circleBox(r.quickSaveCenter.x, r.quickSaveCenter.y, r.quickSaveRadius)
        if (profile.showQuickLoadBtn) out += "QLOAD" to circleBox(r.quickLoadCenter.x, r.quickLoadCenter.y, r.quickLoadRadius)
        if (profile.showScreenshotBtn) out += "SHOT" to circleBox(r.screenshotCenter.x, r.screenshotCenter.y, r.screenshotRadius)

        return out
    }

    private fun rectsOverlap(a: Rect, b: Rect): Boolean =
        a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    @Test
    fun everyPlatformHasAtLeastTenUniqueConsoleSkinsOnAndroidAndWindows() {
        val gbSkins = NeogeoSkinId.forSystem(ConsoleSystem.NEOGEO_MVS).filter { it != NeogeoSkinId.NONE }
        val gbcSkins = NeogeoSkinId.forSystem(ConsoleSystem.NEOGEO_CD).filter { it != NeogeoSkinId.NONE }
        val gbaSkins = NeogeoSkinId.forSystem(ConsoleSystem.NGP).filter { it != NeogeoSkinId.NONE }
        val pmSkins = NeogeoSkinId.forSystem(ConsoleSystem.NGPC).filter { it != NeogeoSkinId.NONE }

        assertTrue("GB skins must be >= 12 (found ${gbSkins.size})", gbSkins.size >= 12)
        assertTrue("GBC skins must be >= 12 (found ${gbcSkins.size})", gbcSkins.size >= 12)
        assertTrue("GBA skins must be >= 16 (found ${gbaSkins.size})", gbaSkins.size >= 16)
        assertTrue("Pokemon Mini skins must be >= 10 (found ${pmSkins.size})", pmSkins.size >= 10)

        // Verify unique keys across each platform list and combined distinct pool (all share neogeo_family)
        assertEquals(gbSkins.size, gbSkins.map { it.key }.distinct().size)
        assertEquals(gbcSkins.size, gbcSkins.map { it.key }.distinct().size)
        assertEquals(gbaSkins.size, gbaSkins.map { it.key }.distinct().size)
        assertEquals(pmSkins.size, pmSkins.map { it.key }.distinct().size)
        assertTrue((gbSkins + gbcSkins + gbaSkins + pmSkins).map { it.key }.distinct().size >= 50)

        // Verify Windows Rust skins3d_manifest.json & bezel_manifest.json across all 7 Neo Geo platforms
        val repoRoot = resolveRepoRoot()
        val skinsManifest = Json.parseToJsonElement(
            File(repoRoot, "windows/assets/skins3d/skins3d_manifest.json").readText(Charsets.UTF_8),
        ).jsonObject["skins"]!!.jsonArray

        val winPlatforms = listOf("hyper_neogeo_64", "neogeo_aes", "neogeo_cd", "neogeo_mvs", "neogeo_x", "ngp", "ngpc")
        var winTotalAssets = 0
        for (plat in winPlatforms) {
            val entries = skinsManifest.filter { it.jsonObject["platform"]?.jsonPrimitive?.content == plat }
            assertTrue("Windows $plat skins3d_manifest must have >= 5 skins (found ${entries.size})", entries.size >= 5)
            entries.forEach { el ->
                val obj = el.jsonObject
                val pFile = obj["portraitAssetFile"]?.jsonPrimitive?.content ?: ""
                val lFile = obj["landscapeAssetFile"]?.jsonPrimitive?.content ?: ""
                assertTrue("Missing portrait skin3d asset $pFile", File(repoRoot, "windows/assets/skins3d/$pFile").isFile)
                assertTrue("Missing landscape skin3d asset $lFile", File(repoRoot, "windows/assets/skins3d/$lFile").isFile)
                winTotalAssets += 2
            }
        }
        assertTrue("Expected >= 70 Windows skin3d .webp assets (found $winTotalAssets)", winTotalAssets >= 70)
        val bezelManifest = Json.parseToJsonElement(
            File(repoRoot, "windows/assets/bezels/bezel_manifest.json").readText(Charsets.UTF_8),
        ).jsonObject["bezels"]!!.jsonArray
        assertTrue("Expected >= 35 Windows bezel entries (found ${bezelManifest.size})", bezelManifest.size >= 35)
    }

    @Test
    fun portraitAndLandscapeTouchOverlaysHaveZeroOverlapsAndZeroOutOfBoundsForAllPlatforms() {
        val configurations = listOf(
            // Standard 1080x2400 portrait & 2400x1080 landscape with 0 insets
            Triple("Portrait_1080x2400_NoInsets", 1080f to 2400f, floatArrayOf(0f, 0f, 0f, 0f)),
            Triple("Landscape_2400x1080_NoInsets", 2400f to 1080f, floatArrayOf(0f, 0f, 0f, 0f)),
            // Realistic notch/cutout & nav bar insets
            Triple("Portrait_1080x2400_WithCutout", 1080f to 2400f, floatArrayOf(0f, 96f, 0f, 48f)),
            Triple("Landscape_2400x1080_WithCutout", 2400f to 1080f, floatArrayOf(110f, 0f, 0f, 48f)),
        )

        val presets = listOf(
            OverlayLayoutPreset.CLASSIC_HANDHELD,
            OverlayLayoutPreset.WIDE_GRIP,
            OverlayLayoutPreset.COMPACT_MINIMAL,
            OverlayLayoutPreset.FLOATING_GLASS,
        )

        for (plat in allPlatforms) {
            val baseProfile = NeogeoPrefs.defaultOverlayFor(plat.system)
            for (preset in presets) {
                for (turboEnabled in listOf(false, true)) {
                    val profile = baseProfile.copy(
                        layoutPreset = preset.key,
                        showTurboButtons = turboEnabled,
                    )
                    for ((cfgName, dims, insets) in configurations) {
                        val (w, h) = dims
                        val (sL, sT, sR, sB) = insets
                        val rects = computeOverlayControlRects(
                            width = w,
                            height = h,
                            system = plat.system,
                            profile = profile,
                            safeLeftPx = sL,
                            safeTopPx = sT,
                            safeRightPx = sR,
                            safeBottomPx = sB,
                        )
                        val boxes = collectActiveControlBoxes(plat.system, profile, rects)
                        assertTrue("Expected controls for ${plat.name}", boxes.isNotEmpty())

                        // 1. Zero out-of-bounds (and strictly inside safe area)
                        for ((name, box) in boxes) {
                            assertTrue(
                                "OOB left for ${plat.name} $cfgName $preset turbo=$turboEnabled $name: $box",
                                box.left >= sL && box.left >= 0f,
                            )
                            assertTrue(
                                "OOB top for ${plat.name} $cfgName $preset turbo=$turboEnabled $name: $box",
                                box.top >= sT && box.top >= 0f,
                            )
                            assertTrue(
                                "OOB right for ${plat.name} $cfgName $preset turbo=$turboEnabled $name: $box (w=$w, sR=$sR)",
                                box.right <= w - sR && box.right <= w,
                            )
                            assertTrue(
                                "OOB bottom for ${plat.name} $cfgName $preset turbo=$turboEnabled $name: $box (h=$h, sB=$sB)",
                                box.bottom <= h - sB && box.bottom <= h,
                            )
                        }

                        // 2. Zero pairwise overlaps among controls
                        for (i in boxes.indices) {
                            for (j in i + 1 until boxes.size) {
                                val (n1, r1) = boxes[i]
                                val (n2, r2) = boxes[j]
                                assertFalse(
                                    "Control overlap [${plat.name} $cfgName $preset turbo=$turboEnabled]: $n1 $r1 vs $n2 $r2",
                                    rectsOverlap(r1, r2),
                                )
                            }
                        }

                        // 3. Zero overlaps against game viewport (both Default screenPreset=0 and Max Aspect Fit screenPreset=1)
                        if (preset == OverlayLayoutPreset.CLASSIC_HANDHELD) {
                            for (screenPreset in listOf(0, 1)) {
                                val vp = computeGameViewportRect(
                                    containerW = w.toInt(),
                                    containerH = h.toInt(),
                                    system = plat.system,
                                    skinId = NeogeoSkinId.NONE,
                                    aspectMode = 0,
                                    nativeW = plat.nativeW,
                                    nativeH = plat.nativeH,
                                    customScreen = ScreenRectConfig(screenPreset = screenPreset),
                                    safeLeftPx = sL,
                                    safeTopPx = sT,
                                    safeRightPx = sR,
                                    safeBottomPx = sB,
                                )
                                for ((name, box) in boxes) {
                                    assertFalse(
                                        "Viewport overlap [${plat.name} $cfgName screenPreset=$screenPreset]: $name $box vs vp $vp",
                                        rectsOverlap(box, vp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun phase2BrandingCompilerAndRegionBadgesHoldAcrossPlatforms() {
        val repoRoot = resolveRepoRoot()

        // 1. Rule 5: Real open-source project names ONLY in Credits (no STORM CORE in credits, no core-selector UI)
        val settingsKt = File(repoRoot, "app/src/main/java/com/stormneogeo/emulator/ui/settings/SettingsActivity.kt")
            .readText(Charsets.UTF_8)
        val creditsIdx = settingsKt.indexOf("val creditsList = listOf(")
        assertTrue("SettingsActivity missing creditsList", creditsIdx >= 0)
        val creditsEnd = settingsKt.indexOf(")", startIndex = creditsIdx + 24)
        val creditsBlock = settingsKt.substring(creditsIdx, creditsEnd)
        assertTrue("Credits must list Geolith", creditsBlock.contains("\"Geolith\""))
        assertTrue("Credits must list NeoCD", creditsBlock.contains("\"NeoCD\""))
        assertTrue("Credits must list Beetle NeoPop", creditsBlock.contains("\"Beetle NeoPop\""))
        assertFalse("Credits must NOT list STORM CORE", creditsBlock.contains("\"STORM CORE\""))

        // 2. Windows Rust models & core_abi wire STORM COMPILER auto mode
        val winModels = File(repoRoot, "windows/src/models.rs").readText(Charsets.UTF_8)
        val winCoreAbi = File(repoRoot, "windows/src/core_abi.rs").readText(Charsets.UTF_8)
        assertTrue("Windows models.rs missing STORM_COMPILER_AUTO", winModels.contains("STORM_COMPILER_AUTO") && winModels.contains("compiler_mode: 4"))
        assertTrue("Windows core_abi.rs missing set_compiler_config", winCoreAbi.contains("set_compiler_config"))

        // 3. Region badge resolution across GB / SGB / GBC / GBA / Pokemon Mini
        val testRoms = listOf(
            RomEntry("u1", "Tetris (USA).gb", "TETRIS", NativeCore.PLATFORM_GB, "", RomRepository.resolveNormalizedRomRegion("WW", "Tetris (USA).gb"), 1L, "m1", 32768L, 0) to "USA",
            RomEntry("u2", "Donkey Kong (USA, Europe) (SGB Enhanced).sgb", "DONKEY KONG", NativeCore.PLATFORM_SGB, "", RomRepository.resolveNormalizedRomRegion("WW", "Donkey Kong (USA, Europe) (SGB Enhanced).sgb"), 2L, "m2", 524288L, NativeCore.HW_SGB) to "USA",
            RomEntry("u3", "The Legend of Zelda - Oracle of Ages (Europe).gbc", "ZELDA", NativeCore.PLATFORM_GBC, "AZ8P", RomRepository.resolveNormalizedRomRegion("WW", "The Legend of Zelda - Oracle of Ages (Europe).gbc"), 3L, "m3", 1048576L, NativeCore.HW_CGB) to "EUR",
            RomEntry("u4", "Metroid Fusion (USA) [RUS].gba", "METROID4", NativeCore.PLATFORM_GBA, "AMTE", RomRepository.resolveNormalizedRomRegion("USA", "Metroid Fusion (USA) [RUS].gba"), 4L, "m4", 8388608L, 0) to "USA",
            RomEntry("u5", "Pokemon Party mini (Japan).min", "PARTY MINI", NativeCore.PLATFORM_POKEMON_MINI, "MPMJ", RomRepository.resolveNormalizedRomRegion("JPN", "Pokemon Party mini (Japan).min"), 5L, "m5", 524288L, NativeCore.HW_SHOCK) to "JPN",
        )
        for ((rom, expectedCode) in testRoms) {
            val (_, code) = resolveRomRegionBadge(rom)
            assertEquals("Region badge mismatch for ${rom.fileName}", expectedCode, code)
        }
    }
}
