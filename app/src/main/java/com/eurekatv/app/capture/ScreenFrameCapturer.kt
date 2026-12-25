package com.eurekatv.app.capture

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.min

sealed interface FrameCaptureResult {
    data class Captured(val jpegBase64: String, val width: Int, val height: Int) : FrameCaptureResult
    data object BlockedByDrm : FrameCaptureResult
    data object NotArmed : FrameCaptureResult
    data class Failed(val reason: String) : FrameCaptureResult
}

/**
 * Manages a MediaProjection token and performs lightweight, on-demand single-frame captures
 * without leaving an active VirtualDisplay running continuously in the background.
 */
class ScreenFrameCapturer(
    private val context: Context,
    private val onProjectionStopped: () -> Unit
) {
    private val projectionManager =
        context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

    private val captureThread = HandlerThread("EurekaTvCapture").apply { start() }
    private val captureHandler = Handler(captureThread.looper)

    @Volatile
    private var mediaProjection: MediaProjection? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection stopped by system or user")
            mediaProjection = null
            onProjectionStopped()
        }
    }

    val isArmed: Boolean
        get() = mediaProjection != null

    fun arm(resultCode: Int, data: Intent): Boolean {
        releaseProjectionOnly()
        return try {
            val projection = projectionManager.getMediaProjection(resultCode, data) ?: return false
            // Android 14+ requires registering a callback before calling createVirtualDisplay
            projection.registerCallback(projectionCallback, captureHandler)
            mediaProjection = projection
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to arm MediaProjection", e)
            mediaProjection = null
            false
        }
    }

    suspend fun captureSingleFrame(): FrameCaptureResult = withContext(Dispatchers.IO) {
        val projection = mediaProjection ?: return@withContext FrameCaptureResult.NotArmed
        val metrics = context.resources.displayMetrics
        val srcWidth = metrics.widthPixels.coerceAtLeast(1280)
        val srcHeight = metrics.heightPixels.coerceAtLeast(720)
        val scale = min(1f, MAX_CAPTURE_WIDTH.toFloat() / srcWidth.toFloat())
        val targetWidth = (srcWidth * scale).toInt().coerceAtLeast(320)
        val targetHeight = (srcHeight * scale).toInt().coerceAtLeast(180)
        val density = metrics.densityDpi

        val bitmap = withTimeoutOrNull(CAPTURE_TIMEOUT_MS) {
            acquireOneBitmap(projection, targetWidth, targetHeight, density)
        } ?: return@withContext FrameCaptureResult.Failed("Timed out waiting for TV frame")

        try {
            val sampledPixels = sampleGridPixels(bitmap, gridSize = 24)
            val lumaStats = FrameAnalyzer.analyzeSampledArgb(sampledPixels)
            if (lumaStats.isLikelyBlankOrDrm) {
                Log.i(TAG, "Captured frame looks blank/DRM (mean luma=${lumaStats.meanLuminance})")
                return@withContext FrameCaptureResult.BlockedByDrm
            }

            val output = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
            val base64 = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
            FrameCaptureResult.Captured(
                jpegBase64 = base64,
                width = bitmap.width,
                height = bitmap.height
            )
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun acquireOneBitmap(
        projection: MediaProjection,
        width: Int,
        height: Int,
        densityDpi: Int
    ): Bitmap? = suspendCancellableCoroutine { continuation ->
        val completed = AtomicBoolean(false)
        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        var virtualDisplay: VirtualDisplay? = null

        fun cleanup() {
            try {
                virtualDisplay?.release()
            } catch (_: Exception) {
            }
            virtualDisplay = null
            try {
                imageReader.setOnImageAvailableListener(null, null)
                imageReader.close()
            } catch (_: Exception) {
            }
        }

        imageReader.setOnImageAvailableListener({ reader ->
            if (!completed.compareAndSet(false, true)) return@setOnImageAvailableListener
            var bitmap: Bitmap? = null
            try {
                val image = reader.acquireLatestImage()
                if (image != null) {
                    try {
                        val plane = image.planes[0]
                        val buffer = plane.buffer
                        val pixelStride = plane.pixelStride
                        val rowStride = plane.rowStride
                        val rowPadding = rowStride - pixelStride * width
                        val paddedWidth = width + rowPadding / pixelStride
                        val fullBitmap = Bitmap.createBitmap(
                            paddedWidth,
                            height,
                            Bitmap.Config.ARGB_8888
                        )
                        fullBitmap.copyPixelsFromBuffer(buffer)
                        bitmap = if (paddedWidth != width) {
                            Bitmap.createBitmap(fullBitmap, 0, 0, width, height).also {
                                fullBitmap.recycle()
                            }
                        } else {
                            fullBitmap
                        }
                    } finally {
                        image.close()
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error decoding captured ImageReader frame", e)
            } finally {
                cleanup()
                if (continuation.isActive) {
                    continuation.resume(bitmap)
                } else {
                    bitmap?.recycle()
                }
            }
        }, captureHandler)

        continuation.invokeOnCancellation {
            if (completed.compareAndSet(false, true)) {
                cleanup()
            }
        }

        try {
            virtualDisplay = projection.createVirtualDisplay(
                "EurekaTvSnapshot",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.surface,
                null,
                captureHandler
            )
        } catch (e: Exception) {
            Log.e(TAG, "createVirtualDisplay failed", e)
            if (completed.compareAndSet(false, true)) {
                cleanup()
                if (continuation.isActive) {
                    continuation.resume(null)
                }
            }
        }
    }

    private fun sampleGridPixels(bitmap: Bitmap, gridSize: Int): IntArray {
        val stepX = (bitmap.width / gridSize).coerceAtLeast(1)
        val stepY = (bitmap.height / gridSize).coerceAtLeast(1)
        val samples = ArrayList<Int>(gridSize * gridSize)
        var y = stepY / 2
        while (y < bitmap.height) {
            var x = stepX / 2
            while (x < bitmap.width) {
                samples.add(bitmap.getPixel(x, y))
                x += stepX
            }
            y += stepY
        }
        return samples.toIntArray()
    }

    fun releaseProjectionOnly() {
        val current = mediaProjection
        mediaProjection = null
        if (current != null) {
            try {
                current.unregisterCallback(projectionCallback)
                current.stop()
            } catch (_: Exception) {
            }
        }
    }

    fun shutdown() {
        releaseProjectionOnly()
        captureThread.quitSafely()
    }

    companion object {
        private const val TAG = "ScreenFrameCapturer"
        private const val MAX_CAPTURE_WIDTH = 720
        private const val JPEG_QUALITY = 72
        private const val CAPTURE_TIMEOUT_MS = 1_800L
    }
}
