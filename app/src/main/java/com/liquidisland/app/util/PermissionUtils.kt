package com.liquidisland.app.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.liquidisland.app.service.IslandNotificationListenerService

/**
 * Snapshot of all permissions required for Phase 1 operation.
 */
data class PermissionStatus(
    val overlayGranted: Boolean = false,
    val notificationAccessGranted: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val postNotificationsGranted: Boolean = true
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
        postNotificationsGranted = hasPostNotificationsPermission(context)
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
        return try {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed checking POST_NOTIFICATIONS permission", t)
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
