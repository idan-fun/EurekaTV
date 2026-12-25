package com.eurekatv.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.eurekatv.app.EurekaTvApp
import com.eurekatv.app.capture.ScreenCapturePermissionActivity
import com.eurekatv.app.data.ServiceStateStore
import com.eurekatv.app.data.SettingsRepository
import com.eurekatv.app.detection.TvMediaNotificationListener
import com.eurekatv.app.model.AppSettings
import com.eurekatv.app.service.OverlayInsightService
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var settingsRepository: SettingsRepository

    private var overlayGranted by mutableStateOf(false)
    private var notificationAccessGranted by mutableStateOf(false)
    private var bannerNotice by mutableStateOf<String?>(null)

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            // Non-blocking: foreground service works even if user skips notification permission
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settingsRepository = (application as EurekaTvApp).settingsRepository

        handleLaunchIntentExtras(intent)
        maybeRequestPostNotificationsPermission()
        refreshPermissions()

        setContent {
            EurekaTvTheme {
                val settings by settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
                val liveState by ServiceStateStore.state.collectAsState()

                val permissions = PermissionSnapshot(
                    overlayGranted = overlayGranted,
                    notificationAccessGranted = notificationAccessGranted,
                    visualCaptureArmed = liveState.isVisualCaptureArmed
                )

                DashboardScreen(
                    settings = settings,
                    liveState = liveState,
                    permissions = permissions,
                    bannerNotice = bannerNotice,
                    onToggleService = {
                        if (liveState.isServiceRunning) {
                            OverlayInsightService.stop(this)
                            bannerNotice = "Stopped background overlay service."
                        } else if (!Settings.canDrawOverlays(this)) {
                            bannerNotice = "Please grant 'Display over other apps' first."
                            openOverlaySettings()
                        } else {
                            OverlayInsightService.start(this)
                            bannerNotice = "EurekaTV is running in the background. Switch to any video app!"
                        }
                    },
                    onRequestOverlayPermission = { openOverlaySettings() },
                    onRequestNotificationAccess = { openNotificationListenerSettings() },
                    onArmVisualCapture = {
                        if (!Settings.canDrawOverlays(this)) {
                            bannerNotice = "Grant 'Display over other apps' first before arming Visual Capture."
                            openOverlaySettings()
                        } else {
                            OverlayInsightService.start(this)
                            startActivity(ScreenCapturePermissionActivity.createIntent(this))
                        }
                    },
                    onTriggerAnalyzeNow = {
                        if (!Settings.canDrawOverlays(this)) {
                            bannerNotice = "Grant 'Display over other apps' to preview the floating overlay."
                            openOverlaySettings()
                        } else {
                            OverlayInsightService.triggerInsightNow(this)
                        }
                    },
                    onSimulateDemoOverlay = {
                        if (!Settings.canDrawOverlays(this)) {
                            bannerNotice = "Grant 'Display over other apps' to preview the floating overlay."
                            openOverlaySettings()
                        } else {
                            OverlayInsightService.simulateDemoInsight(this)
                            bannerNotice = "Displayed floating demo card in the ${settings.overlayCorner.label.lowercase()} corner."
                        }
                    },
                    onClearHistory = { ServiceStateStore.clearHistory() },
                    onSaveApiKey = { key ->
                        lifecycleScope.launch {
                            settingsRepository.updateApiKey(key)
                            bannerNotice = if (key.trim().length >= 16) {
                                "Gemini API key saved. Switched to Live Gemini Mode."
                            } else {
                                "API key cleared or too short; Demo Mode remains available."
                            }
                        }
                    },
                    onSelectModel = { model ->
                        lifecycleScope.launch { settingsRepository.updateModel(model) }
                    },
                    onToggleDemoMode = { enabled ->
                        lifecycleScope.launch { settingsRepository.setDemoMode(enabled) }
                    },
                    onToggleAutoPopup = { enabled ->
                        lifecycleScope.launch { settingsRepository.setAutoPopup(enabled) }
                    },
                    onToggleShowOnPause = { enabled ->
                        lifecycleScope.launch { settingsRepository.setShowInsightOnPause(enabled) }
                    },
                    onSelectPeriodicInterval = { interval ->
                        lifecycleScope.launch { settingsRepository.setPeriodicInterval(interval) }
                    },
                    onToggleVisualCapture = { enabled ->
                        lifecycleScope.launch { settingsRepository.setVisualCapture(enabled) }
                    },
                    onToggleSpoilerFree = { enabled ->
                        lifecycleScope.launch { settingsRepository.setSpoilerFree(enabled) }
                    },
                    onSelectCorner = { corner ->
                        lifecycleScope.launch { settingsRepository.setOverlayCorner(corner) }
                    },
                    onSelectDuration = { sec ->
                        lifecycleScope.launch { settingsRepository.setDisplayDurationSec(sec) }
                    },
                    onToggleBootStart = { enabled ->
                        lifecycleScope.launch { settingsRepository.setAutoStartOnBoot(enabled) }
                    },
                    onSetPinnedTitle = { title ->
                        lifecycleScope.launch {
                            settingsRepository.setManualPinnedTitle(title)
                            bannerNotice = if (title.trim().isNotBlank()) {
                                "Pinned \"${title.trim()}\" — EurekaTV will pair it with your live Netflix/TV timestamp!"
                            } else {
                                "Cleared pinned title; using automatic detection."
                            }
                        }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLaunchIntentExtras(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
    }

    private fun handleLaunchIntentExtras(intent: Intent?) {
        val injectedKey = intent?.getStringExtra(EXTRA_GEMINI_API_KEY)?.trim()
        if (!injectedKey.isNullOrBlank()) {
            lifecycleScope.launch {
                settingsRepository.updateApiKey(injectedKey)
                bannerNotice = "Gemini API key configured via ADB intent."
            }
        }
    }

    private fun refreshPermissions() {
        overlayGranted = Settings.canDrawOverlays(this)
        notificationAccessGranted = TvMediaNotificationListener.isEnabled(this)
        ServiceStateStore.setNotificationListenerConnected(notificationAccessGranted)
    }

    private fun maybeRequestPostNotificationsPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        safeStartSettingsIntent(
            primary = intent,
            fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
            },
            guidance = "On Google TV, go to Settings > Apps > Special app access > Display over other apps > EurekaTV."
        )
    }

    private fun openNotificationListenerSettings() {
        safeStartSettingsIntent(
            primary = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            fallback = Intent(Settings.ACTION_SETTINGS),
            guidance = "Enable 'EurekaTV Media Reader' under Settings > Apps > Special app access > Notification access."
        )
    }

    private fun safeStartSettingsIntent(primary: Intent, fallback: Intent, guidance: String) {
        try {
            startActivity(primary)
        } catch (_: Exception) {
            try {
                startActivity(fallback)
                bannerNotice = guidance
            } catch (_: Exception) {
                bannerNotice = guidance
            }
        }
    }

    companion object {
        const val EXTRA_GEMINI_API_KEY = "gemini_api_key"
    }
}
