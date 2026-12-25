package com.stormneogeo.emulator.ui

import com.stormneogeo.emulator.model.ConsoleSystem
import com.stormneogeo.emulator.model.NeogeoCoreConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Audit tests verifying Rules 21-24 across Android, Windows, and Native C++ core:
 * - Rule 21: Compact bottom-center Back button (38dp landscape / 42dp portrait) & full-height landscape menus
 * - Rule 22: 3-mode left-control cycling (D-Pad <-> Virtual Stick <-> Floating Stick) across all 6 NEOGEO systems
 * - Rule 23: Strictly Single-Player Touch Overlay (no 1P/2P toggle), full 2P gamepad + Netplay input bridge
 * - Rule 24: Auto-hide touch overlay ON by default + InputDeviceListener + Windows XInput auto-hide
 */
class EcosystemRules21To24Test {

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
    fun rule21LandscapeFullHeightAndCompactBackButtonWiredEverywhere() {
        val root = resolveRepoRoot()
        val wc = File(root, "app/src/main/java/com/stormneogeo/emulator/ui/common/WatermelonComponents.kt")
            .readText(Charsets.UTF_8)
        assertTrue(wc.contains("StormBackButtonLandscapeSize: Dp = 38.dp"))
        assertTrue(wc.contains("StormBackButtonSize: Dp = 42.dp"))
        assertTrue(wc.contains("StormBackButtonTopPadding: Dp = 5.dp"))
        assertTrue(wc.contains("StormBackButtonBottomPadding: Dp = 5.dp"))
        assertTrue(wc.contains("if (isLandscape) Modifier.fillMaxHeight()"))

        val pauseKt = File(root, "app/src/main/java/com/stormneogeo/emulator/ui/emulator/PauseMenuOverlay.kt")
            .readText(Charsets.UTF_8)
        assertTrue(pauseKt.contains("if (isLandscape) Modifier.fillMaxHeight() else Modifier"))
        assertTrue(pauseKt.contains("if (isLandscape) Modifier.weight(1f)"))
    }

    @Test
    fun rule22AllSixPlatformsSupportThreeLeftControlModes() {
        assertEquals(6, ConsoleSystem.entries.size)
        for (sys in ConsoleSystem.entries) {
            if (sys == ConsoleSystem.NEOGEO_MVS) {
                assertTrue("${sys.name} is an arcade cabinet system", sys.isArcadeSystem)
                assertEquals(listOf(1, 2), sys.supportedLeftControlModes())
                assertEquals(2, sys.nextLeftControlMode(1))
                assertEquals(1, sys.nextLeftControlMode(2))
            } else {
                assertFalse("${sys.name} should not be an arcade system", sys.isArcadeSystem)
                assertEquals(listOf(0, 1, 2), sys.supportedLeftControlModes())
                assertEquals(1, sys.nextLeftControlMode(0))
                assertEquals(2, sys.nextLeftControlMode(1))
                assertEquals(0, sys.nextLeftControlMode(2))
            }
        }
    }

    @Test
    fun rule23SinglePlayerOverlayOnlyAndSimultaneous2PlayerAndNetplayBridgeWired() {
        val root = resolveRepoRoot()

        val pauseKt = File(root, "app/src/main/java/com/stormneogeo/emulator/ui/emulator/PauseMenuOverlay.kt")
            .readText(Charsets.UTF_8)
        assertFalse("Pause menu must not expose 1P/2P virtual touch port toggle", pauseKt.contains("setActiveVirtualPort"))

        val winAppJs = File(root, "windows/ui/app.js").readText(Charsets.UTF_8)
        assertFalse("Windows app.js pause overlay must not expose SetActiveVirtualPort toggle", winAppJs.contains("SetActiveVirtualPort"))

        val emuKt = File(root, "app/src/main/java/com/stormneogeo/emulator/ui/emulator/EmulatorActivity.kt")
            .readText(Charsets.UTF_8)
        assertTrue(emuKt.contains("NativeCore.nativeSetPlayerKeys(h, 0, p1)"))
        assertTrue(emuKt.contains("NativeCore.nativeSetPlayerKeys(h, 1, p2)"))
        assertFalse(emuKt.contains("if (vPort == 2) touchKeyMask"))

        val coreCpp = File(root, "core/src/storm_neogeo_core.cpp").readText(Charsets.UTF_8)
        assertTrue(coreCpp.contains("ctx->netplay.send_input_state"))
        assertTrue(coreCpp.contains("ctx->netplay.poll_remote_input"))
        assertTrue(coreCpp.contains("storm_neogeo_netplay_pop_outbound_packet"))

        val winInputRs = File(root, "windows/src/input.rs").readText(Charsets.UTF_8)
        assertTrue(winInputRs.contains("struct XInputGamepad") && winInputRs.contains("thumb_lx") && winInputRs.contains("thumb_rx"))
        assertTrue(winAppJs.contains("renderNetplayView") && winAppJs.contains("renderSettingsTab"))
        assertTrue(winAppJs.contains("\"controls\"") && winAppJs.contains("\"hotkeys\""))
    }

    @Test
    fun rule24AutoHideTouchOverlayDefaultTrueAndGamepadListenersActive() {
        val cfg = NeogeoCoreConfig()
        assertTrue("hideTouchOnGamepad must default to true", cfg.hideTouchOnGamepad)
        assertEquals(25, cfg.gamepadDeadzonePercent)

        val root = resolveRepoRoot()
        val emuKt = File(root, "app/src/main/java/com/stormneogeo/emulator/ui/emulator/EmulatorActivity.kt")
            .readText(Charsets.UTF_8)
        assertTrue(emuKt.contains("InputDeviceListener"))
        assertTrue(emuKt.contains("isPhysicalGamepadDevice"))
        assertTrue(emuKt.contains("refreshConnectedGamepadState"))

        val winModelsRs = File(root, "windows/src/models.rs").readText(Charsets.UTF_8)
        assertTrue(winModelsRs.contains("overlay_visible: false"))

        val winInputRs = File(root, "windows/src/input.rs").readText(Charsets.UTF_8)
        assertTrue(winInputRs.contains("load_xinput"))

        val winViewportJs = File(root, "windows/ui/viewport.js").readText(Charsets.UTF_8)
        assertTrue(winViewportJs.contains("renderPad("))
    }
}
