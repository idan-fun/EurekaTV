package com.eurekatv.app.detection

import com.eurekatv.app.ai.DemoInsightProvider
import com.eurekatv.app.model.PeriodicInsightInterval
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
    fun `PlaybackTriggerPolicy fires when transitioning from playing to paused with cooldown`() {
        val policy = PlaybackTriggerPolicy(pauseCooldownMs = 8_000L)

        // Pausing without prior playing state does not trigger
        assertFalse(policy.onPlaybackStateObserved(isPlaying = false, isPaused = true, nowMs = 1_000L))

        // Playing then pausing triggers once
        assertFalse(policy.onPlaybackStateObserved(isPlaying = true, isPaused = false, nowMs = 2_000L))
        assertTrue(policy.onPlaybackStateObserved(isPlaying = false, isPaused = true, nowMs = 5_000L))

        // Duplicate paused callback does not re-trigger
        assertFalse(policy.onPlaybackStateObserved(isPlaying = false, isPaused = true, nowMs = 6_000L))

        // Rapid resume + pause inside cooldown window does not re-trigger
        assertFalse(policy.onPlaybackStateObserved(isPlaying = true, isPaused = false, nowMs = 7_000L))
        assertFalse(policy.onPlaybackStateObserved(isPlaying = false, isPaused = true, nowMs = 10_000L))

        // Resume + pause after cooldown window triggers cleanly
        assertFalse(policy.onPlaybackStateObserved(isPlaying = true, isPaused = false, nowMs = 12_000L))
        assertTrue(policy.onPlaybackStateObserved(isPlaying = false, isPaused = true, nowMs = 14_000L))
    }

    @Test
    fun `PlaybackTriggerPolicy evaluates configurable periodic intervals cleanly`() {
        val policy = PlaybackTriggerPolicy()
        val fiveMin = PeriodicInsightInterval.EVERY_5_MIN.intervalMs

        // OFF never fires
        assertFalse(
            policy.shouldRunPeriodicInsight(
                intervalMs = PeriodicInsightInterval.OFF.intervalMs,
                nowMs = 600_000L,
                lastInsightAtMs = 100_000L,
                isPlaying = true,
                hasVideoOrVisualSource = true
            )
        )

        // Before interval has elapsed -> false
        assertFalse(
            policy.shouldRunPeriodicInsight(
                intervalMs = fiveMin,
                nowMs = 350_000L,
                lastInsightAtMs = 100_000L,
                isPlaying = true,
                hasVideoOrVisualSource = true
            )
        )

        // Once interval elapsed while playing -> true
        assertTrue(
            policy.shouldRunPeriodicInsight(
                intervalMs = fiveMin,
                nowMs = 400_000L,
                lastInsightAtMs = 100_000L,
                isPlaying = true,
                hasVideoOrVisualSource = true
            )
        )

        // When paused -> false (pause trigger handles pause state separately)
        assertFalse(
            policy.shouldRunPeriodicInsight(
                intervalMs = fiveMin,
                nowMs = 500_000L,
                lastInsightAtMs = 100_000L,
                isPlaying = false,
                hasVideoOrVisualSource = true
            )
        )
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

    @Test
    fun `PlaybackPositionCalculator extrapolates exact live playback time and formats progress`() {
        val durationMs = 3_600_000L // 1 hour

        // Playing at 1x speed: 120s elapsed since last update at 600s -> 720s (12:00)
        val livePos = PlaybackPositionCalculator.computeExactPositionMs(
            basePositionMs = 600_000L,
            lastPositionUpdateElapsedMs = 10_000L,
            playbackSpeed = 1.0f,
            isPlaying = true,
            durationMs = durationMs,
            nowElapsedRealtimeMs = 130_000L
        )
        assertEquals(720_000L, livePos)
        assertEquals("12:00 / 1:00:00 (20% through)", PlaybackPositionCalculator.formatMomentSummary(livePos, durationMs))

        // Paused: position stays frozen at basePositionMs even as wall clock advances
        val pausedPos = PlaybackPositionCalculator.computeExactPositionMs(
            basePositionMs = 720_000L,
            lastPositionUpdateElapsedMs = 130_000L,
            playbackSpeed = 1.0f,
            isPlaying = false,
            durationMs = durationMs,
            nowElapsedRealtimeMs = 500_000L
        )
        assertEquals(720_000L, pausedPos)
    }
}
