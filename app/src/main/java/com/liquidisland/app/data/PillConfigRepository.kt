package com.liquidisland.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.liquidisland.app.util.SafeLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.pillConfigDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pill_calibration_prefs"
)

/**
 * Preferences DataStore repository backing the live Cutout Calibrator.
 */
class PillConfigRepository(private val context: Context) {

    private object Keys {
        val X_OFFSET_DP = floatPreferencesKey("x_offset_dp")
        val Y_OFFSET_DP = floatPreferencesKey("y_offset_dp")
        val WIDTH_DP = floatPreferencesKey("width_dp")
        val HEIGHT_DP = floatPreferencesKey("height_dp")
        val CORNER_RADIUS_DP = floatPreferencesKey("corner_radius_dp")
        val OVERLAY_ENABLED = booleanPreferencesKey("overlay_enabled")
    }

    val configFlow: Flow<PillConfig> = context.pillConfigDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                SafeLog.w(TAG, "DataStore read failed, emitting defaults", exception)
                emit(emptyPreferences())
            } else {
                SafeLog.e(TAG, "Unexpected DataStore error, emitting defaults", exception)
                emit(emptyPreferences())
            }
        }
        .map { prefs ->
            PillConfig(
                xOffsetDp = prefs[Keys.X_OFFSET_DP] ?: PillConfig.DEFAULT_X_OFFSET_DP,
                yOffsetDp = prefs[Keys.Y_OFFSET_DP] ?: PillConfig.DEFAULT_Y_OFFSET_DP,
                widthDp = prefs[Keys.WIDTH_DP] ?: PillConfig.DEFAULT_WIDTH_DP,
                heightDp = prefs[Keys.HEIGHT_DP] ?: PillConfig.DEFAULT_HEIGHT_DP,
                cornerRadiusDp = prefs[Keys.CORNER_RADIUS_DP] ?: PillConfig.DEFAULT_CORNER_RADIUS_DP,
                overlayEnabled = prefs[Keys.OVERLAY_ENABLED] ?: true
            ).normalized()
        }

    suspend fun updateConfig(transform: (PillConfig) -> PillConfig) {
        try {
            context.pillConfigDataStore.edit { prefs ->
                val current = PillConfig(
                    xOffsetDp = prefs[Keys.X_OFFSET_DP] ?: PillConfig.DEFAULT_X_OFFSET_DP,
                    yOffsetDp = prefs[Keys.Y_OFFSET_DP] ?: PillConfig.DEFAULT_Y_OFFSET_DP,
                    widthDp = prefs[Keys.WIDTH_DP] ?: PillConfig.DEFAULT_WIDTH_DP,
                    heightDp = prefs[Keys.HEIGHT_DP] ?: PillConfig.DEFAULT_HEIGHT_DP,
                    cornerRadiusDp = prefs[Keys.CORNER_RADIUS_DP] ?: PillConfig.DEFAULT_CORNER_RADIUS_DP,
                    overlayEnabled = prefs[Keys.OVERLAY_ENABLED] ?: true
                ).normalized()

                val updated = transform(current).normalized()
                prefs[Keys.X_OFFSET_DP] = updated.xOffsetDp
                prefs[Keys.Y_OFFSET_DP] = updated.yOffsetDp
                prefs[Keys.WIDTH_DP] = updated.widthDp
                prefs[Keys.HEIGHT_DP] = updated.heightDp
                prefs[Keys.CORNER_RADIUS_DP] = updated.cornerRadiusDp
                prefs[Keys.OVERLAY_ENABLED] = updated.overlayEnabled
            }
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed to persist PillConfig", t)
        }
    }

    suspend fun setXOffset(value: Float) = updateConfig { it.copy(xOffsetDp = value) }
    suspend fun setYOffset(value: Float) = updateConfig { it.copy(yOffsetDp = value) }
    suspend fun setWidth(value: Float) = updateConfig { it.copy(widthDp = value) }
    suspend fun setHeight(value: Float) = updateConfig { it.copy(heightDp = value) }
    suspend fun setCornerRadius(value: Float) = updateConfig { it.copy(cornerRadiusDp = value) }
    suspend fun setOverlayEnabled(enabled: Boolean) = updateConfig { it.copy(overlayEnabled = enabled) }

    suspend fun resetToDefaults() {
        updateConfig { current ->
            PillConfig(overlayEnabled = current.overlayEnabled)
        }
    }

    private companion object {
        const val TAG = "PillConfigRepo"
    }
}
