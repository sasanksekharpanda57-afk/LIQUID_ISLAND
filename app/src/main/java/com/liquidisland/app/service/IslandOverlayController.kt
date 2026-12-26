package com.liquidisland.app.service

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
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
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Hosts the real, interactive, hardware-accelerated Dynamic Island WindowManager overlay
 * directly inside the already-bound [IslandNotificationListenerService]—no Foreground Service,
 * no ongoing notification, and zero "1 app is active" badge in the notification shade.
 *
 * Preserves all Phase 1–3 features and touch fixes:
 * - Process-wide [IslandStateHolder] singleton
 * - Explicit [Recomposer] bound to [AndroidUiDispatcher.CurrentThread]
 * - Idempotent [OverlayLifecycleOwner] moving to RESUMED on attach
 * - [OverlayRootContainer] with FLAG_WATCH_OUTSIDE_TOUCH + ACTION_OUTSIDE auto-collapse
 * - Dynamic FLAG_NOT_FOCUSABLE toggling only while Note input is focused
 * - Balanced FLAG_BLUR_BEHIND (24px) guarded by isCrossWindowBlurEnabled
 * - Gyroscope specular shift & AGSL shader battery/screen-off guards
 */
object IslandOverlayController {
    private const val TAG = "IslandOverlayCtrl"
    private const val COLLAPSE_RESIZE_DELAY_MS = 380L
    private const val BLUR_BEHIND_RADIUS_PX = 24

    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var hostService: Service? = null
    private var appContext: Context? = null
    private var windowManager: WindowManager? = null
    private var rootContainer: OverlayRootContainer? = null
    private var overlayComposeView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var overlayLifecycleOwner: OverlayLifecycleOwner? = null
    private var overlayRecomposer: Recomposer? = null
    private var recomposerJob: Job? = null
    private var shrinkWindowJob: Job? = null
    private var observersJob: Job? = null

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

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

    /**
     * Called by [IslandNotificationListenerService.onListenerConnected].
     * Binds the overlay lifecycle directly to the system-bound listener service.
     */
    fun bind(service: Service) {
        val ctx = service.applicationContext
        appContext = ctx
        hostService = service
        IslandStateHolder.ensureInitialized(ctx)

        FlashlightManager.init(ctx)
        SystemEventsMonitor.start(ctx)
        PoliteModeMonitor.start(ctx)

        windowManager = runCatching {
            service.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        }.getOrNull()

        startObservingSharedState()
        attachOrUpdateOverlaySafely()
        SafeLog.d(TAG, "Overlay controller bound to NotificationListenerService (no FGS)")
    }

    /**
     * Called by [IslandNotificationListenerService.onListenerDisconnected] or [onDestroy].
     */
    fun unbind() {
        shrinkWindowJob?.cancel()
        observersJob?.cancel()
        observersJob = null
        GyroSpecularSensor.unregisterSafely()
        detachOverlaySafely()
        ScreenshotShelfManager.stopObserving()
        ClipboardCatcherManager.stop()
        SystemEventsMonitor.stop()
        PoliteModeMonitor.stop()
        FlashlightManager.release()
        hostService = null
        windowManager = null
        _isRunning.value = false
        SafeLog.d(TAG, "Overlay controller unbound from NotificationListenerService")
    }

    /**
     * Forwarded from [IslandNotificationListenerService.onConfigurationChanged].
     */
    fun onConfigurationChanged(newConfig: Configuration) {
        PoliteModeMonitor.updateConfiguration(newConfig)
        updateVisibilityForPoliteMode()
    }

    /**
     * Enables and attaches the overlay via the already-bound NotificationListenerService.
     * If the listener isn't bound yet, requests a clean system rebind.
     */
    fun start(context: Context): Boolean {
        val ctx = context.applicationContext
        appContext = ctx
        IslandStateHolder.ensureInitialized(ctx)

        if (!PermissionUtils.hasOverlayPermission(ctx)) {
            _lastError.value = "Grant Overlay permission before starting Liquid Island."
            return false
        }
        if (!PermissionUtils.hasNotificationListenerPermission(ctx)) {
            _lastError.value = "Enable Notification Access so Liquid Island can run without a foreground service."
            return false
        }

        _lastError.value = null
        IslandStateHolder.updateConfig { it.copy(overlayEnabled = true) }

        if (hostService != null) {
            attachOrUpdateOverlaySafely()
        } else {
            requestListenerRebindSafely(ctx)
        }
        return true
    }

    /**
     * Hides and detaches the overlay without disconnecting Notification Access.
     */
    fun stop(context: Context) {
        appContext = context.applicationContext
        IslandStateHolder.ensureInitialized(context.applicationContext)
        IslandStateHolder.updateConfig { it.copy(overlayEnabled = false) }
        detachOverlaySafely()
    }

