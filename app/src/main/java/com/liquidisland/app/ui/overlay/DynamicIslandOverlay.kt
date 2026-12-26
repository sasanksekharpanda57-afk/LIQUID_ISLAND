package com.liquidisland.app.ui.overlay

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidisland.app.data.EdgeSwipeMode
import com.liquidisland.app.data.MediaPillState
import com.liquidisland.app.data.ModuleSettings
import com.liquidisland.app.data.PillConfig
import com.liquidisland.app.data.QuickReminder
import com.liquidisland.app.data.VisualMode
import com.liquidisland.app.modules.DockAppInfo
import com.liquidisland.app.modules.DownloadProgressState
import com.liquidisland.app.modules.FlashlightState
import com.liquidisland.app.modules.LiquidGlassRenderer
import com.liquidisland.app.modules.OtpPillState
import com.liquidisland.app.modules.ScrubHudState
import com.liquidisland.app.modules.ShelfScreenshot
import com.liquidisland.app.modules.SystemBannerKind
import com.liquidisland.app.modules.SystemBannerState
import com.liquidisland.app.modules.TimerState
import com.liquidisland.app.ui.theme.AccentAmber
import com.liquidisland.app.ui.theme.AccentCyan
import kotlinx.coroutines.launch
import com.liquidisland.app.ui.theme.AccentEmerald

/**
 * Interactive expansion mode for the Dynamic Island pill.
 */
enum class IslandMode {
    COMPACT,
    EXPANDED,
    EXTENDED
}

/**
 * Modular expanded island tabs switched via tap pills or horizontal swipe.
 */
enum class IslandTab(val label: String) {
    LIVE("Live"),
    SHELF("Shelf"),
    APPS("Apps"),
    QUICK("Quick"),
    NOTE("Note")
}

/**
 * Live activity kinds participating in Split-Pill Multitasking.
 */
enum class LiveActivityType {
    MEDIA,
    TIMER,
    DOWNLOAD,
    OTP,
    SYSTEM
}

fun buildEnabledTabs(settings: ModuleSettings): List<IslandTab> = buildList {
    add(IslandTab.LIVE)
    if (settings.screenshotShelfEnabled || settings.clipboardCatcherEnabled) add(IslandTab.SHELF)
    if (settings.appDockEnabled) add(IslandTab.APPS)
    if (settings.upiLauncherEnabled || settings.flashlightCardEnabled || settings.timerEnabled) add(IslandTab.QUICK)
    if (settings.essentialBridgeEnabled) add(IslandTab.NOTE)
}

