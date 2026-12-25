package com.eurekatv.app.capture

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameAnalyzerTest {

    @Test
    fun `detects solid black DRM frame`() {
        val blackPixels = IntArray(400) { 0xFF000000.toInt() }
        val stats = FrameAnalyzer.analyzeSampledArgb(blackPixels)
        assertTrue(stats.isLikelyBlankOrDrm)
        assertTrue(stats.meanLuminance < 1.0)
    }

    @Test
    fun `detects near-black uniform noise as blank`() {
        val nearBlack = IntArray(400) { idx ->
            val v = idx % 6
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val stats = FrameAnalyzer.analyzeSampledArgb(nearBlack)
        assertTrue(stats.isLikelyBlankOrDrm)
    }

    @Test
    fun `preserves dark DRM frame when bright pause-overlay HUD text is visible`() {
        val pixels = IntArray(400) { 0xFF000000.toInt() }
        // Simulate 2% crisp white title/timestamp text pixels on a paused DRM screen
        for (i in 0 until 8) {
            pixels[i] = 0xFFFFFFFF.toInt()
        }
        val stats = FrameAnalyzer.analyzeSampledArgb(pixels)
        assertFalse(stats.isLikelyBlankOrDrm)
        assertTrue(stats.brightPixelRatio >= 0.02)
    }

    @Test
    fun `accepts normal video frame with visible brightness`() {
        val normalFrame = IntArray(400) { idx ->
            val r = (40 + (idx * 2) % 180)
            val g = (30 + (idx * 3) % 160)
            val b = (50 + (idx * 5) % 170)
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val stats = FrameAnalyzer.analyzeSampledArgb(normalFrame)
        assertFalse(stats.isLikelyBlankOrDrm)
        assertTrue(stats.meanLuminance > 40.0)
    }
}
