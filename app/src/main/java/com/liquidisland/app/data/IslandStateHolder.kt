package com.liquidisland.app.data

import android.content.Context
import com.liquidisland.app.modules.AppDockManager
import com.liquidisland.app.modules.ClipboardCatcherManager
import com.liquidisland.app.modules.DockAppInfo
import com.liquidisland.app.modules.DownloadProgressManager
import com.liquidisland.app.modules.DownloadProgressState
import com.liquidisland.app.modules.FlashlightManager
import com.liquidisland.app.modules.FlashlightState
import com.liquidisland.app.modules.GyroSpecularSensor
import com.liquidisland.app.modules.OtpCatcherManager
import com.liquidisland.app.modules.OtpPillState
import com.liquidisland.app.modules.PoliteModeMonitor
import com.liquidisland.app.modules.QuickActionsManager
import com.liquidisland.app.modules.ScreenshotShelfManager
import com.liquidisland.app.modules.ScrubHudState
import com.liquidisland.app.modules.ShelfScreenshot
import com.liquidisland.app.modules.SystemBannerState
import com.liquidisland.app.modules.SystemEventsMonitor
import com.liquidisland.app.modules.TimerManager
import com.liquidisland.app.modules.TimerState
import com.liquidisland.app.ui.overlay.IslandMode
import com.liquidisland.app.ui.overlay.IslandTab
import com.liquidisland.app.util.SafeLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Process-wide single source of truth shared between:
 * - IslandOverlayController (WindowManager overlay hosted in IslandNotificationListenerService)
 * - IslandNotificationListenerService (MediaSession, OTP, Downloads)
 * - SetupWizardScreen, CutoutCalibratorScreen, and ModulesScreen
 *
 * Survives Activity destruction / swiping the app away from Recents.
 */
object IslandStateHolder {
    private const val TAG = "IslandStateHolder"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var initialized = false
    private var appContext: Context? = null

    private var pillConfigRepo: PillConfigRepository? = null
    private var moduleSettingsRepo: ModuleSettingsRepository? = null
    private var reminderRepo: ReminderRepository? = null

    private var configCollectJob: Job? = null
    private var settingsCollectJob: Job? = null
    private var remindersCollectJob: Job? = null

    // Persisted settings mirrored eagerly in memory
    private val _config = MutableStateFlow(PillConfig())
    val config: StateFlow<PillConfig> = _config.asStateFlow()

    private val _settings = MutableStateFlow(ModuleSettings())
    val settings: StateFlow<ModuleSettings> = _settings.asStateFlow()

    private val _reminders = MutableStateFlow<List<QuickReminder>>(emptyList())
    val reminders: StateFlow<List<QuickReminder>> = _reminders.asStateFlow()

    // Live interactive overlay state shared across service & app UI
    private val _islandMode = MutableStateFlow(IslandMode.COMPACT)
    val islandMode: StateFlow<IslandMode> = _islandMode.asStateFlow()

    private val _activeTab = MutableStateFlow(IslandTab.LIVE)
    val activeTab: StateFlow<IslandTab> = _activeTab.asStateFlow()

    private val _swappedBubble = MutableStateFlow(false)
    val swappedBubble: StateFlow<Boolean> = _swappedBubble.asStateFlow()

    /** True only while user actively focuses the Note/Reminder text input inside the island. */
    private val _isNoteInputFocused = MutableStateFlow(false)
    val isNoteInputFocused: StateFlow<Boolean> = _isNoteInputFocused.asStateFlow()

    private val _dockApps = MutableStateFlow<List<DockAppInfo>>(emptyList())
    val dockApps: StateFlow<List<DockAppInfo>> = _dockApps.asStateFlow()

    // Direct singleton delegates for all live background modules
    val mediaState: StateFlow<MediaPillState> get() = MediaSessionRepository.mediaState
    val listenerConnected: StateFlow<Boolean> get() = MediaSessionRepository.listenerConnected
    val screenshots: StateFlow<List<ShelfScreenshot>> get() = ScreenshotShelfManager.screenshots
    val clipboardSnippets: StateFlow<List<String>> get() = ClipboardCatcherManager.snippets
    val otpState: StateFlow<OtpPillState> get() = OtpCatcherManager.otpState
    val downloadProgress: StateFlow<DownloadProgressState> get() = DownloadProgressManager.activeProgress
    val systemBanner: StateFlow<SystemBannerState> get() = SystemEventsMonitor.bannerState
    val timerState: StateFlow<TimerState> get() = TimerManager.state
    val flashlightState: StateFlow<FlashlightState> get() = FlashlightManager.state
    val scrubHud: StateFlow<ScrubHudState> get() = QuickActionsManager.scrubHud
    val isDeviceLocked: StateFlow<Boolean> get() = PoliteModeMonitor.isDeviceLocked
    val isLandscape: StateFlow<Boolean> get() = PoliteModeMonitor.isLandscape
    val isScreenOn: StateFlow<Boolean> get() = PoliteModeMonitor.isScreenOn
    val tilt: StateFlow<Pair<Float, Float>> get() = GyroSpecularSensor.tilt

