package com.liquidisland.app.modules

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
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

enum class SystemBannerKind {
    NONE,
    BLUETOOTH,
    HOTSPOT,
    CHARGING
}

data class SystemBannerState(
    val kind: SystemBannerKind = SystemBannerKind.NONE,
    val title: String = "",
    val subtitle: String = "",
    val batteryPercent: Int? = null,
    val isCharging: Boolean = false
) {
    val isActive: Boolean get() = kind != SystemBannerKind.NONE
}

/**
 * Monitors Bluetooth ACL connections (with safe battery level lookup),
 * Wi-Fi Hotspot enable pulses, and charging plug-in battery rings.
 */
object SystemEventsMonitor {
    private const val TAG = "SystemEvents"
    private const val ACTION_WIFI_AP_STATE_CHANGED = "android.net.wifi.WIFI_AP_STATE_CHANGED"
    private const val WIFI_AP_STATE_ENABLED = 13
    private const val BANNER_DURATION_MS = 4_500L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var dismissJob: Job? = null

    private val _bannerState = MutableStateFlow(SystemBannerState())
    val bannerState: StateFlow<SystemBannerState> = _bannerState.asStateFlow()

    private val _isCharging = MutableStateFlow(false)
    val isCharging: StateFlow<Boolean> = _isCharging.asStateFlow()

    private val _batteryPercent = MutableStateFlow(100)
    val batteryPercent: StateFlow<Int> = _batteryPercent.asStateFlow()

    @Volatile
    var bluetoothEnabled = true

    @Volatile
    var hotspotEnabled = true

    @Volatile
    var chargingEnabled = true

    private var registered = false
    private var appContext: Context? = null
    private var lastHotspotState = -1

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (context == null || intent == null) return
            try {
                when (intent.action) {
                    BluetoothDevice.ACTION_ACL_CONNECTED -> {
                        if (bluetoothEnabled) handleBluetoothConnected(context, intent)
                    }

                    ACTION_WIFI_AP_STATE_CHANGED -> {
                        if (hotspotEnabled) handleHotspotStateChanged(intent)
                    }

                    Intent.ACTION_POWER_CONNECTED -> {
                        _isCharging.value = true
                        refreshBatteryFromSticky(context)
                        if (chargingEnabled) {
                            showBanner(
                                SystemBannerState(
                                    kind = SystemBannerKind.CHARGING,
                                    title = "Charging",
                                    subtitle = "${_batteryPercent.value}% connected",
                                    batteryPercent = _batteryPercent.value,
                                    isCharging = true
                                )
                            )
                        }
                    }

                    Intent.ACTION_POWER_DISCONNECTED -> {
                        _isCharging.value = false
                        if (_bannerState.value.kind == SystemBannerKind.CHARGING) {
                            dismissBanner()
                        }
                    }

                    Intent.ACTION_BATTERY_CHANGED -> {
                        parseBatteryIntent(intent)
                    }
                }
            } catch (t: Throwable) {
                SafeLog.w(TAG, "Error processing system broadcast ${intent.action}", t)
            }
        }
    }

    fun start(context: Context) {
        appContext = context.applicationContext
        if (registered) return
        try {
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(ACTION_WIFI_AP_STATE_CHANGED)
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
                addAction(Intent.ACTION_BATTERY_CHANGED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.applicationContext.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.applicationContext.registerReceiver(receiver, filter)
            }
            registered = true
            refreshBatteryFromSticky(context.applicationContext)
            SafeLog.d(TAG, "SystemEventsMonitor registered")
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed registering SystemEventsMonitor receiver", t)
        }
    }

    fun stop() {
        val ctx = appContext
        if (registered && ctx != null) {
            try {
                ctx.unregisterReceiver(receiver)
            } catch (_: Throwable) {
            }
        }
        registered = false
        dismissJob?.cancel()
    }

    fun dismissBanner() {
        dismissJob?.cancel()
        _bannerState.value = SystemBannerState()
    }

    private fun handleBluetoothConnected(context: Context, intent: Intent) {
        val device = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
        } catch (_: Throwable) {
            null
        } ?: return

        val hasBtPerm = PermissionUtils.hasBluetoothConnectPermission(context)
        val deviceName = if (hasBtPerm) {
            runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Bluetooth Device"
        } else {
            "Bluetooth Connected"
        }
        val battery = if (hasBtPerm) readBluetoothBatterySafely(device) else null

        showBanner(
            SystemBannerState(
                kind = SystemBannerKind.BLUETOOTH,
                title = deviceName,
                subtitle = if (battery != null) "Connected • $battery%" else "Connected",
                batteryPercent = battery,
                isCharging = false
            )
        )
    }

    private fun readBluetoothBatterySafely(device: BluetoothDevice): Int? {
        return try {
            val method = device.javaClass.getMethod("getBatteryLevel")
            val value = method.invoke(device) as? Int ?: return null
            if (value in 0..100) value else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun handleHotspotStateChanged(intent: Intent) {
        val state = intent.getIntExtra("wifi_state", -1)
        if (state == lastHotspotState) return
        lastHotspotState = state
        if (state == WIFI_AP_STATE_ENABLED) {
            showBanner(
                SystemBannerState(
                    kind = SystemBannerKind.HOTSPOT,
                    title = "Hotspot Active",
                    subtitle = "Wi-Fi tethering turned on"
                )
            )
        }
    }

    private fun refreshBatteryFromSticky(context: Context) {
        try {
            val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (sticky != null) parseBatteryIntent(sticky)
        } catch (_: Throwable) {
        }
    }

    private fun parseBatteryIntent(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level >= 0 && scale > 0) {
            _batteryPercent.value = ((level.toFloat() / scale.toFloat()) * 100f).toInt().coerceIn(0, 100)
        }
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        _isCharging.value = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun showBanner(state: SystemBannerState) {
        _bannerState.value = state
        dismissJob?.cancel()
        dismissJob = scope.launch {
            delay(BANNER_DURATION_MS)
            _bannerState.value = SystemBannerState()
        }
    }
}
