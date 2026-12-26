package com.liquidisland.app.ui.calibrator

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.liquidisland.app.data.IslandStateHolder
import com.liquidisland.app.data.ModuleSettings
import com.liquidisland.app.data.PillConfig
import com.liquidisland.app.service.OverlayForegroundService
import kotlinx.coroutines.flow.StateFlow

/**
 * Thin ViewModel delegating directly to the process-wide [IslandStateHolder] singleton
 * so slider changes instantaneously update the real WindowManager system overlay.
 */
class CalibratorViewModel(application: Application) : AndroidViewModel(application) {

    val pillConfig: StateFlow<PillConfig> = IslandStateHolder.config
    val moduleSettings: StateFlow<ModuleSettings> = IslandStateHolder.settings
    val isServiceRunning: StateFlow<Boolean> = OverlayForegroundService.isRunning

    fun setXOffset(value: Float) = IslandStateHolder.updateConfig { it.copy(xOffsetDp = value) }
    fun setYOffset(value: Float) = IslandStateHolder.updateConfig { it.copy(yOffsetDp = value) }
    fun setWidth(value: Float) = IslandStateHolder.updateConfig { it.copy(widthDp = value) }
    fun setHeight(value: Float) = IslandStateHolder.updateConfig { it.copy(heightDp = value) }
    fun setCornerRadius(value: Float) = IslandStateHolder.updateConfig { it.copy(cornerRadiusDp = value) }
    fun setOverlayEnabled(enabled: Boolean) = IslandStateHolder.updateConfig { it.copy(overlayEnabled = enabled) }
    fun resetToDefaults() = IslandStateHolder.resetConfigToDefaults()
}
