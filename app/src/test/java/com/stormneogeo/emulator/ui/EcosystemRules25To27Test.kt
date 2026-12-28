package com.stormneogeo.emulator.ui

import com.stormneogeo.emulator.R
import com.stormneogeo.emulator.sgw.SgwVersionMatcher
import com.stormneogeo.emulator.ui.common.STORM_FAST_FORWARD_SPEED_OPTIONS
import com.stormneogeo.emulator.ui.common.STORM_REWIND_SPEED_OPTIONS
import com.stormneogeo.emulator.ui.common.formatFastForwardSpeedLabel
import com.stormneogeo.emulator.ui.common.formatRewindSpeedLabel
import com.stormneogeo.emulator.ui.emulator.overlay.SpeedHotkeyGestureController
import com.stormneogeo.emulator.ui.sgw.sgwRegionIconRes
import com.stormneogeo.emulator.ui.sgw.sgwSourceIconRes
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Audit and unit tests for Rules 25-27 across Android and Windows:
 * - Rule 25: SGW Region & Source/Team bespoke icons wired on Android + Windows
 * - Rule 26: Shader gallery deduplication & strict single-row selection by unique id / normalized path
 * - Rule 27: Unified FF & Rewind 3-gesture controls (tap=toggle, hold=momentary, double-tap=radial wheel)
 */
class EcosystemRules25To27Test {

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
    fun rule25All11SgwIconsDeployedAndWiredInAndroidAndWindowsDropdowns() {
        val root = resolveRepoRoot()
        val requiredIcons = listOf(
            "ic_reg_all.png",
            "ic_reg_usa.png",
            "ic_reg_eur.png",
            "ic_reg_jpn.png",
            "ic_reg_ww.png",
            "ic_reg_bra.png",
            "ic_reg_kor.png",
            "ic_src_all.png",
            "ic_src_storm_team.png",
            "ic_src_installed.png",
            "ic_src_other_team.png",
            "ic_cat_translations.png",
        )
        for (icon in requiredIcons) {
            assertTrue("Missing Android icon $icon", File(root, "app/src/main/res/drawable-nodpi/$icon").isFile)
        }
        assertTrue("Missing Windows TV card", File(root, "windows/assets/tv_card_indian_head.png").isFile)
        assertTrue("Missing Windows guide", File(root, "windows/assets/guide/01_library.png").isFile)

        // Verify Android helper mappings & fallback
        assertEquals(R.drawable.ic_reg_all, sgwRegionIconRes("ALL"))
        assertEquals(R.drawable.ic_reg_usa, sgwRegionIconRes("USA"))
        assertEquals(R.drawable.ic_reg_eur, sgwRegionIconRes("EUR"))
        assertEquals(R.drawable.ic_reg_jpn, sgwRegionIconRes("JPN"))
        assertEquals(R.drawable.ic_reg_ww, sgwRegionIconRes("WW"))
        assertEquals(R.drawable.ic_reg_bra, sgwRegionIconRes("BRA"))
        assertEquals(R.drawable.ic_reg_kor, sgwRegionIconRes("KOR"))
        assertEquals(R.drawable.ic_reg_ww, sgwRegionIconRes("UNKNOWN"))

        assertEquals(R.drawable.ic_src_all, sgwSourceIconRes("all"))
        assertEquals(R.drawable.ic_src_storm_team, sgwSourceIconRes("STORM TEAM"))
        assertEquals(R.drawable.ic_cat_translations, sgwSourceIconRes("translations"))
        assertEquals(R.drawable.ic_src_installed, sgwSourceIconRes("installed"))
        assertEquals(R.drawable.ic_src_other_team, sgwSourceIconRes("Shedevr"))

        // Verify region normalization includes BR & KR
        assertEquals(listOf("BR", "KR"), SgwVersionMatcher.normalizeRegions(listOf("BRA", "KOR")))

        // Verify Android & Windows SGW wiring
        val sgwKt = File(root, "app/src/main/java/com/stormneogeo/emulator/ui/sgw/StormGamesWorldScreen.kt").readText(Charsets.UTF_8)
        assertTrue(sgwKt.contains("ic_reg_bra"))
        assertTrue(sgwKt.contains("ic_reg_kor"))
        assertTrue(sgwKt.contains("ic_src_other_team"))
        assertTrue(sgwKt.contains("StormIconDropdown"))

        val winSpec = File(root, "windows/src/spec.rs").readText(Charsets.UTF_8)
        assertTrue(winSpec.contains("SGW_SLUG: &str = \"STORM_NEOGEO\""))
        val winSgw = File(root, "windows/src/sgw.rs").readText(Charsets.UTF_8)
        assertTrue(winSgw.contains("fetch_platforms") && winSgw.contains("fetch_games"))
        val winAppJs = File(root, "windows/ui/app.js").readText(Charsets.UTF_8)
        assertTrue(winAppJs.contains("sgwPlatform") && winAppJs.contains("sgwLang") && winAppJs.contains("renderSgwView"))
    }

