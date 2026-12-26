package com.liquidisland.app.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.session.MediaController
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent

/**
 * Safely dispatches targeted media KeyEvents to a specific app package (e.g., Brave Browser)
 * and provides safe app-launch fallbacks when playback cannot be resumed silently.
 */
object MediaKeyDispatcher {
    private const val TAG = "MediaKeyDispatcher"

    /**
     * Dispatches ACTION_DOWN and ACTION_UP for [keyCode] directly to [packageName].
     * Uses the cached [controller] if present, plus explicit receiver broadcasts for
     * packages whose media session was torn down after pausing.
     */
    fun dispatchMediaKeyToPackage(
        context: Context,
        packageName: String,
        keyCode: Int,
        controller: MediaController? = null
    ): Boolean {
        if (packageName.isBlank()) return false
        var dispatched = false
        val eventTime = SystemClock.uptimeMillis()
        val downEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0)
        val upEvent = KeyEvent(eventTime, eventTime + 20L, KeyEvent.ACTION_UP, keyCode, 0)

        // 1. Try cached MediaController directly if it belongs to the target package.
        if (controller != null && runCatching { controller.packageName == packageName }.getOrDefault(false)) {
            try {
                val downOk = controller.dispatchMediaButtonEvent(downEvent)
                val upOk = controller.dispatchMediaButtonEvent(upEvent)
                if (downOk || upOk) {
                    dispatched = true
                    SafeLog.d(TAG, "Dispatched keyCode=$keyCode via cached MediaController for $packageName")
                }
            } catch (t: Throwable) {
                SafeLog.w(TAG, "Cached MediaController key dispatch failed for $packageName", t)
            }
        }

        // 2. Query explicit ACTION_MEDIA_BUTTON broadcast receivers inside the target package.
        try {
            val probeIntent = Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(packageName)
            val receivers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.queryBroadcastReceivers(
                    probeIntent,
                    PackageManager.ResolveInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.queryBroadcastReceivers(probeIntent, 0)
            }

            for (resolveInfo in receivers) {
                val activityInfo = resolveInfo.activityInfo ?: continue
                if (activityInfo.packageName != packageName) continue
                val component = ComponentName(activityInfo.packageName, activityInfo.name)
                try {
                    val downBroadcast = Intent(Intent.ACTION_MEDIA_BUTTON)
                        .setComponent(component)
                        .putExtra(Intent.EXTRA_KEY_EVENT, downEvent)
                    val upBroadcast = Intent(Intent.ACTION_MEDIA_BUTTON)
                        .setComponent(component)
                        .putExtra(Intent.EXTRA_KEY_EVENT, upEvent)
                    context.sendBroadcast(downBroadcast)
                    context.sendBroadcast(upBroadcast)
                    dispatched = true
                    SafeLog.d(TAG, "Sent explicit MEDIA_BUTTON ($keyCode) to ${component.flattenToShortString()}")
                } catch (t: Throwable) {
                    SafeLog.w(TAG, "Explicit MEDIA_BUTTON broadcast failed for ${component.flattenToShortString()}", t)
                }
            }
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed querying MEDIA_BUTTON receivers for $packageName", t)
        }

        // 3. Fallback package-scoped ACTION_MEDIA_BUTTON broadcast.
        if (!dispatched) {
            try {
                val downBroadcast = Intent(Intent.ACTION_MEDIA_BUTTON)
                    .setPackage(packageName)
                    .putExtra(Intent.EXTRA_KEY_EVENT, downEvent)
                val upBroadcast = Intent(Intent.ACTION_MEDIA_BUTTON)
                    .setPackage(packageName)
                    .putExtra(Intent.EXTRA_KEY_EVENT, upEvent)
                context.sendBroadcast(downBroadcast)
                context.sendBroadcast(upBroadcast)
                dispatched = true
                SafeLog.d(TAG, "Sent package-scoped MEDIA_BUTTON ($keyCode) to $packageName")
            } catch (t: Throwable) {
                SafeLog.w(TAG, "Package-scoped MEDIA_BUTTON broadcast failed for $packageName", t)
            }
        }

        return dispatched
    }

    /**
     * Gracefully launches the target app's main launcher Activity as a fallback.
     */
    fun launchAppMainIntent(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent == null) {
                SafeLog.w(TAG, "No launch intent found for $packageName")
                return false
            }
            launchIntent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            )
            context.startActivity(launchIntent)
            SafeLog.d(TAG, "Launched fallback main intent for $packageName")
            true
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed launching fallback main intent for $packageName", t)
            false
        }
    }
}
