package com.eurekatv.app.data

import com.eurekatv.app.model.LiveServiceState
import com.eurekatv.app.model.ServiceStatus
import com.eurekatv.app.model.VideoContext
import com.eurekatv.app.model.VideoInsight
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface BackgroundSignal {
    data class AccessibilityContextDetected(val context: VideoContext) : BackgroundSignal
    data object RemoteShortcutPressed : BackgroundSignal
    data class DismissOverlayRequested(val reason: String) : BackgroundSignal
}

object ServiceStateStore {
    private const val MAX_HISTORY = 25

    private val _state = MutableStateFlow(LiveServiceState())
    val state: StateFlow<LiveServiceState> = _state.asStateFlow()

    private val _signals = MutableSharedFlow<BackgroundSignal>(
        replay = 0,
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val signals: SharedFlow<BackgroundSignal> = _signals.asSharedFlow()

    fun emitSignal(signal: BackgroundSignal) {
        _signals.tryEmit(signal)
    }

    fun setServiceRunning(running: Boolean, message: String? = null) {
        _state.update { current ->
            current.copy(
                isServiceRunning = running,
                status = if (running) ServiceStatus.WATCHING else ServiceStatus.STOPPED,
                statusMessage = message ?: if (running) {
                    "Watching for active video playback"
                } else {
                    "Background overlay service is stopped"
                },
                isVisualCaptureArmed = if (running) current.isVisualCaptureArmed else false
            )
        }
    }

    fun setStatus(status: ServiceStatus, message: String) {
        _state.update { it.copy(status = status, statusMessage = message) }
    }

    fun setVisualCaptureArmed(armed: Boolean) {
        _state.update { it.copy(isVisualCaptureArmed = armed) }
    }

    fun setNotificationListenerConnected(connected: Boolean) {
        _state.update { it.copy(isNotificationListenerConnected = connected) }
    }

    fun setAccessibilityServiceConnected(connected: Boolean) {
        _state.update { it.copy(isAccessibilityServiceConnected = connected) }
    }

    fun setActiveVideo(video: VideoContext?) {
        _state.update { it.copy(activeVideo = video) }
    }

    fun recordInsight(insight: VideoInsight) {
        _state.update { current ->
            val updatedHistory = (listOf(insight) + current.history).take(MAX_HISTORY)
            current.copy(
                latestInsight = insight,
                history = updatedHistory,
                status = if (current.isServiceRunning) ServiceStatus.WATCHING else current.status,
                statusMessage = "Last insight: ${insight.identifiedTitle}"
            )
        }
    }

    fun clearHistory() {
        _state.update { it.copy(history = emptyList(), latestInsight = null) }
    }
}