    @Test
    fun rule26ShaderCatalogDeduplicatedAndStrictSingleSelectionWired() {
        val root = resolveRepoRoot()
        val forbiddenAliases = setOf(
            "dot_glsl",
            "ds_builtin_lcd",
            "storm_lcd3x_sharp",
            "ds_builtin_scanlines",
            "ds_builtin_hq4x",
            "ds_builtin_ai_upscale",
            "storm_xbrz_smooth",
            "storm_fsr31_super_quality",
        )

        for (rel in listOf("app/src/main/assets/shaders/shaders_catalog.json", "windows/assets/shaders/shaders_catalog.json")) {
            val arr = Json.parseToJsonElement(File(root, rel).readText(Charsets.UTF_8)).jsonArray
            val ids = HashSet<String>()
            val paths = HashSet<String>()
            for (el in arr) {
                val obj = el.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content ?: ""
                val fb = obj["slangpFallback"]?.jsonPrimitive?.content ?: ""
                val pp = obj["presetPath"]?.jsonPrimitive?.content ?: ""
                val path = fb.ifBlank { pp }.lowercase()
                assertFalse("Forbidden alias $id in $rel", id in forbiddenAliases)
                assertTrue("Duplicate shader id $id in $rel", ids.add(id))
                assertTrue("Duplicate shader path $path in $rel", paths.add(path))
            }
        }

        val galleryKt = File(root, "app/src/main/java/com/stormneogeo/emulator/ui/common/StormShaderGalleryDialog.kt").readText(Charsets.UTF_8)
        assertTrue(galleryKt.contains("selectedStableKey"))
        assertTrue(galleryKt.contains("val isRowSelected = entry.stableKey == selectedStableKey"))

        val winShadersJs = File(root, "windows/ui/shaders.js").readText(Charsets.UTF_8)
        assertTrue(winShadersJs.contains("FRAG_PROGRAMS") && winShadersJs.contains("sharp_bilinear"))
        val winViewportJs = File(root, "windows/ui/viewport.js").readText(Charsets.UTF_8)
        assertTrue(winViewportJs.contains("STORM_SHADERS") && winViewportJs.contains("setShader("))
    }

    @Test
    fun rule27SpeedHotkeyGestureControllerAndEmulatorWiring() {
        // 1. Short tap (< 260ms) toggles ON/OFF
        var active = false
        var wheelOpened = 0
        val ctrl = SpeedHotkeyGestureController(
            isActiveProvider = { active },
            onSetActive = { active = it },
            onOpenRadialWheel = { wheelOpened++ },
        )

        ctrl.onPressDown(100L)
        ctrl.onRelease(190L)
        assertTrue("First tap must toggle ON", active)
        assertEquals(0, wheelOpened)

        // Second tap after double-tap window (> 280ms) toggles OFF
        ctrl.onPressDown(700L)
        ctrl.onRelease(780L)
        assertFalse("Tap after window must toggle OFF", active)
        assertEquals(0, wheelOpened)

        // 2. Hold (>= 260ms) activates momentarily and turns OFF on release without radial wheel
        val tok = ctrl.onPressDown(1300L)
        ctrl.onHoldTimeout(tok)
        assertTrue("Hold must activate momentarily", active)
        assertEquals(0, wheelOpened)
        ctrl.onRelease(1700L)
        assertFalse("Hold release must turn OFF", active)
        assertEquals(0, wheelOpened)

        // 3. Fast double-tap (<= 280ms) from OFF restores OFF and opens wheel
        active = false
        ctrl.onPressDown(2000L)
        ctrl.onRelease(2060L)
        ctrl.onPressDown(2160L)
        ctrl.onRelease(2220L)
        assertFalse("Double-tap from OFF must restore OFF", active)
        assertEquals(1, wheelOpened)

        // 4. Fast double-tap (<= 280ms) from ON restores ON and opens wheel
        active = true
        ctrl.onPressDown(3000L)
        ctrl.onRelease(3060L)
        ctrl.onPressDown(3180L)
        ctrl.onRelease(3230L)
        assertTrue("Double-tap from ON must restore ON", active)
        assertEquals(2, wheelOpened)

        // 5. Verify FF & Rewind radial speed ranges
        assertEquals(listOf(0.5f, 1.0f, 2.0f, 3.0f, 4.0f, 5.0f, 6.0f, 16.0f), STORM_FAST_FORWARD_SPEED_OPTIONS)
        assertEquals(listOf(0.5f, 1.0f, 2.0f, 3.0f, 4.0f), STORM_REWIND_SPEED_OPTIONS)
        assertEquals("0.5x", formatFastForwardSpeedLabel(0.5f))
        assertEquals("MAX", formatFastForwardSpeedLabel(16.0f))
        assertEquals("0.5x", formatRewindSpeedLabel(0.5f))
        assertEquals("4x", formatRewindSpeedLabel(4.0f))

        // 6. Verify EmulatorActivity & Windows wiring
        val root = resolveRepoRoot()
        val emuKt = File(root, "app/src/main/java/com/stormneogeo/emulator/ui/emulator/EmulatorActivity.kt").readText(Charsets.UTF_8)
        assertTrue(emuKt.contains("applyRewindState"))
        assertTrue(emuKt.contains("bufferEmptied"))
        assertTrue(emuKt.contains("if (paused && rewindHeld.get())"))

        val winCoreAbi = File(root, "windows/src/core_abi.rs").readText(Charsets.UTF_8)
        assertTrue(winCoreAbi.contains("pub fn rewind_step(") && winCoreAbi.contains("pub fn set_fast_forward("))
        assertTrue(winCoreAbi.contains("flush_rewind_audio"))

        val winAppJs = File(root, "windows/ui/app.js").readText(Charsets.UTF_8)
        assertTrue(winAppJs.contains("hk_rewind") && (winAppJs.contains("hk_ff") || winAppJs.contains("hk_speed_cycle")))
    }
}
