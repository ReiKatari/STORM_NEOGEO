package com.stormneogeo.emulator.ui

import com.stormneogeo.emulator.model.NeogeoCoreConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ecosystem20RulesAuditTest {

    private fun resolveRepoRoot(): File {
        var cur: File? = File(".").canonicalFile
        while (cur != null) {
            if (File(cur, "app/build.gradle.kts").isFile && File(cur, "core/CMakeLists.txt").isFile) {
                return cur
            }
            cur = cur.parentFile
        }
        error("Could not locate STORM NEOGEO repository root from ${File(".").canonicalPath}")
    }

    @Test
    fun nativeVulkanLandscapePreRotationAndShaderEngineFixesArePresent() {
        val root = resolveRepoRoot()
        val vkCpp = File(root, "core/jni/storm_vulkan_renderer.cpp").readText(Charsets.UTF_8)
        assertTrue(vkCpp.contains("caps.currentTransform"))
        assertTrue(vkCpp.contains("VK_SURFACE_TRANSFORM_ROTATE_90_BIT_KHR"))
        assertTrue(vkCpp.contains("VK_API_VERSION_1_0"))

        val spvH = File(root, "core/jni/storm_vk_present_spv.h").readText(Charsets.UTF_8)
        assertTrue(spvH.contains("kStormVkPresentVertSpv"))

        val libraCpp = File(root, "core/jni/storm_librashader.cpp").readText(Charsets.UTF_8)
        assertTrue(libraCpp.contains("GL_TEXTURE_MAX_LEVEL"))
        assertTrue(libraCpp.contains("GL_TEXTURE_BASE_LEVEL"))
        assertTrue(libraCpp.contains("force_no_mipmaps = true"))

        val winShadersJs = File(root, "windows/ui/shaders.js").readText(Charsets.UTF_8)
        assertTrue(winShadersJs.contains("FRAG_PROGRAMS") && winShadersJs.contains("createProgram"))
        val winViewportJs = File(root, "windows/ui/viewport.js").readText(Charsets.UTF_8)
        assertTrue(winViewportJs.contains("STORM_SHADERS") && winViewportJs.contains("webgl2"))
        assertTrue(File(root, "windows/assets/shaders/shaders_catalog.json").isFile)
    }

    @Test
    fun all6PlatformBezelsAnd14DropdownIconsDeployedAndClean() {
        val root = resolveRepoRoot()
        val platforms = listOf("neogeo_aes", "neogeo_mvs", "neogeo_cd", "hyper_neogeo_64", "ngp", "ngpc", "neogeo_x")
        val styles = listOf("cyber_arcade", "museum_dark", "hardware_art", "classic_cartridge", "snk_studio")
        for (plat in platforms) {
            for (style in styles) {
                assertTrue(
                    "Missing Android bezel $plat/${plat}_$style.webp",
                    File(root, "app/src/main/assets/bezels/$plat/${plat}_$style.webp").isFile,
                )
                assertTrue(
                    "Missing Windows bezel $plat/${plat}_$style.webp",
                    File(root, "windows/assets/bezels/$plat/${plat}_$style.webp").isFile,
                )
            }
        }
        val manifest = File(root, "app/src/main/assets/bezels/bezel_manifest.json").readText(Charsets.UTF_8)
        assertFalse(manifest.contains("RetroArch", ignoreCase = true))
        assertFalse(manifest.contains("Bezel Project", ignoreCase = true))

        val icons = listOf(
            "ic_plat_all.png", "ic_plat_neogeo_mvs.png", "ic_plat_neogeo_aes.png",
            "ic_plat_neogeo_x.png", "ic_plat_neogeo_cd.png", "ic_plat_ngp.png", "ic_plat_ngpc.png",
            "ic_cat_all_games.png", "ic_cat_favorites.png", "ic_cat_recent.png",
            "ic_cat_unplayed.png", "ic_cat_saves.png", "ic_cat_translations.png", "ic_cat_achievements.png",
        )
        for (ic in icons) {
            assertTrue("Missing Android icon $ic", File(root, "app/src/main/res/drawable-nodpi/$ic").isFile)
        }
        assertTrue("Missing ic_plat_neogeo_family.xml", File(root, "app/src/main/res/drawable/ic_plat_neogeo_family.xml").isFile)
        assertTrue("Missing Windows bezel manifest", File(root, "windows/assets/bezels/bezel_manifest.json").isFile)
        assertTrue("Missing Windows skins3d manifest", File(root, "windows/assets/skins3d/skins3d_manifest.json").isFile)
        assertTrue("Missing Windows TV card", File(root, "windows/assets/tv_card_indian_head.png").isFile)
        assertTrue("Missing Windows guide", File(root, "windows/assets/guide/01_library.png").isFile)
    }

    @Test
    fun ecosystemDefaultsP2RewindSpeedSgwDirectPlayAndBackBarContractsHold() {
        val cfg = NeogeoCoreConfig()
        assertFalse("FPS counter must default OFF", cfg.showFpsCounter)
        assertFalse("Platform badges on covers must default OFF", cfg.showPlatformBadge)
        assertFalse("SGW Direct Play must default OFF (opt-in)", cfg.sgwDirectPlayEnabled)
        assertEquals("stable", cfg.updateChannel)
        assertEquals(1.0f, cfg.rewindSpeedMultiplier, 0.01f)

        val root = resolveRepoRoot()
        val coreH = File(root, "core/include/storm_neogeo_core.h").readText(Charsets.UTF_8)
        assertTrue(coreH.contains("storm_neogeo_set_player_keys"))
        assertTrue(coreH.contains("storm_neogeo_rewind_step_speed"))

        val nativeKt = File(root, "app/src/main/java/ru/stormgames/neogeo/NativeCore.kt").readText(Charsets.UTF_8)
        assertTrue(nativeKt.contains("nativeSetPlayerKeys"))
        assertTrue(nativeKt.contains("nativeRewindStepSpeed"))

        val emuKt = File(root, "app/src/main/java/com/stormneogeo/emulator/ui/emulator/EmulatorActivity.kt").readText(Charsets.UTF_8)
        assertTrue(emuKt.contains("OnBackPressedCallback"))
        assertTrue(emuKt.contains("Alignment.TopCenter"))

        val ruXml = File(root, "app/src/main/res/values-b+ru/strings.xml").readText(Charsets.UTF_8)
        assertTrue("Russian locale must use Бейджи RetroAchievements", ruXml.contains("Бейджи RetroAchievements"))
        val deXml = File(root, "app/src/main/res/values-de/strings.xml").readText(Charsets.UTF_8)
        assertFalse("German XML must not leak raw 'Rewind-'", deXml.contains("Rewind-Puffer"))
        val idXml = File(root, "app/src/main/res/values-b+id/strings.xml").readText(Charsets.UTF_8)
        assertFalse("Indonesian XML must not leak raw 'Rewind'", Regex("""name="sys_rewind">Rewind<""").containsMatchIn(idXml))
    }
}
