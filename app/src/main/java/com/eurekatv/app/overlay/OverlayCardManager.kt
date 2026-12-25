package com.eurekatv.app.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.eurekatv.app.model.OverlayCorner
import com.eurekatv.app.model.PeriodicInsightInterval
import com.eurekatv.app.model.VideoInsight

/**
 * Renders a sleek, 10-foot-readable, strictly non-focusable floating overlay card
 * over any Google TV streaming app using WindowManager TYPE_APPLICATION_OVERLAY.
 */
class OverlayCardManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var currentView: View? = null
    private var dismissRunnable: Runnable? = null
    private var progressAnimator: ValueAnimator? = null

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun showAnalyzing(
        corner: OverlayCorner,
        subtitle: String = "Identifying scene & crafting insight..."
    ) {
        mainHandler.post {
            if (!canDrawOverlays()) return@post
            cancelScheduledDismiss()
            val card = buildLoadingView(subtitle)
            attachView(card, corner, widthDp = 340)
            animateIn(card, corner)
            scheduleDismiss(durationMs = 65_000L, progressBar = null)
        }
    }

    fun showInsight(
        insight: VideoInsight,
        corner: OverlayCorner,
        durationSec: Int,
        showOnPauseEnabled: Boolean,
        periodicInterval: PeriodicInsightInterval
    ) {
        mainHandler.post {
            if (!canDrawOverlays()) {
                Log.w(TAG, "Cannot show overlay card: SYSTEM_ALERT_WINDOW permission not granted")
                return@post
            }
            cancelScheduledDismiss()
            val footerHint = buildFooterHint(showOnPauseEnabled, periodicInterval)
            val built = buildInsightView(insight, footerHint)
            attachView(built.root, corner, widthDp = 410)
            animateIn(built.root, corner)
            scheduleDismiss(
                durationMs = durationSec.coerceIn(5, 30) * 1_000L,
                progressBar = built.countdownBar
            )
        }
    }

    fun showError(
        title: String,
        detail: String,
        corner: OverlayCorner
    ) {
        mainHandler.post {
            if (!canDrawOverlays()) return@post
            cancelScheduledDismiss()
            val card = buildErrorView(title, detail)
            attachView(card, corner, widthDp = 380)
            animateIn(card, corner)
            scheduleDismiss(durationMs = 6_000L, progressBar = null)
        }
    }

    fun dismissNow() {
        mainHandler.post {
            cancelScheduledDismiss()
            removeCurrentViewImmediately()
        }
    }

    private fun buildFooterHint(
        showOnPauseEnabled: Boolean,
        periodicInterval: PeriodicInsightInterval
    ): String {
        val parts = mutableListOf("EurekaTV")
        if (showOnPauseEnabled) {
            parts.add("Pause video for another fact")
        }
        if (periodicInterval != PeriodicInsightInterval.OFF) {
            parts.add("Auto: ${periodicInterval.label}")
        }
        return parts.joinToString("  ·  ")
    }

    private fun attachView(view: View, corner: OverlayCorner, widthDp: Int) {
        removeCurrentViewImmediately()

        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

        val params = WindowManager.LayoutParams(
            dp(widthDp),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = when (corner) {
                OverlayCorner.TOP_RIGHT -> Gravity.TOP or Gravity.END
                OverlayCorner.TOP_LEFT -> Gravity.TOP or Gravity.START
                OverlayCorner.BOTTOM_RIGHT -> Gravity.BOTTOM or Gravity.END
                OverlayCorner.BOTTOM_LEFT -> Gravity.BOTTOM or Gravity.START
            }
            // Google TV 5% overscan-safe margins
            x = dp(36)
            y = dp(28)
        }

        try {
            windowManager.addView(view, params)
            currentView = view
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach overlay card to WindowManager", e)
            currentView = null
        }
    }

    private fun animateIn(view: View, corner: OverlayCorner) {
        val slideOffset = when (corner) {
            OverlayCorner.TOP_RIGHT, OverlayCorner.BOTTOM_RIGHT -> dp(28).toFloat()
            OverlayCorner.TOP_LEFT, OverlayCorner.BOTTOM_LEFT -> -dp(28).toFloat()
        }
        view.alpha = 0f
        view.translationX = slideOffset
        view.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(260L)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun scheduleDismiss(durationMs: Long, progressBar: View?) {
        if (progressBar != null) {
            progressBar.pivotX = 0f
            progressAnimator = ValueAnimator.ofFloat(1f, 0f).apply {
                duration = durationMs
                interpolator = LinearInterpolator()
                addUpdateListener { anim ->
                    progressBar.scaleX = anim.animatedValue as Float
                }
                start()
            }
        }

        val runnable = Runnable {
            val view = currentView ?: return@Runnable
            view.animate()
                .alpha(0f)
                .translationY(-dp(8).toFloat())
                .setDuration(220L)
                .withEndAction {
                    if (currentView === view) {
                        removeCurrentViewImmediately()
                    }
                }
                .start()
        }
        dismissRunnable = runnable
        mainHandler.postDelayed(runnable, durationMs)
    }

    private fun cancelScheduledDismiss() {
        dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        dismissRunnable = null
        progressAnimator?.cancel()
        progressAnimator = null
    }

    private fun removeCurrentViewImmediately() {
        val view = currentView ?: return
        currentView = null
        view.animate().cancel()
        try {
            windowManager.removeViewImmediate(view)
        } catch (_: Exception) {
        }
    }

    private data class BuiltInsightCard(
        val root: View,
        val countdownBar: View
    )

    private fun buildInsightView(
        insight: VideoInsight,
        footerHint: String
    ): BuiltInsightCard {
        val accentColor = categoryAccentColor(insight.category)

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#E80B1220"))
                setStroke(
                    dp(1),
                    Color.argb(135, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
                )
            }
            elevation = dp(12).toFloat()
        }

        val badgeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val categoryBadge = TextView(context).apply {
            text = "✦  ${formatCategory(insight.category)}"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(accentColor)
            setPadding(dp(8), dp(3), dp(8), dp(3))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20).toFloat()
                setColor(Color.argb(42, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)))
            }
        }
        badgeRow.addView(categoryBadge)

        badgeRow.addView(View(context), LinearLayout.LayoutParams(0, dp(1), 1f))

        val sourceChip = TextView(context).apply {
            text = formatSourceChip(insight.detectionSource)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(dp(7), dp(2), dp(7), dp(2))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#24FFFFFF"))
            }
        }
        badgeRow.addView(sourceChip)
        container.addView(
            badgeRow,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        val titleLine = buildString {
            append(insight.identifiedTitle)
            if (insight.momentLabel.isNotBlank()) {
                append("  ·  ")
                append(insight.momentLabel)
            }
            if (insight.sourceAppLabel.isNotBlank()) {
                append("  ·  ")
                append(insight.sourceAppLabel)
            }
        }
        val titleView = TextView(context).apply {
            text = titleLine
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor("#93C5FD"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        container.addView(
            titleView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        )

        val headlineView = TextView(context).apply {
            text = insight.headline
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        container.addView(
            headlineView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(3) }
        )

        val bodyView = TextView(context).apply {
            text = insight.insight
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(Color.parseColor("#E2E8F0"))
            setLineSpacing(dp(2).toFloat(), 1.15f)
            maxLines = 5
            ellipsize = TextUtils.TruncateAt.END
        }
        container.addView(
            bodyView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        )

        val footerView = TextView(context).apply {
            text = footerHint
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTextColor(Color.parseColor("#64748B"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        container.addView(
            footerView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        )

        val progressTrack = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(4).toFloat()
                setColor(Color.parseColor("#22FFFFFF"))
            }
        }
        val progressFill = View(context).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(4).toFloat()
                setColor(accentColor)
            }
        }
        progressTrack.addView(
            progressFill,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        container.addView(
            progressTrack,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(3)
            ).apply { topMargin = dp(8) }
        )

        return BuiltInsightCard(root = container, countdownBar = progressFill)
    }

    private fun buildLoadingView(subtitle: String): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(18), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#E60B1220"))
                setStroke(dp(1), Color.parseColor("#66F5B82E"))
            }
            elevation = dp(10).toFloat()
        }

        val spinner = ProgressBar(context).apply {
            isIndeterminate = true
        }
        row.addView(spinner, LinearLayout.LayoutParams(dp(22), dp(22)))

        val textColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val header = TextView(context).apply {
            text = "✦  EurekaTV"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#F5B82E"))
        }
        val detail = TextView(context).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(Color.parseColor("#E2E8F0"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        textColumn.addView(header)
        textColumn.addView(detail)

        row.addView(
            textColumn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(12) }
        )
        return row
    }

    private fun buildErrorView(title: String, detail: String): View {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#EA1F1215"))
                setStroke(dp(1), Color.parseColor("#88F87171"))
            }
            elevation = dp(10).toFloat()
        }

        box.addView(
            TextView(context).apply {
                text = title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.parseColor("#FCA5A5"))
            }
        )
        box.addView(
            TextView(context).apply {
                text = detail
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor("#F1F5F9"))
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        )
        return box
    }

    private fun categoryAccentColor(category: String): Int = when (category.uppercase()) {
        "BEHIND_THE_SCENES" -> Color.parseColor("#F5B82E")
        "EASTER_EGG" -> Color.parseColor("#FBBF24")
        "CAST_TRIVIA" -> Color.parseColor("#FB7185")
        "FILMING_LOCATION" -> Color.parseColor("#34D399")
        "SCIENCE_FACT" -> Color.parseColor("#38BDF8")
        "CULTURAL_IMPACT" -> Color.parseColor("#F472B6")
        else -> Color.parseColor("#60A5FA")
    }

    private fun formatCategory(category: String): String =
        category.replace('_', ' ').uppercase()

    private fun formatSourceChip(source: String): String = when (source.uppercase()) {
        "VISUAL_AND_METADATA" -> "VISION + META"
        "VISUAL" -> "VISION"
        "DEMO" -> "DEMO MODE"
        else -> "METADATA"
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()

    companion object {
        private const val TAG = "OverlayCardManager"
    }
}
