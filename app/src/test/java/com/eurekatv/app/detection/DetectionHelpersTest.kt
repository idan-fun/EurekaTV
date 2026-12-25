package com.eurekatv.app.detection

import com.eurekatv.app.ai.DemoInsightProvider
import com.eurekatv.app.model.VideoContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectionHelpersTest {

    @Test
    fun `MediaFingerprint normalizes punctuation and filters system packages`() {
        assertTrue(MediaFingerprint.isIgnoredPackage("com.google.android.apps.tv.launcherx"))
        assertTrue(MediaFingerprint.isIgnoredPackage("com.eurekatv.app"))
        assertFalse(MediaFingerprint.isIgnoredPackage("com.netflix.ninja"))

        assertTrue(MediaFingerprint.isGenericUiText("Loading..."))
        assertTrue(MediaFingerprint.isGenericUiText("14:32 / 45:10"))
        assertFalse(MediaFingerprint.isGenericUiText("Interstellar"))

        val fp1 = MediaFingerprint.build("com.netflix.ninja", "Dune: Part Two!", "2024")
        val fp2 = MediaFingerprint.build("com.netflix.ninja", "  dune part two ", "2024")
        assertEquals(fp1, fp2)
    }

    @Test
    fun `RemoteShortcutDetector fires on double-press within window and respects cooldown`() {
        val detector = RemoteShortcutDetector(doublePressWindowMs = 500L, triggerCooldownMs = 1_500L)

        // First press never triggers
        assertFalse(detector.onTargetKeyDown(1_000L))
        // Second press within 500ms triggers
        assertTrue(detector.onTargetKeyDown(1_300L))
        // Immediate third press ignored by cooldown
        assertFalse(detector.onTargetKeyDown(1_550L))
        // Slow presses beyond window do not trigger
        assertFalse(detector.onTargetKeyDown(4_000L))
        assertFalse(detector.onTargetKeyDown(4_800L))
        // Rapid follow-up triggers cleanly
        assertTrue(detector.onTargetKeyDown(5_100L))
    }

    @Test
    fun `DemoInsightProvider avoids repeating insights for the same video`() {
        val provider = DemoInsightProvider()
        val ctx = VideoContext(title = "Interstellar", sourceAppLabel = "Plex")

        val first = provider.generateDemoInsight(ctx, previousInsights = emptyList())
        val second = provider.generateDemoInsight(ctx, previousInsights = listOf(first.insight))
        val third = provider.generateDemoInsight(
            ctx,
            previousInsights = listOf(first.insight, second.insight)
        )

        assertNotEquals(first.insight, second.insight)
        assertNotEquals(second.insight, third.insight)
        assertNotEquals(first.insight, third.insight)
    }
}