/**
 * Upgraded Phase 2 Dynamic Island composable preserving all Phase 1 behavior
 * (cutout alignment, spring physics, tap/long-press, Palette glow, Brave persistence)
 * while adding Split-Pill Multitasking, modular swipe tabs, progress rings, OTP,
 * Shelf/Clipboard drag-and-drop, Essential Bridge, App Dock, and Quick Actions.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DynamicIslandOverlay(
    config: PillConfig,
    mediaState: MediaPillState,
    mode: IslandMode,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenApp: () -> Unit,
    onUnpin: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
    settings: ModuleSettings = ModuleSettings(),
    activeTab: IslandTab = IslandTab.LIVE,
    onSelectTab: (IslandTab) -> Unit = {},
    onDoubleTap: (() -> Unit)? = null,
    screenshots: List<ShelfScreenshot> = emptyList(),
    clipboardSnippets: List<String> = emptyList(),
    reminders: List<QuickReminder> = emptyList(),
    onSaveReminder: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteReminder: (String) -> Unit = {},
    dockApps: List<DockAppInfo> = emptyList(),
    onLaunchApp: (String) -> Unit = {},
    flashlightState: FlashlightState = FlashlightState(),
    onToggleTorch: () -> Unit = {},
    onTorchLevel: (Int) -> Unit = {},
    onLaunchUpi: () -> Unit = {},
    timerState: TimerState = TimerState(),
    onStartTimer: (Int, String) -> Unit = { _, _ -> },
    onToggleTimer: () -> Unit = {},
    onResetTimer: () -> Unit = {},
    downloadProgress: DownloadProgressState = DownloadProgressState(),
    otpState: OtpPillState = OtpPillState(),
    onCopyOtp: () -> Unit = {},
    onDismissOtp: () -> Unit = {},
    systemBanner: SystemBannerState = SystemBannerState(),
    onDismissBanner: () -> Unit = {},
    scrubHud: ScrubHudState = ScrubHudState(),
    onEdgeSwipeScrub: (EdgeSwipeMode, Float) -> Unit = { _, _ -> },
    isLocked: Boolean = false,
    swappedBubble: Boolean = false,
    onSwapBubble: () -> Unit = {},
    tiltX: Float = 0f,
    tiltY: Float = 0f,
    isScreenOn: Boolean = true,
    onNoteInputFocusChanged: (Boolean) -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val visualMode = settings.visualMode
    val glassRenderer = remember { LiquidGlassRenderer() }

    val enabledTabs = remember(settings) { buildEnabledTabs(settings) }
    val resolvedTab = if (activeTab in enabledTabs) activeTab else IslandTab.LIVE

    // Determine currently active live activities for Split-Pill Multitasking
    val activeActivities = remember(mediaState, timerState, downloadProgress, otpState, systemBanner, settings) {
        buildList {
            if (settings.otpCatcherEnabled && otpState.isActive) add(LiveActivityType.OTP)
            if (systemBanner.isActive) add(LiveActivityType.SYSTEM)
            if (mediaState.hasMedia) add(LiveActivityType.MEDIA)
            if (settings.timerEnabled && timerState.isActive) add(LiveActivityType.TIMER)
            if (settings.downloadProgressEnabled && downloadProgress.isActive) add(LiveActivityType.DOWNLOAD)
        }
    }

    val primaryActivity = if (swappedBubble && activeActivities.size >= 2) activeActivities[1] else activeActivities.firstOrNull()
    val secondaryActivity = if (settings.splitPillEnabled && mode == IslandMode.COMPACT && activeActivities.size >= 2 && !scrubHud.visible) {
        if (swappedBubble) activeActivities[0] else activeActivities[1]
    } else {
        null
    }

    val glowColor = remember(mediaState.dominantColorArgb, primaryActivity, systemBanner.kind, otpState.isActive) {
        when (primaryActivity) {
            LiveActivityType.OTP -> AccentEmerald
            LiveActivityType.DOWNLOAD -> AccentCyan
            LiveActivityType.TIMER -> if (timerState.isFinished) AccentEmerald else AccentAmber
            LiveActivityType.SYSTEM -> when (systemBanner.kind) {
                SystemBannerKind.BLUETOOTH -> AccentCyan
                SystemBannerKind.HOTSPOT -> AccentAmber
                SystemBannerKind.CHARGING -> AccentEmerald
                SystemBannerKind.NONE -> Color(mediaState.dominantColorArgb)
            }
            else -> Color(mediaState.dominantColorArgb)
        }
    }

    val showCompactBanner = mode == IslandMode.COMPACT && (scrubHud.visible || otpState.isActive || systemBanner.isActive)

    // Battery guard: only run continuous AGSL shader clock when expanded (or banner active),
    // screen is ON, and Visual Mode is Liquid Glass (Full).
    val useAgslGlass = visualMode == VisualMode.LIQUID_GLASS && glassRenderer.isAvailable
    val shouldTickShader = useAgslGlass && isScreenOn && (mode != IslandMode.COMPACT || showCompactBanner)

    var shaderTimeSeconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(shouldTickShader) {
        if (!shouldTickShader) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    shaderTimeSeconds = (shaderTimeSeconds + dt) % 60f
                }
                lastNanos = frameNanos
            }
        }
    }

    // Touch-origin liquid ripple state (updated on Initial pass without blocking click/drag)
    var touchX by remember { mutableFloatStateOf(0f) }
    var touchY by remember { mutableFloatStateOf(0f) }
    val rippleProgress = remember { Animatable(0f) }

    val targetWidth = when {
        mode == IslandMode.EXTENDED -> 336.dp
        mode == IslandMode.EXPANDED -> 328.dp
        scrubHud.visible -> 220.dp
        otpState.isActive && settings.otpCatcherEnabled -> 268.dp
        systemBanner.isActive -> 236.dp
        primaryActivity == LiveActivityType.TIMER -> (config.widthDp + 34f).coerceAtLeast(134f).dp
        else -> config.widthDp.dp
    }
    val targetHeight = when {
        mode == IslandMode.EXTENDED -> 208.dp
        mode == IslandMode.EXPANDED -> if (resolvedTab == IslandTab.LIVE && !downloadProgress.isActive) 168.dp else 192.dp
        scrubHud.visible -> 40.dp
        otpState.isActive && settings.otpCatcherEnabled -> 58.dp
        systemBanner.isActive -> 48.dp
        else -> config.heightDp.dp
    }
    val targetCorner = when {
        mode == IslandMode.EXTENDED -> 34.dp
        mode == IslandMode.EXPANDED -> 30.dp
        showCompactBanner -> 24.dp
        else -> config.cornerRadiusDp.dp
    }

    val springSpecDp = spring<androidx.compose.ui.unit.Dp>(
        dampingRatio = 0.68f,
        stiffness = Spring.StiffnessMediumLow
    )
    val animatedWidth by animateDpAsState(targetValue = targetWidth, animationSpec = springSpecDp, label = "islandW")
    val animatedHeight by animateDpAsState(targetValue = targetHeight, animationSpec = springSpecDp, label = "islandH")
    val animatedCorner by animateDpAsState(targetValue = targetCorner, animationSpec = springSpecDp, label = "islandR")

    val hasAnyActivity = activeActivities.isNotEmpty() || scrubHud.visible
    val glowAlpha by animateFloatAsState(
        targetValue = when {
            !hasAnyActivity -> 0f
            mode != IslandMode.COMPACT -> 0.55f
            showCompactBanner -> 0.62f
            mediaState.isPlaying || downloadProgress.isActive || timerState.isRunning -> 0.50f
            mediaState.isPinnedFromCache -> 0.28f
            else -> 0.16f
        },
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "glowAlpha"
    )

    val shape = RoundedCornerShape(animatedCorner)
    val interactionSource = remember { MutableInteractionSource() }
    var swipeAccumulated by remember { mutableFloatStateOf(0f) }

    val glassIntensity = when {
        visualMode == VisualMode.SOLID_AMOLED -> 0f
        mode != IslandMode.COMPACT || showCompactBanner -> 1f
        hasAnyActivity -> 0.55f
        else -> 0.22f
    }

    val rimBrush = remember(visualMode, glowColor, glowAlpha, hasAnyActivity, mode) {
        when (visualMode) {
            VisualMode.SOLID_AMOLED -> Brush.linearGradient(
                colors = listOf(
                    glowColor.copy(alpha = if (hasAnyActivity) glowAlpha * 0.9f else 0.12f),
                    Color.White.copy(alpha = if (mode == IslandMode.COMPACT) 0.08f else 0.14f),
                    glowColor.copy(alpha = if (hasAnyActivity) glowAlpha * 0.45f else 0.08f)
                )
            )
            VisualMode.FROSTED_LITE, VisualMode.LIQUID_GLASS -> Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (mode == IslandMode.COMPACT) 0.20f else 0.44f),
                    glowColor.copy(alpha = if (hasAnyActivity) glowAlpha * 0.85f else 0.20f),
                    Color(0xFFFB7185).copy(alpha = if (mode == IslandMode.COMPACT) 0.08f else 0.20f),
                    Color(0xFF38BDF8).copy(alpha = if (mode == IslandMode.COMPACT) 0.12f else 0.28f)
                )
            )
        }
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        // Main Island Pill
        Box(
            modifier = Modifier
                .shadow(
                    elevation = if (mode == IslandMode.COMPACT && !showCompactBanner) 4.dp else 18.dp,
                    shape = shape,
                    ambientColor = glowColor.copy(alpha = glowAlpha),
                    spotColor = glowColor.copy(alpha = glowAlpha)
                )
                .size(width = animatedWidth, height = animatedHeight)
                .clip(shape)
                .drawWithCache {
                    val cornerPx = animatedCorner.toPx()
                    val cornerRadius = CornerRadius(cornerPx, cornerPx)
                    // Pre-allocated fallback frosted glass gradient (zero alloc inside onDrawBehind)
                    val frostedBrush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xCC121620),
                            Color(0xB8090B12),
                            Color(0xCC111622)
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    )
                    val frostedTintBrush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = if (hasAnyActivity) glowAlpha * 0.32f else 0.12f),
                            Color.Transparent
                        ),
                        center = Offset(
                            size.width * (0.5f + tiltX * 0.28f),
                            size.height * (0.25f + tiltY * 0.20f)
                        ),
                        radius = size.maxDimension * 0.85f
                    )
                    val specularTopBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (mode == IslandMode.COMPACT) 0.10f else 0.20f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.45f
                    )

                    onDrawBehind {
                        when (visualMode) {
                            VisualMode.SOLID_AMOLED -> {
                                drawRoundRect(color = Color.Black, cornerRadius = cornerRadius)
                            }

                            VisualMode.FROSTED_LITE -> {
                                drawRoundRect(brush = frostedBrush, cornerRadius = cornerRadius)
                                drawRoundRect(brush = frostedTintBrush, cornerRadius = cornerRadius)
                                drawRoundRect(brush = specularTopBrush, cornerRadius = cornerRadius)
                            }

                            VisualMode.LIQUID_GLASS -> {
                                val shaderBrush = if (isScreenOn) {
                                    glassRenderer.updateAndGetBrush(
                                        widthPx = size.width,
                                        heightPx = size.height,
                                        cornerRadiusPx = cornerPx,
                                        tintRed = glowColor.red,
                                        tintGreen = glowColor.green,
                                        tintBlue = glowColor.blue,
                                        tintAlpha = 1f,
                                        tiltX = tiltX,
                                        tiltY = tiltY,
                                        touchX = if (touchX > 0f) touchX else size.width * 0.5f,
                                        touchY = if (touchY > 0f) touchY else size.height * 0.5f,
                                        rippleProgress = rippleProgress.value,
                                        timeSeconds = shaderTimeSeconds,
                                        glassIntensity = glassIntensity
                                    )
                                } else {
                                    null
                                }

                                if (shaderBrush != null) {
                                    drawRoundRect(brush = shaderBrush, cornerRadius = cornerRadius)
                                } else {
                                    // Silent crash-proof fallback to Frosted Glass gradient
                                    drawRoundRect(brush = frostedBrush, cornerRadius = cornerRadius)
                                    drawRoundRect(brush = frostedTintBrush, cornerRadius = cornerRadius)
                                    drawRoundRect(brush = specularTopBrush, cornerRadius = cornerRadius)
                                }
                            }
                        }
                    }
                }
                .border(
                    width = if (mode == IslandMode.COMPACT && !hasAnyActivity) 0.6.dp else 1.dp,
                    brush = rimBrush,
                    shape = shape
                )
                .pointerInput(visualMode, isScreenOn) {
                    if (visualMode != VisualMode.LIQUID_GLASS || !isScreenOn) return@pointerInput
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val down = event.changes.firstOrNull { it.changedToDownIgnoreConsumed() }
                            if (down != null) {
                                touchX = down.position.x
                                touchY = down.position.y
                                scope.launch {
                                    rippleProgress.snapTo(0.01f)
                                    rippleProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(durationMillis = 560, easing = LinearEasing)
                                    )
                                    rippleProgress.snapTo(0f)
                                }
                            }
                        }
                    }
                }
                .pointerInput(mode, settings, enabledTabs, resolvedTab) {
                    detectHorizontalDragGestures(
                        onDragStart = { swipeAccumulated = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            if (mode == IslandMode.COMPACT && settings.edgeSwipeScrubEnabled) {
                                // Smooth continuous edge-swipe scrubbing along the collapsed pill
                                val scrubMode = if (dragAmount >= 0f) {
                                    settings.edgeSwipeRightMode
                                } else {
                                    settings.edgeSwipeLeftMode
                                }
                                if (scrubMode != EdgeSwipeMode.NONE) {
                                    onEdgeSwipeScrub(scrubMode, dragAmount / 240f)
                                }
                            } else {
                                swipeAccumulated += dragAmount
                            }
                        },
                        onDragEnd = {
                            if (mode != IslandMode.COMPACT && enabledTabs.size > 1) {
                                val currentIndex = enabledTabs.indexOf(resolvedTab).coerceAtLeast(0)
                                if (swipeAccumulated < -70f && currentIndex < enabledTabs.lastIndex) {
                                    onSelectTab(enabledTabs[currentIndex + 1])
                                } else if (swipeAccumulated > 70f && currentIndex > 0) {
                                    onSelectTab(enabledTabs[currentIndex - 1])
                                }
                            }
                            swipeAccumulated = 0f
                        }
                    )
                }
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onTap,
                    onDoubleClick = onDoubleTap,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPress()
                    }
                )
        ) {
            // Subtle radial ambient glow (AMOLED mode only; glass modes render tint inside shader/cache)
            if (visualMode == VisualMode.SOLID_AMOLED && hasAnyActivity && glowAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    glowColor.copy(alpha = if (mode == IslandMode.COMPACT) glowAlpha * 0.28f else glowAlpha * 0.22f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }

            // Glowing live progress ring overlay on collapsed pill (Downloads / Timer)
            if (mode == IslandMode.COMPACT && !scrubHud.visible && !otpState.isActive && !systemBanner.isActive) {
                val ringFraction = when {
                    primaryActivity == LiveActivityType.DOWNLOAD && settings.downloadProgressEnabled && downloadProgress.isActive ->
                        if (downloadProgress.indeterminate) 0.35f else downloadProgress.fraction
                    primaryActivity == LiveActivityType.TIMER && settings.timerEnabled && timerState.isActive ->
                        timerState.fraction
                    else -> null
                }
                if (ringFraction != null) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRoundRect(
                            color = glowColor.copy(alpha = 0.22f + ringFraction * 0.65f),
                            cornerRadius = CornerRadius(animatedCorner.toPx(), animatedCorner.toPx()),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = when {
                    mode != IslandMode.COMPACT -> "EXPANDED_${resolvedTab.name}_$mode"
                    scrubHud.visible -> "SCRUB"
                    otpState.isActive && settings.otpCatcherEnabled -> "OTP"
                    systemBanner.isActive -> "SYSTEM"
                    else -> "COMPACT_${primaryActivity?.name ?: "IDLE"}"
                },
                transitionSpec = {
                    fadeIn(animationSpec = tween(160)) togetherWith fadeOut(animationSpec = tween(110))
                },
                label = "islandContent"
            ) { stateKey ->
                when {
                    stateKey == "SCRUB" -> ScrubHudBanner(scrubHud = scrubHud)

                    stateKey == "OTP" -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        OtpBannerContent(
                            code = otpState.code,
                            sourceLabel = otpState.sourceLabel,
                            politeModeEnabled = settings.politeModeEnabled,
                            isLocked = isLocked,
                            onCopyAndDismiss = onCopyOtp,
                            onDismiss = onDismissOtp
                        )
                    }

                    stateKey == "SYSTEM" -> SystemEventBanner(
                        banner = systemBanner,
                        onDismiss = onDismissBanner
                    )

                    mode == IslandMode.COMPACT -> CompactActivityContent(
                        primary = primaryActivity,
                        mediaState = mediaState,
                        timerState = timerState,
                        downloadProgress = downloadProgress,
                        glowColor = glowColor
                    )

                    else -> ExpandedTabbedContent(
                        enabledTabs = enabledTabs,
                        activeTab = resolvedTab,
                        onSelectTab = onSelectTab,
                        extended = mode == IslandMode.EXTENDED,
                        mediaState = mediaState,
                        glowColor = glowColor,
                        settings = settings,
                        screenshots = screenshots,
                        clipboardSnippets = clipboardSnippets,
                        reminders = reminders,
                        onSaveReminder = onSaveReminder,
                        onDeleteReminder = onDeleteReminder,
                        dockApps = dockApps,
                        onLaunchApp = onLaunchApp,
                        flashlightState = flashlightState,
                        onToggleTorch = onToggleTorch,
                        onTorchLevel = onTorchLevel,
                        onLaunchUpi = onLaunchUpi,
                        timerState = timerState,
                        onStartTimer = onStartTimer,
                        onToggleTimer = onToggleTimer,
                        onResetTimer = onResetTimer,
                        downloadProgress = downloadProgress,
                        isLocked = isLocked,
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onOpenApp = onOpenApp,
                        onUnpin = onUnpin,
                        onCollapse = onCollapse,
                        onNoteInputFocusChanged = onNoteInputFocusChanged
                    )
                }
            }
        }

        // Split-Pill Multitasking: floating side bubble (tap to swap with main pill)
        AnimatedVisibility(
            visible = secondaryActivity != null,
            enter = fadeIn(tween(180)) + scaleIn(spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium)),
            exit = fadeOut(tween(120)) + scaleOut(tween(120))
        ) {
            Row {
                Spacer(modifier = Modifier.width(8.dp))
                SplitPillSideBubble(
                    activity = secondaryActivity ?: LiveActivityType.MEDIA,
                    mediaState = mediaState,
                    timerState = timerState,
                    downloadProgress = downloadProgress,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSwapBubble()
                    }
                )
            }
        }
    }
}

@Composable
private fun SplitPillSideBubble(
    activity: LiveActivityType,
    mediaState: MediaPillState,
    timerState: TimerState,
    downloadProgress: DownloadProgressState,
    onClick: () -> Unit
) {
    val accent = when (activity) {
        LiveActivityType.MEDIA -> Color(mediaState.dominantColorArgb)
        LiveActivityType.TIMER -> AccentAmber
        LiveActivityType.DOWNLOAD -> AccentCyan
        LiveActivityType.OTP -> AccentEmerald
        LiveActivityType.SYSTEM -> AccentEmerald
    }
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(Color.Black)
            .border(1.2.dp, accent.copy(alpha = 0.72f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        when (activity) {
            LiveActivityType.MEDIA -> AlbumArtThumbnail(
                mediaState = mediaState,
                sizeDp = 22,
                cornerDp = 11,
                glowColor = accent
            )
            LiveActivityType.TIMER -> {
                if (timerState.isActive) {
                    CircularProgressIndicator(
                        progress = { timerState.fraction },
                        strokeWidth = 2.dp,
                        color = AccentAmber,
                        trackColor = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.size(26.dp)
                    )
                }
                Icon(Icons.Rounded.Timer, contentDescription = "Swap timer", tint = AccentAmber, modifier = Modifier.size(14.dp))
            }
            LiveActivityType.DOWNLOAD -> {
                CircularProgressIndicator(
                    progress = { if (downloadProgress.indeterminate) 0.35f else downloadProgress.fraction },
                    strokeWidth = 2.dp,
                    color = AccentCyan,
                    trackColor = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier.size(26.dp)
                )
                Icon(Icons.Rounded.Downloading, contentDescription = "Swap download", tint = AccentCyan, modifier = Modifier.size(13.dp))
            }
            LiveActivityType.OTP -> Icon(Icons.Rounded.Password, contentDescription = "Swap OTP", tint = AccentEmerald, modifier = Modifier.size(14.dp))
            LiveActivityType.SYSTEM -> Icon(Icons.Rounded.BatteryChargingFull, contentDescription = "Swap status", tint = AccentEmerald, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun ScrubHudBanner(scrubHud: ScrubHudState) {
    val isVolume = scrubHud.mode == EdgeSwipeMode.VOLUME
    val accent = if (isVolume) AccentCyan else AccentAmber
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (isVolume) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.Brightness6,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        LinearProgressIndicator(
            progress = { (scrubHud.percent / 100f).coerceIn(0f, 1f) },
            color = accent,
            trackColor = Color.White.copy(alpha = 0.18f),
            modifier = Modifier
                .weight(1f)
                .height(4.dp)
                .clip(CircleShape)
        )
        Text(
            text = if (scrubHud.permissionNeeded) "Allow" else "${scrubHud.percent}%",
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SystemEventBanner(
    banner: SystemBannerState,
    onDismiss: () -> Unit
) {
    val accent = when (banner.kind) {
        SystemBannerKind.BLUETOOTH -> AccentCyan
        SystemBannerKind.HOTSPOT -> AccentAmber
        SystemBannerKind.CHARGING -> AccentEmerald
        SystemBannerKind.NONE -> AccentCyan
    }
    val icon = when (banner.kind) {
        SystemBannerKind.BLUETOOTH -> Icons.Rounded.BluetoothConnected
        SystemBannerKind.HOTSPOT -> Icons.Rounded.WifiTethering
        SystemBannerKind.CHARGING -> Icons.Rounded.BatteryChargingFull
        SystemBannerKind.NONE -> Icons.Rounded.BluetoothConnected
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onDismiss)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = banner.title,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (banner.subtitle.isNotBlank()) {
                Text(
                    text = banner.subtitle,
                    color = accent.copy(alpha = 0.9f),
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
        }
        val pct = banner.batteryPercent
        if (pct != null) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(28.dp)) {
                CircularProgressIndicator(
                    progress = { (pct / 100f).coerceIn(0f, 1f) },
                    color = accent,
                    trackColor = Color.White.copy(alpha = 0.16f),
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.fillMaxSize()
                )
                Text(
                    text = "$pct",
                    color = Color.White,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun CompactActivityContent(
    primary: LiveActivityType?,
    mediaState: MediaPillState,
    timerState: TimerState,
    downloadProgress: DownloadProgressState,
    glowColor: Color
) {
    when (primary) {
        LiveActivityType.TIMER -> Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(Icons.Rounded.Timer, contentDescription = "Timer", tint = AccentAmber, modifier = Modifier.size(14.dp))
            Text(
                text = if (timerState.isFinished) "Done!" else timerState.formattedTime,
                color = if (timerState.isFinished) AccentEmerald else Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
        }

        LiveActivityType.DOWNLOAD -> Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(Icons.Rounded.Downloading, contentDescription = "Downloading", tint = AccentCyan, modifier = Modifier.size(14.dp))
            Text(
                text = if (downloadProgress.indeterminate) "…" else "${downloadProgress.percent}%",
                color = AccentCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        LiveActivityType.MEDIA -> CompactPillContent(mediaState = mediaState, glowColor = glowColor)

        else -> Box(modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun CompactPillContent(
    mediaState: MediaPillState,
    glowColor: Color
) {
    if (!mediaState.hasMedia) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        AlbumArtThumbnail(
            mediaState = mediaState,
            sizeDp = 20,
            cornerDp = 6,
            glowColor = glowColor
        )

        Spacer(modifier = Modifier.width(6.dp))

        if (mediaState.isPlaying) {
            MiniEqualizerBars(color = glowColor)
        } else if (mediaState.isPinnedFromCache) {
            Icon(
                imageVector = Icons.Rounded.PushPin,
                contentDescription = "Pinned media",
                tint = glowColor.copy(alpha = 0.85f),
                modifier = Modifier.size(12.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = "Paused media",
                tint = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
private fun ExpandedTabbedContent(
    enabledTabs: List<IslandTab>,
    activeTab: IslandTab,
    onSelectTab: (IslandTab) -> Unit,
    extended: Boolean,
    mediaState: MediaPillState,
    glowColor: Color,
    settings: ModuleSettings,
    screenshots: List<ShelfScreenshot>,
    clipboardSnippets: List<String>,
    reminders: List<QuickReminder>,
    onSaveReminder: (String, Boolean) -> Unit,
    onDeleteReminder: (String) -> Unit,
    dockApps: List<DockAppInfo>,
    onLaunchApp: (String) -> Unit,
    flashlightState: FlashlightState,
    onToggleTorch: () -> Unit,
    onTorchLevel: (Int) -> Unit,
    onLaunchUpi: () -> Unit,
    timerState: TimerState,
    onStartTimer: (Int, String) -> Unit,
    onToggleTimer: () -> Unit,
    onResetTimer: () -> Unit,
    downloadProgress: DownloadProgressState,
    isLocked: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenApp: () -> Unit,
    onUnpin: () -> Unit,
    onCollapse: () -> Unit,
    onNoteInputFocusChanged: (Boolean) -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Tab switcher strip (only shown when more than 1 module tab is enabled)
        if (enabledTabs.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    enabledTabs.forEach { tab ->
                        val selected = tab == activeTab
                        Surface(
                            onClick = { onSelectTab(tab) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) glowColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f)
                        ) {
                            Text(
                                text = tab.label,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.58f),
                                fontSize = 9.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Collapse",
                    tint = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier
                        .size(18.dp)
                        .clickable(onClick = onCollapse)
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when (activeTab) {
                IslandTab.LIVE -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    ExpandedMediaContent(
                        mediaState = mediaState,
                        glowColor = glowColor,
                        extended = extended,
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onOpenApp = onOpenApp,
                        onUnpin = onUnpin,
                        onCollapse = onCollapse,
                        modifier = Modifier.weight(1f)
                    )
                    if (settings.downloadProgressEnabled && downloadProgress.isActive) {
                        Spacer(modifier = Modifier.height(6.dp))
                        DownloadProgressStrip(progress = downloadProgress)
                    }
                }

                IslandTab.SHELF -> ShelfAndClipboardPanel(
                    settings = settings,
                    screenshots = screenshots,
                    snippets = clipboardSnippets,
                    isLocked = isLocked
                )

                IslandTab.APPS -> AppDockPanel(
                    apps = dockApps,
                    onLaunchApp = onLaunchApp
                )

                IslandTab.QUICK -> QuickActionsPanel(
                    settings = settings,
                    flashlight = flashlightState,
                    timerState = timerState,
                    onToggleTorch = onToggleTorch,
                    onTorchLevel = onTorchLevel,
                    onLaunchUpi = onLaunchUpi,
                    onStartTimer = onStartTimer,
                    onToggleTimer = onToggleTimer,
                    onResetTimer = onResetTimer
                )

                IslandTab.NOTE -> EssentialReminderPanel(
                    reminders = reminders,
                    politeModeEnabled = settings.politeModeEnabled,
                    isLocked = isLocked,
                    onSaveReminder = onSaveReminder,
                    onDeleteReminder = onDeleteReminder,
                    onInputFocusChanged = onNoteInputFocusChanged
                )
            }
        }
    }
}

@Composable
private fun ExpandedMediaContent(
    mediaState: MediaPillState,
    glowColor: Color,
    extended: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenApp: () -> Unit,
    onUnpin: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        if (!mediaState.hasMedia) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Liquid Island Ready",
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Swipe tabs or play media to begin",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 10.5.sp
                        )
                    }
                }
                IconButton(onClick = onCollapse, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Collapse",
                        tint = Color.White.copy(alpha = 0.7f)
                    )
                }
            }
            return@Column
        }

        // Top metadata row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumArtThumbnail(
                mediaState = mediaState,
                sizeDp = 42,
                cornerDp = 11,
                glowColor = glowColor
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mediaState.displayTitle,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = mediaState.displayArtist,
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (mediaState.isPinnedFromCache || !mediaState.statusHint.isNullOrBlank()) {
                    Text(
                        text = mediaState.statusHint ?: "Pinned • Cached session",
                        color = glowColor.copy(alpha = 0.9f),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (mediaState.isPlaying) {
                MiniEqualizerBars(color = glowColor, barHeightMax = 16)
            }
        }

        // Transport controls row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrevious, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            Surface(
                onClick = onPlayPause,
                shape = CircleShape,
                color = if (mediaState.isPlaying) glowColor.copy(alpha = 0.24f) else Color.White,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (mediaState.isResuming) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = if (mediaState.isPlaying) Color.White else Color.Black
                        )
                    } else {
                        Icon(
                            imageVector = if (mediaState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (mediaState.isPlaying) "Pause" else "Play",
                            tint = if (mediaState.isPlaying) Color.White else Color.Black,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Extended actions row (shown on long-press)
        if (extended) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onOpenApp,
                    shape = RoundedCornerShape(11.dp),
                    color = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Open ${mediaState.appLabel.ifBlank { "App" }}",
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    onClick = onUnpin,
                    shape = RoundedCornerShape(11.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.height(32.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Unpin",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Unpin",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumArtThumbnail(
    mediaState: MediaPillState,
    sizeDp: Int,
    cornerDp: Int,
    glowColor: Color
) {
    val safeImageBitmap = remember(mediaState.albumArt) {
        val bmp = mediaState.albumArt
        if (bmp != null && !runCatching { bmp.isRecycled }.getOrDefault(true)) {
            runCatching { bmp.asImageBitmap() }.getOrNull()
        } else {
            null
        }
    }

    val shape = RoundedCornerShape(cornerDp.dp)
    if (safeImageBitmap != null) {
        Image(
            bitmap = safeImageBitmap,
            contentDescription = "Album art",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(shape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(shape)
                .background(glowColor.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = glowColor,
                modifier = Modifier.size((sizeDp * 0.55f).dp)
            )
        }
    }
}

@Composable
private fun MiniEqualizerBars(
    color: Color,
    barHeightMax: Int = 12
) {
    val infinite = rememberInfiniteTransition(label = "eq")
    val b1 by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq1"
    )
    val b2 by infinite.animateFloat(
        initialValue = 0.85f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq2"
    )
    val b3 by infinite.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq3"
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(barHeightMax.dp)
    ) {
        listOf(b1, b2, b3).forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height((barHeightMax * fraction).dp.coerceAtLeast(3.dp))
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}
