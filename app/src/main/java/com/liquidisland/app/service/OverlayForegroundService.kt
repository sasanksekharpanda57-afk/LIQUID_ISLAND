package com.liquidisland.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.compositionContext
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.liquidisland.app.MainActivity
import com.liquidisland.app.R
import com.liquidisland.app.data.DoubleTapAction
import com.liquidisland.app.data.IslandStateHolder
import com.liquidisland.app.data.MediaSessionRepository
import com.liquidisland.app.data.ModuleSettings
import com.liquidisland.app.data.PillConfig
import com.liquidisland.app.data.VisualMode
import com.liquidisland.app.modules.AppDockManager
import com.liquidisland.app.modules.ClipboardCatcherManager
import com.liquidisland.app.modules.DownloadProgressManager
import com.liquidisland.app.modules.FlashlightManager
import com.liquidisland.app.modules.GyroSpecularSensor
import com.liquidisland.app.modules.OtpCatcherManager
import com.liquidisland.app.modules.PoliteModeMonitor
import com.liquidisland.app.modules.QuickActionsManager
import com.liquidisland.app.modules.ScreenshotShelfManager
import com.liquidisland.app.modules.SystemEventsMonitor
import com.liquidisland.app.modules.TimerManager
import com.liquidisland.app.ui.overlay.DynamicIslandOverlay
import com.liquidisland.app.ui.overlay.IslandMode
import com.liquidisland.app.ui.overlay.IslandTab
import com.liquidisland.app.util.PermissionUtils
import com.liquidisland.app.util.SafeLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * specialUse Foreground Service hosting the real, interactive, hardware-accelerated
 * Dynamic Island Jetpack Compose overlay over the home screen and all other apps.
 *
 * Uses a process-wide [IslandStateHolder] singleton, an explicit [Recomposer] bound to
 * [AndroidUiDispatcher.CurrentThread], a fully RESUMED [OverlayLifecycleOwner], and
 * dynamic WindowManager touch/focus/outside-touch flags.
 */
class OverlayForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var windowManager: WindowManager? = null
    private var rootContainer: OverlayRootContainer? = null
    private var overlayComposeView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var overlayLifecycleOwner: OverlayLifecycleOwner? = null
    private var overlayRecomposer: Recomposer? = null
    private var recomposerJob: Job? = null
    private var shrinkWindowJob: Job? = null

    /**
     * Root FrameLayout container that intercepts MotionEvent.ACTION_OUTSIDE when expanded
     * (paired with FLAG_WATCH_OUTSIDE_TOUCH) to smoothly collapse back to the pill.
     */
    private class OverlayRootContainer(
        context: Context,
        private val onOutsideTouch: () -> Unit
    ) : FrameLayout(context) {
        init {
            clipChildren = false
            clipToPadding = false
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
        }

        override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
            if (ev != null && ev.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                onOutsideTouch()
                return true
            }
            return super.dispatchTouchEvent(ev)
        }
    }

    override fun onCreate() {
        super.onCreate()
        IslandStateHolder.ensureInitialized(applicationContext)
        FlashlightManager.init(applicationContext)
        SystemEventsMonitor.start(applicationContext)
        PoliteModeMonitor.start(applicationContext)

        ensureNotificationChannel()
        startForegroundSafely()
        _isRunning.value = true
        _lastError.value = null

        windowManager = runCatching {
            getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        }.getOrNull()

        observeSharedState()
        SafeLog.d(TAG, "OverlayForegroundService created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                SafeLog.d(TAG, "Received ACTION_STOP")
                stopSelfSafely()
                return START_NOT_STICKY
            }

            else -> {
                startForegroundSafely()
                attachOrUpdateOverlaySafely()
            }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        PoliteModeMonitor.updateConfiguration(newConfig)
        updateVisibilityForPoliteMode()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        shrinkWindowJob?.cancel()
        GyroSpecularSensor.unregisterSafely()
        detachOverlaySafely()
        ScreenshotShelfManager.stopObserving()
        ClipboardCatcherManager.stop()
        SystemEventsMonitor.stop()
        PoliteModeMonitor.stop()
        FlashlightManager.release()
        serviceScope.cancel()
        _isRunning.value = false
        SafeLog.d(TAG, "OverlayForegroundService destroyed")
        super.onDestroy()
    }

    private fun observeSharedState() {
        // Cutout calibration & overlay enable/disable
        serviceScope.launch {
            IslandStateHolder.config.collect { config ->
                if (!config.overlayEnabled) {
                    detachOverlaySafely()
                } else {
                    attachOrUpdateOverlaySafely()
                }
            }
        }

        // Modular toggles & Visual Mode
        serviceScope.launch {
            IslandStateHolder.settings.collect { settings ->
                applyModuleSettings(settings)
                syncGyroSensorState()
                updateVisibilityForPoliteMode()
                updateLayoutParamsSafely(IslandStateHolder.islandMode.value)
            }
        }

        // Screen ON/OFF battery guard for gyroscope
        serviceScope.launch {
            IslandStateHolder.isScreenOn.collect {
                syncGyroSensorState()
            }
        }

        // Background live activities & polite mode updates -> resize/show overlay automatically
        serviceScope.launch {
            combine(
                IslandStateHolder.isLandscape,
                IslandStateHolder.mediaState,
                IslandStateHolder.otpState,
                IslandStateHolder.systemBanner,
                IslandStateHolder.scrubHud
            ) { _, _, _, _, _ -> Unit }.collect {
                updateVisibilityForPoliteMode()
                if (IslandStateHolder.islandMode.value == IslandMode.COMPACT) {
                    updateLayoutParamsSafely(IslandMode.COMPACT)
                }
            }
        }

        serviceScope.launch {
            combine(
                IslandStateHolder.timerState,
                IslandStateHolder.downloadProgress
            ) { _, _ -> Unit }.collect {
                if (IslandStateHolder.islandMode.value == IslandMode.COMPACT) {
                    updateLayoutParamsSafely(IslandMode.COMPACT)
                }
            }
        }

        // Interactive expansion, tab switching & Note keyboard focus toggle
        serviceScope.launch {
            combine(
                IslandStateHolder.islandMode,
                IslandStateHolder.activeTab,
                IslandStateHolder.isNoteInputFocused
            ) { mode, tab, noteFocused -> Triple(mode, tab, noteFocused) }.collect { (mode, _, _) ->
                syncGyroSensorState()
                if (mode == IslandMode.COMPACT) {
                    shrinkWindowJob?.cancel()
                    shrinkWindowJob = serviceScope.launch {
                        delay(COLLAPSE_RESIZE_DELAY_MS)
                        if (IslandStateHolder.islandMode.value == IslandMode.COMPACT) {
                            updateLayoutParamsSafely(IslandMode.COMPACT)
                        }
                    }
                } else {
                    shrinkWindowJob?.cancel()
                    updateLayoutParamsSafely(mode)
                }
            }
        }
    }

    private fun syncGyroSensorState() {
        val shouldRunGyro = rootContainer != null &&
            IslandStateHolder.isScreenOn.value &&
            IslandStateHolder.settings.value.visualMode == VisualMode.LIQUID_GLASS &&
            IslandStateHolder.islandMode.value != IslandMode.COMPACT
        GyroSpecularSensor.setActive(applicationContext, shouldRunGyro)
    }

    private fun applyModuleSettings(settings: ModuleSettings) {
        ScreenshotShelfManager.setEnabled(applicationContext, settings.screenshotShelfEnabled)
        ClipboardCatcherManager.setEnabled(applicationContext, settings.clipboardCatcherEnabled)
        SystemEventsMonitor.bluetoothEnabled = settings.bluetoothAnimEnabled
        SystemEventsMonitor.hotspotEnabled = settings.hotspotAnimEnabled
        SystemEventsMonitor.chargingEnabled = settings.chargingAnimEnabled
        OtpCatcherManager.setEnabled(settings.otpCatcherEnabled)
        DownloadProgressManager.setEnabled(settings.downloadProgressEnabled)
        IslandStateHolder.refreshDockApps()
    }

    private fun updateVisibilityForPoliteMode() {
        val container = rootContainer ?: return
        val shouldHide = PoliteModeMonitor.shouldAutoHide(IslandStateHolder.settings.value.politeModeEnabled) &&
            IslandStateHolder.islandMode.value == IslandMode.COMPACT
        try {
            container.visibility = if (shouldHide) View.GONE else View.VISIBLE
        } catch (_: Throwable) {
        }
    }

    private fun startForegroundSafely() {
        try {
            val notification = buildNotification()
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed entering foreground state", t)
            _lastError.value = "Could not start foreground service: ${t.localizedMessage ?: t.javaClass.simpleName}"
            stopSelfSafely()
        }
    }

    private fun attachOrUpdateOverlaySafely() {
        if (!IslandStateHolder.config.value.overlayEnabled) {
            detachOverlaySafely()
            return
        }
        if (!PermissionUtils.hasOverlayPermission(this)) {
            SafeLog.w(TAG, "Overlay permission missing or revoked; detaching pill safely")
            _lastError.value = "Overlay permission revoked. Re-enable Draw over other apps."
            detachOverlaySafely()
            return
        }

        _lastError.value = null
        if (rootContainer == null) {
            createAndAttachOverlaySafely()
        } else {
            updateLayoutParamsSafely(IslandStateHolder.islandMode.value)
        }
    }

    private fun createAndAttachOverlaySafely() {
        val wm = windowManager ?: run {
            _lastError.value = "WindowManager unavailable."
            return
        }

        try {
            val lifecycleOwner = OverlayLifecycleOwner().apply {
                onCreate()
                onStart()
            }

            // Explicit Recomposer on AndroidUiDispatcher.CurrentThread so Compose animations,
            // springs, withFrameNanos, and StateFlow updates run reliably outside any Activity.
            val uiContext = AndroidUiDispatcher.CurrentThread
            val recomposer = Recomposer(uiContext)
            val recomposeJob = serviceScope.launch(uiContext) {
                try {
                    recomposer.runRecomposeAndApplyChanges()
                } catch (t: Throwable) {
                    SafeLog.w(TAG, "Overlay Recomposer stopped", t)
                }
            }

            val container = OverlayRootContainer(
                context = this,
                onOutsideTouch = {
                    if (IslandStateHolder.islandMode.value != IslandMode.COMPACT) {
                        IslandStateHolder.collapse()
                    }
                }
            ).apply {
                setViewTreeLifecycleOwner(lifecycleOwner)
                setViewTreeViewModelStoreOwner(lifecycleOwner)
                setViewTreeSavedStateRegistryOwner(lifecycleOwner)
                addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {
                        // Move strictly to RESUMED once attached to the WindowManager surface.
                        runCatching { lifecycleOwner.onResume() }
                        syncGyroSensorState()
                        SafeLog.d(TAG, "Overlay window attached and lifecycle RESUMED")
                    }

                    override fun onViewDetachedFromWindow(v: View) {
                        runCatching { lifecycleOwner.onPause() }
                        GyroSpecularSensor.unregisterSafely()
                    }
                })
            }

            val composeView = ComposeView(this).apply {
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                setViewTreeLifecycleOwner(lifecycleOwner)
                setViewTreeViewModelStoreOwner(lifecycleOwner)
                setViewTreeSavedStateRegistryOwner(lifecycleOwner)
                compositionContext = recomposer

                setContent {
                    val config by IslandStateHolder.config.collectAsState()
                    val settings by IslandStateHolder.settings.collectAsState()
                    val mediaState by IslandStateHolder.mediaState.collectAsState()
                    val mode by IslandStateHolder.islandMode.collectAsState()
                    val tab by IslandStateHolder.activeTab.collectAsState()
                    val screenshots by IslandStateHolder.screenshots.collectAsState()
                    val snippets by IslandStateHolder.clipboardSnippets.collectAsState()
                    val reminders by IslandStateHolder.reminders.collectAsState()
                    val apps by IslandStateHolder.dockApps.collectAsState()
                    val torchState by IslandStateHolder.flashlightState.collectAsState()
                    val timerState by IslandStateHolder.timerState.collectAsState()
                    val downloadProgress by IslandStateHolder.downloadProgress.collectAsState()
                    val otpState by IslandStateHolder.otpState.collectAsState()
                    val systemBanner by IslandStateHolder.systemBanner.collectAsState()
                    val scrubHud by IslandStateHolder.scrubHud.collectAsState()
                    val isLocked by IslandStateHolder.isDeviceLocked.collectAsState()
                    val isScreenOn by IslandStateHolder.isScreenOn.collectAsState()
                    val tilt by IslandStateHolder.tilt.collectAsState()
                    val swapped by IslandStateHolder.swappedBubble.collectAsState()

                    Box(
                        modifier = Modifier.wrapContentSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        DynamicIslandOverlay(
                            config = config,
                            mediaState = mediaState,
                            mode = mode,
                            settings = settings,
                            activeTab = tab,
                            onSelectTab = { newTab -> IslandStateHolder.selectTab(newTab) },
                            onTap = {
                                if (otpState.isActive && mode == IslandMode.COMPACT) {
                                    if (!(settings.politeModeEnabled && isLocked)) {
                                        OtpCatcherManager.copyAndDismiss(applicationContext)
                                    }
                                    return@DynamicIslandOverlay
                                }
                                IslandStateHolder.toggleExpand()
                            },
                            onDoubleTap = { handleDoubleTapAction(settings) },
                            onLongPress = { IslandStateHolder.toggleExtended() },
                            onPlayPause = { MediaSessionRepository.onPlayPauseClicked(applicationContext) },
                            onNext = { MediaSessionRepository.onNextClicked(applicationContext) },
                            onPrevious = { MediaSessionRepository.onPreviousClicked(applicationContext) },
                            onOpenApp = {
                                MediaSessionRepository.openActiveApp(applicationContext)
                                IslandStateHolder.collapse()
                            },
                            onUnpin = {
                                MediaSessionRepository.unpinCachedMedia()
                                IslandStateHolder.collapse()
                            },
                            onCollapse = { IslandStateHolder.collapse() },
                            screenshots = screenshots,
                            clipboardSnippets = snippets,
                            reminders = reminders,
                            onSaveReminder = { text, shared ->
                                IslandStateHolder.addReminder(text, sharedToEssential = shared)
                            },
                            onDeleteReminder = { id -> IslandStateHolder.deleteReminder(id) },
                            dockApps = apps,
                            onLaunchApp = { pkg ->
                                AppDockManager.launchApp(applicationContext, pkg)
                                IslandStateHolder.collapse()
                            },
                            flashlightState = torchState,
                            onToggleTorch = { FlashlightManager.toggle(applicationContext) },
                            onTorchLevel = { level -> FlashlightManager.setStrengthLevel(applicationContext, level) },
                            onLaunchUpi = {
                                QuickActionsManager.launchUpiApp(applicationContext, settings.upiPackageName)
                                IslandStateHolder.collapse()
                            },
                            timerState = timerState,
                            onStartTimer = { seconds, label -> TimerManager.startTimer(seconds, label) },
                            onToggleTimer = { TimerManager.togglePauseResume() },
                            onResetTimer = { TimerManager.reset() },
                            downloadProgress = downloadProgress,
                            otpState = otpState,
                            onCopyOtp = { OtpCatcherManager.copyAndDismiss(applicationContext) },
                            onDismissOtp = { OtpCatcherManager.dismiss() },
                            systemBanner = systemBanner,
                            onDismissBanner = { SystemEventsMonitor.dismissBanner() },
                            scrubHud = scrubHud,
                            onEdgeSwipeScrub = { scrubMode, fraction ->
                                QuickActionsManager.scrub(applicationContext, scrubMode, fraction)
                            },
                            isLocked = isLocked,
                            swappedBubble = swapped,
                            onSwapBubble = { IslandStateHolder.swapBubble() },
                            tiltX = tilt.first,
                            tiltY = tilt.second,
                            isScreenOn = isScreenOn,
                            onNoteInputFocusChanged = { focused ->
                                IslandStateHolder.setNoteInputFocused(focused)
                            }
                        )
                    }
                }
            }

            container.addView(
                composeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.CENTER_HORIZONTAL
                )
            )

            val params = buildLayoutParams(
                config = IslandStateHolder.config.value,
                mode = IslandStateHolder.islandMode.value
            )
            wm.addView(container, params)

            overlayLifecycleOwner = lifecycleOwner
            overlayRecomposer = recomposer
            recomposerJob = recomposeJob
            overlayComposeView = composeView
            rootContainer = container
            layoutParams = params

            // Safety net in case OnAttachStateChangeListener already fired synchronously.
            runCatching { lifecycleOwner.onResume() }
            updateVisibilityForPoliteMode()
            syncGyroSensorState()
            SafeLog.d(TAG, "Interactive overlay attached with explicit Recomposer & RESUMED lifecycle")
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed adding overlay view to WindowManager", t)
            _lastError.value = "Overlay attach error: ${t.localizedMessage ?: t.javaClass.simpleName}"
            detachOverlaySafely()
        }
    }

    private fun handleDoubleTapAction(settings: ModuleSettings) {
        when (settings.doubleTapAction) {
            DoubleTapAction.TOGGLE_EXPAND -> IslandStateHolder.toggleExpand()
            DoubleTapAction.OPEN_UPI -> QuickActionsManager.launchUpiApp(applicationContext, settings.upiPackageName)
            DoubleTapAction.TOGGLE_FLASHLIGHT -> FlashlightManager.toggle(applicationContext)
            DoubleTapAction.OPEN_SHELF -> {
                IslandStateHolder.selectTab(IslandTab.SHELF)
                IslandStateHolder.setIslandMode(IslandMode.EXPANDED)
            }
            DoubleTapAction.OPEN_REMINDER -> {
                IslandStateHolder.selectTab(IslandTab.NOTE)
                IslandStateHolder.setIslandMode(IslandMode.EXPANDED)
            }
            DoubleTapAction.NONE -> Unit
        }
    }

    private fun updateLayoutParamsSafely(mode: IslandMode) {
        val wm = windowManager ?: return
        val container = rootContainer ?: return
        if (!PermissionUtils.hasOverlayPermission(this)) {
            detachOverlaySafely()
            return
        }

        try {
            val updated = buildLayoutParams(IslandStateHolder.config.value, mode)
            layoutParams = updated
            wm.updateViewLayout(container, updated)
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed updating overlay layout params", t)
        }
    }

    private fun detachOverlaySafely() {
        GyroSpecularSensor.unregisterSafely()
        val container = rootContainer
        val owner = overlayLifecycleOwner
        val recomposer = overlayRecomposer
        val recJob = recomposerJob

        rootContainer = null
        overlayComposeView = null
        overlayLifecycleOwner = null
        overlayRecomposer = null
        recomposerJob = null
        layoutParams = null

        if (container != null) {
            try {
                windowManager?.removeViewImmediate(container)
            } catch (t: Throwable) {
                SafeLog.w(TAG, "Failed removing overlay view cleanly", t)
                try {
                    windowManager?.removeView(container)
                } catch (_: Throwable) {
                }
            }
        }

        try {
            recomposer?.cancel()
            recJob?.cancel()
        } catch (_: Throwable) {
        }

        if (owner != null) {
            try {
                owner.onPause()
                owner.onStop()
                owner.onDestroy()
            } catch (t: Throwable) {
                SafeLog.w(TAG, "Error destroying OverlayLifecycleOwner", t)
            }
        }
    }

    private fun buildLayoutParams(config: PillConfig, mode: IslandMode): WindowManager.LayoutParams {
        val density = resources.displayMetrics.density
        val settings = IslandStateHolder.settings.value

        val activeCount = countActiveActivities(settings)
        val hasTransientBanner = mode == IslandMode.COMPACT && (
            IslandStateHolder.scrubHud.value.visible ||
                (settings.otpCatcherEnabled && IslandStateHolder.otpState.value.isActive) ||
                IslandStateHolder.systemBanner.value.isActive
            )
        val showSideBubble = mode == IslandMode.COMPACT &&
            settings.splitPillEnabled &&
            activeCount >= 2 &&
            !IslandStateHolder.scrubHud.value.visible
        val extraBubbleDp = if (showSideBubble) 44f else 0f
        val extraTimerDp = if (mode == IslandMode.COMPACT && settings.timerEnabled && IslandStateHolder.timerState.value.isActive) 34f else 0f
        val glowPaddingDp = if (mode == IslandMode.COMPACT && !hasTransientBanner) 10f else 22f

        val targetWidthDp = when {
            mode == IslandMode.EXTENDED -> 336f + glowPaddingDp
            mode == IslandMode.EXPANDED -> 328f + glowPaddingDp
            hasTransientBanner -> 276f + glowPaddingDp
            else -> config.widthDp + extraTimerDp + extraBubbleDp + glowPaddingDp
        }
        val targetHeightDp = when {
            mode == IslandMode.EXTENDED -> 208f + glowPaddingDp
            mode == IslandMode.EXPANDED -> 196f + glowPaddingDp
            settings.otpCatcherEnabled && IslandStateHolder.otpState.value.isActive -> 62f + glowPaddingDp
            IslandStateHolder.systemBanner.value.isActive -> 52f + glowPaddingDp
            IslandStateHolder.scrubHud.value.visible -> 44f + glowPaddingDp
            else -> config.heightDp.coerceAtLeast(30f) + glowPaddingDp
        }

        val allowKeyboardInput = IslandStateHolder.shouldAllowKeyboardFocus(
            mode = mode,
            activeTab = IslandStateHolder.activeTab.value,
            noteFocused = IslandStateHolder.isNoteInputFocused.value,
            essentialBridgeEnabled = settings.essentialBridgeEnabled
        )

        val crossWindowBlurAllowed = try {
            windowManager?.isCrossWindowBlurEnabled == true
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Unable to query isCrossWindowBlurEnabled", t)
            false
        }
        val enableBlurBehind = crossWindowBlurAllowed &&
            mode != IslandMode.COMPACT &&
            settings.visualMode == VisualMode.LIQUID_GLASS

        // NEVER use FLAG_NOT_TOUCHABLE: pill must always receive taps, swipes, and gestures.
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL

        if (!allowKeyboardInput) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        if (mode != IslandMode.COMPACT) {
            // Receive ACTION_OUTSIDE whenever user taps anywhere outside the expanded island.
            flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        }
        if (enableBlurBehind) {
            flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        }

        return WindowManager.LayoutParams(
            (targetWidthDp * density).roundToInt(),
            (targetHeightDp * density).roundToInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = (config.xOffsetDp * density).roundToInt()
            y = ((config.yOffsetDp - glowPaddingDp / 2f) * density).roundToInt()
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            try {
                blurBehindRadius = if (enableBlurBehind) BLUR_BEHIND_RADIUS_PX else 0
            } catch (t: Throwable) {
                SafeLog.w(TAG, "Unable to set blurBehindRadius", t)
            }
            if (allowKeyboardInput) {
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN or
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
            }
            title = "LiquidIslandOverlay"
        }
    }

    private fun countActiveActivities(settings: ModuleSettings): Int {
        var count = 0
        if (settings.otpCatcherEnabled && IslandStateHolder.otpState.value.isActive) count++
        if (IslandStateHolder.systemBanner.value.isActive) count++
        if (IslandStateHolder.mediaState.value.hasMedia) count++
        if (settings.timerEnabled && IslandStateHolder.timerState.value.isActive) count++
        if (settings.downloadProgressEnabled && IslandStateHolder.downloadProgress.value.isActive) count++
        return count
    }

    private fun ensureNotificationChannel() {
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.fgs_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.fgs_channel_description)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed creating foreground notification channel", t)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, OverlayForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(getString(R.string.fgs_notification_title))
            .setContentText(getString(R.string.fgs_notification_text))
            .setContentIntent(openPendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.action_open), openPendingIntent)
            .addAction(0, getString(R.string.action_stop), stopPendingIntent)
            .build()
    }

    private fun stopSelfSafely() {
        try {
            detachOverlaySafely()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Error during stopSelfSafely", t)
        }
    }

    companion object {
        private const val TAG = "OverlayFGS"
        private const val CHANNEL_ID = "liquid_island_overlay_channel"
        private const val NOTIFICATION_ID = 1001
        private const val COLLAPSE_RESIZE_DELAY_MS = 380L
        private const val BLUR_BEHIND_RADIUS_PX = 24

        const val ACTION_START = "com.liquidisland.app.action.START_OVERLAY"
        const val ACTION_STOP = "com.liquidisland.app.action.STOP_OVERLAY"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _lastError = MutableStateFlow<String?>(null)
        val lastError: StateFlow<String?> = _lastError.asStateFlow()

        fun start(context: Context): Boolean {
            if (!PermissionUtils.hasOverlayPermission(context)) {
                _lastError.value = "Grant Overlay permission before starting the service."
                return false
            }
            return try {
                val intent = Intent(context, OverlayForegroundService::class.java).apply {
                    action = ACTION_START
                }
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (t: Throwable) {
                SafeLog.e(TAG, "Failed starting OverlayForegroundService", t)
                _lastError.value = "Could not start service: ${t.localizedMessage ?: t.javaClass.simpleName}"
                false
            }
        }

        fun stop(context: Context) {
            try {
                val intent = Intent(context, OverlayForegroundService::class.java).apply {
                    action = ACTION_STOP
                }
                context.stopService(intent)
                _isRunning.value = false
            } catch (t: Throwable) {
                SafeLog.w(TAG, "Failed stopping OverlayForegroundService", t)
            }
        }
    }
}
