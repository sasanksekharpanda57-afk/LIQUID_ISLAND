package com.liquidisland.app.ui.modules

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.liquidisland.app.data.AppDockSource
import com.liquidisland.app.data.DoubleTapAction
import com.liquidisland.app.data.EdgeSwipeMode
import com.liquidisland.app.data.IslandStateHolder
import com.liquidisland.app.data.ModuleSettings
import com.liquidisland.app.data.QuickReminder
import com.liquidisland.app.data.VisualMode
import com.liquidisland.app.modules.AppDockManager
import com.liquidisland.app.modules.DockAppInfo
import com.liquidisland.app.util.PermissionStatus
import com.liquidisland.app.util.PermissionUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Thin ViewModel delegating all settings and reminders to the process-wide [IslandStateHolder]
 * singleton so toggling any module or Visual Mode immediately updates the real system overlay.
 */
class ModulesViewModel(application: Application) : AndroidViewModel(application) {

    val settings: StateFlow<ModuleSettings> = IslandStateHolder.settings
    val reminders: StateFlow<List<QuickReminder>> = IslandStateHolder.reminders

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
        IslandStateHolder.updateSettings(transform)
    }

    fun setVisualMode(mode: VisualMode) = updateSettings { it.copy(visualMode = mode) }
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

    fun addReminder(text: String) = IslandStateHolder.addReminder(text)
    fun deleteReminder(id: String) = IslandStateHolder.deleteReminder(id)
}
