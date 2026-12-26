package com.liquidisland.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.liquidisland.app.util.SafeLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.moduleSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "module_settings_prefs"
)

/**
 * Preferences DataStore repository storing individual Phase 2 module toggles
 * and configurable gesture / App Dock / UPI preferences.
 */
class ModuleSettingsRepository(private val context: Context) {

    private object Keys {
        val VISUAL_MODE = stringPreferencesKey("mod_visual_mode")
        val SCREENSHOT_SHELF = booleanPreferencesKey("mod_screenshot_shelf")
        val CLIPBOARD_CATCHER = booleanPreferencesKey("mod_clipboard_catcher")
        val ESSENTIAL_BRIDGE = booleanPreferencesKey("mod_essential_bridge")
        val APP_DOCK = booleanPreferencesKey("mod_app_dock")
        val APP_DOCK_SOURCE = stringPreferencesKey("mod_app_dock_source")
        val PINNED_PACKAGES = stringPreferencesKey("mod_pinned_packages")
        val EDGE_SWIPE_SCRUB = booleanPreferencesKey("mod_edge_swipe_scrub")
        val EDGE_SWIPE_LEFT = stringPreferencesKey("mod_edge_swipe_left")
        val EDGE_SWIPE_RIGHT = stringPreferencesKey("mod_edge_swipe_right")
        val DOUBLE_TAP_ACTION = stringPreferencesKey("mod_double_tap_action")
        val UPI_LAUNCHER = booleanPreferencesKey("mod_upi_launcher")
        val UPI_PACKAGE = stringPreferencesKey("mod_upi_package")
        val FLASHLIGHT_CARD = booleanPreferencesKey("mod_flashlight_card")
        val BLUETOOTH_ANIM = booleanPreferencesKey("mod_bluetooth_anim")
        val HOTSPOT_ANIM = booleanPreferencesKey("mod_hotspot_anim")
        val CHARGING_ANIM = booleanPreferencesKey("mod_charging_anim")
        val OTP_CATCHER = booleanPreferencesKey("mod_otp_catcher")
        val DOWNLOAD_PROGRESS = booleanPreferencesKey("mod_download_progress")
        val TIMER = booleanPreferencesKey("mod_timer")
        val SPLIT_PILL = booleanPreferencesKey("mod_split_pill")
        val POLITE_MODE = booleanPreferencesKey("mod_polite_mode")
    }

    val settingsFlow: Flow<ModuleSettings> = context.moduleSettingsDataStore.data
        .catch { error ->
            if (error is IOException) {
                SafeLog.w(TAG, "Module settings read IO error, emitting defaults", error)
            } else {
                SafeLog.e(TAG, "Module settings read error, emitting defaults", error)
            }
            emit(emptyPreferences())
        }
        .map { prefs -> prefs.toModuleSettings() }

    suspend fun update(transform: (ModuleSettings) -> ModuleSettings) {
        try {
            context.moduleSettingsDataStore.edit { prefs ->
                val updated = transform(prefs.toModuleSettings())
                prefs[Keys.VISUAL_MODE] = updated.visualMode.name
                prefs[Keys.SCREENSHOT_SHELF] = updated.screenshotShelfEnabled
                prefs[Keys.CLIPBOARD_CATCHER] = updated.clipboardCatcherEnabled
                prefs[Keys.ESSENTIAL_BRIDGE] = updated.essentialBridgeEnabled
                prefs[Keys.APP_DOCK] = updated.appDockEnabled
                prefs[Keys.APP_DOCK_SOURCE] = updated.appDockSource.name
                prefs[Keys.PINNED_PACKAGES] = updated.pinnedPackages
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(8)
                    .joinToString(",")
                prefs[Keys.EDGE_SWIPE_SCRUB] = updated.edgeSwipeScrubEnabled
                prefs[Keys.EDGE_SWIPE_LEFT] = updated.edgeSwipeLeftMode.name
                prefs[Keys.EDGE_SWIPE_RIGHT] = updated.edgeSwipeRightMode.name
                prefs[Keys.DOUBLE_TAP_ACTION] = updated.doubleTapAction.name
                prefs[Keys.UPI_LAUNCHER] = updated.upiLauncherEnabled
                prefs[Keys.UPI_PACKAGE] = updated.upiPackageName.trim()
                prefs[Keys.FLASHLIGHT_CARD] = updated.flashlightCardEnabled
                prefs[Keys.BLUETOOTH_ANIM] = updated.bluetoothAnimEnabled
                prefs[Keys.HOTSPOT_ANIM] = updated.hotspotAnimEnabled
                prefs[Keys.CHARGING_ANIM] = updated.chargingAnimEnabled
                prefs[Keys.OTP_CATCHER] = updated.otpCatcherEnabled
                prefs[Keys.DOWNLOAD_PROGRESS] = updated.downloadProgressEnabled
                prefs[Keys.TIMER] = updated.timerEnabled
                prefs[Keys.SPLIT_PILL] = updated.splitPillEnabled
                prefs[Keys.POLITE_MODE] = updated.politeModeEnabled
            }
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed persisting ModuleSettings", t)
        }
    }

    private fun Preferences.toModuleSettings(): ModuleSettings {
        val rawPinned = this[Keys.PINNED_PACKAGES].orEmpty()
        val pinned = rawPinned.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        return ModuleSettings(
            visualMode = VisualMode.fromName(this[Keys.VISUAL_MODE]),
            screenshotShelfEnabled = this[Keys.SCREENSHOT_SHELF] ?: true,
            clipboardCatcherEnabled = this[Keys.CLIPBOARD_CATCHER] ?: true,
            essentialBridgeEnabled = this[Keys.ESSENTIAL_BRIDGE] ?: true,
            appDockEnabled = this[Keys.APP_DOCK] ?: true,
            appDockSource = AppDockSource.fromName(this[Keys.APP_DOCK_SOURCE]),
            pinnedPackages = pinned,
            edgeSwipeScrubEnabled = this[Keys.EDGE_SWIPE_SCRUB] ?: true,
            edgeSwipeLeftMode = EdgeSwipeMode.fromName(this[Keys.EDGE_SWIPE_LEFT], EdgeSwipeMode.BRIGHTNESS),
            edgeSwipeRightMode = EdgeSwipeMode.fromName(this[Keys.EDGE_SWIPE_RIGHT], EdgeSwipeMode.VOLUME),
            doubleTapAction = DoubleTapAction.fromName(this[Keys.DOUBLE_TAP_ACTION]),
            upiLauncherEnabled = this[Keys.UPI_LAUNCHER] ?: true,
            upiPackageName = this[Keys.UPI_PACKAGE].orEmpty(),
            flashlightCardEnabled = this[Keys.FLASHLIGHT_CARD] ?: true,
            bluetoothAnimEnabled = this[Keys.BLUETOOTH_ANIM] ?: true,
            hotspotAnimEnabled = this[Keys.HOTSPOT_ANIM] ?: true,
            chargingAnimEnabled = this[Keys.CHARGING_ANIM] ?: true,
            otpCatcherEnabled = this[Keys.OTP_CATCHER] ?: true,
            downloadProgressEnabled = this[Keys.DOWNLOAD_PROGRESS] ?: true,
            timerEnabled = this[Keys.TIMER] ?: true,
            splitPillEnabled = this[Keys.SPLIT_PILL] ?: true,
            politeModeEnabled = this[Keys.POLITE_MODE] ?: true
        )
    }

    private companion object {
        const val TAG = "ModuleSettingsRepo"
    }
}
