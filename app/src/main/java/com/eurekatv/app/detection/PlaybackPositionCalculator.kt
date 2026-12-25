package com.eurekatv.app.detection

import android.media.session.PlaybackState

/**
 * Computes the exact live playback position by extrapolating Android's PlaybackState
 * (which stores position as of lastPositionUpdateTime) using playbackSpeed.
 */
object PlaybackPositionCalculator {

    fun computeExactPositionMs(
        basePositionMs: Long,
        lastPositionUpdateElapsedMs: Long,
        playbackSpeed: Float,
        isPlaying: Boolean,
        durationMs: Long,
        nowElapsedRealtimeMs: Long
    ): Long {
        if (basePositionMs < 0L) return -1L
        val extrapolated = if (isPlaying && playbackSpeed > 0f && lastPositionUpdateElapsedMs > 0L) {
            val deltaMs = (nowElapsedRealtimeMs - lastPositionUpdateElapsedMs).coerceAtLeast(0L)
            basePositionMs + (deltaMs * playbackSpeed).toLong()
        } else {
            basePositionMs
        }
        return if (durationMs > 0L) {
            extrapolated.coerceIn(0L, durationMs)
        } else {
            extrapolated.coerceAtLeast(0L)
        }
    }

    fun computeExactPositionMs(
        state: PlaybackState?,
        durationMs: Long,
        nowElapsedRealtimeMs: Long
    ): Long {
        if (state == null) return -1L
        val isPlaying = state.state == PlaybackState.STATE_PLAYING
        return computeExactPositionMs(
            basePositionMs = state.position,
            lastPositionUpdateElapsedMs = state.lastPositionUpdateTime,
            playbackSpeed = state.playbackSpeed,
            isPlaying = isPlaying,
            durationMs = durationMs,
            nowElapsedRealtimeMs = nowElapsedRealtimeMs
        )
    }

    fun formatTimestamp(ms: Long): String {
        if (ms < 0L) return ""
        val totalSeconds = ms / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }

    fun formatMomentSummary(positionMs: Long, durationMs: Long): String {
        if (positionMs < 0L) return ""
        val posStr = formatTimestamp(positionMs)
        if (durationMs > 0L) {
            val durStr = formatTimestamp(durationMs)
            val pct = ((positionMs.toDouble() / durationMs.toDouble()) * 100.0)
                .toInt()
                .coerceIn(0, 100)
            return "$posStr / $durStr ($pct% through)"
        }
        return posStr
    }
}
