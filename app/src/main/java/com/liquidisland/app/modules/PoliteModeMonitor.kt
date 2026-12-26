package com.liquidisland.app.modules

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Build
import com.liquidisland.app.util.SafeLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Polite Mode:
 * - Tracks device lock state (KeyguardManager) so private text (OTP, reminders, clipboard)
 *   is masked while locked.
 * - Tracks fullscreen landscape orientation so the pill smoothly auto-hides during
 *   landscape videos and games.
 */
object PoliteModeMonitor {
    private const val TAG = "PoliteMode"

    private val _isDeviceLocked = MutableStateFlow(false)
    val isDeviceLocked: StateFlow<Boolean> = _isDeviceLocked.asStateFlow()

    private val _isLandscape = MutableStateFlow(false)
    val isLandscape: StateFlow<Boolean> = _isLandscape.asStateFlow()

    private val _isScreenOn = MutableStateFlow(true)
    val isScreenOn: StateFlow<Boolean> = _isScreenOn.asStateFlow()

    private var registered = false
    private var appContext: Context? = null

    private val lockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (context == null || intent == null) return
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    _isScreenOn.value = false
                    GyroSpecularSensor.unregisterSafely()
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    _isScreenOn.value = true
                }
            }
            refreshLockState(context)
        }
    }

    fun start(context: Context) {
        appContext = context.applicationContext
        refreshLockState(context.applicationContext)
        _isScreenOn.value = runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            pm?.isInteractive != false
        }.getOrDefault(true)
        updateConfiguration(context.resources.configuration)
        if (registered) return
        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.applicationContext.registerReceiver(lockReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.applicationContext.registerReceiver(lockReceiver, filter)
            }
            registered = true
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed registering lock state receiver", t)
        }
    }

    fun stop() {
        val ctx = appContext
        if (registered && ctx != null) {
            try {
                ctx.unregisterReceiver(lockReceiver)
            } catch (_: Throwable) {
            }
        }
        registered = false
    }

    fun refreshLockState(context: Context) {
        _isDeviceLocked.value = try {
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.isKeyguardLocked == true
        } catch (_: Throwable) {
            false
        }
    }

    fun updateConfiguration(configuration: Configuration?) {
        if (configuration == null) return
        _isLandscape.value = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }

    fun shouldAutoHide(politeModeEnabled: Boolean): Boolean {
        return politeModeEnabled && _isLandscape.value
    }

    fun maskIfLocked(
        raw: String,
        politeModeEnabled: Boolean,
        lockedPlaceholder: String = "Unlock to view private info"
    ): String {
        return if (politeModeEnabled && _isDeviceLocked.value) lockedPlaceholder else raw
    }
}
