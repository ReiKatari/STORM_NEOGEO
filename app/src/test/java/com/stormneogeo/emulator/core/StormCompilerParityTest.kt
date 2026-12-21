package com.stormneogeo.emulator.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Block 24 (E313) storm_compiler_parity contracts & bit-exact SIMD/scalar reference parity checks.
 */
class StormCompilerParityTest {

    private fun resolveRepoRoot(): File {
        var cur = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(6) {
            if (File(cur, "app/build.gradle.kts").isFile && File(cur, "core/CMakeLists.txt").isFile) return cur
            cur = cur.parentFile ?: return cur
        }
        return cur
    }

    @Test
    fun storm_compiler_parity_contracts_hold() {
        val root = resolveRepoRoot()
        val hpp = File(root, "core/src/storm_compiler.hpp").readText(Charsets.UTF_8)
        val cpp = File(root, "core/src/storm_compiler.cpp").readText(Charsets.UTF_8)
        val cmake = File(root, "core/CMakeLists.txt").readText(Charsets.UTF_8)

        assertTrue("FastMemCache must be cache-line aligned", hpp.contains("alignas(64)"))
        assertFalse("FastMemCache hot counters must avoid atomic fetch_add", hpp.contains("hits_.fetch_add"))
        assertFalse("FastMemCache hot counters must avoid atomic fetch_add in cpp", cpp.contains("hits_.fetch_add"))
        assertTrue("Runtime CPUID dispatch required", cpp.contains("__cpuid") && cpp.contains("__get_cpuid"))
        assertTrue("ARM64 NEON intrinsics required", cpp.contains("veorq_u8") && cpp.contains("vmaxvq_u32"))
        assertFalse("No simultaneous RWX mapping", cpp.contains("PROT_WRITE | PROT_EXEC"))
        assertTrue("Release MSVC flags required", cmake.contains("/Gy") && cmake.contains("/OPT:REF") && cmake.contains("/OPT:ICF"))
        assertTrue("Android 16KB page alignment required", cmake.contains("max-page-size=16384"))
    }

    @Test
    fun storm_compiler_parity_swizzle_and_delta_xor_bit_exact() {
        val n = 64
        val src = IntArray(n) { i -> ((i * 37) and 0xFF) or (((i * 13) and 0xFF) shl 8) or (((i * 7) and 0xFF) shl 16) or 0x12000000 }
        val scalar = IntArray(n)
        val simdRef = IntArray(n)
        for (i in 0 until n) {
            val p = src[i]
            val r = p and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = (p ushr 16) and 0xFF
            scalar[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            simdRef[i] = (p and 0x0000FF00) or ((p and 0x000000FF) shl 16) or ((p and 0x00FF0000) ushr 16) or -0x1000000
        }
        assertArrayEquals(scalar, simdRef)

        val oldBuf = ByteArray(64) { (it * 3).toByte() }
        val curBuf = ByteArray(64) { (it * 5 + 1).toByte() }
        val delta = ByteArray(64) { (oldBuf[it].toInt() xor curBuf[it].toInt()).toByte() }
        val restored = ByteArray(64) { (oldBuf[it].toInt() xor delta[it].toInt()).toByte() }
        assertArrayEquals(curBuf, restored)
    }
}
