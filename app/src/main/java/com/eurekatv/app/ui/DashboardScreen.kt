package com.eurekatv.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eurekatv.app.model.AppSettings
import com.eurekatv.app.model.GeminiModelOption
import com.eurekatv.app.model.LiveServiceState
import com.eurekatv.app.model.OverlayCorner
import com.eurekatv.app.model.PeriodicInsightInterval
import com.eurekatv.app.model.ServiceStatus
import com.eurekatv.app.model.VideoInsight

data class PermissionSnapshot(
    val overlayGranted: Boolean,
    val notificationAccessGranted: Boolean,
    val visualCaptureArmed: Boolean
)

enum class DashboardTab(val label: String, val icon: ImageVector) {
    CONTROL("Control Center", Icons.Rounded.Tv),
    HISTORY("Recent Insights", Icons.Rounded.History),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

@Composable
fun DashboardScreen(
    settings: AppSettings,
    liveState: LiveServiceState,
    permissions: PermissionSnapshot,
    bannerNotice: String?,
    onToggleService: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationAccess: () -> Unit,
    onArmVisualCapture: () -> Unit,
    onTriggerAnalyzeNow: () -> Unit,
    onSimulateDemoOverlay: () -> Unit,
    onClearHistory: () -> Unit,
    onSaveApiKey: (String) -> Unit,
    onSelectModel: (GeminiModelOption) -> Unit,
    onToggleDemoMode: (Boolean) -> Unit,
    onToggleAutoPopup: (Boolean) -> Unit,
    onToggleShowOnPause: (Boolean) -> Unit,
    onSelectPeriodicInterval: (PeriodicInsightInterval) -> Unit,
    onToggleVisualCapture: (Boolean) -> Unit,
    onToggleSpoilerFree: (Boolean) -> Unit,
    onSelectCorner: (OverlayCorner) -> Unit,
    onSelectDuration: (Int) -> Unit,
    onToggleBootStart: (Boolean) -> Unit,
    onSetPinnedTitle: (String) -> Unit
) {
    var activeTab by remember { mutableStateOf(DashboardTab.CONTROL) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(EurekaTvColors.Background)
            .padding(horizontal = 36.dp, vertical = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        NavigationSidebar(
            activeTab = activeTab,
            liveState = liveState,
            settings = settings,
            onSelectTab = { activeTab = it }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            if (!bannerNotice.isNullOrBlank()) {
                Surface(
                    color = Color(0xFF0E293D),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, EurekaTvColors.AccentCyan.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                ) {
                    Text(
                        text = bannerNotice,
                        color = EurekaTvColors.TextPrimary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }

            when (activeTab) {
                DashboardTab.CONTROL -> ControlCenterPane(
                    settings = settings,
                    liveState = liveState,
                    permissions = permissions,
                    onToggleService = onToggleService,
                    onRequestOverlayPermission = onRequestOverlayPermission,
                    onRequestNotificationAccess = onRequestNotificationAccess,
                    onArmVisualCapture = onArmVisualCapture,
                    onTriggerAnalyzeNow = onTriggerAnalyzeNow,
                    onSimulateDemoOverlay = onSimulateDemoOverlay,
                    onSetPinnedTitle = onSetPinnedTitle
                )

                DashboardTab.HISTORY -> HistoryPane(
                    history = liveState.history,
                    onClearHistory = onClearHistory
                )

                DashboardTab.SETTINGS -> SettingsPane(
                    settings = settings,
                    onSaveApiKey = onSaveApiKey,
                    onSelectModel = onSelectModel,
                    onToggleDemoMode = onToggleDemoMode,
                    onToggleAutoPopup = onToggleAutoPopup,
                    onToggleShowOnPause = onToggleShowOnPause,
                    onSelectPeriodicInterval = onSelectPeriodicInterval,
                    onToggleVisualCapture = onToggleVisualCapture,
                    onToggleSpoilerFree = onToggleSpoilerFree,
                    onSelectCorner = onSelectCorner,
                    onSelectDuration = onSelectDuration,
                    onToggleBootStart = onToggleBootStart
                )
            }
        }
    }
}

@Composable
private fun NavigationSidebar(
    activeTab: DashboardTab,
    liveState: LiveServiceState,
    settings: AppSettings,
    onSelectTab: (DashboardTab) -> Unit
) {
    Surface(
        color = EurekaTvColors.Surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, EurekaTvColors.Border),
        modifier = Modifier
            .width(240.dp)
            .fillMaxHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(EurekaTvColors.AccentIndigo.copy(alpha = 0.25f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = EurekaTvColors.AccentCyan
                    )
                }
                Column {
                    Text(
                        text = "EurekaTV",
                        color = EurekaTvColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Text(
                        text = if (settings.effectiveDemoMode) "Demo Mode" else "Gemini Live",
                        color = if (settings.effectiveDemoMode) {
                            EurekaTvColors.AccentAmber
                        } else {
                            EurekaTvColors.AccentEmerald
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            DashboardTab.entries.forEach { tab ->
                TvNavButton(
                    label = tab.label,
                    icon = tab.icon,
                    selected = tab == activeTab,
                    onClick = { onSelectTab(tab) }
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            val statusColor = when (liveState.status) {
                ServiceStatus.WATCHING -> EurekaTvColors.AccentEmerald
                ServiceStatus.ANALYZING -> EurekaTvColors.AccentCyan
                ServiceStatus.ERROR -> EurekaTvColors.AccentRose
                ServiceStatus.STOPPED -> EurekaTvColors.TextMuted
            }
            Surface(
                color = EurekaTvColors.SurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = if (liveState.isServiceRunning) "Overlay Running" else "Overlay Stopped",
                            color = EurekaTvColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = liveState.statusMessage,
                        color = EurekaTvColors.TextSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TvNavButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bgColor = when {
        selected -> EurekaTvColors.AccentIndigo.copy(alpha = 0.28f)
        focused -> EurekaTvColors.SurfaceElevated
        else -> Color.Transparent
    }
    val borderColor = when {
        focused -> EurekaTvColors.FocusRing
        selected -> EurekaTvColors.AccentIndigo.copy(alpha = 0.6f)
        else -> Color.Transparent
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(if (focused) 2.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected || focused) EurekaTvColors.AccentCyan else EurekaTvColors.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                color = if (selected || focused) EurekaTvColors.TextPrimary else EurekaTvColors.TextSecondary,
                fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ControlCenterPane(
    settings: AppSettings,
    liveState: LiveServiceState,
    permissions: PermissionSnapshot,
    onToggleService: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationAccess: () -> Unit,
    onArmVisualCapture: () -> Unit,
    onTriggerAnalyzeNow: () -> Unit,
    onSimulateDemoOverlay: () -> Unit,
    onSetPinnedTitle: (String) -> Unit
) {
    var pinnedDraft by remember(settings.manualPinnedTitle) {
        mutableStateOf(settings.manualPinnedTitle)
    }

    val activeTriggerSummary = buildList {
        if (settings.autoPopupOnContentChange) add("on new video")
        if (settings.showInsightOnPause) add("when paused")
        if (settings.periodicInterval != PeriodicInsightInterval.OFF) {
            add(settings.periodicInterval.label.lowercase())
        }
    }.ifEmpty { listOf("manual only") }.joinToString(" · ")

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Surface(
                color = EurekaTvColors.Surface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, EurekaTvColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(22.dp)) {
                    Text(
                        text = "Background TV Insight Overlay",
                        color = EurekaTvColors.TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Automatically identifies what's playing on Google TV and floats exact-moment trivia cards in the ${settings.overlayCorner.label.lowercase()} corner ($activeTriggerSummary).",
                        color = EurekaTvColors.TextSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TvPrimaryButton(
                            label = if (liveState.isServiceRunning) "Stop Overlay" else "Start Overlay",
                            icon = if (liveState.isServiceRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            containerColor = if (liveState.isServiceRunning) {
                                Color(0xFF991B1B)
                            } else {
                                EurekaTvColors.AccentIndigo
                            },
                            onClick = onToggleService
                        )

                        TvSecondaryButton(
                            label = "Test Floating Card",
                            icon = Icons.Rounded.AutoAwesome,
                            onClick = onSimulateDemoOverlay
                        )

                        TvSecondaryButton(
                            label = "Analyze Current Video",
                            icon = Icons.Rounded.ScreenshotMonitor,
                            onClick = onTriggerAnalyzeNow
                        )
                    }
                }
            }
        }

        // Permissions & Capabilities Checklist (no Accessibility needed!)
        item {
            Surface(
                color = EurekaTvColors.Surface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, EurekaTvColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Google TV Permissions & Detection Sources",
                        color = EurekaTvColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    PermissionRow(
                        title = "1. Display Over Other Apps (Required)",
                        subtitle = "Allows the floating trivia card to render over YouTube, Netflix, Plex, and other TV apps without stealing remote focus.",
                        granted = permissions.overlayGranted,
                        actionLabel = if (permissions.overlayGranted) "Granted" else "Grant Overlay",
                        onClick = onRequestOverlayPermission
                    )

                    PermissionRow(
                        title = "2. Notification / MediaSession Access (Recommended)",
                        subtitle = "Reads active video titles, exact playback timestamps, artwork, and pause/play state across streaming apps.",
                        granted = permissions.notificationAccessGranted,
                        actionLabel = if (permissions.notificationAccessGranted) "Connected" else "Enable Media",
                        onClick = onRequestNotificationAccess
                    )

                    PermissionRow(
                        title = "3. Visual Scene Recognition (Optional — MediaProjection)",
                        subtitle = "Captures an on-demand snapshot for Gemini vision on non-DRM apps and readable pause HUDs.",
                        granted = permissions.visualCaptureArmed,
                        actionLabel = if (permissions.visualCaptureArmed) "Armed" else "Arm Vision",
                        onClick = onArmVisualCapture
                    )
                }
            }
        }

        // Netflix / DRM Title Pin Fallback
        item {
            Surface(
                color = EurekaTvColors.Surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, EurekaTvColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Now Watching Pin (For Netflix / DRM Apps)",
                        color = EurekaTvColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Netflix hides video titles and blocks screenshots via DRM on many Google TV devices, but still shares your exact playback time & Pause state. Pin the title here (e.g. \"Stranger Things S4E7\") to get exact-moment insights every time you pause Netflix.",
                        color = EurekaTvColors.TextSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )
                    OutlinedTextField(
                        value = pinnedDraft,
                        onValueChange = { pinnedDraft = it },
                        singleLine = true,
                        label = { Text("Movie or Show + Episode (optional override)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EurekaTvColors.FocusRing,
                            unfocusedBorderColor = EurekaTvColors.Border,
                            focusedTextColor = EurekaTvColors.TextPrimary,
                            unfocusedTextColor = EurekaTvColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvPrimaryButton(
                            label = "Pin Title",
                            icon = null,
                            containerColor = EurekaTvColors.AccentIndigo,
                            onClick = { onSetPinnedTitle(pinnedDraft) }
                        )
                        if (settings.manualPinnedTitle.isNotBlank()) {
                            TvSecondaryButton(
                                label = "Clear Pin",
                                icon = null,
                                onClick = {
                                    pinnedDraft = ""
                                    onSetPinnedTitle("")
                                }
                            )
                        }
                    }
                }
            }
        }

        // Live Detection + Latest Insight Card
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = EurekaTvColors.Surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, EurekaTvColors.Border),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = if (liveState.isPlaybackPaused) "Currently Paused" else "Currently Detected",
                            color = if (liveState.isPlaybackPaused) {
                                EurekaTvColors.AccentAmber
                            } else {
                                EurekaTvColors.AccentCyan
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val active = liveState.activeVideo
                        val effectiveLabel = when {
                            active != null && active.hasMetadata -> active.displayLabel
                            settings.manualPinnedTitle.isNotBlank() -> "${settings.manualPinnedTitle} (Pinned)"
                            active != null -> "${active.sourceAppLabel.ifBlank { "Streaming App" }} (Title hidden by DRM)"
                            else -> "No active video detected yet"
                        }
                        Text(
                            text = effectiveLabel,
                            color = EurekaTvColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val posText = active?.let {
                            val ts = com.eurekatv.app.detection.PlaybackPositionCalculator.formatMomentSummary(
                                positionMs = it.playbackPositionMs,
                                durationMs = it.durationMs
                            )
                            buildString {
                                append("App: ")
                                append(it.sourceAppLabel.ifBlank { it.sourcePackage.ifBlank { "Unknown" } })
                                if (ts.isNotBlank()) {
                                    append("  ·  ")
                                    append(ts)
                                }
                            }
                        } ?: "Play or pause any video in YouTube, Netflix, or Plex—or press 'Test Floating Card'."
                        Text(
                            text = posText,
                            color = EurekaTvColors.TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }

                Surface(
                    color = EurekaTvColors.Surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, EurekaTvColors.Border),
                    modifier = Modifier.weight(1.3f)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "Latest Insight",
                            color = EurekaTvColors.AccentEmerald,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val latest = liveState.latestInsight
                        if (latest == null) {
                            Text(
                                text = "Ready to surprise you",
                                color = EurekaTvColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Triggers: $activeTriggerSummary",
                                color = EurekaTvColors.TextSecondary,
                                fontSize = 13.sp
                            )
                        } else {
                            Text(
                                text = latest.headline,
                                color = EurekaTvColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (latest.momentLabel.isNotBlank()) {
                                Text(
                                    text = "${latest.identifiedTitle} · ${latest.momentLabel}",
                                    color = EurekaTvColors.AccentCyan,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = latest.insight,
                                color = EurekaTvColors.TextSecondary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Surface(
        color = EurekaTvColors.SurfaceElevated,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (granted) EurekaTvColors.AccentEmerald else EurekaTvColors.AccentAmber,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = EurekaTvColors.TextPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    color = EurekaTvColors.TextSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp
                )
            }
            TvSecondaryButton(
                label = actionLabel,
                icon = null,
                onClick = onClick
            )
        }
    }
}

@Composable
private fun HistoryPane(
    history: List<VideoInsight>,
    onClearHistory: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp)
        ) {
            Text(
                text = "Recent Insights (${history.size})",
                color = EurekaTvColors.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            if (history.isNotEmpty()) {
                TvSecondaryButton(
                    label = "Clear History",
                    icon = null,
                    onClick = onClearHistory
                )
            }
        }

        if (history.isEmpty()) {
            Surface(
                color = EurekaTvColors.Surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, EurekaTvColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = "No insights captured yet",
                        color = EurekaTvColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Start the overlay service and play or pause a video—or click 'Test Floating Card' in the Control Center to preview insights here.",
                        color = EurekaTvColors.TextSecondary,
                        fontSize = 14.sp
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(history) { item ->
                    Surface(
                        color = EurekaTvColors.Surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, EurekaTvColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.category.replace('_', ' '),
                                    color = EurekaTvColors.AccentCyan,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "·  ${item.identifiedTitle}",
                                    color = EurekaTvColors.TextSecondary,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = item.detectionSource,
                                    color = EurekaTvColors.TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = item.headline,
                                color = EurekaTvColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.insight,
                                color = EurekaTvColors.TextSecondary,
                                fontSize = 14.sp,
                                lineHeight = 20.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPane(
    settings: AppSettings,
    onSaveApiKey: (String) -> Unit,
    onSelectModel: (GeminiModelOption) -> Unit,
    onToggleDemoMode: (Boolean) -> Unit,
    onToggleAutoPopup: (Boolean) -> Unit,
    onToggleShowOnPause: (Boolean) -> Unit,
    onSelectPeriodicInterval: (PeriodicInsightInterval) -> Unit,
    onToggleVisualCapture: (Boolean) -> Unit,
    onToggleSpoilerFree: (Boolean) -> Unit,
    onSelectCorner: (OverlayCorner) -> Unit,
    onSelectDuration: (Int) -> Unit,
    onToggleBootStart: (Boolean) -> Unit
) {
    var apiKeyDraft by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var showKey by remember { mutableStateOf(false) }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 28.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Text(
                text = "Gemini AI & Overlay Settings",
                color = EurekaTvColors.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Gemini API Key Card
        item {
            Surface(
                color = EurekaTvColors.Surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, EurekaTvColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Gemini API Key (Direct On-Device Calls)",
                        color = EurekaTvColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Get a free key at aistudio.google.com/api-keys. Tip: paste it easily from your phone using the Google TV app's remote keyboard.",
                        color = EurekaTvColors.TextSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )
                    OutlinedTextField(
                        value = apiKeyDraft,
                        onValueChange = { apiKeyDraft = it },
                        singleLine = true,
                        label = { Text("AIza... Gemini API Key") },
                        visualTransformation = if (showKey) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EurekaTvColors.FocusRing,
                            unfocusedBorderColor = EurekaTvColors.Border,
                            focusedTextColor = EurekaTvColors.TextPrimary,
                            unfocusedTextColor = EurekaTvColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvPrimaryButton(
                            label = "Save Key",
                            icon = null,
                            containerColor = EurekaTvColors.AccentIndigo,
                            onClick = { onSaveApiKey(apiKeyDraft) }
                        )
                        TvSecondaryButton(
                            label = if (showKey) "Hide Key" else "Show Key",
                            icon = null,
                            onClick = { showKey = !showKey }
                        )
                    }
                }
            }
        }

        // Insight Triggers Card (Pause + Periodic Timer + Content Change)
        item {
            Surface(
                color = EurekaTvColors.Surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, EurekaTvColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "When to Show Insights",
                        color = EurekaTvColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    TvToggleRow(
                        title = "Show Insight When Pausing Video",
                        subtitle = "Automatically pop up a fresh fact whenever you press Pause during playback.",
                        checked = settings.showInsightOnPause,
                        onCheckedChange = onToggleShowOnPause
                    )
                    TvToggleRow(
                        title = "Auto-show on New Video",
                        subtitle = "Show an initial insight card automatically when a new movie, show, or YouTube video starts.",
                        checked = settings.autoPopupOnContentChange,
                        onCheckedChange = onToggleAutoPopup
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Periodic Auto-Insight Interval (While Watching)",
                        color = EurekaTvColors.TextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PeriodicInsightInterval.entries.take(3).forEach { interval ->
                            TvChipButton(
                                label = interval.label,
                                selected = settings.periodicInterval == interval,
                                onClick = { onSelectPeriodicInterval(interval) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PeriodicInsightInterval.entries.drop(3).forEach { interval ->
                            TvChipButton(
                                label = interval.label,
                                selected = settings.periodicInterval == interval,
                                onClick = { onSelectPeriodicInterval(interval) }
                            )
                        }
                    }
                }
            }
        }

        // Model selector
        item {
            Surface(
                color = EurekaTvColors.Surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, EurekaTvColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Gemini Model",
                        color = EurekaTvColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GeminiModelOption.entries.forEach { option ->
                            TvChipButton(
                                label = option.displayName,
                                selected = settings.modelId == option.modelId,
                                onClick = { onSelectModel(option) }
                            )
                        }
                    }
                }
            }
        }

        // Behavior & Privacy Toggles
        item {
            Surface(
                color = EurekaTvColors.Surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, EurekaTvColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Recognition & Preferences",
                        color = EurekaTvColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    TvToggleRow(
                        title = "Demo Mode (Offline Testing)",
                        subtitle = if (settings.hasValidApiKey) {
                            "Use curated offline trivia instead of live Gemini API calls."
                        } else {
                            "Active automatically until you save a Gemini API key."
                        },
                        checked = settings.demoModeEnabled,
                        onCheckedChange = onToggleDemoMode
                    )
                    TvToggleRow(
                        title = "Visual Scene Recognition",
                        subtitle = "Include an on-demand TV screenshot with Gemini requests when Visual Capture is armed.",
                        checked = settings.visualCaptureEnabled,
                        onCheckedChange = onToggleVisualCapture
                    )
                    TvToggleRow(
                        title = "Spoiler-Free Insights",
                        subtitle = "Instructs Gemini to avoid endings, character deaths, or plot twists.",
                        checked = settings.spoilerFreeMode,
                        onCheckedChange = onToggleSpoilerFree
                    )
                    TvToggleRow(
                        title = "Auto-start on Google TV Boot",
                        subtitle = "Automatically resume the background overlay after TV restarts.",
                        checked = settings.autoStartOnBoot,
                        onCheckedChange = onToggleBootStart
                    )
                }
            }
        }

        // Layout & Duration
        item {
            Surface(
                color = EurekaTvColors.Surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, EurekaTvColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Overlay Position",
                        color = EurekaTvColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OverlayCorner.entries.forEach { corner ->
                            TvChipButton(
                                label = corner.label,
                                selected = settings.overlayCorner == corner,
                                onClick = { onSelectCorner(corner) }
                            )
                        }
                    }

                    Text(
                        text = "Auto-Dismiss Duration",
                        color = EurekaTvColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(8, 12, 16, 20).forEach { seconds ->
                            TvChipButton(
                                label = "${seconds}s",
                                selected = settings.displayDurationSec == seconds,
                                onClick = { onSelectDuration(seconds) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = { onCheckedChange(!checked) },
        shape = RoundedCornerShape(12.dp),
        color = if (focused) EurekaTvColors.SurfaceElevated else Color.Transparent,
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) EurekaTvColors.FocusRing else EurekaTvColors.Border.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = EurekaTvColors.TextPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = subtitle,
                    color = EurekaTvColors.TextSecondary,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = EurekaTvColors.AccentIndigo
                )
            )
        }
    }
}

@Composable
private fun TvPrimaryButton(
    label: String,
    icon: ImageVector?,
    containerColor: Color,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = containerColor),
        border = if (focused) BorderStroke(2.dp, EurekaTvColors.FocusRing) else null,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        modifier = Modifier.onFocusChanged { focused = it.isFocused }
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text = label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
private fun TvSecondaryButton(
    label: String,
    icon: ImageVector?,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) EurekaTvColors.FocusRing else EurekaTvColors.Border
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (focused) EurekaTvColors.SurfaceElevated else Color.Transparent,
            contentColor = EurekaTvColors.TextPrimary
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 11.dp),
        modifier = Modifier.onFocusChanged { focused = it.isFocused }
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = EurekaTvColors.AccentCyan,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text = label, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun TvChipButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = when {
            selected -> EurekaTvColors.AccentIndigo.copy(alpha = 0.35f)
            focused -> EurekaTvColors.SurfaceElevated
            else -> EurekaTvColors.Background
        },
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = when {
                focused -> EurekaTvColors.FocusRing
                selected -> EurekaTvColors.AccentCyan
                else -> EurekaTvColors.Border
            }
        ),
        modifier = Modifier.onFocusChanged { focused = it.isFocused }
    ) {
        Text(
            text = label,
            color = if (selected || focused) EurekaTvColors.TextPrimary else EurekaTvColors.TextSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}
