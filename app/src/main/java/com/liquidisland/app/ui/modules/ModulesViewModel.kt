package com.liquidisland.app.ui.modules

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.liquidisland.app.LiquidIslandApp
import com.liquidisland.app.data.AppDockSource
import com.liquidisland.app.data.DoubleTapAction
import com.liquidisland.app.data.EdgeSwipeMode
import com.liquidisland.app.data.ModuleSettings
import com.liquidisland.app.data.QuickReminder
import com.liquidisland.app.modules.AppDockManager
import com.liquidisland.app.modules.DockAppInfo
import com.liquidisland.app.util.PermissionStatus
import com.liquidisland.app.util.PermissionUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel backing the Phase 2 Modules & Settings screen with individual ON/OFF toggles,
 * gesture configuration, UPI app picker, App Dock pinned app picker, and saved reminders.
 */
class ModulesViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as LiquidIslandApp
    private val settingsRepo = app.moduleSettingsRepository
    private val reminderRepo = app.reminderRepository

    val settings: StateFlow<ModuleSettings> = settingsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ModuleSettings()
    )

    val reminders: StateFlow<List<QuickReminder>> = reminderRepo.remindersFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val _permissions = MutableStateFlow(PermissionUtils.getStatus(application))
    val permissions: StateFlow<PermissionStatus> = _permissions.asStateFlow()

    private val _installedApps = MutableStateFlow<List<DockAppInfo>>(emptyList())
    val installedApps: StateFlow<List<DockAppInfo>> = _installedApps.asStateFlow()

    fun refreshPermissions() {
        _permissions.value = PermissionUtils.getStatus(getApplication())
    }

    fun loadInstalledAppsIfNeeded() {
        if (_installedApps.value.isNotEmpty()) return
        viewModelScope.launch {
            _installedApps.value = AppDockManager.loadInstalledApps(getApplication())
        }
    }

    fun updateSettings(transform: (ModuleSettings) -> ModuleSettings) {
        viewModelScope.launch { settingsRepo.update(transform) }
    }

    fun setVisualMode(mode: com.liquidisland.app.data.VisualMode) = updateSettings { it.copy(visualMode = mode) }
    fun setDoubleTapAction(action: DoubleTapAction) = updateSettings { it.copy(doubleTapAction = action) }
    fun setEdgeSwipeLeft(mode: EdgeSwipeMode) = updateSettings { it.copy(edgeSwipeLeftMode = mode) }
    fun setEdgeSwipeRight(mode: EdgeSwipeMode) = updateSettings { it.copy(edgeSwipeRightMode = mode) }
    fun setAppDockSource(source: AppDockSource) = updateSettings { it.copy(appDockSource = source) }
    fun setUpiPackage(pkg: String) = updateSettings { it.copy(upiPackageName = pkg) }

    fun togglePinnedPackage(pkg: String) {
        updateSettings { current ->
            val updated = if (pkg in current.pinnedPackages) {
                current.pinnedPackages - pkg
            } else {
                (current.pinnedPackages + pkg).take(6)
            }
            current.copy(pinnedPackages = updated)
        }
    }

    fun addReminder(text: String) {
        viewModelScope.launch { reminderRepo.addReminder(text) }
    }

    fun deleteReminder(id: String) {
        viewModelScope.launch { reminderRepo.deleteReminder(id) }
    }
}
