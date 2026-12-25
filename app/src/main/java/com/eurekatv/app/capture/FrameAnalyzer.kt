package com.eurekatv.app.capture

data class FrameLumaStats(
    val meanLuminance: Double,
    val maxLuminance: Double,
    val darkPixelRatio: Double,
    val brightPixelRatio: Double,
    val isLikelyBlankOrDrm: Boolean
)

/**
 * Samples ARGB pixels to detect solid-black frames produced when DRM-protected
 * streaming apps (e.g., Netflix, Disney+, Prime Video) mark their video surface
 * with FLAG_SECURE. Preserves frames that contain bright UI/pause-overlay text
 * (like show title or timestamp HUD) even over a black video layer.
 */
object FrameAnalyzer {

    private const val DARK_LUMA_THRESHOLD = 14.0
    private const val BRIGHT_UI_LUMA_THRESHOLD = 140.0
    private const val MAX_BLANK_MEAN_LUMA = 8.0
    private const val MAX_BLANK_PEAK_LUMA = 38.0
    private const val MIN_BLANK_DARK_RATIO = 0.98
    private const val MIN_UI_BRIGHT_RATIO = 0.004

    fun analyzeSampledArgb(argbPixels: IntArray): FrameLumaStats {
        if (argbPixels.isEmpty()) {
            return FrameLumaStats(
                meanLuminance = 0.0,
                maxLuminance = 0.0,
                darkPixelRatio = 1.0,
                brightPixelRatio = 0.0,
                isLikelyBlankOrDrm = true
            )
        }

        var sumLuma = 0.0
        var maxLuma = 0.0
        var darkCount = 0
        var brightCount = 0

        for (pixel in argbPixels) {
            val r = (pixel ushr 16) and 0xFF
            val g = (pixel ushr 8) and 0xFF
            val b = pixel and 0xFF
            val luma = 0.2126 * r + 0.7152 * g + 0.0722 * b
            sumLuma += luma
            if (luma > maxLuma) maxLuma = luma
            if (luma <= DARK_LUMA_THRESHOLD) darkCount++
            if (luma >= BRIGHT_UI_LUMA_THRESHOLD) brightCount++
        }

        val mean = sumLuma / argbPixels.size
        val darkRatio = darkCount.toDouble() / argbPixels.size
        val brightRatio = brightCount.toDouble() / argbPixels.size

        // If bright UI/pause HUD text is present on screen, keep the frame so Gemini Vision can read it
        val hasReadableUiOverlay = brightRatio >= MIN_UI_BRIGHT_RATIO
        val isBlank = !hasReadableUiOverlay &&
            mean <= MAX_BLANK_MEAN_LUMA &&
            maxLuma <= MAX_BLANK_PEAK_LUMA &&
            darkRatio >= MIN_BLANK_DARK_RATIO

        return FrameLumaStats(
            meanLuminance = mean,
            maxLuminance = maxLuma,
            darkPixelRatio = darkRatio,
            brightPixelRatio = brightRatio,
            isLikelyBlankOrDrm = isBlank
        )
    }
}
