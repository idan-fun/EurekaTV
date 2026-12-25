package com.eurekatv.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.eurekatv.app.EurekaTvApp
import com.eurekatv.app.R
import com.eurekatv.app.ai.DemoInsightProvider
import com.eurekatv.app.ai.GeminiInsightClient
import com.eurekatv.app.capture.FrameCaptureResult
import com.eurekatv.app.capture.ScreenFrameCapturer
import com.eurekatv.app.data.ServiceStateStore
import com.eurekatv.app.data.SettingsRepository
import com.eurekatv.app.detection.MediaFingerprint
import com.eurekatv.app.detection.MediaSessionEvent
import com.eurekatv.app.detection.MediaSessionTracker
import com.eurekatv.app.detection.PlaybackPositionCalculator
import com.eurekatv.app.detection.PlaybackTriggerPolicy
import com.eurekatv.app.detection.TvMediaNotificationListener
import com.eurekatv.app.model.AppSettings
import com.eurekatv.app.model.PeriodicInsightInterval
import com.eurekatv.app.model.ServiceStatus
import com.eurekatv.app.model.VideoContext
import com.eurekatv.app.overlay.OverlayCardManager
import com.eurekatv.app.ui.MainActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Foreground background service that watches Google TV playback via MediaSession and optional
 * MediaProjection snapshots, surfacing moment-specific Gemini insight cards automatically on:
 *  1) Content changes (new video/episode starts),
 *  2) Pausing playback (anchored to exact current timestamp), and
 *  3) Configurable periodic intervals while watching.
 */
class OverlayInsightService : LifecycleService() {

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var overlayCardManager: OverlayCardManager
    private lateinit var mediaSessionTracker: MediaSessionTracker
    private lateinit var screenFrameCapturer: ScreenFrameCapturer

    private val geminiClient = GeminiInsightClient()
    private val demoProvider = DemoInsightProvider()
    private val triggerPolicy = PlaybackTriggerPolicy()

    @Volatile
    private var currentSettings: AppSettings = AppSettings()

    @Volatile
    private var latestVideoContext: VideoContext? = null

    @Volatile
    private var isPlaybackCurrentlyPlaying: Boolean = false

    @Volatile
    private var lastInsightShownAtMs: Long = 0L

    private var lastAutoTriggeredFingerprint: String = ""
    private var debounceJob: Job? = null
    private var activeInsightJob: Job? = null
    private var periodicSchedulerJob: Job? = null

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
        mediaSessionTracker = MediaSessionTracker(applicationContext) { event ->
            onMediaSessionEvent(event)
        }

        ensureNotificationChannel()
        startAsForeground(withMediaProjection = false)
        ServiceStateStore.setServiceRunning(true, "Watching for active video playback")
        ServiceStateStore.setNotificationListenerConnected(
            TvMediaNotificationListener.isEnabled(this)
        )

