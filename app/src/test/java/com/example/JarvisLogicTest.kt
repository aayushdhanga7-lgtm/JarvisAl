package com.example

import com.jarvis.assistant.audio.AudioStreamEngine
import com.jarvis.assistant.coding.CodingEngine
import com.jarvis.assistant.service.JarvisAccessibilityService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisLogicTest {

    @Test
    fun parseCodeFiles_extractsMultipleDelimitedFiles() {
        val sample = """
            Here is your Linux Python project:
            ### FILE: src/app.py
            ```python
            print("hello linux")
            ```
            ### FILE: README.md
            ```md
            # Demo App
            ```
        """.trimIndent()

        val files = CodingEngine.parseCodeFiles(sample, "py")
        assertEquals(2, files.size)
        assertEquals("src/app.py", files[0].path)
        assertEquals("python", files[0].language)
        assertTrue(files[0].content.contains("hello linux"))
        assertEquals("README.md", files[1].path)
    }

    @Test
    fun restrictedPackage_blocksBankingWalletAndAuthApps() {
        assertTrue(JarvisAccessibilityService.isRestrictedPackage("com.google.android.apps.walletnfcrel"))
        assertTrue(JarvisAccessibilityService.isRestrictedPackage("com.phonepe.app"))
        assertTrue(JarvisAccessibilityService.isRestrictedPackage("com.x8bit.bitwarden"))
        assertTrue(JarvisAccessibilityService.isRestrictedPackage("com.example.mybankapp"))
        assertFalse(JarvisAccessibilityService.isRestrictedPackage("com.android.chrome"))
        assertFalse(JarvisAccessibilityService.isRestrictedPackage("org.videolan.vlc"))
    }

    @Test
    fun normalizedRms_returnsZeroForSilenceAndClampsPeak() {
        val silence = ByteArray(100) { 0 }
        assertEquals(0f, AudioStreamEngine.computeNormalizedRms(silence, silence.size), 0.0001f)

        val peak = ByteArray(100)
        for (i in 0 until peak.size step 2) {
            peak[i] = 0xFF.toByte()
            peak[i + 1] = 0x7F.toByte()
        }
        assertEquals(1f, AudioStreamEngine.computeNormalizedRms(peak, peak.size), 0.0001f)
    }
}
