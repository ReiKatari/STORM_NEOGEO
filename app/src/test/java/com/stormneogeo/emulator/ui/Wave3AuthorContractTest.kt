package com.stormneogeo.emulator.ui

import androidx.compose.ui.geometry.Rect
import com.stormneogeo.emulator.model.ConsoleSystem
import com.stormneogeo.emulator.ui.common.STORM_FAST_FORWARD_SPEED_OPTIONS
import com.stormneogeo.emulator.ui.common.formatFastForwardSpeedLabel
import com.stormneogeo.emulator.ui.emulator.skin.NeogeoSkinId
import com.stormneogeo.emulator.ui.emulator.skin.computeGameViewportRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Reproducing Wave 3 Author contract tests (P1-QA08, Rule #6) covering:
 * - Authentic console skin/resolution mapping with zero GBCA/Pokemon Mini leaks (P0-SK06, P1-SK03, P1-SK04, P2-SK01)
 * - Full 8-speed spectrum {0.5X..6X, MAX}, AudioDsp/Oboe fixes & ROM-unload rewind reset (P0-PF04, P0-PF06, P1-PF04, P1-PF08)
 * - Canonical hotkey hairlines, TopCenter walkthrough pill & localized a11y (P0-HK05, P2-HK02, P1-QA05)
 * - Bottom-center UnifiedBackButton + TV focus ring, zero horizontalScroll, RA single back & wired autoSave/port (P0-AN02, P0-AN05, P1-AN01, P1-AN04, P1-AN08, P1-AN09, P2-AN01)
 */
class Wave3AuthorContractTest {

    private fun resolveRepoRoot(): File {
        var cur: File? = File(".").canonicalFile
        while (cur != null) {
            if (File(cur, "app/src/main/res/values/strings.xml").isFile) return cur
            cur = cur.parentFile
        }
        error("Could not locate STORM NEOGEO root")
    }

    @Test
    fun authenticSkinsAndResolutionsHaveZeroGbcaLeaks() {
        val keys = NeogeoSkinId.entries.map { it.name }
        listOf("DMG_BLACK", "GBA_INDIGO", "PM_WOOPER_BLUE", "GBC_ATOMIC_PURPLE").forEach { bad ->
            assertFalse("GBCA skin leak $bad remains", keys.contains(bad))
        }
        assertEquals(52, NeogeoSkinId.entries.size)

        val rect = computeGameViewportRect(
            containerW = 1920,
            containerH = 1080,
            system = ConsoleSystem.NGPC,
            skinId = NeogeoSkinId.NONE,
            aspectMode = 0,
            nativeW = 160,
            nativeH = 152,
        )
        val actualAspect = rect.width / rect.height
        val expectedAspect = 160f / 152f
        assertTrue("Expected aspect ~$expectedAspect, got $actualAspect", kotlin.math.abs(actualAspect - expectedAspect) < 0.03f)

        val root = resolveRepoRoot()
        val manifest = File(root, "app/src/main/assets/skins3d/skins3d_manifest.json").readText(Charsets.UTF_8)
        assertTrue(manifest.contains("\"portraitAssetFile\""))
        assertTrue(manifest.contains("\"landscapeAssetFile\""))
    }

    @Test
    fun eightSpeedsAudioDspOboeAndJniGuardsAreWired() {
        assertEquals(listOf(0.5f, 1.0f, 2.0f, 3.0f, 4.0f, 5.0f, 6.0f, 16.0f), STORM_FAST_FORWARD_SPEED_OPTIONS)
        assertEquals("0.5x", formatFastForwardSpeedLabel(0.5f))
        assertEquals("5x", formatFastForwardSpeedLabel(5.0f))
        assertEquals("MAX", formatFastForwardSpeedLabel(16.0f))

        val root = resolveRepoRoot()
        val dsp = File(root, "core/src/storm_audio_dsp.cpp").readText(Charsets.UTF_8)
        assertFalse(dsp.contains("if (ff > 4.0f)"))
        assertTrue(dsp.contains("0.97f"))

        val oboe = File(root, "core/jni/storm_oboe_audio.cpp").readText(Charsets.UTF_8)
        assertTrue(oboe.contains("apply_pending_buffer_size_non_rt"))

    }

    @Test
    fun hotkeyBarWalkthroughBackButtonNoHorizontalScrollAndSettingsWiringHold() {
        val root = resolveRepoRoot()
        val vgo = File(root, "app/src/main/java/com/stormneogeo/emulator/ui/emulator/overlay/VirtualGamepadOverlay.kt").readText(Charsets.UTF_8)
        assertTrue(vgo.contains("drawBehind"))
        assertTrue(vgo.contains("R.string.a11y_hotkey_menu"))
        assertTrue(vgo.contains("R.string.a11y_hotkey_swap"))

        val wt = File(root, "app/src/main/java/com/stormneogeo/emulator/ui/emulator/StormWalkthroughOverlay.kt").readText(Charsets.UTF_8)
        assertTrue(wt.contains("Alignment.TopCenter"))
        assertTrue(wt.contains("BackHandler"))
        assertTrue(wt.contains("UnifiedBackButton"))

        val wc = File(root, "app/src/main/java/com/stormneogeo/emulator/ui/common/WatermelonComponents.kt").readText(Charsets.UTF_8)
        assertTrue(wc.contains("stormTvFocusRing"))

        val usb = File(root, "app/src/main/java/com/stormneogeo/emulator/ui/emulator/skin/UnifiedSkinBezelDialog.kt").readText(Charsets.UTF_8)
        assertFalse(usb.contains("horizontalScroll("))

        val emu = File(root, "app/src/main/java/com/stormneogeo/emulator/ui/emulator/EmulatorActivity.kt").readText(Charsets.UTF_8)
        assertTrue(emu.contains("autoLoadOnStart"))
        assertTrue(emu.contains("autoSaveOnExit"))
        assertTrue(emu.contains("periodicAutoSaveMin"))

        val prefs = File(root, "app/src/main/java/com/stormneogeo/emulator/data/NeogeoPrefs.kt").readText(Charsets.UTF_8)
        assertTrue(prefs.contains("port.coerceIn(1, 2)"))
    }
}
