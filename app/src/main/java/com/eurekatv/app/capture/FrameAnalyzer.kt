package com.eurekatv.app.capture

data class FrameLumaStats(
    val meanLuminance: Double,
    val darkPixelRatio: Double,
    val isLikelyBlankOrDrm: Boolean
)

/**
 * Samples ARGB pixels to detect solid-black or near-black frames produced when
 * DRM-protected streaming apps (e.g., Netflix, Disney+, Prime Video) mark their
 * video surface with FLAG_SECURE.
 */
object FrameAnalyzer {

    private const val DARK_LUMA_THRESHOLD = 14.0
    private const val MAX_BLANK_MEAN_LUMA = 8.0
    private const val MIN_BLANK_DARK_RATIO = 0.96

    fun analyzeSampledArgb(argbPixels: IntArray): FrameLumaStats {
        if (argbPixels.isEmpty()) {
            return FrameLumaStats(
                meanLuminance = 0.0,
                darkPixelRatio = 1.0,
                isLikelyBlankOrDrm = true
            )
        }

        var sumLuma = 0.0
        var darkCount = 0

        for (pixel in argbPixels) {
            val r = (pixel ushr 16) and 0xFF
            val g = (pixel ushr 8) and 0xFF
            val b = pixel and 0xFF
            // Rec. 709 luma approximation
            val luma = 0.2126 * r + 0.7152 * g + 0.0722 * b
            sumLuma += luma
            if (luma <= DARK_LUMA_THRESHOLD) {
                darkCount++
            }
        }

        val mean = sumLuma / argbPixels.size
        val darkRatio = darkCount.toDouble() / argbPixels.size
        val isBlank = mean <= MAX_BLANK_MEAN_LUMA && darkRatio >= MIN_BLANK_DARK_RATIO

        return FrameLumaStats(
            meanLuminance = mean,
            darkPixelRatio = darkRatio,
            isLikelyBlankOrDrm = isBlank
        )
    }
}
