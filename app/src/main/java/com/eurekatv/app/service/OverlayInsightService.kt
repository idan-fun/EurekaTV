package com.eurekatv.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.eurekatv.app.R
import com.eurekatv.app.EurekaTvApp
import com.eurekatv.app.ai.DemoInsightProvider
import com.eurekatv.app.ai.GeminiInsightClient
import com.eurekatv.app.capture.FrameCaptureResult
import com.eurekatv.app.capture.ScreenFrameCapturer
import com.eurekatv.app.data.BackgroundSignal
import com.eurekatv.app.data.ServiceStateStore
import com.eurekatv.app.data.SettingsRepository
import com.eurekatv.app.detection.MediaSessionTracker
import com.eurekatv.app.detection.TvAccessibilityService
import com.eurekatv.app.detection.TvMediaNotificationListener
import com.eurekatv.app.model.AppSettings
import com.eurekatv.app.model.ServiceStatus
import com.eurekatv.app.model.VideoContext
import com.eurekatv.app.overlay.OverlayCardManager
import com.eurekatv.app.ui.MainActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Foreground background service that listens to Google TV playback metadata,
 * Accessibility fallback titles, optional MediaProjection snapshots, and remote hotkeys,
 * then renders non-focusable Gemini insight cards via OverlayCardManager.
 */
class OverlayInsightService : LifecycleService() {

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var overlayCardManager: OverlayCardManager
    private lateinit var mediaSessionTracker: MediaSessionTracker
    private lateinit var screenFrameCapturer: ScreenFrameCapturer

    private val geminiClient = GeminiInsightClient()
    private val demoProvider = DemoInsightProvider()

    @Volatile
    private var currentSettings: AppSettings = AppSettings()

    @Volatile
    private var latestVideoContext: VideoContext? = null

    private var lastAutoTriggeredFingerprint: String = ""
    private var debounceJob: Job? = null
    private var activeInsightJob: Job? = null

    // Tracks previously displayed insight strings per video fingerprint to avoid repeats
    private val shownInsightsByFingerprint = ConcurrentHashMap<String, MutableList<String>>()

    override fun onCreate() {
        super.onCreate()
        settingsRepository = (application as EurekaTvApp).settingsRepository
        overlayCardManager = OverlayCardManager(applicationContext)
        screenFrameCapturer = ScreenFrameCapturer(applicationContext) {
            ServiceStateStore.setVisualCaptureArmed(false)
            updateForegroundNotification(withMediaProjection = false)
        }
        mediaSessionTracker = MediaSessionTracker(applicationContext) { video ->
            onVideoContextUpdate(video, fromAccessibilityFallback = false)
        }

        ensureNotificationChannel()
        startAsForeground(withMediaProjection = false)
        ServiceStateStore.setServiceRunning(true, "Watching for active video playback")
        ServiceStateStore.setNotificationListenerConnected(
            TvMediaNotificationListener.isEnabled(this)
        )
        ServiceStateStore.setAccessibilityServiceConnected(
            TvAccessibilityService.isEnabled(this)
        )

        observeSettings()
        observeSignals()
        mediaSessionTracker.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        // Re-attempt attaching MediaSessionTracker in case the user just granted Notification Access
        mediaSessionTracker.start()

        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_SET_MEDIA_PROJECTION -> {
                val resultCode = intent.getIntExtra(EXTRA_PROJECTION_CODE, Int.MIN_VALUE)
                val projectionData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
                }
                if (resultCode != Int.MIN_VALUE && projectionData != null) {
                    // Android 14+ requires foreground service type MEDIA_PROJECTION BEFORE getMediaProjection()
                    startAsForeground(withMediaProjection = true)
                    val armed = screenFrameCapturer.arm(resultCode, projectionData)
                    ServiceStateStore.setVisualCaptureArmed(armed)
                    if (armed) {
                        ServiceStateStore.setStatus(
                            ServiceStatus.WATCHING,
                            "Visual scene recognition armed & watching"
                        )
                    } else {
                        startAsForeground(withMediaProjection = false)
                    }
                }
            }

            ACTION_TRIGGER_NOW -> {
                triggerOnDemandInsight()
            }

            ACTION_SIMULATE_DEMO -> {
                triggerSimulatedDemoChange()
            }

            ACTION_DISMISS_OVERLAY -> {
                overlayCardManager.dismissNow()
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        debounceJob?.cancel()
        activeInsightJob?.cancel()
        mediaSessionTracker.stop()
        screenFrameCapturer.shutdown()
        overlayCardManager.dismissNow()
        ServiceStateStore.setVisualCaptureArmed(false)
        ServiceStateStore.setServiceRunning(false)
        super.onDestroy()
    }

    private fun observeSettings() {
        lifecycleScope.launch {
            settingsRepository.settingsFlow.collectLatest { settings ->
                currentSettings = settings
            }
        }
    }

