package com.liquidisland.app.ui.setup

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import com.liquidisland.app.data.IslandStateHolder
import com.liquidisland.app.data.MediaPillState
import com.liquidisland.app.data.MediaSessionRepository
import com.liquidisland.app.service.IslandOverlayController
import com.liquidisland.app.util.PermissionStatus
import com.liquidisland.app.util.PermissionUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ViewModel for Setup Wizard delegating live media and overlay controller state
 * directly to [IslandStateHolder] and [IslandOverlayController] (no Foreground Service).
 */
class SetupViewModel(application: Application) : AndroidViewModel(application) {

    private val _permissionStatus = MutableStateFlow(PermissionUtils.getStatus(application))
    val permissionStatus: StateFlow<PermissionStatus> = _permissionStatus.asStateFlow()

    val isServiceRunning: StateFlow<Boolean> = IslandOverlayController.isRunning
    val serviceError: StateFlow<String?> = IslandOverlayController.lastError
    val mediaState: StateFlow<MediaPillState> = IslandStateHolder.mediaState
    val listenerConnected: StateFlow<Boolean> = IslandStateHolder.listenerConnected

    fun refreshPermissions() {
        val app = getApplication<Application>()
        _permissionStatus.value = PermissionUtils.getStatus(app)
        if (_permissionStatus.value.notificationAccessGranted) {
            MediaSessionRepository.refreshActiveSessions()
        }
        IslandOverlayController.syncWithPermissions(app)
    }

    fun startOverlay(context: Context) {
        val started = IslandOverlayController.start(context)
        if (!started) {
            refreshPermissions()
        }
    }

    fun stopOverlay(context: Context) {
        IslandOverlayController.stop(context)
    }

    fun onPlayPause(context: Context) = MediaSessionRepository.onPlayPauseClicked(context)
    fun onNext(context: Context) = MediaSessionRepository.onNextClicked(context)
    fun onPrevious(context: Context) = MediaSessionRepository.onPreviousClicked(context)
    fun onOpenMediaApp(context: Context) = MediaSessionRepository.openActiveApp(context)
    fun onUnpinMedia() = MediaSessionRepository.unpinCachedMedia()
}
