package com.liquidisland.app.modules

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import com.liquidisland.app.util.SafeLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class FlashlightState(
    val available: Boolean = false,
    val isOn: Boolean = false,
    val supportsStrengthSlider: Boolean = false,
    val maxLevel: Int = 1,
    val currentLevel: Int = 1
)

/**
 * Hardware-safe Camera2 torch controller supporting Android 13+ variable torch
 * brightness (FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) when supported by the device.
 */
object FlashlightManager {
    private const val TAG = "FlashlightManager"

    private val _state = MutableStateFlow(FlashlightState())
    val state: StateFlow<FlashlightState> = _state.asStateFlow()

    private var cameraManager: CameraManager? = null
    private var torchCameraId: String? = null
    private var initialized = false

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchCameraId) {
                _state.value = _state.value.copy(isOn = enabled)
            }
        }

        override fun onTorchStrengthLevelChanged(cameraId: String, newStrengthLevel: Int) {
            if (cameraId == torchCameraId) {
                val max = _state.value.maxLevel.coerceAtLeast(1)
                _state.value = _state.value.copy(currentLevel = newStrengthLevel.coerceIn(1, max))
            }
        }
    }

    fun init(context: Context) {
        if (initialized) return
        try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
            cameraManager = cm

            var foundId: String? = null
            var maxStrength = 1

            for (id in cm.cameraIdList) {
                val chars = runCatching { cm.getCameraCharacteristics(id) }.getOrNull() ?: continue
                val hasFlash = runCatching {
                    chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }.getOrDefault(false)
                val facing = runCatching {
                    chars.get(CameraCharacteristics.LENS_FACING)
                }.getOrNull()
                if (hasFlash && (facing == CameraCharacteristics.LENS_FACING_BACK || foundId == null)) {
                    foundId = id
                    maxStrength = readMaxStrengthSafely(chars)
                    if (facing == CameraCharacteristics.LENS_FACING_BACK) break
                }
            }

            torchCameraId = foundId
            val supportsSlider = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && maxStrength > 1
            _state.value = FlashlightState(
                available = foundId != null,
                isOn = false,
                supportsStrengthSlider = supportsSlider,
                maxLevel = maxStrength.coerceAtLeast(1),
                currentLevel = maxStrength.coerceAtLeast(1)
            )

            cm.registerTorchCallback(torchCallback, null)
            initialized = true
            SafeLog.d(TAG, "Torch ready id=$foundId maxStrength=$maxStrength slider=$supportsSlider")
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed initializing FlashlightManager", t)
        }
    }

    private fun readMaxStrengthSafely(chars: CameraCharacteristics): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return 1
        return try {
            chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
        } catch (t: Throwable) {
            SafeLog.w(TAG, "FLASH_INFO_STRENGTH_MAXIMUM_LEVEL unavailable", t)
            1
        }
    }

    fun toggle(context: Context) {
        init(context)
        val current = _state.value
        setEnabled(context, !current.isOn, current.currentLevel)
    }

    fun setEnabled(context: Context, enable: Boolean, level: Int = _state.value.currentLevel) {
        init(context)
        val cm = cameraManager ?: return
        val id = torchCameraId ?: return
        val max = _state.value.maxLevel.coerceAtLeast(1)
        val clampedLevel = level.coerceIn(1, max)

        try {
            if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && _state.value.supportsStrengthSlider) {
                cm.turnOnTorchWithStrengthLevel(id, clampedLevel)
                _state.value = _state.value.copy(isOn = true, currentLevel = clampedLevel)
            } else {
                cm.setTorchMode(id, enable)
                _state.value = _state.value.copy(isOn = enable)
            }
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Torch toggle failed, attempting fallback setTorchMode", t)
            runCatching {
                cm.setTorchMode(id, enable)
                _state.value = _state.value.copy(isOn = enable)
            }
        }
    }

    fun setStrengthLevel(context: Context, level: Int) {
        init(context)
        val max = _state.value.maxLevel.coerceAtLeast(1)
        val clamped = level.coerceIn(1, max)
        _state.value = _state.value.copy(currentLevel = clamped)
        if (_state.value.isOn) {
            setEnabled(context, true, clamped)
        }
    }

    fun release() {
        try {
            cameraManager?.unregisterTorchCallback(torchCallback)
        } catch (_: Throwable) {
        }
        initialized = false
    }
}
