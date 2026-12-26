package com.liquidisland.app.service

import android.app.Notification
import android.content.ComponentName
import android.media.session.MediaSession
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.liquidisland.app.data.MediaSessionRepository
import com.liquidisland.app.util.SafeLog

/**
 * NotificationListenerService powering active MediaSession observation and
 * secondary notification-based MediaSession.Token discovery (e.g., Brave Browser).
 */
class IslandNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        try {
            val componentName = ComponentName(this, IslandNotificationListenerService::class.java)
            MediaSessionRepository.onListenerConnected(applicationContext, componentName)
            scanActiveNotificationsForMedia()
            SafeLog.d(TAG, "NotificationListener connected")
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Error in onListenerConnected", t)
        }
    }

    override fun onListenerDisconnected() {
        try {
            MediaSessionRepository.onListenerDisconnected()
            SafeLog.d(TAG, "NotificationListener disconnected")
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Error in onListenerDisconnected", t)
        }
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        try {
            val token = extractMediaSessionToken(sbn.notification)
            if (token != null) {
                MediaSessionRepository.onMediaNotificationToken(
                    context = applicationContext,
                    token = token,
                    packageName = sbn.packageName.orEmpty()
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
            MediaSessionRepository.onListenerDisconnected()
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Error cleaning up in onDestroy", t)
        }
        super.onDestroy()
    }

    private fun scanActiveNotificationsForMedia() {
        try {
            val active = activeNotifications ?: return
            for (sbn in active) {
                val token = extractMediaSessionToken(sbn.notification) ?: continue
                MediaSessionRepository.onMediaNotificationToken(
                    context = applicationContext,
                    token = token,
                    packageName = sbn.packageName.orEmpty()
                )
            }
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed scanning active notifications for media tokens", t)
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

    private companion object {
        const val TAG = "IslandNotifListener"
    }
}