        observeSettings()
        mediaSessionTracker.start()
        startPeriodicScheduler()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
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
                triggerInsightNow(loadingSubtitle = null)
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
        periodicSchedulerJob?.cancel()
        mediaSessionTracker.stop()
        screenFrameCapturer.shutdown()
        overlayCardManager.dismissNow()
        triggerPolicy.reset()
        ServiceStateStore.setVisualCaptureArmed(false)
        ServiceStateStore.setServiceRunning(false)
        super.onDestroy()
    }

    private fun observeSettings() {
        lifecycleScope.launch {
            settingsRepository.settingsFlow.collectLatest { settings ->
                val previousInterval = currentSettings.periodicInterval
                currentSettings = settings
                if (previousInterval != settings.periodicInterval) {
                    startPeriodicScheduler()
                }
            }
        }
    }

    private fun startPeriodicScheduler() {
        periodicSchedulerJob?.cancel()
        periodicSchedulerJob = lifecycleScope.launch {
            while (isActive) {
                delay(PERIODIC_POLL_TICK_MS)
                val settings = currentSettings
                if (settings.periodicInterval == PeriodicInsightInterval.OFF) continue

                val freshVideo = mediaSessionTracker.pollCurrentActiveVideo()
                if (freshVideo != null) {
                    latestVideoContext = freshVideo
                    isPlaybackCurrentlyPlaying = freshVideo.isPlaying
                    ServiceStateStore.setActiveVideo(freshVideo)
                }

                val hasMetadataOrPin = (latestVideoContext?.hasMetadata == true) ||
                    settings.manualPinnedTitle.isNotBlank()
                val hasVideoOrVision = hasMetadataOrPin ||
                    (settings.visualCaptureEnabled && screenFrameCapturer.isArmed)

                val effectivelyPlaying = isPlaybackCurrentlyPlaying ||
                    (latestVideoContext == null && settings.visualCaptureEnabled && screenFrameCapturer.isArmed)

                val now = System.currentTimeMillis()
                val shouldFire = triggerPolicy.shouldRunPeriodicInsight(
                    intervalMs = settings.periodicInterval.intervalMs,
                    nowMs = now,
                    lastInsightAtMs = lastInsightShownAtMs,
                    isPlaying = effectivelyPlaying,
                    hasVideoOrVisualSource = hasVideoOrVision
                )

                if (shouldFire) {
                    val contextToAnalyze = latestVideoContext ?: VideoContext(
                        sourceAppLabel = "Google TV",
                        fingerprint = "visual|periodic"
                    )
                    lastInsightShownAtMs = now
                    runInsightPipeline(
                        baseContext = contextToAnalyze,
                        showLoadingBanner = false,
                        customLoadingMessage = null
                    )
                }
            }
        }
    }

    private fun onMediaSessionEvent(event: MediaSessionEvent) {
        val video = event.video
        latestVideoContext = video
        isPlaybackCurrentlyPlaying = event.isPlaying
        ServiceStateStore.setActiveVideo(video)
        ServiceStateStore.setPlaybackPaused(event.isPaused)

        val now = System.currentTimeMillis()
        val pausedFromPlaying = triggerPolicy.onPlaybackStateObserved(
            isPlaying = event.isPlaying,
            isPaused = event.isPaused,
            nowMs = now
        )

        if (pausedFromPlaying && currentSettings.showInsightOnPause) {
            debounceJob?.cancel()
            lastInsightShownAtMs = now
            val ts = PlaybackPositionCalculator.formatTimestamp(
                video.currentPlaybackPositionMs(SystemClock.elapsedRealtime())
            )
            val label = video.title.ifBlank {
                currentSettings.manualPinnedTitle.ifBlank { video.sourceAppLabel.ifBlank { "this scene" } }
            }
            val msg = if (ts.isNotBlank()) {
                "Paused at $ts · Finding insight for $label..."
            } else {
                "Paused · Finding a fresh insight for $label..."
            }
            runInsightPipeline(
                baseContext = video,
                showLoadingBanner = true,
                customLoadingMessage = msg
            )
            return
        }

        if (!event.isPlaying) return
        if (!currentSettings.autoPopupOnContentChange) return
        // Only auto-pop on content change when we actually have a real title or pinned title
        val effectiveTitle = video.title.ifBlank { currentSettings.manualPinnedTitle }
        if (effectiveTitle.isBlank()) return
        val effectiveFingerprint = if (video.title.isNotBlank()) {
            video.fingerprint
        } else {
            MediaFingerprint.build(video.sourcePackage, effectiveTitle)
        }
        if (effectiveFingerprint.isBlank() || effectiveFingerprint == lastAutoTriggeredFingerprint) return

        debounceJob?.cancel()
        debounceJob = lifecycleScope.launch {
            delay(CONTENT_CHANGE_DEBOUNCE_MS)
            if (effectiveFingerprint == lastAutoTriggeredFingerprint) return@launch
            lastAutoTriggeredFingerprint = effectiveFingerprint
            lastInsightShownAtMs = System.currentTimeMillis()
            runInsightPipeline(
                baseContext = video,
                showLoadingBanner = false,
                customLoadingMessage = null
            )
        }
    }

    private fun triggerInsightNow(loadingSubtitle: String?) {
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

        lastInsightShownAtMs = System.currentTimeMillis()
        runInsightPipeline(
            baseContext = baseContext,
            showLoadingBanner = true,
            customLoadingMessage = loadingSubtitle
        )
    }

    private fun triggerSimulatedDemoChange() {
        val scenario = demoProvider.nextSimulatedScenario()
        val demoVideo = scenario.sampleContext.copy(capturedAtMs = System.currentTimeMillis())
        latestVideoContext = demoVideo
        lastAutoTriggeredFingerprint = demoVideo.fingerprint
        lastInsightShownAtMs = System.currentTimeMillis()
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
                showOnPauseEnabled = settings.showInsightOnPause,
                periodicInterval = settings.periodicInterval
            )
        }
    }

    private fun runInsightPipeline(
        baseContext: VideoContext,
        showLoadingBanner: Boolean,
        customLoadingMessage: String?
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

            // Merge manual pinned title when DRM apps (like Netflix) hide MediaMetadata title
            var enrichedContext = if (!baseContext.hasMetadata && settings.manualPinnedTitle.isNotBlank()) {
                val pinned = settings.manualPinnedTitle
                baseContext.copy(
                    title = pinned,
                    fingerprint = MediaFingerprint.build(baseContext.sourcePackage, pinned)
                )
            } else {
                baseContext
            }

            val exactPositionMs = enrichedContext.currentPlaybackPositionMs(SystemClock.elapsedRealtime())
            val formattedTime = PlaybackPositionCalculator.formatTimestamp(exactPositionMs)

            if (showLoadingBanner) {
                overlayCardManager.showAnalyzing(
                    corner = settings.overlayCorner,
                    subtitle = customLoadingMessage ?: when {
                        enrichedContext.hasMetadata && formattedTime.isNotBlank() ->
                            "Finding insight for ${enrichedContext.title} at $formattedTime..."
                        enrichedContext.hasMetadata ->
                            "Finding a fresh insight for ${enrichedContext.title}..."
                        else ->
                            "Scanning TV screen to identify what's playing..."
                    }
                )
            }

            ServiceStateStore.setStatus(
                ServiceStatus.ANALYZING,
                if (formattedTime.isNotBlank()) {
                    "Analyzing ${enrichedContext.displayLabel} at $formattedTime..."
                } else {
                    "Analyzing ${enrichedContext.displayLabel}..."
                }
            )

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
                        // Fall back cleanly to metadata/artwork + exact timestamp
                    }
                }
            }

            val fingerprintKey = enrichedContext.fingerprint.ifBlank { "default_session" }
            val priorList = shownInsightsByFingerprint.getOrPut(fingerprintKey) { mutableListOf() }

            if (settings.effectiveDemoMode) {
                if (showLoadingBanner) delay(450L)
                val demoInsight = demoProvider.generateDemoInsight(enrichedContext, priorList)
                    .let { ins ->
                        if (formattedTime.isNotBlank() && ins.momentLabel.isBlank()) {
                            ins.copy(momentLabel = "At $formattedTime")
                        } else {
                            ins
                        }
                    }
                priorList.add(demoInsight.insight)
                lastInsightShownAtMs = System.currentTimeMillis()
                ServiceStateStore.recordInsight(demoInsight)
                overlayCardManager.showInsight(
                    insight = demoInsight,
                    corner = settings.overlayCorner,
                    durationSec = settings.displayDurationSec,
                    showOnPauseEnabled = settings.showInsightOnPause,
                    periodicInterval = settings.periodicInterval
                )
                return@launch
            }

            if (!enrichedContext.hasMetadata && !enrichedContext.hasAnyVisual) {
                val appName = enrichedContext.sourceAppLabel.ifBlank { "This app" }
                val msg = if (enrichedContext.captureBlockedByDrm ||
                    enrichedContext.sourcePackage.contains("netflix", ignoreCase = true)
                ) {
                    "$appName hides its title via DRM. Open EurekaTV and pin what you're watching—we'll pair it with your exact live timestamp ($formattedTime)!"
                } else {
                    "No video title or screen frame found. Enable Media Access, Arm Vision, or pin the title in EurekaTV."
                }
                ServiceStateStore.setStatus(ServiceStatus.WATCHING, msg)
                if (showLoadingBanner) {
                    overlayCardManager.showError("Title Hidden by DRM", msg, settings.overlayCorner)
                }
                return@launch
            }

            val result = geminiClient.identifyAndGenerateInsight(
                apiKey = settings.geminiApiKey,
                modelId = settings.modelId,
                videoContext = enrichedContext,
                spoilerFree = settings.spoilerFreeMode,
                previousInsights = priorList,
                exactPositionMs = exactPositionMs
            )

            result.fold(
                onSuccess = { insight ->
                    priorList.add(insight.insight)
                    lastInsightShownAtMs = System.currentTimeMillis()
                    ServiceStateStore.recordInsight(insight)
                    overlayCardManager.showInsight(
                        insight = insight,
                        corner = settings.overlayCorner,
                        durationSec = settings.displayDurationSec,
                        showOnPauseEnabled = settings.showInsightOnPause,
                        periodicInterval = settings.periodicInterval
                    )
                },
                onFailure = { error ->
                    val detail = error.message ?: "Unable to reach Gemini API"
                    Log.w(TAG, "Gemini insight request failed: $detail", error)
                    ServiceStateStore.setStatus(ServiceStatus.ERROR, detail)
                    if (showLoadingBanner) {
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
            "Active · Visual capture + exact-moment Pause & timed insights"
        } else {
            "Active · Pause video or wait for timed moment insights"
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
        private const val PERIODIC_POLL_TICK_MS = 10_000L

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
