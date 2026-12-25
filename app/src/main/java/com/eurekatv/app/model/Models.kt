package com.eurekatv.app.model

import com.eurekatv.app.detection.PlaybackPositionCalculator
import kotlinx.serialization.Serializable

@Serializable
enum class OverlayCorner(val label: String) {
    TOP_RIGHT("Top Right"),
    TOP_LEFT("Top Left"),
    BOTTOM_RIGHT("Bottom Right"),
    BOTTOM_LEFT("Bottom Left")
}

@Serializable
enum class PeriodicInsightInterval(val minutes: Int, val label: String) {
    OFF(0, "Off"),
    EVERY_1_MIN(1, "Every 1 min"),
    EVERY_3_MIN(3, "Every 3 min"),
    EVERY_5_MIN(5, "Every 5 min"),
    EVERY_10_MIN(10, "Every 10 min"),
    EVERY_15_MIN(15, "Every 15 min");

    val intervalMs: Long
        get() = minutes * 60_000L

    companion object {
        fun fromMinutes(minutes: Int): PeriodicInsightInterval =
            entries.firstOrNull { it.minutes == minutes } ?: EVERY_5_MIN
    }
}

@Serializable
enum class GeminiModelOption(val modelId: String, val displayName: String, val description: String) {
    GEMINI_HELIUM(
        modelId = "gemini-helium",
        displayName = "Gemini Helium (Recommended)",
        description = "Fast, high-accuracy multimodal scene & moment trivia (low thinking)"
    ),
    GEMINI_FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite (Fastest)",
        description = "Lowest latency (~1-2s) for instant pause & periodic insights"
    );

    companion object {
        fun fromModelId(id: String): GeminiModelOption =
            entries.firstOrNull { it.modelId == id } ?: GEMINI_HELIUM
    }
}

@Serializable
data class AppSettings(
    val geminiApiKey: String = "",
    val modelId: String = GeminiModelOption.GEMINI_HELIUM.modelId,
    val demoModeEnabled: Boolean = true,
    val autoPopupOnContentChange: Boolean = true,
    val showInsightOnPause: Boolean = true,
    val periodicInterval: PeriodicInsightInterval = PeriodicInsightInterval.EVERY_5_MIN,
    val visualCaptureEnabled: Boolean = true,
    val spoilerFreeMode: Boolean = true,
    val overlayCorner: OverlayCorner = OverlayCorner.TOP_RIGHT,
    val displayDurationSec: Int = 12,
    val autoStartOnBoot: Boolean = false,
    val manualPinnedTitle: String = ""
) {
    val hasValidApiKey: Boolean
        get() = geminiApiKey.trim().length >= 16

    val effectiveDemoMode: Boolean
        get() = demoModeEnabled || !hasValidApiKey
}

data class VideoContext(
    val title: String = "",
    val subtitle: String = "",
    val artistOrChannel: String = "",
    val description: String = "",
    val sourcePackage: String = "",
    val sourceAppLabel: String = "",
    val playbackPositionMs: Long = -1L,
    val positionUpdatedAtElapsedMs: Long = -1L,
    val playbackSpeed: Float = 1.0f,
    val durationMs: Long = -1L,
    val isPlaying: Boolean = true,
    val artworkJpegBase64: String? = null,
    val capturedFrameJpegBase64: String? = null,
    val captureBlockedByDrm: Boolean = false,
    val capturedAtMs: Long = System.currentTimeMillis(),
    val fingerprint: String = ""
) {
    val hasMetadata: Boolean
        get() = title.isNotBlank() || subtitle.isNotBlank() || description.isNotBlank()

    val hasAnyVisual: Boolean
        get() = !capturedFrameJpegBase64.isNullOrBlank() || !artworkJpegBase64.isNullOrBlank()

    fun currentPlaybackPositionMs(nowElapsedRealtimeMs: Long): Long =
        PlaybackPositionCalculator.computeExactPositionMs(
            basePositionMs = playbackPositionMs,
            lastPositionUpdateElapsedMs = positionUpdatedAtElapsedMs,
            playbackSpeed = playbackSpeed,
            isPlaying = isPlaying,
            durationMs = durationMs,
            nowElapsedRealtimeMs = nowElapsedRealtimeMs
        )

    fun formattedTimestamp(nowElapsedRealtimeMs: Long): String {
        val exact = currentPlaybackPositionMs(nowElapsedRealtimeMs)
        return PlaybackPositionCalculator.formatTimestamp(exact)
    }

    val displayLabel: String
        get() = buildString {
            if (title.isNotBlank()) append(title)
            if (subtitle.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(subtitle)
            }
            if (isEmpty() && artistOrChannel.isNotBlank()) append(artistOrChannel)
            if (isEmpty() && sourceAppLabel.isNotBlank()) append(sourceAppLabel)
            if (isEmpty()) append("Active TV Video")
        }
}

@Serializable
data class VideoInsight(
    val identifiedTitle: String,
    val contentType: String = "VIDEO",
    val detectionSource: String = "METADATA",
    val momentLabel: String = "",
    val headline: String,
    val insight: String,
    val category: String = "FUN_FACT",
    val confidence: Double = 0.85,
    val spoilerSafe: Boolean = true,
    val sourceAppLabel: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

enum class ServiceStatus {
    STOPPED,
    WATCHING,
    ANALYZING,
    ERROR
}

data class LiveServiceState(
    val status: ServiceStatus = ServiceStatus.STOPPED,
    val statusMessage: String = "Background overlay service is stopped",
    val isServiceRunning: Boolean = false,
    val isVisualCaptureArmed: Boolean = false,
    val isNotificationListenerConnected: Boolean = false,
    val isPlaybackPaused: Boolean = false,
    val activeVideo: VideoContext? = null,
    val latestInsight: VideoInsight? = null,
    val history: List<VideoInsight> = emptyList()
)