    /**
     * Re-checks permissions on Activity ON_RESUME and re-attaches or requests rebind if needed.
     */
    fun syncWithPermissions(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        IslandStateHolder.ensureInitialized(ctx)

        if (!PermissionUtils.hasOverlayPermission(ctx)) {
            if (rootContainer != null) {
                _lastError.value = "Overlay permission revoked. Re-enable Draw over other apps."
                detachOverlaySafely()
            }
            return
        }

        if (!PermissionUtils.hasNotificationListenerPermission(ctx)) {
            return
        }

        if (IslandStateHolder.config.value.overlayEnabled) {
            if (hostService != null) {
                attachOrUpdateOverlaySafely()
            } else {
                requestListenerRebindSafely(ctx)
            }
        }
    }

    private fun requestListenerRebindSafely(context: Context) {
        try {
            val component = ComponentName(context, IslandNotificationListenerService::class.java)
            android.service.notification.NotificationListenerService.requestRebind(component)
            SafeLog.d(TAG, "Requested NotificationListenerService rebind")
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed requesting NotificationListenerService rebind", t)
            _lastError.value = "Toggle Notification Access off and on to reconnect."
        }
    }

    private fun startObservingSharedState() {
        observersJob?.cancel()
        observersJob = controllerScope.launch {
            launch {
                IslandStateHolder.config.collect { config ->
                    if (!config.overlayEnabled) {
                        detachOverlaySafely()
                    } else {
                        attachOrUpdateOverlaySafely()
                    }
                }
            }

            launch {
                IslandStateHolder.settings.collect { settings ->
                    applyModuleSettings(settings)
                    syncGyroSensorState()
                    updateVisibilityForPoliteMode()
                    updateLayoutParamsSafely(IslandStateHolder.islandMode.value)
                }
            }

            launch {
                IslandStateHolder.isScreenOn.collect {
                    syncGyroSensorState()
                }
            }

            launch {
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

            launch {
                combine(
                    IslandStateHolder.timerState,
                    IslandStateHolder.downloadProgress
                ) { _, _ -> Unit }.collect {
                    if (IslandStateHolder.islandMode.value == IslandMode.COMPACT) {
                        updateLayoutParamsSafely(IslandMode.COMPACT)
                    }
                }
            }

            launch {
                combine(
                    IslandStateHolder.islandMode,
                    IslandStateHolder.activeTab,
                    IslandStateHolder.isNoteInputFocused
                ) { mode, tab, noteFocused -> Triple(mode, tab, noteFocused) }.collect { (mode, _, _) ->
                    syncGyroSensorState()
                    if (mode == IslandMode.COMPACT) {
                        shrinkWindowJob?.cancel()
                        shrinkWindowJob = controllerScope.launch {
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
    }

    private fun syncGyroSensorState() {
        val ctx = appContext ?: return
        val shouldRunGyro = rootContainer != null &&
            IslandStateHolder.isScreenOn.value &&
            IslandStateHolder.settings.value.visualMode == VisualMode.LIQUID_GLASS &&
            IslandStateHolder.islandMode.value != IslandMode.COMPACT
        GyroSpecularSensor.setActive(ctx, shouldRunGyro)
    }

    private fun applyModuleSettings(settings: ModuleSettings) {
        val ctx = appContext ?: return
        ScreenshotShelfManager.setEnabled(ctx, settings.screenshotShelfEnabled)
        ClipboardCatcherManager.setEnabled(ctx, settings.clipboardCatcherEnabled)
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

    private fun attachOrUpdateOverlaySafely() {
        val service = hostService ?: return
        if (!IslandStateHolder.config.value.overlayEnabled) {
            detachOverlaySafely()
            return
        }
        if (!PermissionUtils.hasOverlayPermission(service)) {
            SafeLog.w(TAG, "Overlay permission missing or revoked; detaching pill safely")
            _lastError.value = "Overlay permission revoked. Re-enable Draw over other apps."
            detachOverlaySafely()
            return
        }

        _lastError.value = null
        if (rootContainer == null) {
            createAndAttachOverlaySafely(service)
        } else {
            updateLayoutParamsSafely(IslandStateHolder.islandMode.value)
        }
    }

    private fun createAndAttachOverlaySafely(service: Service) {
        val wm = windowManager ?: runCatching {
            service.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        }.getOrNull()?.also { windowManager = it } ?: run {
            _lastError.value = "WindowManager unavailable."
            return
        }
        val appCtx = service.applicationContext

        try {
            val lifecycleOwner = OverlayLifecycleOwner().apply {
                onCreate()
                onStart()
            }

            // Explicit Recomposer on AndroidUiDispatcher.CurrentThread so Compose animations,
            // springs, withFrameNanos, and StateFlow updates run smoothly outside any Activity.
            val uiContext = AndroidUiDispatcher.CurrentThread
            val recomposer = Recomposer(uiContext)
            val recomposeJob = controllerScope.launch(uiContext) {
                try {
                    recomposer.runRecomposeAndApplyChanges()
                } catch (t: Throwable) {
                    SafeLog.w(TAG, "Overlay Recomposer stopped", t)
                }
            }

            val container = OverlayRootContainer(
                context = service,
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
                        runCatching { lifecycleOwner.onResume() }
                        syncGyroSensorState()
                        SafeLog.d(TAG, "Overlay window attached inside NotificationListenerService")
                    }

                    override fun onViewDetachedFromWindow(v: View) {
                        runCatching { lifecycleOwner.onPause() }
                        GyroSpecularSensor.unregisterSafely()
                    }
                })
            }

            val composeView = ComposeView(service).apply {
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
                                        OtpCatcherManager.copyAndDismiss(appCtx)
                                    }
                                    return@DynamicIslandOverlay
                                }
                                IslandStateHolder.toggleExpand()
                            },
                            onDoubleTap = { handleDoubleTapAction(appCtx, settings) },
                            onLongPress = { IslandStateHolder.toggleExtended() },
                            onPlayPause = { MediaSessionRepository.onPlayPauseClicked(appCtx) },
                            onNext = { MediaSessionRepository.onNextClicked(appCtx) },
                            onPrevious = { MediaSessionRepository.onPreviousClicked(appCtx) },
                            onOpenApp = {
                                MediaSessionRepository.openActiveApp(appCtx)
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
                                AppDockManager.launchApp(appCtx, pkg)
                                IslandStateHolder.collapse()
                            },
                            flashlightState = torchState,
                            onToggleTorch = { FlashlightManager.toggle(appCtx) },
                            onTorchLevel = { level -> FlashlightManager.setStrengthLevel(appCtx, level) },
                            onLaunchUpi = {
                                QuickActionsManager.launchUpiApp(appCtx, settings.upiPackageName)
                                IslandStateHolder.collapse()
                            },
                            timerState = timerState,
                            onStartTimer = { seconds, label -> TimerManager.startTimer(seconds, label) },
                            onToggleTimer = { TimerManager.togglePauseResume() },
                            onResetTimer = { TimerManager.reset() },
                            downloadProgress = downloadProgress,
                            otpState = otpState,
                            onCopyOtp = { OtpCatcherManager.copyAndDismiss(appCtx) },
                            onDismissOtp = { OtpCatcherManager.dismiss() },
                            systemBanner = systemBanner,
                            onDismissBanner = { SystemEventsMonitor.dismissBanner() },
                            scrubHud = scrubHud,
                            onEdgeSwipeScrub = { scrubMode, fraction ->
                                QuickActionsManager.scrub(appCtx, scrubMode, fraction)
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
                context = service,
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
            _isRunning.value = true

            runCatching { lifecycleOwner.onResume() }
            updateVisibilityForPoliteMode()
            syncGyroSensorState()
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed adding overlay view to WindowManager", t)
            _lastError.value = "Overlay attach error: ${t.localizedMessage ?: t.javaClass.simpleName}"
            detachOverlaySafely()
        }
    }

    private fun handleDoubleTapAction(context: Context, settings: ModuleSettings) {
        when (settings.doubleTapAction) {
            DoubleTapAction.TOGGLE_EXPAND -> IslandStateHolder.toggleExpand()
            DoubleTapAction.OPEN_UPI -> QuickActionsManager.launchUpiApp(context, settings.upiPackageName)
            DoubleTapAction.TOGGLE_FLASHLIGHT -> FlashlightManager.toggle(context)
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
        val service = hostService ?: return
        val wm = windowManager ?: return
        val container = rootContainer ?: return
        if (!PermissionUtils.hasOverlayPermission(service)) {
            detachOverlaySafely()
            return
        }

        try {
            val updated = buildLayoutParams(service, IslandStateHolder.config.value, mode)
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
        _isRunning.value = false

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

    private fun buildLayoutParams(
        context: Context,
        config: PillConfig,
        mode: IslandMode
    ): WindowManager.LayoutParams {
        val density = context.resources.displayMetrics.density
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

        // Pill must always stay touchable (no FLAG_NOT_TOUCHABLE).
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL

        if (!allowKeyboardInput) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        if (mode != IslandMode.COMPACT) {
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
}