    fun init(
        context: Context,
        pillConfigRepository: PillConfigRepository,
        moduleSettingsRepository: ModuleSettingsRepository,
        reminderRepository: ReminderRepository
    ) {
        appContext = context.applicationContext
        if (initialized) return
        initialized = true

        pillConfigRepo = pillConfigRepository
        moduleSettingsRepo = moduleSettingsRepository
        reminderRepo = reminderRepository

        MediaSessionRepository.init(context.applicationContext)

        configCollectJob?.cancel()
        configCollectJob = scope.launch {
            pillConfigRepository.configFlow.collect { cfg ->
                _config.value = cfg
            }
        }

        settingsCollectJob?.cancel()
        settingsCollectJob = scope.launch {
            moduleSettingsRepository.settingsFlow.collect { s ->
                _settings.value = s
                applyLiveModuleToggles(context.applicationContext, s)
            }
        }

        remindersCollectJob?.cancel()
        remindersCollectJob = scope.launch {
            reminderRepository.remindersFlow.collect { list ->
                _reminders.value = list
            }
        }

        SafeLog.d(TAG, "IslandStateHolder initialized (process-wide singleton)")
    }

    /**
     * Safe lightweight init callable from any background service (e.g. NotificationListenerService).
     */
    fun ensureInitialized(context: Context) {
        if (initialized) return
        val app = context.applicationContext as? com.liquidisland.app.LiquidIslandApp
        if (app != null) {
            init(
                context = app,
                pillConfigRepository = app.pillConfigRepository,
                moduleSettingsRepository = app.moduleSettingsRepository,
                reminderRepository = app.reminderRepository
            )
        } else {
            MediaSessionRepository.init(context.applicationContext)
        }
    }

    private fun applyLiveModuleToggles(context: Context, s: ModuleSettings) {
        OtpCatcherManager.setEnabled(s.otpCatcherEnabled)
        DownloadProgressManager.setEnabled(s.downloadProgressEnabled)
        SystemEventsMonitor.bluetoothEnabled = s.bluetoothAnimEnabled
        SystemEventsMonitor.hotspotEnabled = s.hotspotAnimEnabled
        SystemEventsMonitor.chargingEnabled = s.chargingAnimEnabled
    }

    // --- Interactive island transitions ---

    fun setIslandMode(mode: IslandMode) {
        _islandMode.value = mode
        if (mode == IslandMode.COMPACT) {
            _isNoteInputFocused.value = false
        }
    }

    fun toggleExpand() {
        val next = when (_islandMode.value) {
            IslandMode.COMPACT -> IslandMode.EXPANDED
            IslandMode.EXPANDED, IslandMode.EXTENDED -> IslandMode.COMPACT
        }
        setIslandMode(next)
        if (next == IslandMode.EXPANDED && _settings.value.appDockEnabled) {
            refreshDockApps()
        }
    }

    fun toggleExtended() {
        val next = when (_islandMode.value) {
            IslandMode.COMPACT, IslandMode.EXPANDED -> IslandMode.EXTENDED
            IslandMode.EXTENDED -> IslandMode.COMPACT
        }
        setIslandMode(next)
    }

    fun collapse() {
        _isNoteInputFocused.value = false
        _islandMode.value = IslandMode.COMPACT
        _activeTab.value = IslandTab.LIVE
    }

    fun selectTab(tab: IslandTab) {
        _activeTab.value = tab
        if (tab != IslandTab.NOTE) {
            _isNoteInputFocused.value = false
        }
        val ctx = appContext
        if (ctx != null && tab == IslandTab.SHELF && _settings.value.clipboardCatcherEnabled) {
            ClipboardCatcherManager.captureCurrentClipboard(ctx)
        }
        if (tab == IslandTab.APPS && _settings.value.appDockEnabled) {
            refreshDockApps()
        }
    }

    fun setNoteInputFocused(focused: Boolean) {
        _isNoteInputFocused.value = focused &&
            _islandMode.value != IslandMode.COMPACT &&
            _activeTab.value == IslandTab.NOTE &&
            _settings.value.essentialBridgeEnabled
    }

    fun swapBubble() {
        _swappedBubble.value = !_swappedBubble.value
    }

    fun refreshDockApps() {
        val ctx = appContext ?: return
        val s = _settings.value
        if (!s.appDockEnabled) {
            _dockApps.value = emptyList()
            return
        }
        scope.launch {
            _dockApps.value = AppDockManager.loadDockApps(
                context = ctx,
                source = s.appDockSource,
                pinnedPackages = s.pinnedPackages
            )
        }
    }

    // --- Persisted mutations ---

    fun updateConfig(transform: (PillConfig) -> PillConfig) {
        _config.value = transform(_config.value).normalized()
        scope.launch { pillConfigRepo?.updateConfig(transform) }
    }

    fun resetConfigToDefaults() {
        val keepEnabled = _config.value.overlayEnabled
        _config.value = PillConfig(overlayEnabled = keepEnabled)
        scope.launch { pillConfigRepo?.resetToDefaults() }
    }

    fun updateSettings(transform: (ModuleSettings) -> ModuleSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        appContext?.let { applyLiveModuleToggles(it, next) }
        if (next.appDockEnabled) {
            refreshDockApps()
        } else {
            _dockApps.value = emptyList()
        }
        scope.launch { moduleSettingsRepo?.update(transform) }
    }

    fun addReminder(text: String, sharedToEssential: Boolean = false) {
        scope.launch { reminderRepo?.addReminder(text, sharedToEssential = sharedToEssential) }
    }

    fun deleteReminder(id: String) {
        scope.launch { reminderRepo?.deleteReminder(id) }
    }

    /**
     * Pure helper determining whether the overlay window should currently accept IME focus.
     */
    fun shouldAllowKeyboardFocus(
        mode: IslandMode,
        activeTab: IslandTab,
        noteFocused: Boolean,
        essentialBridgeEnabled: Boolean
    ): Boolean {
        return mode != IslandMode.COMPACT &&
            activeTab == IslandTab.NOTE &&
            noteFocused &&
            essentialBridgeEnabled
    }
}
