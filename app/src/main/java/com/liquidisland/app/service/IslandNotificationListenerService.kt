package com.liquidisland.app.service

import android.app.Notification
import android.content.ComponentName
import android.content.res.Configuration
import android.media.session.MediaSession
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.liquidisland.app.data.IslandStateHolder
import com.liquidisland.app.data.MediaSessionRepository
import com.liquidisland.app.modules.DownloadProgressManager
import com.liquidisland.app.modules.OtpCatcherManager
import com.liquidisland.app.util.SafeLog

/**
 * NotificationListenerService hosting the entire Liquid Island runtime with NO Foreground Service:
 * 1. Hosts the interactive WindowManager Dynamic Island overlay via [IslandOverlayController]
 * 2. Active MediaSession observation & Brave Browser pause/dismissal fix (Phase 1)
 * 3. Offline OTP Catcher local notification parsing (Phase 2, zero INTERNET)
 * 4. Live Download Progress Ring mirroring ongoing progress bars (Phase 2)
 */
class IslandNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        try {
            IslandStateHolder.ensureInitialized(applicationContext)
            val componentName = ComponentName(this, IslandNotificationListenerService::class.java)
            MediaSessionRepository.onListenerConnected(applicationContext, componentName)
            scanActiveNotifications()
            IslandOverlayController.bind(this)
            SafeLog.d(TAG, "NotificationListener connected & overlay bound")
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Error in onListenerConnected", t)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        try {
            IslandOverlayController.onConfigurationChanged(newConfig)
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Error forwarding configuration change to overlay", t)
        }
    }

    override fun onListenerDisconnected() {
        try {
            IslandOverlayController.unbind()
            MediaSessionRepository.onListenerDisconnected()
            DownloadProgressManager.clearAll()
            SafeLog.d(TAG, "NotificationListener disconnected & overlay unbound")
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Error in onListenerDisconnected", t)
        }
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        try {
            IslandStateHolder.ensureInitialized(applicationContext)
            val notification = sbn.notification ?: return
            val pkg = sbn.packageName.orEmpty()

            // Phase 1: Media session discovery
            val token = extractMediaSessionToken(notification)
            if (token != null) {
                MediaSessionRepository.onMediaNotificationToken(
                    context = applicationContext,
                    token = token,
                    packageName = pkg
                )
            }

            val extras = notification.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
                ?: extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

            // Phase 2: Offline OTP Catcher (local only, zero network)
            if (title.isNotBlank() || text.isNotBlank()) {
                OtpCatcherManager.inspectNotification(
                    title = title,
                    body = text,
                    sourceLabel = resolveAppLabel(pkg)
                )
            }

            // Phase 2: Live Download Progress Ring
            if (extras != null) {
                val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
                val progress = extras.getInt(Notification.EXTRA_PROGRESS, 0)
                val indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
                val isOngoing = sbn.isOngoing || (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
                DownloadProgressManager.updateFromNotification(
                    key = sbn.key.orEmpty(),
                    packageName = pkg,
                    appLabel = resolveAppLabel(pkg),
                    title = title.ifBlank { text },
                    progress = progress,
                    max = max,
                    indeterminate = indeterminate,
                    isOngoing = isOngoing
                )
            }
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Error in onNotificationPosted", t)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        try {
            val pkg = sbn.packageName ?: return
            sbn.key?.let { DownloadProgressManager.removeByKey(it) }

            val hasToken = extractMediaSessionToken(sbn.notification) != null
            if (hasToken || pkg == MediaSessionRepository.mediaState.value.packageName) {
                // Repository keeps the media pill pinned from cache (Brave Browser fix).
                MediaSessionRepository.onNotificationRemoved(pkg)
            }
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Error in onNotificationRemoved", t)
        }
    }

    override fun onDestroy() {
        try {
            IslandOverlayController.unbind()
            MediaSessionRepository.onListenerDisconnected()
            DownloadProgressManager.clearAll()
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Error cleaning up in onDestroy", t)
        }
        super.onDestroy()
    }

    private fun scanActiveNotifications() {
        try {
            val active = activeNotifications ?: return
            for (sbn in active) {
                if (sbn.packageName == packageName) continue
                val notification = sbn.notification ?: continue
                val token = extractMediaSessionToken(notification)
                if (token != null) {
                    MediaSessionRepository.onMediaNotificationToken(
                        context = applicationContext,
                        token = token,
                        packageName = sbn.packageName.orEmpty()
                    )
                }
                val extras = notification.extras ?: continue
                val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
                val progress = extras.getInt(Notification.EXTRA_PROGRESS, 0)
                val indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
                val isOngoing = sbn.isOngoing || (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
                if (isOngoing && (indeterminate || max > 0)) {
                    val pkg = sbn.packageName.orEmpty()
                    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                    DownloadProgressManager.updateFromNotification(
                        key = sbn.key.orEmpty(),
                        packageName = pkg,
                        appLabel = resolveAppLabel(pkg),
                        title = title,
                        progress = progress,
                        max = max,
                        indeterminate = indeterminate,
                        isOngoing = true
                    )
                }
            }
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed scanning active notifications", t)
        }
    }

    private fun extractMediaSessionToken(notification: Notification?): MediaSession.Token? {
        val extras = notification?.extras ?: return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
            } else {
                @Suppress("DEPRECATION")
                extras.getParcelable(Notification.EXTRA_MEDIA_SESSION)
            }
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed extracting EXTRA_MEDIA_SESSION token", t)
            null
        }
    }

    private fun resolveAppLabel(packageName: String): String {
        if (packageName.isBlank()) return "App"
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: Throwable) {
            packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }

    private companion object {
        const val TAG = "IslandNotifListener"
    }
}
