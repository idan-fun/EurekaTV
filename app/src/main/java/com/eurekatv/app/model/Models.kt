package com.eurekatv.app.model

import android.view.KeyEvent
import kotlinx.serialization.Serializable

@Serializable
enum class OverlayCorner(val label: String) {
    TOP_RIGHT("Top Right"),
    TOP_LEFT("Top Left"),
    BOTTOM_RIGHT("Bottom Right"),
    BOTTOM_LEFT("Bottom Left")
}

@Serializable
enum class RemoteShortcut(val label: String, val keyCode: Int, val hint: String) {
    DOUBLE_PRESS_INFO("Double-press Info", KeyEvent.KEYCODE_INFO, "Press Info (i) twice quickly"),
    DOUBLE_PRESS_MENU("Double-press Menu", KeyEvent.KEYCODE_MENU, "Press Menu twice quickly"),
    DOUBLE_PRESS_CAPTIONS("Double-press Captions", KeyEvent.KEYCODE_CAPTIONS, "Press CC / Captions twice quickly"),
    DOUBLE_PRESS_BOOKMARK("Double-press Bookmark", KeyEvent.KEYCODE_BOOKMARK, "Press Bookmark twice quickly"),
    DOUBLE_PRESS_MUTE("Double-press Mute", KeyEvent.KEYCODE_VOLUME_MUTE, "Press Mute twice quickly")
}

@Serializable
enum class GeminiModelOption(val modelId: String, val displayName: String, val description: String) {
    GEMINI_HELIUM(
        modelId = "gemini-helium",
        displayName = "Gemini Helium (Recommended)",
        description = "Fast, high-accuracy multimodal scene & trivia identification"
    ),
    GEMINI_FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        description = "Ultra-fast, lowest-cost model for frequent scene checks"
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
    val visualCaptureEnabled: Boolean = true,
    val spoilerFreeMode: Boolean = true,
    val overlayCorner: OverlayCorner = OverlayCorner.TOP_RIGHT,
    val displayDurationSec: Int = 12,
    val remoteShortcut: RemoteShortcut = RemoteShortcut.DOUBLE_PRESS_INFO,
    val autoStartOnBoot: Boolean = false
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
    val durationMs: Long = -1L,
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
    val isAccessibilityServiceConnected: Boolean = false,
    val activeVideo: VideoContext? = null,
    val latestInsight: VideoInsight? = null,
    val history: List<VideoInsight> = emptyList()
)
