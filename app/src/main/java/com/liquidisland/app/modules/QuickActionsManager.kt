package com.liquidisland.app.modules

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import com.liquidisland.app.data.EdgeSwipeMode
import com.liquidisland.app.util.MediaKeyDispatcher
import com.liquidisland.app.util.PermissionUtils
import com.liquidisland.app.util.SafeLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class ScrubHudState(
    val visible: Boolean = false,
    val mode: EdgeSwipeMode = EdgeSwipeMode.NONE,
    val percent: Int = 0,
    val permissionNeeded: Boolean = false
)

data class UpiPreset(
    val label: String,
    val packageName: String
)

/**
 * Handles instant UPI / QR scanner launches and smooth edge-swipe Brightness / Volume scrubbing.
 */
object QuickActionsManager {
    private const val TAG = "QuickActions"

    val KNOWN_UPI_PRESETS = listOf(
        UpiPreset("GPay", "com.google.android.apps.nbu.paisa.user"),
        UpiPreset("PhonePe", "com.phonepe.app"),
        UpiPreset("Paytm", "net.one97.paytm"),
        UpiPreset("BHIM", "in.org.npci.upiapp")
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var hideHudJob: Job? = null

    private val _scrubHud = MutableStateFlow(ScrubHudState())
    val scrubHud: StateFlow<ScrubHudState> = _scrubHud.asStateFlow()

    fun getInstalledUpiPresets(context: Context): List<UpiPreset> {
        val pm = context.packageManager
        return KNOWN_UPI_PRESETS.filter { preset ->
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(preset.packageName, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(preset.packageName, 0)
                }
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    fun resolveUpiPackage(context: Context, configuredPkg: String): String? {
        if (configuredPkg.isNotBlank()) return configuredPkg
        return getInstalledUpiPresets(context).firstOrNull()?.packageName
    }

    fun launchUpiApp(context: Context, configuredPkg: String): Boolean {
        val target = resolveUpiPackage(context, configuredPkg) ?: return false
        return MediaKeyDispatcher.launchAppMainIntent(context, target)
    }

    fun readVolumePercent(context: Context): Int {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            ((current.toFloat() / max) * 100f).roundToInt().coerceIn(0, 100)
        } catch (_: Throwable) {
            0
        }
    }

    fun readBrightnessPercent(context: Context): Int {
        return try {
            val current = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            ((current.toFloat() / 255f) * 100f).roundToInt().coerceIn(0, 100)
        } catch (_: Throwable) {
            50
        }
    }

    fun scrub(context: Context, mode: EdgeSwipeMode, deltaFraction: Float) {
        when (mode) {
            EdgeSwipeMode.VOLUME -> scrubVolume(context, deltaFraction)
            EdgeSwipeMode.BRIGHTNESS -> scrubBrightness(context, deltaFraction)
            EdgeSwipeMode.NONE -> return
        }
    }

    private fun scrubVolume(context: Context, deltaFraction: Float) {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val deltaSteps = (deltaFraction * max).roundToInt()
            val target = if (deltaSteps != 0) {
                (current + deltaSteps).coerceIn(0, max)
            } else {
                current
            }
            if (target != current) {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            }
            val pct = ((target.toFloat() / max) * 100f).roundToInt().coerceIn(0, 100)
            showHud(EdgeSwipeMode.VOLUME, pct, permissionNeeded = false)
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed scrubbing media volume", t)
        }
    }

    private fun scrubBrightness(context: Context, deltaFraction: Float) {
        if (!PermissionUtils.hasWriteSettingsPermission(context)) {
            showHud(EdgeSwipeMode.BRIGHTNESS, readBrightnessPercent(context), permissionNeeded = true)
            return
        }
        try {
            val current = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            val delta = (deltaFraction * 255f).roundToInt()
            val target = (current + delta).coerceIn(5, 255)
            // Switch out of automatic brightness only if user actively scrubs.
            runCatching {
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
            }
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, target)
            val pct = ((target.toFloat() / 255f) * 100f).roundToInt().coerceIn(0, 100)
            showHud(EdgeSwipeMode.BRIGHTNESS, pct, permissionNeeded = false)
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed scrubbing screen brightness", t)
        }
    }

    private fun showHud(mode: EdgeSwipeMode, percent: Int, permissionNeeded: Boolean) {
        _scrubHud.value = ScrubHudState(
            visible = true,
            mode = mode,
            percent = percent,
            permissionNeeded = permissionNeeded
        )
        hideHudJob?.cancel()
        hideHudJob = scope.launch {
            delay(1400L)
            _scrubHud.value = _scrubHud.value.copy(visible = false)
        }
    }
}
