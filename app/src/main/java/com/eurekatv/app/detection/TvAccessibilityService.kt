package com.eurekatv.app.detection

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.eurekatv.app.EurekaTvApp
import com.eurekatv.app.data.BackgroundSignal
import com.eurekatv.app.data.ServiceStateStore
import com.eurekatv.app.model.RemoteShortcut
import com.eurekatv.app.model.VideoContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class TvAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val shortcutDetector = RemoteShortcutDetector()

    @Volatile
    private var activeShortcut: RemoteShortcut = RemoteShortcut.DOUBLE_PRESS_INFO
    private var lastScrapeAtMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        ServiceStateStore.setAccessibilityServiceConnected(true)
        val app = applicationContext as? EurekaTvApp ?: return
        scope.launch {
            app.settingsRepository.settingsFlow.collectLatest { settings ->
                if (activeShortcut != settings.remoteShortcut) {
                    activeShortcut = settings.remoteShortcut
                    shortcutDetector.reset()
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (MediaFingerprint.isIgnoredPackage(pkg)) return

        val now = System.currentTimeMillis()
        if (now - lastScrapeAtMs < SCRAPE_COOLDOWN_MS) return
        lastScrapeAtMs = now

        val root = rootInActiveWindow ?: return
        try {
            val candidates = mutableListOf<String>()
            collectCandidateTexts(root, candidates, maxNodes = 60)
            if (candidates.isEmpty()) return

            val primaryTitle = candidates.first()
            val description = candidates.drop(1).take(3).joinToString(" · ")
            val appLabel = resolveAppLabel(pkg)

            val videoContext = VideoContext(
                title = primaryTitle,
                description = description,
                sourcePackage = pkg,
                sourceAppLabel = appLabel,
                capturedAtMs = now,
                fingerprint = MediaFingerprint.build(pkg, primaryTitle)
            )
            ServiceStateStore.emitSignal(BackgroundSignal.AccessibilityContextDetected(videoContext))
        } finally {
            @Suppress("DEPRECATION")
            root.recycle()
        }
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            if (event.keyCode == activeShortcut.keyCode) {
                if (shortcutDetector.onTargetKeyDown(event.eventTime)) {
                    ServiceStateStore.emitSignal(BackgroundSignal.RemoteShortcutPressed)
                    // Consume only the second press of the shortcut so normal single-press works
                    return true
                }
            } else {
                shortcutDetector.reset()
            }
        }
        return false
    }

    override fun onInterrupt() {
        shortcutDetector.reset()
    }

    override fun onDestroy() {
        super.onDestroy()
        ServiceStateStore.setAccessibilityServiceConnected(false)
        scope.cancel()
    }

    private fun collectCandidateTexts(
        node: AccessibilityNodeInfo?,
        output: MutableList<String>,
        maxNodes: Int,
        visited: IntArray = intArrayOf(0)
    ) {
        if (node == null || visited[0] >= maxNodes || output.size >= 5) return
        visited[0]++

        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val candidate = when {
            text.length in 4..140 && !MediaFingerprint.isGenericUiText(text) -> text
            desc.length in 4..140 && !MediaFingerprint.isGenericUiText(desc) -> desc
            else -> ""
        }
        if (candidate.isNotEmpty() && !output.contains(candidate)) {
            output.add(candidate)
        }

        val count = node.childCount
        for (i in 0 until count) {
            if (visited[0] >= maxNodes || output.size >= 5) break
            val child = node.getChild(i) ?: continue
            try {
                collectCandidateTexts(child, output, maxNodes, visited)
            } finally {
                @Suppress("DEPRECATION")
                child.recycle()
            }
        }
    }

    private fun resolveAppLabel(packageName: String): String {
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName.substringAfterLast('.')
        }
    }

    companion object {
        private const val SCRAPE_COOLDOWN_MS = 2_000L

        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val target = ComponentName(context, TvAccessibilityService::class.java).flattenToString()
            return enabled.split(':').any { entry ->
                entry.equals(target, ignoreCase = true) ||
                    ComponentName.unflattenFromString(entry) == ComponentName(
                        context,
                        TvAccessibilityService::class.java
                    )
            }
        }
    }
}