    private fun observeSignals() {
        lifecycleScope.launch {
            ServiceStateStore.signals.collect { signal ->
                when (signal) {
                    is BackgroundSignal.AccessibilityContextDetected -> {
                        onVideoContextUpdate(signal.context, fromAccessibilityFallback = true)
                    }

                    BackgroundSignal.RemoteShortcutPressed -> {
                        triggerOnDemandInsight()
                    }

                    is BackgroundSignal.DismissOverlayRequested -> {
                        overlayCardManager.dismissNow()
                    }
                }
            }
        }
    }

    private fun onVideoContextUpdate(video: VideoContext, fromAccessibilityFallback: Boolean) {
        val current = latestVideoContext
        // Prefer rich MediaSession metadata over Accessibility screen scraping for the same app
        if (fromAccessibilityFallback &&
            current != null &&
            current.sourcePackage == video.sourcePackage &&
            (System.currentTimeMillis() - current.capturedAtMs) < 15_000L &&
            current.hasMetadata
        ) {
            return
        }

        latestVideoContext = video
        ServiceStateStore.setActiveVideo(video)

        if (!currentSettings.autoPopupOnContentChange) return
        if (video.fingerprint.isBlank() || video.fingerprint == lastAutoTriggeredFingerprint) return

        debounceJob?.cancel()
        debounceJob = lifecycleScope.launch {
            delay(CONTENT_CHANGE_DEBOUNCE_MS)
            if (video.fingerprint == lastAutoTriggeredFingerprint) return@launch
            lastAutoTriggeredFingerprint = video.fingerprint
            runInsightPipeline(
                baseContext = video,
                isOnDemand = false
            )
        }
    }

    private fun triggerOnDemandInsight() {
        val freshMediaContext = mediaSessionTracker.pollCurrentActiveVideo()
        val baseContext = freshMediaContext ?: latestVideoContext ?: VideoContext(
            title = "",
            sourceAppLabel = "Google TV",
            fingerprint = "screen|on_demand"
        )
        if (freshMediaContext != null) {
            latestVideoContext = freshMediaContext
            ServiceStateStore.setActiveVideo(freshMediaContext)
        }

        runInsightPipeline(
            baseContext = baseContext,
            isOnDemand = true
        )
    }

    private fun triggerSimulatedDemoChange() {
        val scenario = demoProvider.nextSimulatedScenario()
        val demoVideo = scenario.sampleContext.copy(capturedAtMs = System.currentTimeMillis())
        latestVideoContext = demoVideo
        lastAutoTriggeredFingerprint = demoVideo.fingerprint
        ServiceStateStore.setActiveVideo(demoVideo)

        activeInsightJob?.cancel()
        activeInsightJob = lifecycleScope.launch {
            val settings = currentSettings
            val prior = shownInsightsByFingerprint.getOrPut(demoVideo.fingerprint) { mutableListOf() }
            val insight = demoProvider.generateDemoInsight(demoVideo, prior)
            prior.add(insight.insight)
            ServiceStateStore.recordInsight(insight)
            overlayCardManager.showInsight(
                insight = insight,
                corner = settings.overlayCorner,
                durationSec = settings.displayDurationSec,
                shortcut = settings.remoteShortcut
            )
        }
    }

