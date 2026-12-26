package com.liquidisland.app.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.liquidisland.app.service.IslandNotificationListenerService

/**
 * Snapshot of core (Phase 1) and optional (Phase 2) permissions.
 */
data class PermissionStatus(
    val overlayGranted: Boolean = false,
    val notificationAccessGranted: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val postNotificationsGranted: Boolean = true,
    val mediaImagesGranted: Boolean = false,
    val bluetoothConnectGranted: Boolean = false,
    val usageStatsGranted: Boolean = false,
    val writeSettingsGranted: Boolean = false
) {
    val allCoreGranted: Boolean
        get() = overlayGranted && notificationAccessGranted && batteryOptimizationIgnored
}

object PermissionUtils {
    private const val TAG = "PermissionUtils"

    fun getStatus(context: Context): PermissionStatus = PermissionStatus(
        overlayGranted = hasOverlayPermission(context),
        notificationAccessGranted = hasNotificationListenerPermission(context),
        batteryOptimizationIgnored = isIgnoringBatteryOptimizations(context),
        postNotificationsGranted = hasPostNotificationsPermission(context),
        mediaImagesGranted = hasMediaImagesPermission(context),
        bluetoothConnectGranted = hasBluetoothConnectPermission(context),
        usageStatsGranted = hasUsageStatsPermission(context),
        writeSettingsGranted = hasWriteSettingsPermission(context)
    )

    fun hasOverlayPermission(context: Context): Boolean {
        return try {
            Settings.canDrawOverlays(context)
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed checking overlay permission", t)
            false
        }
    }

    fun hasNotificationListenerPermission(context: Context): Boolean {
        return try {
            val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
            if (enabledPackages.contains(context.packageName)) return true

            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val target = ComponentName(context, IslandNotificationListenerService::class.java)
                .flattenToString()
            flat.split(":").any { it.equals(target, ignoreCase = true) }
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed checking notification listener permission", t)
            false
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
            pm.isIgnoringBatteryOptimizations(context.packageName)
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed checking battery optimization exemption", t)
            false
        }
    }

    fun hasPostNotificationsPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return checkRuntime(context, Manifest.permission.POST_NOTIFICATIONS)
    }

    fun mediaImagesPermissionName(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    fun hasMediaImagesPermission(context: Context): Boolean {
        return checkRuntime(context, mediaImagesPermissionName())
    }

    fun hasBluetoothConnectPermission(context: Context): Boolean {
        return checkRuntime(context, Manifest.permission.BLUETOOTH_CONNECT)
    }

    fun hasUsageStatsPermission(context: Context): Boolean {
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            val mode = appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
            mode == AppOpsManager.MODE_ALLOWED
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed checking usage stats permission", t)
            false
        }
    }

    fun hasWriteSettingsPermission(context: Context): Boolean {
        return try {
            Settings.System.canWrite(context)
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed checking WRITE_SETTINGS permission", t)
            false
        }
    }

    fun openOverlaySettings(context: Context) {
        val primary = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val fallback = createAppInfoIntent(context)
        launchSafely(context, primary, fallback)
    }

    fun openNotificationListenerSettings(context: Context) {
        val primary = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val fallback = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        launchSafely(context, primary, fallback)
    }

    @SuppressLint("BatteryLife")
    fun openBatteryOptimizationSettings(context: Context) {
        val primary = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        launchSafely(context, primary, fallback)
    }

    fun openUsageAccessSettings(context: Context) {
        val primary = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val fallback = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        launchSafely(context, primary, fallback)
    }

    fun openWriteSettings(context: Context) {
        val primary = Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val fallback = createAppInfoIntent(context)
        launchSafely(context, primary, fallback)
    }

    /**
     * Opens the app's system info page so sideloaded APK users on Android 13+ can tap
     * the top-right overflow menu (⋮) -> "Allow restricted settings".
     */
    fun openAppInfoSettings(context: Context) {
        val primary = createAppInfoIntent(context)
        val fallback = Intent(Settings.ACTION_APPLICATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        launchSafely(context, primary, fallback)
    }

    fun isAndroid13OrHigher(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    private fun checkRuntime(context: Context, permission: String): Boolean {
        return try {
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed checking permission $permission", t)
            false
        }
    }

    private fun createAppInfoIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun launchSafely(context: Context, primary: Intent, fallback: Intent?) {
        try {
            context.startActivity(primary)
        } catch (primaryError: Throwable) {
            SafeLog.w(TAG, "Primary settings intent failed, attempting fallback", primaryError)
            if (fallback != null) {
                try {
                    context.startActivity(fallback)
                } catch (fallbackError: Throwable) {
                    SafeLog.e(TAG, "Fallback settings intent also failed", fallbackError)
                }
            }
        }
    }
}
