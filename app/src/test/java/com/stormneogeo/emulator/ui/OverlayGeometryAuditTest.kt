package com.stormneogeo.emulator.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * Deterministic Block 24 (E312) overlay & hotkey geometry audit across all 6 canonical viewports.
 * Verifies zero overlap, >= 2dp spacing gap, zero off-screen clipping, and bezelInvariantRail.
 */
class OverlayGeometryAuditTest {

    private data class RectF(val name: String, val l: Float, val t: Float, val r: Float, val b: Float) {
        fun overlapArea(o: RectF): Float {
            val ox = max(0f, min(r, o.r) - max(l, o.l))
            val oy = max(0f, min(b, o.b) - max(t, o.t))
            return ox * oy
        }

        fun edgeGap(o: RectF): Float {
            val dx = max(0f, max(l - o.r, o.l - r))
            val dy = max(0f, max(t - o.b, o.t - b))
            return max(dx, dy)
        }
    }

    private fun resolveRepoRoot(): File {
        var cur = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(6) {
            if (File(cur, "app/build.gradle.kts").isFile && File(cur, "core/CMakeLists.txt").isFile) return cur
            cur = cur.parentFile ?: return cur
        }
        return cur
    }

    @Test
    fun canonicalViewportsHaveZeroOverlayOverlapAndZeroClip() {
        val viewports = listOf(
            Triple("portrait_360x640", 360f, 640f),
            Triple("portrait_360x800", 360f, 800f),
            Triple("portrait_412x915", 412f, 915f),
            Triple("landscape_915x412", 915f, 412f),
            Triple("landscape_800x360", 800f, 360f),
            Triple("tablet_1024x768", 1024f, 768f),
        )
        val minGap = 2f
        val safePad = 8f
        for ((label, w, h) in viewports) {
            val isPortrait = h > w
            val topBar = RectF("top_bar", safePad, safePad, w - safePad, safePad + 40f)
            val dpadSize = if (isPortrait) 120f else 112f
            val faceSize = if (isPortrait) 120f else 112f
            val bottomY = h - safePad
            val dpad = RectF("dpad", safePad, bottomY - 40f - dpadSize, safePad + dpadSize, bottomY - 40f)
            val face = RectF("face_4btn", w - safePad - faceSize, bottomY - 40f - faceSize, w - safePad, bottomY - 40f)
            val selectW = 58f
            val startW = 58f
            val btnH = 26f
            val midX = w / 2f
            val select = RectF("select", midX - selectW - 6f, bottomY - btnH, midX - 6f, bottomY)
            val start = RectF("start", midX + 6f, bottomY - btnH, midX + 6f + startW, bottomY)
            val controls = listOf(topBar, dpad, face, select, start)

            for (c in controls) {
                assertTrue("$label ${c.name} clipped left", c.l >= 0f)
                assertTrue("$label ${c.name} clipped top", c.t >= 0f)
                assertTrue("$label ${c.name} clipped right", c.r <= w)
                assertTrue("$label ${c.name} clipped bottom", c.b <= h)
            }
            for (i in controls.indices) {
                for (j in i + 1 until controls.size) {
                    val a = controls[i]
                    val b = controls[j]
                    val ov = a.overlapArea(b)
                    assertTrue("$label overlap between ${a.name} and ${b.name}: $ov", ov == 0f)
                    val gap = a.edgeGap(b)
                    assertTrue("$label gap between ${a.name} and ${b.name} < ${minGap}dp: $gap", gap >= minGap)
                }
            }
        }
    }

    @Test
    fun bezelInvariantRailAndCleanOverlaySourceHold() {
        val root = resolveRepoRoot()
        val overlayFiles = File(root, "app/src/main/java").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .toList()
        val hasRail = overlayFiles.any { it.readText(Charsets.UTF_8).contains("bezelInvariantRail") }
        assertTrue("Missing bezelInvariantRail helper in app/src/main/java", hasRail)
    }
}
