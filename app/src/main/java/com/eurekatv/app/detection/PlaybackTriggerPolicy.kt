package com.eurekatv.app.detection

/**
 * Pure state machine governing pause-triggered insights (with cooldown against rapid
 * scrubbing/play-pause taps) and periodic timed insights while actively watching.
 */
class PlaybackTriggerPolicy(
    private val pauseCooldownMs: Long = 8_000L
) {
    private var lastPlaybackWasPlaying = false
    private var lastPauseTriggerAtMs = -1L

    fun onPlaybackStateObserved(isPlaying: Boolean, isPaused: Boolean, nowMs: Long): Boolean {
        if (isPlaying) {
            lastPlaybackWasPlaying = true
            return false
        }
        if (isPaused && lastPlaybackWasPlaying) {
            lastPlaybackWasPlaying = false
            val withinCooldown =
                lastPauseTriggerAtMs >= 0L && (nowMs - lastPauseTriggerAtMs) < pauseCooldownMs
            if (!withinCooldown) {
                lastPauseTriggerAtMs = nowMs
                return true
            }
        } else if (!isPaused) {
            lastPlaybackWasPlaying = false
        }
        return false
    }

    fun shouldRunPeriodicInsight(
        intervalMs: Long,
        nowMs: Long,
        lastInsightAtMs: Long,
        isPlaying: Boolean,
        hasVideoOrVisualSource: Boolean
    ): Boolean {
        if (intervalMs <= 0L) return false
        if (!isPlaying || !hasVideoOrVisualSource) return false
        if (lastInsightAtMs <= 0L) return true
        return (nowMs - lastInsightAtMs) >= intervalMs
    }

    fun reset() {
        lastPlaybackWasPlaying = false
        lastPauseTriggerAtMs = -1L
    }
}
