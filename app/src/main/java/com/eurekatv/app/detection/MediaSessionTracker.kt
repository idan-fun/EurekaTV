package com.eurekatv.app.detection

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import com.eurekatv.app.model.VideoContext
import java.io.ByteArrayOutputStream
import kotlin.math.min

data class MediaSessionEvent(
    val video: VideoContext,
    val isPlaying: Boolean,
    val isPaused: Boolean
)

class MediaSessionTracker(
    private val context: Context,
    private val onSessionEvent: (MediaSessionEvent) -> Unit
) {
    private val mediaSessionManager =
        context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val registeredCallbacks = mutableMapOf<MediaController, MediaController.Callback>()
    private var isStarted = false

    private val activeSessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            attachToControllers(controllers.orEmpty())
        }

    fun start(): Boolean {
        if (isStarted) return true
        if (!TvMediaNotificationListener.isEnabled(context)) {
            Log.w(TAG, "Notification access not granted; MediaSession tracking unavailable.")
            return false
        }
        return try {
            val component = TvMediaNotificationListener.componentName(context)
            mediaSessionManager.addOnActiveSessionsChangedListener(
                activeSessionsListener,
                component,
                mainHandler
            )
            val current = mediaSessionManager.getActiveSessions(component)
            attachToControllers(current)
            isStarted = true
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "Unable to attach MediaSessionManager listener", se)
            false
        }
    }

    fun stop() {
        if (!isStarted) return
        try {
            mediaSessionManager.removeOnActiveSessionsChangedListener(activeSessionsListener)
        } catch (_: Exception) {
        }
        clearControllerCallbacks()
        isStarted = false
    }

    fun pollCurrentActiveVideo(): VideoContext? {
        if (!TvMediaNotificationListener.isEnabled(context)) return null
        return try {
            val component = TvMediaNotificationListener.componentName(context)
            val controllers = mediaSessionManager.getActiveSessions(component)
            val active = selectBestController(controllers) ?: return null
            buildVideoContext(active)
        } catch (_: SecurityException) {
            null
        }
    }

    private fun attachToControllers(controllers: List<MediaController>) {
        clearControllerCallbacks()
        controllers.forEach { controller ->
            val callback = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    emitControllerState(controller)
                }

                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    emitControllerState(controller)
                }
            }
            controller.registerCallback(callback, mainHandler)
            registeredCallbacks[controller] = callback
        }
        selectBestController(controllers)?.let { emitControllerState(it) }
    }

    private fun clearControllerCallbacks() {
        registeredCallbacks.forEach { (controller, callback) ->
            try {
                controller.unregisterCallback(callback)
            } catch (_: Exception) {
            }
        }
        registeredCallbacks.clear()
    }

    private fun selectBestController(controllers: List<MediaController>): MediaController? {
        val valid = controllers.filterNot { MediaFingerprint.isIgnoredPackage(it.packageName) }
        return valid.firstOrNull { isPlayingState(it.playbackState?.state) }
            ?: valid.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED }
            ?: valid.firstOrNull { it.metadata != null }
    }

    private fun emitControllerState(controller: MediaController) {
        if (MediaFingerprint.isIgnoredPackage(controller.packageName)) return
        val state = controller.playbackState?.state
        val isPlaying = isPlayingState(state)
        val isPaused = state == PlaybackState.STATE_PAUSED
        if (!isPlaying && !isPaused) return

        val video = buildVideoContext(controller)
        onSessionEvent(
            MediaSessionEvent(
                video = video,
                isPlaying = isPlaying,
                isPaused = isPaused
            )
        )
    }

    /**
     * Builds a VideoContext even when a streaming app (notably Netflix Android TV)
     * hides MediaMetadata while still publishing PlaybackState position, duration, and pause/play.
     */
    private fun buildVideoContext(controller: MediaController): VideoContext {
        val pkg = controller.packageName.orEmpty()
        val appLabel = resolveAppLabel(pkg)
        val meta = controller.metadata
        val desc = meta?.description
        val notifHint = TvMediaNotificationListener.findMediaHintForPackage(pkg)

        var title = firstNonBlank(
            meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
            meta?.getString(MediaMetadata.METADATA_KEY_TITLE),
            desc?.title?.toString(),
            notifHint?.title
        )
        val subtitle = firstNonBlank(
            meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
            meta?.getString(MediaMetadata.METADATA_KEY_ALBUM),
            desc?.subtitle?.toString(),
            notifHint?.subtitle
        )
        val artistOrChannel = firstNonBlank(
            meta?.getString(MediaMetadata.METADATA_KEY_ARTIST),
            meta?.getString(MediaMetadata.METADATA_KEY_AUTHOR),
            meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            meta?.getString(MediaMetadata.METADATA_KEY_WRITER)
        )
        val description = firstNonBlank(
            meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION),
            desc?.description?.toString(),
            meta?.getString(MediaMetadata.METADATA_KEY_GENRE),
            notifHint?.description
        )

        // Scan any extra custom MediaMetadata string keys if title is still blank
        if (title.isBlank() && meta != null) {
            val extraStrings = meta.keySet().orEmpty()
                .mapNotNull { key ->
                    try {
                        meta.getString(key)?.trim()
                    } catch (_: Exception) {
                        null
                    }
                }
                .filter { it.length in 2..140 && !MediaFingerprint.isGenericUiText(it) }
            if (extraStrings.isNotEmpty()) {
                title = extraStrings.first()
            }
        }

        if (MediaFingerprint.isGenericUiText(title)) {
            title = ""
        }

        val artworkBitmap = meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: desc?.iconBitmap
        val artworkBase64 = artworkBitmap?.let { encodeResizedJpeg(it, maxDim = 512, quality = 72) }

        val duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.takeIf { it > 0L } ?: -1L
        val playbackState = controller.playbackState
        val nowElapsed = SystemClock.elapsedRealtime()
        val exactPosition = PlaybackPositionCalculator.computeExactPositionMs(
            state = playbackState,
            durationMs = duration,
            nowElapsedRealtimeMs = nowElapsed
        )
        val playing = isPlayingState(playbackState?.state)
        val speed = playbackState?.playbackSpeed?.takeIf { it > 0f } ?: 1.0f

        val fingerprint = if (title.isNotBlank() || subtitle.isNotBlank()) {
            MediaFingerprint.build(pkg, title, subtitle, artistOrChannel)
        } else {
            // Keep a package-level fingerprint so pause/periodic triggers still operate on DRM apps
            MediaFingerprint.build(pkg, appLabel)
        }

        return VideoContext(
            title = title,
            subtitle = subtitle,
            artistOrChannel = artistOrChannel,
            description = description,
            sourcePackage = pkg,
            sourceAppLabel = appLabel,
            playbackPositionMs = exactPosition,
            positionUpdatedAtElapsedMs = nowElapsed,
            playbackSpeed = speed,
            durationMs = duration,
            isPlaying = playing,
            artworkJpegBase64 = artworkBase64,
            capturedAtMs = System.currentTimeMillis(),
            fingerprint = fingerprint
        )
    }

    private fun isPlayingState(state: Int?): Boolean {
        return state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
    }

    private fun firstNonBlank(vararg values: String?): String =
        values.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()

    private fun resolveAppLabel(packageName: String): String {
        if (packageName.isBlank()) return ""
        return try {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(info).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName.substringAfterLast('.')
        }
    }

    private fun encodeResizedJpeg(bitmap: Bitmap, maxDim: Int, quality: Int): String? {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
        val scale = min(1f, maxDim.toFloat() / maxOf(bitmap.width, bitmap.height).toFloat())
        val target = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        return try {
            val out = ByteArrayOutputStream()
            target.compress(Bitmap.CompressFormat.JPEG, quality, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } finally {
            if (target !== bitmap) {
                target.recycle()
            }
        }
    }

    companion object {
        private const val TAG = "MediaSessionTracker"
    }
}