    private fun runInsightPipeline(
        baseContext: VideoContext,
        isOnDemand: Boolean
    ) {
        activeInsightJob?.cancel()
        activeInsightJob = lifecycleScope.launch {
            val settings = currentSettings

            if (!overlayCardManager.canDrawOverlays()) {
                ServiceStateStore.setStatus(
                    ServiceStatus.ERROR,
                    "Grant 'Display over other apps' permission to show overlays"
                )
                return@launch
            }

            if (isOnDemand) {
                overlayCardManager.showAnalyzing(
                    corner = settings.overlayCorner,
                    subtitle = if (baseContext.hasMetadata) {
                        "Finding a fresh insight for ${baseContext.title}..."
                    } else {
                        "Scanning TV screen to identify what's playing..."
                    }
                )
            }

            ServiceStateStore.setStatus(
                ServiceStatus.ANALYZING,
                "Analyzing ${baseContext.displayLabel}..."
            )

            // Capture a single live frame when visual capture is enabled and armed
            var enrichedContext = baseContext
            if (settings.visualCaptureEnabled && screenFrameCapturer.isArmed && !settings.effectiveDemoMode) {
                when (val capture = screenFrameCapturer.captureSingleFrame()) {
                    is FrameCaptureResult.Captured -> {
                        enrichedContext = enrichedContext.copy(
                            capturedFrameJpegBase64 = capture.jpegBase64,
                            captureBlockedByDrm = false
                        )
                    }

                    FrameCaptureResult.BlockedByDrm -> {
                        enrichedContext = enrichedContext.copy(
                            capturedFrameJpegBase64 = null,
                            captureBlockedByDrm = true
                        )
                    }

                    FrameCaptureResult.NotArmed,
                    is FrameCaptureResult.Failed -> {
                        // Fall back cleanly to metadata/artwork
                    }
                }
            }

            val fingerprintKey = enrichedContext.fingerprint.ifBlank { "default_session" }
            val priorList = shownInsightsByFingerprint.getOrPut(fingerprintKey) { mutableListOf() }

            if (settings.effectiveDemoMode) {
                if (isOnDemand) delay(450L)
                val demoInsight = demoProvider.generateDemoInsight(enrichedContext, priorList)
                priorList.add(demoInsight.insight)
                ServiceStateStore.recordInsight(demoInsight)
                overlayCardManager.showInsight(
                    insight = demoInsight,
                    corner = settings.overlayCorner,
                    durationSec = settings.displayDurationSec,
                    shortcut = settings.remoteShortcut
                )
                return@launch
            }

            if (!enrichedContext.hasMetadata && !enrichedContext.hasAnyVisual) {
                val msg = if (enrichedContext.captureBlockedByDrm) {
                    "Video is DRM-protected and no MediaSession title was detected. Enable Notification Access in Settings."
                } else {
                    "No active video title or screen frame found. Enable Notification Access or Visual Capture."
                }
                ServiceStateStore.setStatus(ServiceStatus.WATCHING, msg)
                if (isOnDemand) {
                    overlayCardManager.showError("Nothing Detected Yet", msg, settings.overlayCorner)
                }
                return@launch
            }

            val result = geminiClient.identifyAndGenerateInsight(
                apiKey = settings.geminiApiKey,
                modelId = settings.modelId,
                videoContext = enrichedContext,
                spoilerFree = settings.spoilerFreeMode,
                previousInsights = priorList
            )

            result.fold(
                onSuccess = { insight ->
                    priorList.add(insight.insight)
                    ServiceStateStore.recordInsight(insight)
                    overlayCardManager.showInsight(
                        insight = insight,
                        corner = settings.overlayCorner,
                        durationSec = settings.displayDurationSec,
                        shortcut = settings.remoteShortcut
                    )
                },
                onFailure = { error ->
                    val detail = error.message ?: "Unable to reach Gemini API"
                    Log.w(TAG, "Gemini insight request failed: $detail", error)
                    ServiceStateStore.setStatus(ServiceStatus.ERROR, detail)
                    if (isOnDemand) {
                        overlayCardManager.showError(
                            title = "EurekaTV Error",
                            detail = detail,
                            corner = settings.overlayCorner
                        )
                    }
                }
            )
        }
    }

    private fun startAsForeground(withMediaProjection: Boolean) {
        val notification = buildNotification(withMediaProjection)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (withMediaProjection) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && withMediaProjection) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        } else {
            0
        }

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            serviceType
        )
    }

    private fun updateForegroundNotification(withMediaProjection: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(withMediaProjection))
    }

    private fun buildNotification(withMediaProjection: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val triggerIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OverlayInsightService::class.java).setAction(ACTION_TRIGGER_NOW),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, OverlayInsightService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val contentText = if (withMediaProjection) {
            "Active · Visual scene capture + media metadata ready"
        } else {
            "Active · Watching media playback for video insights"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("EurekaTV Overlay")
            .setContentText(contentText)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .addAction(0, "Analyze Scene", triggerIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "EurekaTV Background Service",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps the Google TV video insight overlay running in the background"
        }
        nm.createNotificationChannel(channel)
    }

    companion object {
        private const val TAG = "OverlayInsightService"
        private const val CHANNEL_ID = "eurekatv_overlay_channel"
        private const val NOTIFICATION_ID = 4201
        private const val CONTENT_CHANGE_DEBOUNCE_MS = 2_200L

        const val ACTION_START = "com.eurekatv.app.action.START"
        const val ACTION_STOP = "com.eurekatv.app.action.STOP"
        const val ACTION_TRIGGER_NOW = "com.eurekatv.app.action.TRIGGER_NOW"
        const val ACTION_SIMULATE_DEMO = "com.eurekatv.app.action.SIMULATE_DEMO"
        const val ACTION_DISMISS_OVERLAY = "com.eurekatv.app.action.DISMISS_OVERLAY"
        const val ACTION_SET_MEDIA_PROJECTION = "com.eurekatv.app.action.SET_MEDIA_PROJECTION"

        private const val EXTRA_PROJECTION_CODE = "projection_result_code"
        private const val EXTRA_PROJECTION_DATA = "projection_result_data"

        fun start(context: Context) {
            val intent = Intent(context, OverlayInsightService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, OverlayInsightService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }

        fun triggerInsightNow(context: Context) {
            val intent =
                Intent(context, OverlayInsightService::class.java).setAction(ACTION_TRIGGER_NOW)
            ContextCompat.startForegroundService(context, intent)
        }

        fun simulateDemoInsight(context: Context) {
            val intent =
                Intent(context, OverlayInsightService::class.java).setAction(ACTION_SIMULATE_DEMO)
            ContextCompat.startForegroundService(context, intent)
        }

        fun deliverMediaProjectionResult(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, OverlayInsightService::class.java).apply {
                action = ACTION_SET_MEDIA_PROJECTION
                putExtra(EXTRA_PROJECTION_CODE, resultCode)
                putExtra(EXTRA_PROJECTION_DATA, data)
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
