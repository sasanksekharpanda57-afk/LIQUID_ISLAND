package com.liquidisland.app.ui.calibrator

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.liquidisland.app.LiquidIslandApp
import com.liquidisland.app.data.PillConfig
import com.liquidisland.app.service.OverlayForegroundService
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel for the Cutout Calibrator screen backed by Preferences DataStore.
 */
class CalibratorViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as LiquidIslandApp).pillConfigRepository

    val pillConfig: StateFlow<PillConfig> = repository.configFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PillConfig()
    )

    val isServiceRunning: StateFlow<Boolean> = OverlayForegroundService.isRunning

    fun setXOffset(value: Float) {
        viewModelScope.launch { repository.setXOffset(value) }
    }

    fun setYOffset(value: Float) {
        viewModelScope.launch { repository.setYOffset(value) }
    }

    fun setWidth(value: Float) {
        viewModelScope.launch { repository.setWidth(value) }
    }

    fun setHeight(value: Float) {
        viewModelScope.launch { repository.setHeight(value) }
    }

    fun setCornerRadius(value: Float) {
        viewModelScope.launch { repository.setCornerRadius(value) }
    }

    fun setOverlayEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setOverlayEnabled(enabled) }
    }

    fun resetToDefaults() {
        viewModelScope.launch { repository.resetToDefaults() }
    }
}
