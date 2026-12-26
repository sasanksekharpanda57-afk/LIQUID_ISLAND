package com.liquidisland.app.ui.setup

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import com.liquidisland.app.data.IslandStateHolder
import com.liquidisland.app.data.MediaPillState
import com.liquidisland.app.data.MediaSessionRepository
import com.liquidisland.app.service.OverlayForegroundService
import com.liquidisland.app.util.PermissionStatus
import com.liquidisland.app.util.PermissionUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ViewModel for Setup Wizard delegating live media state directly to [IslandStateHolder].
 */
class SetupViewModel(application: Application) : AndroidViewModel(application) {

    private val _permissionStatus = MutableStateFlow(PermissionUtils.getStatus(application))
    val permissionStatus: StateFlow<PermissionStatus> = _permissionStatus.asStateFlow()

    val isServiceRunning: StateFlow<Boolean> = OverlayForegroundService.isRunning
    val serviceError: StateFlow<String?> = OverlayForegroundService.lastError
    val mediaState: StateFlow<MediaPillState> = IslandStateHolder.mediaState
    val listenerConnected: StateFlow<Boolean> = IslandStateHolder.listenerConnected

    fun refreshPermissions() {
        _permissionStatus.value = PermissionUtils.getStatus(getApplication())
        if (_permissionStatus.value.notificationAccessGranted) {
            MediaSessionRepository.refreshActiveSessions()
        }
    }

    fun startOverlay(context: Context) {
        val started = OverlayForegroundService.start(context)
        if (!started) {
            refreshPermissions()
        }
    }

    fun stopOverlay(context: Context) {
        OverlayForegroundService.stop(context)
    }

    fun onPlayPause(context: Context) = MediaSessionRepository.onPlayPauseClicked(context)
    fun onNext(context: Context) = MediaSessionRepository.onNextClicked(context)
    fun onPrevious(context: Context) = MediaSessionRepository.onPreviousClicked(context)
    fun onOpenMediaApp(context: Context) = MediaSessionRepository.openActiveApp(context)
    fun onUnpinMedia() = MediaSessionRepository.unpinCachedMedia()
}
